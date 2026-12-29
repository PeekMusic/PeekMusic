package com.metrolist.shared.peek

import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * PeekMusic: the user's own ratings as Music Companion last gave them, for the player and the page with all ratings.
 * They are kept on the device, so they show right after a start and without a connection. Music Companion stays the
 * source: this copy is not part of backups and goes away with the pairing.
 */
internal class PeekRatingStore(
    private val scope: CoroutineScope,
) {
    @Serializable
    private data class Saved(
        val username: String,
        val ratings: List<PeekCompanionApi.RatedSong>,
        val albums: List<PeekCompanionApi.RatedAlbum>? = null,
        /** Further videos of the rated songs: a rated song names only one */
        val videos: Map<String, String> = emptyMap(),
    )

    /** When a request started. Its answer says nothing about what changed after that or about another pairing. */
    class Request(
        val session: Int,
        val order: Long,
    )

    private class Match(
        val state: PeekCompanion.SongState,
        val checkedAt: Instant?,
    )

    private class Change(
        val order: Long,
        val song: PeekCompanionApi.Song,
        val videoId: String?,
    )

    private val lock = SynchronizedObject()
    private var session = 0
    private var order = 0L
    private var listOrder = 0L
    private var videos = emptyMap<String, String>()
    private val matches = mutableMapOf<String, Match>()
    private val changes = mutableMapOf<String, Change>()
    private val rechecking = mutableSetOf<String>()

    private val restoring = Mutex()
    private var restored = false
    private val saving = Mutex()
    private var unsaved = false

    private val _ratings = MutableStateFlow<List<PeekCompanionApi.RatedSong>?>(null)
    val ratings: StateFlow<List<PeekCompanionApi.RatedSong>?> = _ratings.asStateFlow()

    private val _albums = MutableStateFlow<List<PeekCompanionApi.RatedAlbum>?>(null)
    val albums: StateFlow<List<PeekCompanionApi.RatedAlbum>?> = _albums.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    /** Changes with every answer, also with those the player got returned and needs no [revision] for. */
    private val answers = MutableStateFlow(0)

    val index: StateFlow<PeekRatingIndex> =
        combine(_revision, answers) { _, _ -> buildIndex() }
            .conflate()
            .flowOn(Dispatchers.Default)
            .stateIn(scope, SharingStarted.Eagerly, PeekRatingIndex())

    /** Reads the saved copy once; [username] is null when this device may not have one. */
    suspend fun restore(username: String?) =
        restoring.withLock {
            val before =
                synchronized(lock) {
                    if (restored) return@withLock
                    session
                }
            val text = withContext(Dispatchers.IO) { Settings.shared.peekCompanionRatings }
            val saved = if (text.isBlank()) null else runCatching { json.decodeFromString<Saved>(text) }.getOrNull()
            synchronized(lock) {
                restored = true
                if (session != before) return@withLock
                if (saved != null && saved.username == username) {
                    _ratings.value = saved.ratings
                    _albums.value = saved.albums
                    videos = saved.videos
                    changed()
                } else if (text.isNotBlank()) {
                    save()
                }
            }
        }

    /** Forgets everything, here and on the device, and ignores answers that are still on their way. */
    fun clear() =
        synchronized(lock) {
            session++
            restored = true
            matches.clear()
            changes.clear()
            rechecking.clear()
            videos = emptyMap()
            _ratings.value = null
            _albums.value = null
            changed()
            save()
        }

    fun changed() = _revision.update { it + 1 }

    fun startRequest(): Request = synchronized(lock) { Request(session, ++order) }

    /** What is known about the video without asking. */
    fun match(videoId: String): PeekCompanion.SongState? =
        synchronized(lock) {
            matches[videoId]?.let { return it.state }
            val songId = videos[videoId]
            val rated = _ratings.value?.find { if (songId != null) it.songId == songId else it.videoId == videoId } ?: return null
            val state =
                PeekCompanion.SongState.Matched(
                    PeekCompanionApi.Song(
                        songId = rated.songId,
                        title = rated.title,
                        artists = rated.artists,
                        album = rated.album,
                        imageUrl = rated.imageUrl,
                        durationMs = rated.durationMs,
                        rating = rated.rating,
                    ),
                )
            matches[videoId] = Match(state, checkedAt = null)
            state
        }

    /** True when it is time to ask again about a known song; [endRecheck] has to follow. */
    fun startRecheck(videoId: String): Boolean =
        synchronized(lock) {
            val match = matches[videoId] ?: return false
            if (match.state !is PeekCompanion.SongState.Matched) return false
            if (match.checkedAt != null && Clock.System.now() - match.checkedAt < RECHECK_AFTER) return false
            rechecking.add(videoId)
        }

    fun endRecheck(videoId: String) {
        synchronized(lock) { rechecking -= videoId }
    }

    /** Takes over what Music Companion answered about a video and returns what counts now. */
    fun answered(
        request: Request,
        videoId: String,
        answer: PeekCompanion.SongState,
    ): PeekCompanion.SongState =
        synchronized(lock) {
            if (request.session != session) return PeekCompanion.SongState.Unavailable
            val before = matches[videoId]?.state
            answers.update { it + 1 }
            if (answer !is PeekCompanion.SongState.Matched) {
                matches[videoId] = Match(answer, Clock.System.now())
                if (before != null && before != answer) changed()
                return answer
            }
            val change = changes[answer.song.songId]
            val song =
                when {
                    change != null && change.order > request.order -> {
                        answer.song.copy(rating = change.song.rating, hidden = change.song.hidden)
                    }

                    listOrder > request.order -> {
                        answer.song.ratedAsIn(ratedSongs())
                    }

                    else -> {
                        answer.song
                    }
                }
            val state = PeekCompanion.SongState.Matched(song)
            matches[videoId] = Match(state, Clock.System.now())
            if (change == null || change.order < request.order) changes[song.songId] = Change(request.order, song, videoId)
            val listChanged = applyToList(song, videoId)
            if (listChanged || (before != null && before != state)) changed()
            val rated = _ratings.value?.find { it.songId == song.songId }
            if (listChanged || (rated != null && rated.videoId != videoId && videos[videoId] != song.songId)) save()
            state
        }

    /** Takes over a rating or an ignored song that was just saved on Music Companion from here. */
    fun changedHere(
        request: Request,
        videoId: String?,
        song: PeekCompanionApi.Song,
    ): Unit =
        synchronized(lock) {
            if (request.session != session) return
            if (videoId != null) matches[videoId] = Match(PeekCompanion.SongState.Matched(song), Clock.System.now())
            // Not the start of the request: a list asked for meanwhile may not have it yet
            changes[song.songId] = Change(++order, song, videoId)
            applyToList(song, videoId)
            changed()
            save()
        }

    /** Takes over all ratings; null when the answer came too late to count. */
    fun loaded(
        request: Request,
        loaded: List<PeekCompanionApi.RatedSong>,
    ): List<PeekCompanionApi.RatedSong>? =
        synchronized(lock) {
            if (request.session != session) return null
            if (request.order < listOrder) return _ratings.value
            listOrder = request.order
            changes.values.removeAll { it.order < request.order }
            val list = changes.values.fold(loaded) { list, change -> list.with(change.song, change.videoId) }
            val before = _ratings.value
            _ratings.value = list
            val rated = ratedSongs()
            matches.toMap().forEach { (videoId, match) ->
                val song = (match.state as? PeekCompanion.SongState.Matched)?.song ?: return@forEach
                val now = song.ratedAsIn(rated)
                // Not in the list any more means removed or ignored; only asking about the song tells which
                if (now != song) {
                    matches[videoId] = Match(PeekCompanion.SongState.Matched(now), match.checkedAt.takeIf { now.rating != null })
                }
            }
            if (list != before) {
                changed()
                save()
            }
            list
        }

    fun loadedAlbums(
        request: Request,
        albums: List<PeekCompanionApi.RatedAlbum>,
    ): Unit =
        synchronized(lock) {
            if (request.session != session || albums == _albums.value) return
            _albums.value = albums
            save()
        }

    /** True while a rated song is missing on the albums, because it was rated after they were loaded. */
    fun needsAlbums(): Boolean {
        val listed =
            _albums.value?.flatMapTo(mutableSetOf()) { album -> album.songs.map { it.songId } } ?: return _ratings.value != null
        return _ratings.value.orEmpty().any { it.albumId != null && it.songId !in listed }
    }

    private fun buildIndex(): PeekRatingIndex {
        val (rated, byVideo) =
            synchronized(lock) {
                val rated = _ratings.value ?: return PeekRatingIndex()
                val bySong = ratedSongs()
                val byVideo = mutableMapOf<String, Double?>()
                rated.forEach { song -> song.videoId?.let { byVideo[it] = song.rating } }
                videos.forEach { (videoId, songId) -> bySong[songId]?.let { byVideo[videoId] = it.rating } }
                matches.forEach { (videoId, match) ->
                    if (match.state is PeekCompanion.SongState.Matched) byVideo[videoId] = bySong[match.state.song.songId]?.rating
                }
                rated to byVideo
            }
        return PeekRatingIndex(byVideo, rated)
    }

    private fun ratedSongs() = _ratings.value.orEmpty().associateBy { it.songId }

    private fun applyToList(
        song: PeekCompanionApi.Song,
        videoId: String?,
    ): Boolean {
        matches.toMap().forEach { (id, match) ->
            val other = (match.state as? PeekCompanion.SongState.Matched)?.song
            if (other?.songId == song.songId && (other.rating != song.rating || other.hidden != song.hidden)) {
                val state = PeekCompanion.SongState.Matched(other.copy(rating = song.rating, hidden = song.hidden))
                matches[id] = Match(state, match.checkedAt)
            }
        }
        val before = _ratings.value ?: return false
        val now = before.with(song, videoId)
        _ratings.value = now
        return now !== before
    }

    /** Writes the current state; several calls in a row become one write. */
    private fun save() {
        unsaved = true
        scope.launch {
            saving.withLock {
                val saved =
                    synchronized(lock) {
                        if (!unsaved) return@launch
                        unsaved = false
                        snapshot()
                    }
                try {
                    Settings.shared.peekCompanionRatings = saved?.let { json.encodeToString(it) }.orEmpty()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Logger.w("PeekCompanion", "Ratings could not be kept: ${error.message}")
                }
            }
        }
    }

    private fun snapshot(): Saved? {
        val ratings = _ratings.value ?: return null
        val rated = ratedSongs()
        val matched =
            matches.mapNotNull { (id, match) ->
                (match.state as? PeekCompanion.SongState.Matched)?.let { id to it.song.songId }
            }
        videos =
            (videos.filterKeys { it !in matches } + matched).filter { (videoId, songId) ->
                rated[songId].let { it != null && it.videoId != videoId }
            }
        return Saved(
            username = Settings.shared.peekCompanionUsername,
            // When a song was played last belongs to the listening history and is not needed here
            ratings = ratings.map { it.copy(lastListenedAt = null) },
            albums = _albums.value,
            videos = videos,
        )
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Enough to ask once when the button, the rating window and the return to the app come together. */
        val RECHECK_AFTER = 15.seconds

        fun PeekCompanionApi.Song.ratedAsIn(rated: Map<String, PeekCompanionApi.RatedSong>): PeekCompanionApi.Song {
            val current = rated[songId]
            return when {
                current != null -> copy(rating = current.rating, hidden = false)
                hidden -> this
                else -> copy(rating = null)
            }
        }

        /** The same list when nothing about the song changes. */
        fun List<PeekCompanionApi.RatedSong>.with(
            song: PeekCompanionApi.Song,
            videoId: String?,
        ): List<PeekCompanionApi.RatedSong> {
            val index = indexOfFirst { it.songId == song.songId }
            val rating = song.rating?.takeIf { it >= 0 && !song.hidden }
            return when {
                rating == null -> {
                    if (index < 0) this else filterIndexed { i, _ -> i != index }
                }

                index < 0 -> {
                    // Its artist pictures and album follow with the next list
                    this +
                        PeekCompanionApi.RatedSong(
                            songId = song.songId,
                            title = song.title,
                            artists = song.artists,
                            album = song.album,
                            imageUrl = song.imageUrl,
                            durationMs = song.durationMs,
                            rating = rating,
                            ratedAt = Clock.System.now(),
                            videoId = videoId,
                        )
                }

                this[index].rating == rating -> {
                    this
                }

                else -> {
                    toMutableList().also { it[index] = it[index].copy(rating = rating, ratedAt = Clock.System.now()) }
                }
            }
        }
    }
}
