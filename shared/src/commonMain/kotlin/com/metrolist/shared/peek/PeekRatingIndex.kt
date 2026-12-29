package com.metrolist.shared.peek

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.utils.normalizeForSearch
import kotlin.math.abs

/** PeekMusic: finds the user's rating for a song in any list, from what is on the device and without asking. */
internal class PeekRatingIndex(
    /** Videos known to be a certain song; null when that song is not rated */
    private val byVideo: Map<String, Double?> = emptyMap(),
    rated: List<PeekCompanionApi.RatedSong> = emptyList(),
) {
    private val byTitle = rated.groupBy { it.title.matchKey() }

    fun ratingOf(song: SongItem): Double? = if (song.id in byVideo) byVideo[song.id] else sameSong(song)?.rating

    /**
     * YouTube Music has another video for each version of an album and Music Companion knows only some of them. A wrong
     * rating is worse than none, so title and all artists have to be the same, and the length or else the album.
     */
    private fun sameSong(song: SongItem): PeekCompanionApi.RatedSong? {
        val sameTitle = byTitle[song.title.matchKey()] ?: return null
        val artists = song.artists.mapTo(mutableSetOf()) { it.name.matchKey() }
        return sameTitle.singleOrNull { rated ->
            val seconds = rated.durationMs?.div(1000)
            val length = song.duration
            val fits =
                if (seconds != null && length != null) {
                    abs(length - seconds) <= LENGTH_TOLERANCE_SECONDS
                } else {
                    rated.album != null && rated.album.matchKey() == song.album?.name?.matchKey()
                }
            fits && rated.artists.mapTo(mutableSetOf()) { it.matchKey() } == artists
        }
    }

    private companion object {
        const val LENGTH_TOLERANCE_SECONDS = 3

        fun String.matchKey() = trim().normalizeForSearch()
    }
}
