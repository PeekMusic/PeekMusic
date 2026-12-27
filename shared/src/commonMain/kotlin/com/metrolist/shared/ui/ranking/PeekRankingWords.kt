package com.metrolist.shared.ui.ranking

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.metrolist.shared.peek.PeekRatingGroup

/** Another artist or album that the user rated better or worse. */
internal data class PeekRankingRival(
    val id: String,
    val name: String,
    /** Whose album it is; null for an artist. */
    val artist: String?,
    val imageUrl: String?,
    val average: Double,
    /** album, ep or single; null for an artist. */
    val albumType: String?,
)

/** What an image compares its artist or album with. */
internal data class PeekRankingComparison(
    val better: PeekRankingRival?,
    val worse: PeekRankingRival?,
)

/** Everything there is to compare one artist or album with, the closest first. */
internal class PeekRankingRivals(
    group: PeekRatingGroup,
    isAlbum: Boolean,
    others: List<PeekRatingGroup>,
) {
    val better: List<PeekRankingRival>
    val worse: List<PeekRankingRival>

    init {
        // Compared as shown, so that no "better" one has the same number
        fun PeekRatingGroup.shown() = PeekRanking.score(this, isAlbum).toOneDecimal().toDouble()
        val own = group.shown()
        val type = group.songs.firstOrNull()?.albumType
        val (above, below) =
            others
                .filter { it.id != group.id && it.shown() != own }
                .map {
                    PeekRankingRival(
                        id = it.id,
                        name = it.name,
                        artist = it.artists.firstOrNull().takeIf { isAlbum },
                        imageUrl = it.imageUrl,
                        average = it.shown(),
                        albumType =
                            it.songs
                                .firstOrNull()
                                ?.albumType
                                .takeIf { isAlbum },
                    )
                }.partition { it.average > own }
        // Albums are first compared with albums, singles with singles
        val sameTypeFirst = compareByDescending<PeekRankingRival> { it.albumType == type }
        better = above.sortedWith(sameTypeFirst.thenBy { it.average }.thenBy { it.name }).take(MAX)
        worse = below.sortedWith(sameTypeFirst.thenByDescending { it.average }.thenBy { it.name }).take(MAX)
    }

    private companion object {
        const val MAX = 50
    }
}

internal enum class PeekRankingRelation { BETTER, CURRENT, WORSE }

/** One of the up to three things next to each other on the comparison page. */
internal class PeekRankingCard(
    val relation: PeekRankingRelation,
    val label: String,
    val name: String,
    val artist: String?,
    val image: ImageBitmap?,
    val average: Double,
) {
    val isCurrent: Boolean get() = relation == PeekRankingRelation.CURRENT
}

/** What only the page with thoughts and comparisons says. */
internal class PeekRankingWordTexts(
    val thoughts: String,
    val comparison: String,
    val better: String,
    val worse: String,
    /** Artist or Album */
    val current: String,
)

/** What lies behind a ranking image. */
internal sealed interface PeekRankingBackground {
    /** Made from the colors of the cover, as each style does it. */
    data object Automatic : PeekRankingBackground

    /** One color; null takes the first one the cover offers. */
    data class Solid(
        val color: Color?,
    ) : PeekRankingBackground

    /** The cover itself, blurred by up to [MAX_BLUR]. */
    data class Picture(
        val blur: Int,
    ) : PeekRankingBackground

    companion object {
        const val MAX_BLUR = 30
    }
}
