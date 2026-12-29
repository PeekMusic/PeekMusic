package com.metrolist.shared.peek

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.utils.Logger
import com.metrolist.shared.utils.normalizeForSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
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
            val track = song.toImportTrack()
            Result.success(
                stored?.toSongItem()
                    ?: resolve(track)
                    // The importer never replaces a video that is gone, but a rated song may play from another one
                    ?: track.videoId?.let { resolve(track.copy(videoId = null)) },
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Logger.w("PeekSongLookup", "Looking up a rated song failed: ${error.cause?.message ?: error.message}")
            Result.failure(error)
        }

    private suspend fun resolve(track: PlaylistImportManager.CsvTrack): SongItem? {
        // An import waits for minutes while YouTube refuses searches, also behind another import. Here a song is to play.
        val resolution =
            withTimeoutOrNull(LOOKUP_TIMEOUT) {
                importer.resolveImportTracks(
                    listOf(track),
                    destination = null,
                    provider = ImportSourceType.SPOTIFY,
                    onSearchPaused = { paused -> check(!paused) { "YouTube Music refuses searches" } },
                )
            }
        check(resolution?.hasFailures == false) { "YouTube Music did not answer" }
        return resolution.matches.firstOrNull()?.second
    }

    /**
     * The songs of [album] as they are on this very album, by catalogue song. YouTube Music has a video for each version
     * of an album, so a song's known video may show the cover of another one. Null when YouTube Music could not be asked.
     */
    suspend fun findAlbumSongs(album: PeekRatingGroup): Map<String, SongItem>? =
        try {
            val artists = album.artists.map { it.matchKey() }
            val found =
                GlobalYouTubeRepository.instance
                    .searchFiltered(
                        "${album.artists.take(1).joinToString()} ${album.name}",
                        SearchFilter.ALBUM,
                        allowOfflineFallback = false,
                    ).items
                    .filterIsInstance<AlbumItem>()
                    .firstOrNull { hit ->
                        hit.title.matchKey() == album.name.matchKey() && hit.artists.any { it.name.matchKey() in artists }
                    }
            val page = found?.let { GlobalYouTubeRepository.instance.getAlbum(it.id) }
            if (page == null) {
                emptyMap()
            } else {
                val tracks =
                    page.songs.map {
                        it.copy(thumbnail = it.thumbnail ?: found.thumbnail, album = AlbumTiny(found.id, found.title))
                    }
                album.songs
                    .mapNotNull { song -> tracks.singleTrackFor(song)?.let { song.songId to it } }
                    .toMap()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Logger.w("PeekSongLookup", "Looking up a rated album failed: ${error.message}")
            null
        }

    /** The one track with this title and length; guests are named in the title on one side only at times. */
    private fun List<SongItem>.singleTrackFor(song: PeekCompanionApi.RatedSong): SongItem? {
        val seconds = song.durationMs?.div(1000)
        val sameLength =
            filter { track ->
                val length = track.duration
                seconds == null || length == null || abs(length - seconds) <= DURATION_TOLERANCE_SECONDS
            }
        return sameLength.singleOrNull { it.title.matchKey() == song.title.matchKey() }
            ?: sameLength.singleOrNull { it.title.withoutGuests().matchKey() == song.title.withoutGuests().matchKey() }
    }

    private fun String.withoutGuests() = replace(GUESTS, "")

    private fun String.matchKey() = normalizeForSearch().filter { it.isLetterOrDigit() }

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
        private const val LOW_RATED_RETRY_WEEKS = 4
        private const val DURATION_TOLERANCE_SECONDS = 3
        private val LOOKUP_TIMEOUT = 20.seconds
        private val GUESTS = Regex("""[(\[](feat|ft|with)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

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
        fun storedMisses(week: Long): MutableSet<String> = Settings.shared.peekRatingPlaylistMisses.missesOf(week)

        // Songs too low rated for a playlist can wait longer; they are only searched to complete the matches
        fun storedLowRatedMisses(week: Long): Set<String> = Settings.shared.peekLowRatedMisses.missesOf(week / LOW_RATED_RETRY_WEEKS)

        fun addLowRatedMisses(
            week: Long,
            misses: Set<String>,
        ) {
            val all = storedLowRatedMisses(week) + misses
            Settings.shared.peekLowRatedMisses = "${week / LOW_RATED_RETRY_WEEKS}:${all.joinToString(",")}"
        }

        private fun String.missesOf(period: Long): MutableSet<String> =
            if (substringBefore(':') != period.toString()) {
                mutableSetOf()
            } else {
                substringAfter(':').split(',').filterTo(mutableSetOf(), String::isNotBlank)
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
