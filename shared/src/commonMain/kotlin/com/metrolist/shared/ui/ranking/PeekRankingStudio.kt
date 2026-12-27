package com.metrolist.shared.ui.ranking

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.n_artist
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.peek.PeekRatingGroup
import com.metrolist.shared.ui.utils.configurePreparedArtwork
import com.metrolist.shared.ui.utils.toImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import kotlin.time.Duration.Companion.seconds

/** Which places of a ranking are in the image. Without a [last] one it ends with the last song. */
internal data class PeekRankingPlaces(
    val first: Int = 1,
    val last: Int? = null,
) {
    fun within(total: Int): IntRange {
        val start = first.coerceIn(1, total)
        return start..(last ?: total).coerceIn(start, total)
    }
}

/** Everything the user chose for the images of one ranking. */
internal data class PeekRankingRequest(
    val groups: List<PeekRatingGroup>,
    val isAlbum: Boolean,
    val albumName: String?,
    val style: PeekRankingStyle,
    val neonAccent: Color,
    val places: PeekRankingPlaces,
    val withCover: Boolean,
    val username: String?,
    val background: PeekRankingBackground,
    val thoughts: String?,
    val comparison: PeekRankingComparison?,
)

/** The pages a [request] leads to, known before any cover is loaded. */
internal class PeekRankingPlan(
    val request: PeekRankingRequest,
) {
    val ranking = PeekRanking(request.groups, request.isAlbum, request.albumName)
    val range = request.places.within(ranking.places)
    val selected = ranking.select(range)
    val pages: List<PeekRankingPage> =
        ranking.pages(
            selected,
            request.withCover,
            PeekRankingPage.Words(request.thoughts, request.comparison).takeIf {
                !ranking.isShared && (it.thoughts != null || it.comparison != null)
            },
        )
}

/** A plan with all its covers, ready to be drawn. */
internal class PeekRankingPrepared(
    val plan: PeekRankingPlan,
    val renderer: PeekRankingRenderer,
    /** The background colors the cover offers; empty without a cover. */
    val palette: List<Color>,
)

/** What does not depend on the chosen songs, in the user's language. */
internal class PeekRankingWording(
    val brand: String,
    val heading: String,
    val kind: String,
    val legend: List<Pair<Double, String>>,
    val artists: String,
    val songs: String,
    val rating: String,
    val words: PeekRankingWordTexts,
)

/** Loads the covers for ranking images and keeps those of the last one, so that a changed option shows at once. */
internal class PeekRankingStudio(
    private val context: PlatformContext,
    private val measurer: TextMeasurer,
    private val textStyle: TextStyle,
    private val wording: PeekRankingWording,
    /** How many times larger than usual the images get. */
    private val scale: Int = 1,
) {
    private var artwork: Artwork? = null
    private var backdrop: Triple<ImageBitmap, Int, ImageBitmap>? = null
    private var covers = emptyMap<String, ImageBitmap>()

    suspend fun prepare(plan: PeekRankingPlan): PeekRankingPrepared {
        val request = plan.request
        val artwork = artwork(plan.ranking.imageUrls)
        val cover = artwork.images.first()
        val songUrls =
            if (request.style.showsSongCovers) {
                plan.pages
                    .filterIsInstance<PeekRankingPage.Songs>()
                    .flatMap { it.songs }
                    .mapNotNull { it.imageUrl }
            } else {
                emptyList()
            }
        val rivalUrls = listOfNotNull(request.comparison?.better?.imageUrl, request.comparison?.worse?.imageUrl)
        val wanted = songUrls.toSet().associateBy { it } + rivalUrls.associateBy { RIVAL + it }
        val loaded =
            coroutineScope {
                (wanted - covers.keys)
                    .map { (key, url) ->
                        async { load(url, if (key.startsWith(RIVAL)) RIVAL_COVER_SIZE else SONG_COVER_SIZE * scale)?.let { key to it } }
                    }.awaitAll()
            }.filterNotNull()
        covers = covers.filterKeys { it in wanted } + loaded
        val shared = covers

        val counts = plan.ranking.counts(plan.range).map { getPluralString(Res.plurals.n_song, it, it) }
        val artistCount = plan.ranking.artists.size
        val texts =
            PeekRankingTexts(
                brand = wording.brand,
                heading = wording.heading,
                kind = wording.kind,
                songCount = getPluralString(Res.plurals.n_song, plan.selected.size, plan.selected.size),
                legend = wording.legend,
                words = wording.words,
                shared =
                    if (plan.ranking.isShared) {
                        val artists = getPluralString(Res.plurals.n_artist, artistCount, artistCount)
                        PeekRankingArtistTexts(wording.artists, wording.songs, wording.rating, artists, counts)
                    } else {
                        null
                    },
            )
        return withContext(Dispatchers.Default) {
            val background = request.background.resolve(artwork, plan.ranking.isShared, request.style)
            val solid = (background as? PeekRankingBackground.Solid)?.color
            val content =
                PeekRankingContent(
                    ranking = plan.ranking,
                    texts = texts,
                    songCount = plan.selected.size,
                    username = request.username,
                    artworks = artwork.images,
                    songCovers = shared,
                    colors = if (solid == null) artwork.colors else PeekRankingColors.around(solid, cover),
                    edges = artwork.edges,
                    background = background,
                    backdrop = if (background is PeekRankingBackground.Picture && cover != null) backdrop(cover, background.blur) else null,
                    neonAccent = request.neonAccent,
                    rivalCovers = rivalUrls.mapNotNull { url -> shared[RIVAL + url]?.let { url to it } }.toMap(),
                )
            PeekRankingPrepared(plan, PeekRankingRenderer.create(request.style, content, measurer, textStyle), artwork.palette)
        }
    }

    private suspend fun artwork(urls: List<String?>): Artwork {
        artwork?.takeIf { it.urls == urls }?.let { return it }
        val size = if (urls.size == 1) 1024 else 576
        val images = coroutineScope { urls.map { url -> async { url?.let { load(it, size) } } }.awaitAll() }
        val image = images.first()
        return withContext(Dispatchers.Default) {
            val edges = image?.let(PeekRankingEdges::from)
            val palette = if (image == null || edges == null) emptyList() else coverPalette(image, edges)
            Artwork(urls, images, edges, PeekRankingColors.from(image, edges), palette)
        }.also { artwork = it }
    }

    private fun backdrop(
        cover: ImageBitmap,
        blur: Int,
    ): ImageBitmap {
        backdrop?.let { (image, level, result) -> if (image === cover && level == blur) return result }
        return rankingBackdrop(cover, blur).also { backdrop = Triple(cover, blur, it) }
    }

    private suspend fun load(
        url: String,
        size: Int,
    ): ImageBitmap? =
        try {
            withTimeoutOrNull(15.seconds) {
                SingletonImageLoader
                    .get(context)
                    .execute(
                        ImageRequest
                            .Builder(context)
                            .data(url)
                            .size(size)
                            .configurePreparedArtwork()
                            .build(),
                    ).image
                    ?.toImageBitmap()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

    /** The pictures, null for those that are missing, with the colors made from the first one. */
    private class Artwork(
        val urls: List<String?>,
        val images: List<ImageBitmap?>,
        val edges: PeekRankingEdges?,
        val colors: PeekRankingColors,
        val palette: List<Color>,
    )

    private fun PeekRankingBackground.resolve(
        artwork: Artwork,
        isShared: Boolean,
        style: PeekRankingStyle,
    ): PeekRankingBackground {
        if (this !is PeekRankingBackground.Solid) return this
        val color = color ?: (if (isShared) SharedPalette else artwork.palette).firstOrNull() ?: return PeekRankingBackground.Automatic
        return PeekRankingBackground.Solid(style.background(color))
    }

    private companion object {
        const val SONG_COVER_SIZE = 144
        const val RIVAL_COVER_SIZE = 640
        const val RIVAL = "rival:"
    }
}

/** [color] as it looks behind this style. Expressive makes its own tones of it, the others put white text on it. */
internal fun PeekRankingStyle.background(color: Color): Color = if (this == PeekRankingStyle.EXPRESSIVE) color else color.behindWhiteText()
