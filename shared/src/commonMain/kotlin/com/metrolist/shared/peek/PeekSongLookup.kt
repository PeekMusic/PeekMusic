package com.metrolist.shared.peek

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** PeekMusic: finds the YouTube Music song of a rated song, for the rating playlists and the page with all ratings. */
internal class PeekSongLookup(
    private val database: MusicDatabase,
) {
    private val importer by lazy { PlaylistImportManager(database, GlobalYouTubeRepository.instance) }

    /** The certain match, null without one; a failure means YouTube Music could not be asked. */
    suspend fun find(song: PeekCompanionApi.RatedSong): Result<SongItem?> =
        try {
            val stored = song.videoId?.let { database.dao().getSongById(it) }
            Result.success(
                stored?.toSongItem()
                    ?: importer
                        .resolveImportTracks(listOf(song.toImportTrack()), destination = null, provider = ImportSourceType.SPOTIFY)
                        .firstOrNull()
                        ?.second,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Logger.w("PeekSongLookup", "Looking up a rated song failed: ${error.cause?.message ?: error.message}")
            Result.failure(error)
        }

    /** What YouTube Music offers for a song none of whose hits was a certain match. */
    suspend fun searchHits(song: PeekCompanionApi.RatedSong): List<SongItem> =
        try {
            GlobalYouTubeRepository.instance
                .searchFiltered("${song.artists.joinToString(" ")} ${song.title}", SearchFilter.SONG, allowOfflineFallback = false)
                .items
                .filterIsInstance<SongItem>()
                .take(MAX_CANDIDATES)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Logger.w("PeekSongLookup", "Searching candidates failed: ${error.message}")
            emptyList()
        }

    private fun PeekCompanionApi.RatedSong.toImportTrack() =
        PlaylistImportManager.CsvTrack(
            title = title,
            artist = artists.joinToString(),
            videoId = videoId,
            album = album.orEmpty(),
            durationSeconds = durationMs?.div(1000),
        )

    companion object {
        private const val MAX_CANDIDATES = 5

        /** Between two lookups, because YouTube blocks a connection that searches too much. */
        val LOOKUP_PAUSE = 4.seconds

        /** Weeks start on Monday, in the user's time zone. */
        fun currentWeek(): Long {
            val today =
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
            return (today.toEpochDays() + 3) / 7
        }

        /** Includes the video, so a song whose video an admin picked is tried again at once. */
        fun PeekCompanionApi.RatedSong.missKey() = songId.substringBefore('-') + videoId.orEmpty()

        // Songs YouTube Music does not have are searched again only once a week
        fun storedMisses(week: Long): MutableSet<String> {
            val stored = Settings.shared.peekRatingPlaylistMisses
            if (stored.substringBefore(':') != week.toString()) return mutableSetOf()
            return stored
                .substringAfter(':')
                .split(',')
                .filterTo(mutableSetOf(), String::isNotBlank)
        }

        /** Keeps what the playlists and the page with all ratings found out in between. */
        fun addMisses(
            week: Long,
            misses: Set<String>,
        ) {
            Settings.shared.peekRatingPlaylistMisses = "$week:${(storedMisses(week) + misses).joinToString(",")}"
        }
    }
}
