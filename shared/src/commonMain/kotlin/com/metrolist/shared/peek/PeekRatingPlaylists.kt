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
import com.metrolist.shared.generated.resources.peek_rating_playlist_forgotten
import com.metrolist.shared.generated.resources.peek_rating_playlist_forgotten_description
import com.metrolist.shared.generated.resources.peek_rating_playlist_fresh
import com.metrolist.shared.generated.resources.peek_rating_playlist_fresh_description
import com.metrolist.shared.generated.resources.peek_rating_playlist_tens
import com.metrolist.shared.generated.resources.peek_rating_playlist_tens_description
import com.metrolist.shared.generated.resources.peek_rating_playlist_unrated
import com.metrolist.shared.generated.resources.peek_rating_playlist_unrated_description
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
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

/** A playlist with fewer songs is not worth its place in the library, so it is not created or removed again. */
internal const val PEEK_RATING_PLAYLIST_MIN_SONGS = 10

/** In the order of the Home section: what changes most comes first. */
internal enum class PeekRatingPlaylist(
    val playlistId: String,
    val title: StringResource,
    val description: StringResource,
) {
    WEEKLY("LP_PEEK_RATED_WEEKLY", Res.string.peek_rating_playlist_weekly, Res.string.peek_rating_playlist_weekly_description),

    FRESH("LP_PEEK_RATED_FRESH", Res.string.peek_rating_playlist_fresh, Res.string.peek_rating_playlist_fresh_description),
    FORGOTTEN("LP_PEEK_RATED_FORGOTTEN", Res.string.peek_rating_playlist_forgotten, Res.string.peek_rating_playlist_forgotten_description),
    TENS("LP_PEEK_RATED_TENS", Res.string.peek_rating_playlist_tens, Res.string.peek_rating_playlist_tens_description),

    /** Holds every rated song of the others, so the matches between ratings and YouTube songs are stored with it. */
    FAVORITES("LP_PEEK_RATED_FAVORITES", Res.string.peek_rating_playlist_favorites, Res.string.peek_rating_playlist_favorites_description),
    UNRATED("LP_PEEK_UNRATED", Res.string.peek_rating_playlist_unrated, Res.string.peek_rating_playlist_unrated_description),
}

internal val PEEK_RATING_PLAYLIST_IDS = PeekRatingPlaylist.entries.map { it.playlistId }

/** The playlists that exist right now as cards for Home. */
internal fun MusicDatabase.peekRatingPlaylistItems(): Flow<List<PlaylistItem>> =
    dao()
        .allPlaylists()
        .map { playlists -> playlists.filter { isPeekRatingPlaylistId(it.id) } }
        .distinctUntilChanged()
        .map { playlists ->
            PeekRatingPlaylist.entries.mapNotNull { type ->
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

    // Kept here too, because the database keeps matches only for songs of a playlist that exists
    private val matches = mutableMapOf<String, String>()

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
        database
            .importTrackMatchDao()
            .importTrackMatches(PeekRatingPlaylist.FAVORITES.playlistId, MATCH_PROVIDER)
            .associateTo(matches) { it.trackKey to it.songId }
        val storedSongs =
            database
                .dao()
                .getSongsByIds(matches.values.toList())
                .mapTo(mutableSetOf()) { it.id }
        matches.values.retainAll(storedSongs)
        val misses = storedMisses(week)
        val failed = mutableSetOf<String>()
        var budget = MAX_LOOKUPS_PER_RUN
        write(rated, misses, week)
        val complete = writeUnrated(rated)
        while (wanted) {
            val batch =
                lookupOrder(rated, misses, week)
                    .filter { it.songId !in matches && it.songId !in failed && it.songId.missKey() !in misses }
                    .take(minOf(LOOKUP_BATCH, budget))
            if (batch.isEmpty()) return complete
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
            write(rated, misses, week)
            companion.reportVideos(found.filter { it.first.videoId == null }.map { it.second })
            if (!reachable) return false
            delay(LOOKUP_PAUSE)
        }
        delete()
        return true
    }

    /** The songs of this week's mix first, then the small playlists, then the best rated ones. */
    private fun lookupOrder(
        rated: List<PeekCompanionApi.RatedSong>,
        misses: Set<String>,
        week: Long,
    ): List<PeekCompanionApi.RatedSong> =
        (
            weeklySongs(rated, misses, week) + freshSongs(rated).take(MIXED_SONGS) +
                forgottenSongs(rated, week).take(MIXED_SONGS) + rated
        ).distinctBy { it.songId }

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
                        weeklySongs(rated, misses, week)
                    }

                    PeekRatingPlaylist.FRESH -> {
                        freshSongs(rated).filter { it.songId in matches }.take(MIXED_SONGS)
                    }

                    PeekRatingPlaylist.FORGOTTEN -> {
                        val played =
                            database
                                .dao()
                                .peekSongIdsPlayedSince(
                                    (Clock.System.now() - FORGOTTEN_AFTER).toEpochMilliseconds(),
                                ).toSet()
                        forgottenSongs(rated, week).filter { song -> matches[song.songId]?.let { it !in played } == true }.take(MIXED_SONGS)
                    }

                    PeekRatingPlaylist.UNRATED -> {
                        return@forEach
                    }

                    // Ties in another order than the tens, or both playlists would show the same cover
                    PeekRatingPlaylist.FAVORITES -> {
                        rated.sortedWith(bestFirst("favorites"))
                    }
                }
            writePlaylist(playlist, songs.mapNotNull { matches[it.songId] }.distinct())
        }
        val favorites = PeekRatingPlaylist.FAVORITES.playlistId
        if (database.dao().findPlaylistEntity(favorites) == null) return
        database.importTrackMatchDao().upsert(
            rated.mapNotNull { song ->
                matches[song.songId]?.let { ImportTrackMatch(favorites, MATCH_PROVIDER, song.songId, it) }
            },
        )
    }

    /** Takes the plays from this device, so it needs neither a search nor the listening history on Music Companion. */
    private suspend fun writeUnrated(rated: List<PeekCompanionApi.RatedSong>): Boolean {
        val dao = database.dao()
        val known = rated.mapNotNullTo(mutableSetOf()) { matches[it.songId] }
        val often = dao.peekOftenPlayedSongIds(MIN_UNRATED_PLAYS).filter { it !in known }.take(MAX_UNRATED_CHECKS)
        val songs = dao.getSongsByIds(often).associateBy { it.id }
        val unrated = companion.unratedAmong(often.mapNotNull { songs[it]?.toSongItem() }) ?: return false
        if (wanted) writePlaylist(PeekRatingPlaylist.UNRATED, unrated.map { it.id })
        return true
    }

    private suspend fun writePlaylist(
        playlist: PeekRatingPlaylist,
        songIds: List<String>,
    ) {
        val dao = database.dao()
        val existing = dao.findPlaylistEntity(playlist.playlistId)
        if (songIds.size < PEEK_RATING_PLAYLIST_MIN_SONGS) {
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
        matches.clear()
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

    private companion object {
        const val MATCH_PROVIDER = "MUSIC_COMPANION"
        const val MIN_RATING = 7.0
        const val TOP_RATING = 10.0
        const val WEEKLY_POOL = 500
        const val WEEKLY_SONGS = 50

        // With fewer rated songs the mix would hardly change from week to week
        const val WEEKLY_MIN_POOL = 100
        const val HIGH_RATING = 8.0
        const val MIXED_SONGS = 50
        const val MIN_UNRATED_PLAYS = 3
        const val MAX_UNRATED_CHECKS = 100
        val FRESH_FOR = 30.days
        val FORGOTTEN_AFTER = 90.days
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

        fun String.missKey() = substringBefore('-')

        fun weeklySongs(
            rated: List<PeekCompanionApi.RatedSong>,
            misses: Set<String>,
            week: Long,
        ): List<PeekCompanionApi.RatedSong> =
            if (rated.size < WEEKLY_MIN_POOL) {
                emptyList()
            } else {
                weeklyOrder(rated, week).filter { it.songId.missKey() !in misses }.take(WEEKLY_SONGS)
            }

        fun freshSongs(rated: List<PeekCompanionApi.RatedSong>): List<PeekCompanionApi.RatedSong> {
            val since = Clock.System.now() - FRESH_FOR
            return rated
                .filter { song -> song.rating >= HIGH_RATING && song.ratedAt?.let { it >= since } == true }
                .sortedByDescending { it.ratedAt }
        }

        /** Rating a song means hearing it, so a recent rating counts as a play. */
        fun forgottenSongs(
            rated: List<PeekCompanionApi.RatedSong>,
            week: Long,
        ): List<PeekCompanionApi.RatedSong> {
            val before = Clock.System.now() - FORGOTTEN_AFTER
            return rated
                .filter { song ->
                    song.rating >= HIGH_RATING &&
                        song.ratedAt?.let { it < before } == true &&
                        song.lastListenedAt?.let { it < before } != false
                }.sortedBy { stableHash("forgotten:$week:${it.songId}") }
        }

        /** The best rated songs in an order that is random per week but the same on every device. */
        fun weeklyOrder(
            rated: List<PeekCompanionApi.RatedSong>,
            week: Long,
        ): List<PeekCompanionApi.RatedSong> =
            rated
                .sortedWith(bestFirst("pool:$week"))
                .take(WEEKLY_POOL)
                .sortedBy { stableHash("mix:$week:${it.songId}") }

        /** Best rated first, equal ratings in an order that is fixed per [salt]. */
        fun bestFirst(salt: String): Comparator<PeekCompanionApi.RatedSong> =
            compareByDescending<PeekCompanionApi.RatedSong> { it.rating }.thenBy { stableHash("$salt:${it.songId}") }

        // FNV-1a with a final mix; String.hashCode barely changes when only the week does
        fun stableHash(value: String): Long {
            var hash = -0x340d631b7bdddcdbL
            value.forEach { hash = (hash xor it.code.toLong()) * 0x100000001b3L }
            hash = (hash xor (hash ushr 32)) * -0x61c8864680b583ebL
            return hash xor (hash ushr 29)
        }
    }
}
