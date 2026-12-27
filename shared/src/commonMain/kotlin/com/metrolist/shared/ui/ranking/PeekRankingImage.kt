package com.metrolist.shared.ui.ranking

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.peek.PeekRatingGroup

internal const val PEEK_RANKING_WIDTH = 1400
internal const val PEEK_RANKING_HEIGHT = 1878

/** The looks Music Companion offers, in its order. Only some show the cover of every song. */
internal enum class PeekRankingStyle(
    val showsSongCovers: Boolean = false,
) {
    EXPRESSIVE,
    GLASS(showsSongCovers = true),
    NEON(showsSongCovers = true),
    LIQUID,
}

/** One song of a ranking image. [place] is 1 to 3 for the best songs, which stand out. */
internal class PeekRankingSong(
    val number: Int,
    val title: String,
    /** Whose song it is, if the image shows several artists. */
    val artist: String?,
    val album: String?,
    val imageUrl: String?,
    val rating: Double,
    val place: Int?,
)

internal sealed interface PeekRankingPage {
    data object Cover : PeekRankingPage

    class Songs(
        val songs: List<PeekRankingSong>,
        val number: Int,
        val count: Int,
    ) : PeekRankingPage

    /** What the user thinks of the artist or album and what else they rated. At least one of the two is there. */
    class Words(
        val thoughts: String?,
        val comparison: PeekRankingComparison?,
    ) : PeekRankingPage
}

/** What a ranking image says, already in the user's language. */
internal class PeekRankingTexts(
    val brand: String,
    val heading: String,
    /** What kind of image this is, such as Artist Ranking. */
    val kind: String,
    val songCount: String,
    val legend: List<Pair<Double, String>>,
    val words: PeekRankingWordTexts,
    val shared: PeekRankingArtistTexts? = null,
)

/** What only an image of several artists says. The numbers stand next to the labels or are already part of them. */
internal class PeekRankingArtistTexts(
    val artists: String,
    val songs: String,
    val rating: String,
    val artistCount: String,
    /** How many songs each artist has in the image, in the order of the artists. */
    val songCounts: List<String>,
)

/**
 * PeekMusic: the ranking of one album, one artist or several artists together as Music Companion exports it.
 * Songs rated 0 are left out.
 */
internal class PeekRanking(
    groups: List<PeekRatingGroup>,
    val isAlbum: Boolean,
    /** What the user calls the album in the image. */
    albumName: String? = null,
) {
    /** The artists who share the image, if there are several. */
    val artists: List<PeekRatingGroup> = groups.takeIf { it.size > 1 }.orEmpty()
    val isShared: Boolean = artists.isNotEmpty()
    val name: String = albumName?.takeIf { isAlbum } ?: groups.joinToString(" • ") { it.name }
    val artist: String =
        if (isAlbum) {
            groups
                .first()
                .artists
                .firstOrNull()
                .orEmpty()
        } else {
            name
        }
    val album: String? = name.takeIf { isAlbum }
    val imageUrls: List<String?> = groups.map { it.imageUrl }

    /** The songs of each group in the order of the image: an album as it plays, an artist from the best song down. */
    private val songs: List<List<PeekCompanionApi.RatedSong>> =
        groups.map { group ->
            group.songs.filter { it.rating > 0 }.sortedWith(
                if (isAlbum) compareBy({ it.discNumber }, { it.trackNumber }) else BestFirst,
            )
        }

    /** The last place there is; with several artists that of the artist with the most songs. */
    val places: Int = songs.maxOf { it.size }

    val average: Double = groups.sumOf { score(it, isAlbum) * it.count } / groups.sumOf { it.count }

    /** How many songs of each artist are in [range]. */
    fun counts(range: IntRange): List<Int> = songs.map { list -> list.indices.count { it + 1 in range } }

    /** The songs on the places in [range], counted from 1 for each artist, with their number in the image. */
    fun select(range: IntRange): List<IndexedValue<PeekCompanionApi.RatedSong>> {
        if (!isShared) return songs.single().withIndex().filter { it.index + 1 in range }
        // A song that two of the artists made together is there once
        return songs
            .flatMap { list -> list.filterIndexed { index, _ -> index + 1 in range } }
            .distinctBy { it.songId }
            .sortedWith(BestFirst)
            .withIndex()
            .toList()
    }

    fun pages(
        selected: List<IndexedValue<PeekCompanionApi.RatedSong>>,
        withCover: Boolean,
        words: PeekRankingPage.Words? = null,
    ): List<PeekRankingPage> {
        val chunks = mutableListOf<List<IndexedValue<PeekCompanionApi.RatedSong>>>()
        var rest = selected
        while (rest.isNotEmpty()) {
            val size = songsPerPage(rest.size)
            chunks += rest.take(size)
            rest = rest.drop(size)
        }
        val songPages =
            chunks.mapIndexed { page, chunk ->
                val best = if (isAlbum) chunk.sortedByDescending { it.value.rating }.take(3).map { it.index } else listOf(0, 1, 2)
                PeekRankingPage.Songs(
                    songs =
                        chunk.map { (index, song) ->
                            PeekRankingSong(
                                number = index + 1,
                                title = song.title,
                                artist = song.artists.joinToString().takeIf { isShared },
                                album = song.album.takeIf { !isAlbum },
                                imageUrl = song.imageUrl,
                                rating = song.rating,
                                place = (best.indexOf(index) + 1).takeIf { it > 0 },
                            )
                        },
                    number = page + 1,
                    count = chunks.size,
                )
            }
        return listOfNotNull(PeekRankingPage.Cover.takeIf { withCover }) + songPages + listOfNotNull(words)
    }

    companion object {
        /** Music Companion puts no more artists into one image. */
        const val MAX_ARTISTS = 5

        /** Music Companion pulls an artist with few ratings towards 7, so one loved song does not beat a whole career. */
        fun score(
            group: PeekRatingGroup,
            isAlbum: Boolean,
        ): Double = if (isAlbum) group.average else (7 * 5 + group.average * group.count) / (5 + group.count)

        private val BestFirst =
            compareByDescending<PeekCompanionApi.RatedSong> { it.rating }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }
}

internal fun songsPerPage(songs: Int): Int =
    when {
        songs <= 10 -> 10
        songs <= 15 -> 15
        else -> 20
    }

/** The colors Neon can glow in, the one of Music Companion first. */
internal val PeekRankingNeonAccents =
    listOf(0xFFFF2D78, 0xFF00E5FF, 0xFF69FF47, 0xFFFFD600, 0xFFFF6B35, 0xFFB388FF).map(::Color)

/** What the images of a ranking show, whatever their style. */
internal class PeekRankingContent(
    val ranking: PeekRanking,
    val texts: PeekRankingTexts,
    val songCount: Int,
    val username: String?,
    /** The cover of the album or a picture of each artist. */
    val artworks: List<ImageBitmap?>,
    /** The covers of the songs by their address, as far as they could be loaded. */
    val songCovers: Map<String, ImageBitmap>,
    val colors: PeekRankingColors,
    val edges: PeekRankingEdges?,
    val background: PeekRankingBackground = PeekRankingBackground.Automatic,
    /** The cover prepared as [PeekRankingBackground.Picture], if that is chosen and there is a cover. */
    val backdrop: ImageBitmap? = null,
    val neonAccent: Color = PeekRankingNeonAccents.first(),
    /** The covers of what the image compares with, by their address. */
    val rivalCovers: Map<String, ImageBitmap> = emptyMap(),
) {
    val solid: Color? get() = (background as? PeekRankingBackground.Solid)?.color
    val artwork: ImageBitmap? get() = artworks.first()
}

/** Draws the pages of a ranking image, for the preview and for the saved file alike. */
internal abstract class PeekRankingRenderer(
    protected val content: PeekRankingContent,
    private val measurer: TextMeasurer,
    private val textStyle: TextStyle,
) {
    /** Draws [page] with [scale] times the usual number of pixels on each side. */
    fun render(
        page: PeekRankingPage,
        scale: Int = 1,
    ): ImageBitmap {
        val bitmap = ImageBitmap(PEEK_RANKING_WIDTH * scale, PEEK_RANKING_HEIGHT * scale)
        val canvas = Canvas(bitmap).apply { scale(scale.toFloat(), scale.toFloat()) }
        val size = Size(PEEK_RANKING_WIDTH.toFloat(), PEEK_RANKING_HEIGHT.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, size) {
            when (page) {
                PeekRankingPage.Cover -> content.texts.shared?.let { drawArtists(it) } ?: drawCover()
                is PeekRankingPage.Songs -> drawSongs(page)
                is PeekRankingPage.Words -> drawWords(page)
            }
        }
        return bitmap
    }

    protected abstract fun DrawScope.drawCover()

    /** The cover page for several artists. */
    protected abstract fun DrawScope.drawArtists(texts: PeekRankingArtistTexts)

    protected abstract fun DrawScope.drawSongs(page: PeekRankingPage.Songs)

    protected abstract fun DrawScope.drawWords(page: PeekRankingPage.Words)

    /** Fills the image with its cover, as far as [brightness] lets it through. */
    protected fun DrawScope.drawBackdrop(
        image: ImageBitmap,
        brightness: Float,
        alpha: Float = 1f,
    ) {
        val size = IntSize(PEEK_RANKING_WIDTH, PEEK_RANKING_HEIGHT)
        drawImage(image, dstSize = size, alpha = alpha, filterQuality = FilterQuality.Medium)
        drawRect(Color.Black.copy(alpha = (1 - brightness) * alpha))
    }

    protected val isBlurred: Boolean get() = (content.background as? PeekRankingBackground.Picture)?.let { it.blur > 0 } == true

    protected fun wordsHeading(page: PeekRankingPage.Words): String =
        with(content.texts.words) {
            listOfNotNull(thoughts.takeIf { page.thoughts != null }, comparison.takeIf { page.comparison != null }).joinToString(" & ")
        }

    /**
     * Puts the thoughts above the comparison into [area]. [panel] draws the box around the text, which keeps [padding]
     * to it and leaves [titleSpace] above; [card] draws one of the compared things, centered in its box.
     */
    protected fun DrawScope.drawWordsIn(
        area: Rect,
        page: PeekRankingPage.Words,
        padding: Float,
        titleSpace: Float,
        textSize: Float,
        textColor: Color,
        monospace: Boolean,
        cardGap: Float,
        panel: DrawScope.(Rect) -> Unit,
        card: DrawScope.(PeekRankingCard, Rect) -> Unit,
    ) {
        val comparison = page.comparison
        var top = area.top
        page.thoughts?.let { thoughts ->
            val space = (if (comparison == null) area.height else area.height * 0.42f) - 2 * padding - titleSpace
            val text = measureParagraph(thoughts, textSize, textColor, area.width - 2 * padding, space, monospace)
            val height = text.size.height + 2 * padding + titleSpace
            if (comparison == null) top += (area.height - height) / 2
            panel(Rect(Offset(area.left, top), Size(area.width, height)))
            drawText(text, topLeft = Offset(area.left + padding, top + padding + titleSpace))
            top += height + 24
        }
        if (comparison == null) return
        val unit = (area.width - 2 * cardGap) / 3
        val side = unit * 0.85f
        val center = unit * 1.3f
        val words = content.texts.words

        fun rival(
            rival: PeekRankingRival,
            relation: PeekRankingRelation,
            label: String,
        ) = PeekRankingCard(relation, label, rival.name, rival.artist, rival.imageUrl?.let(content.rivalCovers::get), rival.average)

        fun box(
            left: Float,
            width: Float,
        ) = Rect(left, top, left + width, area.bottom)
        comparison.better?.let { card(rival(it, PeekRankingRelation.BETTER, words.better), box(area.left, side)) }
        val ranking = content.ranking
        card(
            PeekRankingCard(
                PeekRankingRelation.CURRENT,
                words.current,
                ranking.name,
                ranking.artist.takeIf { ranking.isAlbum },
                content.artwork,
                ranking.average,
            ),
            box(area.left + side + cardGap, center),
        )
        comparison.worse?.let { card(rival(it, PeekRankingRelation.WORSE, words.worse), box(area.right - side, side)) }
    }

    /** A text over several lines, smaller when it needs more than [maxHeight] and cut off if that is not enough. */
    private fun measureParagraph(
        text: String,
        size: Float,
        color: Color,
        maxWidth: Float,
        maxHeight: Float,
        monospace: Boolean,
    ): TextLayoutResult {
        fun layout(
            size: Float,
            lines: Int,
        ) = measurer.measure(
            text,
            style =
                textStyle.copy(
                    color = color,
                    fontSize = size.sp,
                    lineHeight = (size * 1.6f).sp,
                    fontWeight = FontWeight(500),
                    fontFamily = if (monospace) FontFamily.Monospace else textStyle.fontFamily,
                ),
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxWidth.toInt()),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f),
        )
        return generateSequence(size) { it - 1 }
            .takeWhile { it >= SMALLEST_PARAGRAPH }
            .map { layout(it, Int.MAX_VALUE) }
            .firstOrNull { it.size.height <= maxHeight }
            ?: layout(SMALLEST_PARAGRAPH, (maxHeight / (SMALLEST_PARAGRAPH * 1.6f)).toInt().coerceAtLeast(1))
    }

    protected fun measure(
        text: String,
        size: Float,
        weight: Int,
        color: Color,
        maxWidth: Float = PEEK_RANKING_WIDTH.toFloat(),
        spacing: Float = 0f,
        monospace: Boolean = false,
        glow: Color? = null,
        glowSize: Float = 0f,
        lines: Int = 1,
    ): TextLayoutResult =
        measurer.measure(
            text,
            style =
                textStyle.copy(
                    color = color,
                    fontSize = size.sp,
                    lineHeight = (size * 1.2f).sp,
                    fontWeight = FontWeight(weight),
                    fontFamily = if (monospace) FontFamily.Monospace else textStyle.fontFamily,
                    letterSpacing = spacing.em,
                    fontFeatureSettings = "tnum",
                    textAlign = if (lines > 1) TextAlign.Center else TextAlign.Unspecified,
                    shadow = glow?.let { Shadow(it, Offset.Zero, glowSize) },
                ),
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = maxWidth.toInt().coerceAtLeast(0)),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f),
        )

    protected fun DrawScope.drawCentered(
        text: TextLayoutResult,
        centerY: Float,
    ) = drawText(text, (PEEK_RANKING_WIDTH - text.size.width) / 2f, centerY)

    /** The title of a song from [left] to [right], followed by its artist if the image shows several. */
    protected fun DrawScope.drawSongTitle(
        song: PeekRankingSong,
        size: Float,
        weight: Int,
        color: Color,
        left: Float,
        right: Float,
        centerY: Float,
    ) {
        val gap = size * 0.7f
        val artist =
            song.artist?.let { measure(it, size - 3, 500, color.copy(alpha = color.alpha * 0.65f), (right - left) * 0.4f) }
        val space = right - left - if (artist == null) 0f else artist.size.width + gap
        val title = measure(song.title, size, weight, color, space)
        drawText(title, left, centerY)
        if (artist != null) drawText(artist, left + title.size.width + gap, centerY)
    }

    /**
     * Explains the rating colors in one line around [centerY], smaller when a translation needs more than [maxWidth].
     * [background] gets the left edge and the width of the line.
     */
    protected fun DrawScope.drawLegend(
        centerY: Float,
        maxWidth: Float,
        textSize: Float,
        weight: Int,
        color: Color,
        swatchSize: Float,
        swatchGap: Float,
        gap: Float,
        background: DrawScope.(left: Float, width: Float) -> Unit,
        swatch: DrawScope.(rating: Double, center: Offset) -> Unit,
    ) {
        fun labels(size: Float) = content.texts.legend.map { (rating, label) -> rating to measure(label, size, weight, color) }

        fun width(labels: List<Pair<Double, TextLayoutResult>>) =
            labels.sumOf { it.second.size.width }.toFloat() + labels.size * (swatchSize + swatchGap) + (labels.size - 1) * gap

        val sizes = generateSequence(textSize) { it - 1 }.takeWhile { it >= 12 }.map(::labels)
        val labels = sizes.firstOrNull { width(it) <= maxWidth } ?: labels(12f)
        val width = width(labels)
        var left = (PEEK_RANKING_WIDTH - width) / 2
        background(left, width)
        labels.forEach { (rating, label) ->
            swatch(rating, Offset(left + swatchSize / 2, centerY))
            drawText(label, left + swatchSize + swatchGap, centerY)
            left += swatchSize + swatchGap + label.size.width + gap
        }
    }

    companion object {
        private const val SMALLEST_PARAGRAPH = 18f

        fun create(
            style: PeekRankingStyle,
            content: PeekRankingContent,
            measurer: TextMeasurer,
            textStyle: TextStyle,
        ): PeekRankingRenderer =
            when (style) {
                PeekRankingStyle.EXPRESSIVE -> PeekRankingExpressive(content, measurer, textStyle)
                PeekRankingStyle.GLASS -> PeekRankingGlow(neon = false, content, measurer, textStyle)
                PeekRankingStyle.NEON -> PeekRankingGlow(neon = true, content, measurer, textStyle)
                PeekRankingStyle.LIQUID -> PeekRankingLiquid(content, measurer, textStyle)
            }
    }
}

/** Text gets smaller the more [rows] share a page. */
internal fun rowSize(
    rows: Int,
    few: Float,
    some: Float,
    many: Float,
): Float =
    when (rows) {
        10 -> few
        15 -> some
        else -> many
    }
