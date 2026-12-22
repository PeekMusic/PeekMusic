/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.ImportTrackMatch
import com.metrolist.shared.db.entities.PlaylistEntity
import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.db.entities.toPlaylistItem
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.db.upsertHistorySongs
import com.metrolist.shared.db.withDatabaseTransaction
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.generated.resources.peek_rating_playlist_favorites
import com.metrolist.shared.generated.resources.peek_rating_playlist_favorites_description
import com.metrolist.shared.generated.resources.peek_rating_playlist_tens
import com.metrolist.shared.generated.resources.peek_rating_playlist_tens_description
import com.metrolist.shared.generated.resources.peek_rating_playlist_weekly
import com.metrolist.shared.generated.resources.peek_rating_playlist_weekly_description
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playlist.PlaylistChanges
import com.metrolist.shared.playlistimport.ImportSourceType
import com.metrolist.shared.playlistimport.PlaylistImportManager
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

internal enum class PeekRatingPlaylist(
    val playlistId: String,
    val title: StringResource,
    val description: StringResource,
) {
    TENS("LP_PEEK_RATED_TENS", Res.string.peek_rating_playlist_tens, Res.string.peek_rating_playlist_tens_description),
    WEEKLY("LP_PEEK_RATED_WEEKLY", Res.string.peek_rating_playlist_weekly, Res.string.peek_rating_playlist_weekly_description),

    /** Holds every song of the other two, so the matches between ratings and YouTube songs are stored with it. */
    FAVORITES("LP_PEEK_RATED_FAVORITES", Res.string.peek_rating_playlist_favorites, Res.string.peek_rating_playlist_favorites_description),
}

internal val PEEK_RATING_PLAYLIST_IDS = PeekRatingPlaylist.entries.map { it.playlistId }

/** The playlists that exist right now as cards for Home, the weekly mix first because it changes most. */
internal fun MusicDatabase.peekRatingPlaylistItems(): Flow<List<PlaylistItem>> =
    dao()
        .allPlaylists()
        .map { playlists -> playlists.filter { isPeekRatingPlaylistId(it.id) } }
        .distinctUntilChanged()
        .map { playlists ->
            listOf(PeekRatingPlaylist.WEEKLY, PeekRatingPlaylist.TENS, PeekRatingPlaylist.FAVORITES).mapNotNull { type ->
                playlists.find { it.id == type.playlistId }?.let { playlist ->
                    val songs = dao().playlistSongMaps(playlist.id, 0).size
                    playlist.toPlaylistItem(songs).copy(
                        subtitle = getPluralString(Res.plurals.n_song, songs, songs),
                        artworkThumbnails = dao().playlistPreviewThumbnails(playlist.id),
                    )
                }
            }
        }

fun isPeekRatingPlaylistId(id: String): Boolean = id in PEEK_RATING_PLAYLIST_IDS

/**
 * PeekMusic: local playlists built from the user's Music Companion ratings. Music Companion knows songs, not
 * YouTube videos, so songs without a known video are searched once and the match is kept.
 */
internal class PeekRatingPlaylists(
    private val database: MusicDatabase,
    private val companion: PeekCompanion,
) {
    private val importer by lazy { PlaylistImportManager(database, GlobalYouTubeRepository.instance) }

    private val wanted: Boolean
        get() = Settings.shared.peekRatingPlaylistsEnabled && companion.account.value?.canRate == true

    /** Rebuilds the playlists; false when Music Companion or YouTube could not be reached and a retry makes sense. */
    suspend fun refresh(): Boolean {
        if (!wanted) {
            delete()
            return true
        }
        val rated = companion.ratedSongs(MIN_RATING) ?: return false
        val week = currentWeek()
        val matches =
            database
                .importTrackMatchDao()
                .importTrackMatches(PeekRatingPlaylist.FAVORITES.playlistId, MATCH_PROVIDER)
                .associateTo(mutableMapOf()) { it.trackKey to it.songId }
        val misses = storedMisses(week)
        val failed = mutableSetOf<String>()
        var budget = MAX_LOOKUPS_PER_RUN
        write(rated, matches, misses, week)
        while (wanted) {
            val batch =
                lookupOrder(rated, misses, week)
                    .filter { it.songId !in matches && it.songId !in failed && it.songId.missKey() !in misses }
                    .take(minOf(LOOKUP_BATCH, budget))
            if (batch.isEmpty()) return true
            budget -= batch.size
            val found = mutableListOf<Pair<PeekCompanionApi.RatedSong, SongItem>>()
            var reachable = true
            for (group in batch.chunked(LOOKUP_CONCURRENCY)) {
                val results = coroutineScope { group.map { song -> async { song to lookUp(song) } }.awaitAll() }
                results.forEach { (song, result) ->
                    val item = result.getOrNull()
                    when {
                        result.isFailure -> failed += song.songId
                        item == null -> misses += song.songId.missKey()
                        else -> found += song to item
                    }
                }
                reachable = results.any { it.second.isSuccess }
                if (!reachable) break
            }
            storeMisses(week, misses)
            store(found.map { it.second })
            found.forEach { (song, item) -> matches[song.songId] = item.id }
            if (!wanted) break
            write(rated, matches, misses, week)
            companion.reportVideos(found.filter { it.first.videoId == null }.map { it.second })
            if (!reachable) return false
            delay(LOOKUP_PAUSE)
        }
        delete()
        return true
    }

    /** The songs of this week's mix first, then the best rated ones. */
    private fun lookupOrder(
        rated: List<PeekCompanionApi.RatedSong>,
        misses: Set<String>,
        week: Long,
    ): List<PeekCompanionApi.RatedSong> =
        (weeklyOrder(rated, week).filter { it.songId.missKey() !in misses }.take(WEEKLY_SONGS) + rated).distinctBy { it.songId }

    private suspend fun lookUp(song: PeekCompanionApi.RatedSong): Result<SongItem?> =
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
            Logger.w("PeekRatingPlaylists", "Looking up a rated song failed: ${error.message}")
            Result.failure(error)
        }

    private fun PeekCompanionApi.RatedSong.toImportTrack() =
        PlaylistImportManager.CsvTrack(
            title = title,
            artist = artists.joinToString(),
            videoId = videoId,
            album = album.orEmpty(),
            durationSeconds = durationMs?.div(1000),
        )

    private suspend fun store(songs: List<SongItem>) {
        if (songs.isEmpty()) return
        val known =
            database
                .dao()
                .getSongsByIds(songs.map(SongItem::id))
                .mapTo(mutableSetOf()) { it.id }
        val missing = songs.filter { it.id !in known }.distinctBy(SongItem::id)
        if (missing.isNotEmpty()) database.withDatabaseTransaction { database.dao().upsertHistorySongs(missing) }
    }

    private suspend fun write(
        rated: List<PeekCompanionApi.RatedSong>,
        matches: Map<String, String>,
        misses: Set<String>,
        week: Long,
    ) {
        PeekRatingPlaylist.entries.forEach { playlist ->
            val songs =
                when (playlist) {
                    PeekRatingPlaylist.TENS -> {
                        rated.filter { it.rating >= TOP_RATING }
                    }

                    PeekRatingPlaylist.WEEKLY -> {
                        weeklyOrder(rated, week).filter { it.songId.missKey() !in misses }.take(WEEKLY_SONGS)
                    }

                    // Ties in another order than the tens, or both playlists would show the same cover
                    PeekRatingPlaylist.FAVORITES -> {
                        rated.sortedWith(
                            compareByDescending<PeekCompanionApi.RatedSong> { it.rating }.thenBy { stableHash("favorites:${it.songId}") },
                        )
                    }
                }
            writePlaylist(playlist, songs.mapNotNull { matches[it.songId] }.distinct())
        }
        val ratedIds = rated.mapTo(mutableSetOf()) { it.songId }
        val stored = matches.filterKeys { it in ratedIds }
        if (stored.isNotEmpty()) {
            database.importTrackMatchDao().upsert(
                stored.map { (songId, videoId) ->
                    ImportTrackMatch(PeekRatingPlaylist.FAVORITES.playlistId, MATCH_PROVIDER, songId, videoId)
                },
            )
        }
    }

    private suspend fun writePlaylist(
        playlist: PeekRatingPlaylist,
        songIds: List<String>,
    ) {
        val dao = database.dao()
        val existing = dao.findPlaylistEntity(playlist.playlistId)
        if (songIds.isEmpty()) {
            if (existing != null) dao.deletePlaylistById(playlist.playlistId)
            return
        }
        val name = getString(playlist.title)
        val description = getString(playlist.description)
        val current = dao.playlistSongMaps(playlist.playlistId, 0).sortedBy { it.position }.map { it.songId }
        if (existing != null && existing.name == name && existing.description == description && current == songIds) return
        val now = Clock.System.now().toLocalDateTime(TimeZone.UTC)
        database.withDatabaseTransaction {
            val entity =
                (existing ?: PlaylistEntity(id = playlist.playlistId, name = name, isEditable = false, isLocal = true)).copy(
                    name = name,
                    description = description,
                    lastUpdateTime = now,
                )
            dao.upsert(entity)
            dao.clearPlaylist(playlist.playlistId)
            songIds.forEachIndexed { index, songId ->
                dao.insert(PlaylistSongMap(playlistId = playlist.playlistId, songId = songId, position = index))
            }
            dao.upsert(entity.copy(thumbnailUrl = dao.playlistPreviewThumbnails(playlist.playlistId).firstOrNull()))
        }
        PlaylistChanges.notifyChanged(playlist.playlistId)
    }

    private suspend fun delete() {
        val dao = database.dao()
        PeekRatingPlaylist.entries.forEach { playlist ->
            if (dao.findPlaylistEntity(playlist.playlistId) != null) dao.deletePlaylistById(playlist.playlistId)
        }
        Settings.shared.peekRatingPlaylistMisses = ""
    }

    // Songs YouTube Music does not have are searched again only once a week
    private fun storedMisses(week: Long): MutableSet<String> {
        val stored = Settings.shared.peekRatingPlaylistMisses
        if (stored.substringBefore(':') != week.toString()) return mutableSetOf()
        return stored
            .substringAfter(':')
            .split(',')
            .filterTo(mutableSetOf(), String::isNotBlank)
    }

    private fun storeMisses(
        week: Long,
        misses: Set<String>,
    ) {
        Settings.shared.peekRatingPlaylistMisses = "$week:${misses.joinToString(",")}"
    }

    private fun String.missKey() = substringBefore('-')

    private companion object {
        const val MATCH_PROVIDER = "MUSIC_COMPANION"
        const val MIN_RATING = 7.0
        const val TOP_RATING = 10.0
        const val WEEKLY_POOL = 500
        const val WEEKLY_SONGS = 50
        const val LOOKUP_BATCH = 40
        const val LOOKUP_CONCURRENCY = 4
        val LOOKUP_PAUSE = 5.seconds

        // A large collection fills over several runs instead of sending thousands of searches at once
        const val MAX_LOOKUPS_PER_RUN = 240

        /** Weeks start on Monday, in the user's time zone. */
        fun currentWeek(): Long {
            val today =
                Clock.System
                    .now()
                    .toLocalDateTime(TimeZone.currentSystemDefault())
                    .date
            return (today.toEpochDays() + 3) / 7
        }

        /** The best rated songs in an order that is random per week but the same on every device. */
        fun weeklyOrder(
            rated: List<PeekCompanionApi.RatedSong>,
            week: Long,
        ): List<PeekCompanionApi.RatedSong> =
            rated
                .sortedWith(compareByDescending<PeekCompanionApi.RatedSong> { it.rating }.thenBy { stableHash("pool:$week:${it.songId}") })
                .take(WEEKLY_POOL)
                .sortedBy { stableHash("mix:$week:${it.songId}") }

        // FNV-1a with a final mix; String.hashCode barely changes when only the week does
        fun stableHash(value: String): Long {
            var hash = -0x340d631b7bdddcdbL
            value.forEach { hash = (hash xor it.code.toLong()) * 0x100000001b3L }
            hash = (hash xor (hash ushr 32)) * -0x61c8864680b583ebL
            return hash xor (hash ushr 29)
        }
    }
}
