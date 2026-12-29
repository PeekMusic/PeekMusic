package com.metrolist.shared.peek

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekSongLookup.Companion.missKey
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.utils.youTubeThumbnailUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform
import kotlin.time.Duration.Companion.seconds

/** Type of the built-in collection that opens the page with all ratings. */
const val PEEK_RATINGS_COLLECTION = "peek_ratings"

/**
 * PeekMusic: plays the rated songs. Songs without a known video are looked up only when they are tapped or come up
 * next, because YouTube blocks a connection that searches for a whole collection.
 */
object PeekRatedSongs {
    enum class Problem {
        NOT_FOUND,

        /** Not found while the list played on, so the next song plays instead. */
        SKIPPED,
        UNREACHABLE,
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _songs = MutableStateFlow<Map<String, SongItem>>(emptyMap())

    /** The YouTube Music songs known so far, by catalogue song. */
    val songs: StateFlow<Map<String, SongItem>> = _songs.asStateFlow()

    private val _searching = MutableStateFlow<String?>(null)

    /** The tapped song that is being looked up. */
    val searching: StateFlow<String?> = _searching.asStateFlow()

    private val _problems = MutableSharedFlow<Pair<String, Problem>>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** The titles of songs that could not be played, for a short message on the open page. */
    val problems: SharedFlow<Pair<String, Problem>> = _problems.asSharedFlow()

    private var playJob: Job? = null
    private val preparedAlbums = mutableSetOf<String>()

    private fun database(): MusicDatabase = KoinPlatform.getKoin().get()

    /** Fills [songs] from this device and from the videos Music Companion knows, without any search. */
    suspend fun prepare(rated: List<PeekCompanionApi.RatedSong>) {
        val known =
            withContext(Dispatchers.IO) {
                val matches =
                    database()
                        .importTrackMatchDao()
                        .importTrackMatches(PeekRatingPlaylist.FAVORITES.playlistId, PEEK_MATCH_PROVIDER)
                        .associate { it.trackKey to it.songId }
                val videos = rated.mapNotNull { song -> (matches[song.songId] ?: song.videoId)?.let { song to it } }
                val stored =
                    database()
                        .dao()
                        .getSongsByIds(videos.map { it.second }.distinct())
                        .associate { it.id to it.toSongItem() }
                videos.associate { (song, video) ->
                    val item = stored[video] ?: song.toSongItem(video)
                    // Music Companion has no cover for some songs, but every video has a picture
                    song.songId to if (item.thumbnail == null) item.copy(thumbnail = youTubeThumbnailUrl(video)) else item
                }
            }
        // What was looked up since then fits better, such as the right version of an album
        _songs.update { found -> known + found }
    }

    /** The known songs in the order of the page's default sorting, for menus outside the page. */
    suspend fun playableSongs(): List<SongItem> {
        PeekCompanion.restoreRatings()
        if (PeekCompanion.ratings.value == null) PeekCompanion.loadRatings()
        val rated = PeekCompanion.ratings.value.orEmpty()
        prepare(rated)
        return rated.mapNotNull { _songs.value[it.songId] }.distinctBy(SongItem::id)
    }

    /**
     * Plays [rated] from [index] on, or from the first playable song without one, and adds songs without a known video
     * when they come up. The songs of an [album] are played from this album.
     */
    fun play(
        playback: PlaybackController,
        rated: List<PeekCompanionApi.RatedSong>,
        index: Int?,
        title: String,
        album: PeekRatingGroup? = null,
    ) {
        if (rated.isEmpty()) return
        val previous = playJob
        val generation = playback.reserveExplicitPlaybackGeneration()
        playJob =
            scope.launch {
                previous?.cancelAndJoin()
                if (album != null) prepareAlbum(album, (index?.let(rated::getOrNull) ?: rated.first()).songId)
                val tapped = index?.let(rated::getOrNull) ?: rated.firstOrNull { it.songId in _songs.value } ?: rated.first()
                val first = _songs.value[tapped.songId] ?: lookUpTapped(tapped) ?: return@launch
                if (playback.explicitPlaybackGeneration != generation) return@launch
                val known = _songs.value
                val queued = rated.filter { it.songId in known }.distinctBy { known.getValue(it.songId).id }
                val queue = queued.map { known.getValue(it.songId) }
                playback.playQueueAtGeneration(generation, queue, queue.indexOfFirst { it.id == first.id }, title)
                addUpcoming(playback, rated, queued.mapTo(mutableSetOf()) { it.songId }, queue.mapTo(mutableSetOf()) { it.id })
            }
    }

    fun shuffle(
        playback: PlaybackController,
        rated: List<PeekCompanionApi.RatedSong>,
        title: String,
        album: PeekRatingGroup? = null,
    ) {
        if (rated.isEmpty()) return
        val previous = playJob
        val generation = playback.reserveExplicitPlaybackGeneration()
        playJob =
            scope.launch {
                previous?.cancelAndJoin()
                if (album != null) prepareAlbum(album, rated.first().songId)
                if (playback.explicitPlaybackGeneration != generation) return@launch
                val songs = rated.mapNotNull { _songs.value[it.songId] }.distinctBy(SongItem::id)
                if (songs.isNotEmpty()) playback.shuffleQueue(songs, title)
            }
    }

    /** Asks once for the album's own songs, which also finds those without a known video at one go. */
    private suspend fun prepareAlbum(
        album: PeekRatingGroup,
        searchingId: String,
    ) {
        if (album.id in preparedAlbums) return
        _searching.value = searchingId
        val found =
            try {
                withTimeoutOrNull(ALBUM_TIMEOUT) {
                    withContext(Dispatchers.IO) { PeekSongLookup(database()).findAlbumSongs(album) }
                }
            } finally {
                _searching.value = null
            } ?: return
        preparedAlbums += album.id
        val unknown = found.filterKeys { it !in _songs.value }
        _songs.update { it + found }
        if (unknown.isNotEmpty()) scope.launch(Dispatchers.IO) { PeekCompanion.reportVideos(unknown) }
    }

    private suspend fun lookUpTapped(song: PeekCompanionApi.RatedSong): SongItem? {
        val result =
            if (isMissing(song)) {
                Result.success(null)
            } else {
                _searching.value = song.songId
                try {
                    lookUp(song)
                } finally {
                    _searching.value = null
                }
            }
        result.getOrNull()?.let { return it }
        _problems.tryEmit(song.title to if (result.isFailure) Problem.UNREACHABLE else Problem.NOT_FOUND)
        return null
    }

    /** Looks up the song after the playing one and queues it next, until something else plays. */
    private suspend fun addUpcoming(
        playback: PlaybackController,
        rated: List<PeekCompanionApi.RatedSong>,
        queued: MutableSet<String>,
        queueIds: Set<String>,
    ) {
        var started = false
        playback.presentationState
            .distinctUntilChanged { old, new ->
                old.currentSong?.id == new.currentSong?.id && old.isShuffled == new.isShuffled && old.queue === new.queue
            }.takeWhile { state ->
                val ours = state.queue.mapTo(mutableSetOf()) { it.id }.containsAll(queueIds)
                if (ours) started = true
                ours || !started
            }.collectLatest { state ->
                val playingId = state.currentSong?.id
                if (!started || playingId == null || state.isShuffled) return@collectLatest
                val playing = rated.indexOfFirst { it.songId in queued && _songs.value[it.songId]?.id == playingId }
                if (playing < 0) return@collectLatest
                var searches = 0
                for (song in rated.drop(playing + 1)) {
                    if (song.songId in queued) return@collectLatest
                    if (_songs.value[song.songId] == null) {
                        if (isMissing(song)) continue
                        if (searches++ == MAX_SEARCHES_PER_SONG) return@collectLatest
                        delay(PeekSongLookup.LOOKUP_PAUSE)
                    }
                    val result = lookUp(song)
                    if (result.isFailure) return@collectLatest
                    val found = result.getOrNull()
                    if (found == null) {
                        _problems.tryEmit(song.title to Problem.SKIPPED)
                        continue
                    }
                    queued += song.songId
                    // Two rated songs can lead to the same video, which is in the queue already then
                    if (queued.any { it != song.songId && _songs.value[it]?.id == found.id }) continue
                    playback.playNextAtGeneration(playback.playbackReplacementGeneration, listOf(found))
                    return@collectLatest
                }
            }
    }

    /** Searched this week without a certain match. */
    private fun isMissing(song: PeekCompanionApi.RatedSong) = song.missKey() in PeekSongLookup.storedMisses(PeekSongLookup.currentWeek())

    private suspend fun lookUp(song: PeekCompanionApi.RatedSong): Result<SongItem?> {
        _songs.value[song.songId]?.let { return Result.success(it) }
        val lookup = PeekSongLookup(database())
        val result = withContext(Dispatchers.IO) { lookup.find(song) }
        val found = result.getOrNull()
        if (found != null) {
            _songs.update { it + (song.songId to found) }
            scope.launch(Dispatchers.IO) { PeekCompanion.reportVideos(mapOf(song.songId to found)) }
        } else if (result.isSuccess) {
            PeekSongLookup.addMisses(PeekSongLookup.currentWeek(), setOf(song.missKey()))
            scope.launch(Dispatchers.IO) {
                delay(PeekSongLookup.LOOKUP_PAUSE)
                PeekCompanion.reportMissingVideos(mapOf(song.songId to lookup.searchHits(song)))
            }
        }
        return result
    }

    private const val MAX_SEARCHES_PER_SONG = 3

    /** After this an album plays with the videos known so far. */
    private val ALBUM_TIMEOUT = 8.seconds
}

/** The song as Music Companion knows it, with [id] as its video or as a placeholder for display. */
internal fun PeekCompanionApi.RatedSong.toSongItem(id: String) =
    SongItem(
        id = id,
        title = title,
        thumbnail = imageUrl,
        artists = artists.map { ArtistTiny(null, it) },
        album = album?.let { AlbumTiny(null, it) },
        duration = durationMs?.div(1000),
    )
