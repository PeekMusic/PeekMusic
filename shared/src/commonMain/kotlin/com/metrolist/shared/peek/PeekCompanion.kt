package com.metrolist.shared.peek

import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.EventWithSong
import com.metrolist.shared.deviceconnect.getDefaultDeviceName
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.koin.mp.KoinPlatform
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * PeekMusic: the link to a Music Companion account. Pairing uses a code the user confirms on the
 * website; afterwards the player can show and set ratings and, if allowed, upload its own plays.
 */
object PeekCompanion {
    data class Account(
        val username: String,
        val scopes: Set<String>,
    ) {
        val canRate: Boolean get() = PeekCompanionApi.SCOPE_RATINGS in scopes
        val sendsHistory: Boolean get() = PeekCompanionApi.SCOPE_HISTORY in scopes
        val seesFriends: Boolean get() = PeekCompanionApi.SCOPE_FRIENDS in scopes
    }

    sealed interface Pairing {
        data object Idle : Pairing

        data object Starting : Pairing

        data class Waiting(
            val userCode: String,
            val verificationUrl: String,
            val verificationUrlComplete: String,
        ) : Pairing

        data object Denied : Pairing

        data object Expired : Pairing

        data object Failed : Pairing
    }

    /** What the player knows about the song that is playing. */
    sealed interface SongState {
        data object Loading : SongState

        data class Matched(
            val song: PeekCompanionApi.Song,
        ) : SongState

        data class Ambiguous(
            val candidates: List<PeekCompanionApi.Song>,
        ) : SongState

        /** Not in the catalogue yet, but Music Companion's provider has these; picking one imports it. */
        data class External(
            val candidates: List<PeekCompanionApi.ExternalSong>,
        ) : SongState

        data object NotInCatalog : SongState

        data object Unavailable : SongState
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api by lazy { PeekCompanionApi(createHttpClient()) }
    private val _account = MutableStateFlow(storedAccount())
    val account: StateFlow<Account?> = _account.asStateFlow()
    private val _pairing = MutableStateFlow<Pairing>(Pairing.Idle)
    val pairing: StateFlow<Pairing> = _pairing.asStateFlow()
    private var pairingJob: Job? = null
    private var historyJob: Job? = null
    private val historyWake = Channel<Unit>(Channel.CONFLATED)
    private var playlistsJob: Job? = null
    private val playlistsWake = Channel<Unit>(Channel.CONFLATED)
    private val store = PeekRatingStore(scope)

    /** Changes whenever a stored match or rating changes, so player buttons can read [songState] again. */
    val revision: StateFlow<Int> = store.revision

    /** Every rated song for the page with all ratings; null until they were loaded once on this device. */
    val ratings: StateFlow<List<PeekCompanionApi.RatedSong>?> = store.ratings

    /** The releases the rated songs are on; null until they were loaded once or if Music Companion does not know them. */
    val ratedAlbums: StateFlow<List<PeekCompanionApi.RatedAlbum>?> = store.albums

    /** The ratings to look up for any song of a list. */
    internal val ratingIndex: StateFlow<PeekRatingIndex> = store.index

    private fun storedAccount(): Account? {
        val settings = Settings.shared
        if (settings.peekCompanionToken.isBlank()) return null
        return Account(
            settings.peekCompanionUsername,
            settings.peekCompanionScopes
                .split(',')
                .filter { it.isNotBlank() }
                .toSet(),
        )
    }

    /** Starts the permission check, the upload of plays, the refresh of the ratings and the rating playlists; safe to call more than once. */
    fun start() {
        if (historyJob?.isActive == true) return
        scope.launch {
            restoreRatings()
            while (isActive) {
                delay(if (refreshAccount()) ACCOUNT_INTERVAL else ACCOUNT_RETRY)
            }
        }
        historyJob =
            scope.launch {
                delay(20.seconds)
                while (isActive) {
                    if (_account.value?.sendsHistory == true) uploadHistory()
                    withTimeoutOrNull(HISTORY_INTERVAL) { historyWake.receive() }
                }
            }
        playlistsJob =
            scope.launch {
                delay(30.seconds)
                val playlists = PeekRatingPlaylists(database(), this@PeekCompanion)
                while (isActive) {
                    val complete =
                        try {
                            val rated = refreshRatings()
                            playlists.refresh(rated) && (rated != null || _account.value?.canRate != true)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            Logger.w("PeekCompanion", "Rating refresh failed: ${error.message}")
                            false
                        }
                    withTimeoutOrNull(if (complete) PLAYLISTS_INTERVAL else PLAYLISTS_RETRY) { playlistsWake.receive() }
                }
            }
    }

    /** Rebuilds or removes the rating playlists soon, after their setting changed. */
    fun refreshRatingPlaylists() {
        playlistsWake.trySend(Unit)
    }

    fun startPairing(platform: String) {
        pairingJob?.cancel()
        _pairing.value = Pairing.Starting
        pairingJob =
            scope.launch {
                try {
                    val start = api.startPairing(getDefaultDeviceName().take(60).ifBlank { platform }, platform)
                    _pairing.value = Pairing.Waiting(start.userCode, start.verificationUrl, start.verificationUrlComplete)
                    val deadline = start.expiresIn.seconds
                    val outcome =
                        withTimeoutOrNull(deadline) {
                            var result: PeekCompanionApi.PairingPoll
                            do {
                                delay(start.interval.seconds)
                                result = api.pollPairing(start.deviceCode)
                            } while (result.status == "pending")
                            result
                        }
                    when {
                        outcome?.status == "approved" && outcome.token != null -> completePairing(outcome.token)
                        outcome?.status == "denied" -> _pairing.value = Pairing.Denied
                        else -> _pairing.value = Pairing.Expired
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Logger.w("PeekCompanion", "Pairing failed: ${error.message}")
                    _pairing.value = Pairing.Failed
                }
            }
    }

    fun cancelPairing() {
        pairingJob?.cancel()
        _pairing.value = Pairing.Idle
    }

    private suspend fun completePairing(token: String) {
        val me = api.me(token)
        val settings = Settings.shared
        // Only plays from now on are sent; the device's older history stays on the device
        settings.peekCompanionHistoryCursor = database().dao().peekCompanionLatestEventId()
        settings.peekCompanionUsername = me.username
        settings.peekCompanionScopes = me.scopes.joinToString(",")
        settings.peekCompanionToken = token
        store.clear()
        _account.value = storedAccount()
        _pairing.value = Pairing.Idle
        historyWake.trySend(Unit)
        playlistsWake.trySend(Unit)
    }

    /**
     * Asks Music Companion again for the name and the permissions, which can change after pairing.
     * Keeps what is stored and returns false when it could not be asked.
     */
    internal suspend fun refreshAccount(
        api: PeekCompanionApi = this.api,
        latestEventId: suspend () -> Long = { database().dao().peekCompanionLatestEventId() },
    ): Boolean {
        val settings = Settings.shared
        val token = settings.peekCompanionToken
        if (token.isBlank()) return true
        val me = request { api.me(token) } ?: return false
        val before = storedAccount() ?: return true
        val now = Account(me.username, me.scopes.toSet())
        if (now == before) return true
        // As when pairing: plays from before the permission stay on the device
        val historyStart = if (now.sendsHistory && !before.sendsHistory) latestEventId() else null
        // Unpaired or paired again while waiting for the answer
        if (settings.peekCompanionToken != token) return true
        historyStart?.let { settings.peekCompanionHistoryCursor = it }
        settings.peekCompanionUsername = now.username
        settings.peekCompanionScopes = now.scopes.joinToString(",")
        _account.value = now
        if (now.canRate) store.changed() else store.clear()
        playlistsWake.trySend(Unit)
        return true
    }

    /** Unpairs this device here and, when reachable, on Music Companion. */
    fun unpair() {
        val token = Settings.shared.peekCompanionToken
        forget()
        if (token.isNotBlank()) {
            scope.launch {
                runCatching { api.unpair(token) }.onFailure { Logger.w("PeekCompanion", "Unpair request failed: ${it.message}") }
            }
        }
    }

    private fun forget() {
        val settings = Settings.shared
        settings.peekCompanionToken = ""
        settings.peekCompanionUsername = ""
        settings.peekCompanionScopes = ""
        settings.peekCompanionHistoryCursor = -1L
        _account.value = null
        store.clear()
        playlistsWake.trySend(Unit)
    }

    /** Reads the ratings kept on this device, if that has not happened yet. */
    internal suspend fun restoreRatings() = store.restore(_account.value?.takeIf { it.canRate }?.username)

    /** The catalogue song for [song]. A known one is returned at once and checked again in the background. */
    suspend fun songState(song: SongItem): SongState {
        if (!canMatch(song)) return SongState.Unavailable
        restoreRatings()
        val known = store.match(song.id) ?: return ask(song) ?: SongState.Unavailable
        recheck(song)
        return known
    }

    /** Asks again about a known song, whose rating may have changed on the website; [revision] tells when it did. */
    fun recheck(song: SongItem) {
        if (!canMatch(song) || !store.startRecheck(song.id)) return
        scope.launch {
            try {
                ask(song)
            } finally {
                store.endRecheck(song.id)
            }
        }
    }

    private fun canMatch(song: SongItem) = _account.value?.canRate == true && YOUTUBE_VIDEO_ID.matches(song.id)

    private suspend fun ask(song: SongItem): SongState? {
        val started = store.startRequest()
        val token = Settings.shared.peekCompanionToken
        if (token.isBlank()) return null
        val answer =
            request {
                val match = api.match(token, listOf(song.toTrack())).firstOrNull()
                when (match?.status) {
                    "matched" -> match.song?.let { SongState.Matched(it) } ?: SongState.NotInCatalog
                    "ambiguous" -> SongState.Ambiguous(match.candidates)
                    "external" -> SongState.External(match.external)
                    else -> SongState.NotInCatalog
                }
            } ?: return null
        return store.answered(started, song.id, answer)
    }

    /** Remembers which of the offered catalogue songs [song] is. */
    suspend fun choose(
        song: SongItem,
        candidate: PeekCompanionApi.Song,
    ): SongState {
        restoreRatings()
        val started = store.startRequest()
        val token = Settings.shared.peekCompanionToken
        val state =
            request {
                api.choose(token, song.id, candidate.songId).song?.let { SongState.Matched(it) } ?: SongState.NotInCatalog
            } ?: return SongState.Unavailable
        return store.answered(started, song.id, state).also { store.changed() }
    }

    /** Adds the picked provider track to the catalogue as [song]. */
    suspend fun chooseExternal(
        song: SongItem,
        candidate: PeekCompanionApi.ExternalSong,
    ): SongState {
        restoreRatings()
        val started = store.startRequest()
        val token = Settings.shared.peekCompanionToken
        val state =
            request {
                api.chooseExternal(token, song.id, candidate).song?.let { SongState.Matched(it) } ?: SongState.NotInCatalog
            } ?: return SongState.Unavailable
        return store.answered(started, song.id, state).also { store.changed() }
    }

    /** Saves [rating] (0 to 10 in half steps, null removes it) and returns the stored state, or null when it failed. */
    suspend fun rate(
        song: SongItem,
        matched: PeekCompanionApi.Song,
        rating: Double?,
    ): SongState? {
        restoreRatings()
        val started = store.startRequest()
        val token = Settings.shared.peekCompanionToken
        val saved = request { api.rate(token, matched.songId, rating) } ?: return null
        val state = SongState.Matched(matched.copy(rating = saved.rating))
        store.changedHere(started, song.id.takeIf(YOUTUBE_VIDEO_ID::matches), state.song)
        ratingsChanged()
        return state
    }

    /** Ignores the song everywhere on Music Companion or shows it again; returns the stored state, or null when it failed. */
    suspend fun setHidden(
        song: SongItem,
        matched: PeekCompanionApi.Song,
        hidden: Boolean,
    ): SongState.Matched? {
        restoreRatings()
        val started = store.startRequest()
        val token = Settings.shared.peekCompanionToken
        val saved = request { api.setHidden(token, matched.songId, hidden) } ?: return null
        val state = SongState.Matched(matched.copy(hidden = saved.hidden))
        store.changedHere(started, song.id.takeIf(YOUTUBE_VIDEO_ID::matches), state.song)
        if (!saved.hidden && ratings.value != null) {
            // The page with all ratings has to get the song back with its albums
            scope.launch {
                loadRatings()
                loadRatedAlbums()
            }
        }
        ratingsChanged()
        return state
    }

    private fun ratingsChanged() {
        // Several songs are often rated in a row; the list and the playlists follow once
        scope.launch {
            delay(RATING_SETTLE)
            playlistsWake.trySend(Unit)
        }
    }

    /** Loads [ratings] again and keeps the old ones when Music Companion could not be asked; false in that case. */
    suspend fun loadRatings(): Boolean = freshRatings() != null

    /** Loads [ratedAlbums] again and keeps the old ones when Music Companion could not be asked. */
    suspend fun loadRatedAlbums() {
        if (_account.value?.canRate != true) return
        restoreRatings()
        val started = store.startRequest()
        request { api.ratedAlbums(Settings.shared.peekCompanionToken) }?.let { store.loadedAlbums(started, it) }
    }

    private suspend fun freshRatings(): List<PeekCompanionApi.RatedSong>? {
        if (_account.value?.canRate != true) return null
        restoreRatings()
        val started = store.startRequest()
        return request { api.ratedSongs(Settings.shared.peekCompanionToken, 0.0) }?.let { store.loaded(started, it) }
    }

    /** The ratings as they are now, with the albums when a song is new; null when Music Companion could not be asked. */
    private suspend fun refreshRatings(): List<PeekCompanionApi.RatedSong>? {
        val rated = freshRatings() ?: return null
        if (store.needsAlbums()) loadRatedAlbums()
        return rated
    }

    /** What friends and the community gave [songId]; null without the permission or when it could not be loaded. */
    suspend fun otherRatings(songId: String): PeekCompanionApi.OtherRatings? {
        if (_account.value?.seesFriends != true) return null
        return request { api.otherRatings(Settings.shared.peekCompanionToken, songId) }
    }

    /** The user's own link for friend requests, or null when Music Companion could not be asked. */
    suspend fun friendLink(): String? = request { api.friendLink(Settings.shared.peekCompanionToken).url }

    /** Empty without the permission or on a Music Companion without friends, null when it could not be asked. */
    internal suspend fun lovedByFriends(): List<PeekCompanionApi.RatedSong>? {
        if (_account.value?.seesFriends != true) return emptyList()
        return request {
            try {
                api.lovedByFriends(Settings.shared.peekCompanionToken)
            } catch (error: PeekCompanionApi.ApiException) {
                if (error.status == 403 || error.status == 404) emptyList() else throw error
            }
        }
    }

    /**
     * The [songs] that can be rated on Music Companion but are not rated or hidden there. A song with several
     * possible matches counts as unrated only when none of them is. Null when Music Companion could not be asked.
     */
    internal suspend fun unratedAmong(songs: List<SongItem>): List<SongItem>? {
        val tracks = songs.filter { YOUTUBE_VIDEO_ID.matches(it.id) }.map { it.toTrack() }.filter { it.artists.isNotEmpty() }
        val answers =
            tracks.chunked(PeekCompanionApi.MAX_BATCH).flatMap { batch ->
                request { api.match(Settings.shared.peekCompanionToken, batch) } ?: return null
            }
        val unrated =
            answers
                .filter { match ->
                    val known = listOfNotNull(match.song) + match.candidates
                    (known.isNotEmpty() || match.external.isNotEmpty()) && known.none { it.rating != null || it.hidden }
                }.distinctBy { it.song?.songId ?: it.videoId }
                .mapTo(mutableSetOf()) { it.videoId }
        return songs.filter { it.id in unrated }
    }

    /** The videos found for rated songs, by catalogue song. */
    internal suspend fun reportVideos(songs: Map<String, SongItem>) {
        val tracks =
            songs
                .filterValues { YOUTUBE_VIDEO_ID.matches(it.id) }
                .map { (songId, item) -> item.toTrack().copy(songId = songId) }
                .filter { it.artists.isNotEmpty() }
        tracks.chunked(PeekCompanionApi.MAX_BATCH).forEach { batch ->
            request { api.reportVideos(Settings.shared.peekCompanionToken, batch) } ?: return
        }
    }

    /** Songs that were not found, each with its closest search hits. */
    internal suspend fun reportMissingVideos(songs: Map<String, List<SongItem>>) {
        val missing =
            songs.map { (songId, hits) ->
                PeekCompanionApi.MissingVideo(songId, hits.filter { YOUTUBE_VIDEO_ID.matches(it.id) }.map { it.toTrack() })
            }
        missing.chunked(PeekCompanionApi.MAX_BATCH).forEach { batch ->
            request { api.reportMissingVideos(Settings.shared.peekCompanionToken, batch) } ?: return
        }
    }

    private suspend fun <T> request(block: suspend () -> T): T? =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: PeekCompanionApi.ApiException) {
            if (error.status == 401) forget()
            Logger.w("PeekCompanion", "Request failed (${error.status}): ${error.message}")
            null
        } catch (error: Exception) {
            Logger.w("PeekCompanion", "Request failed: ${error.message}")
            null
        }

    private suspend fun uploadHistory() {
        val settings = Settings.shared
        val dao = database().dao()
        while (true) {
            val token = settings.peekCompanionToken
            if (token.isBlank() || _account.value?.sendsHistory != true) return
            val events = dao.peekCompanionEventsAfter(settings.peekCompanionHistoryCursor, PeekCompanionApi.MAX_BATCH)
            if (events.isEmpty()) return
            val listens = events.mapNotNull { it.toListen() }
            if (listens.isNotEmpty()) {
                try {
                    api.sendListens(token, listens)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PeekCompanionApi.ApiException) {
                    if (error.status == 401) forget()
                    Logger.w("PeekCompanion", "History upload failed (${error.status}): ${error.message}")
                    // A batch the server rejects as invalid would block every later play, so it is skipped
                    if (error.status != 400) return
                } catch (error: Exception) {
                    Logger.w("PeekCompanion", "History upload failed: ${error.message}")
                    return
                }
            }
            // Plays that were too short or have no certain match are dropped on purpose; resending would not change that
            settings.peekCompanionHistoryCursor = events.last().event.id
            if (events.size < PeekCompanionApi.MAX_BATCH) return
        }
    }

    private fun database(): MusicDatabase = KoinPlatform.getKoin().get()

    private fun SongItem.toTrack() =
        PeekCompanionApi.Track(
            videoId = id,
            title = title,
            artists = artists.map { it.name }.filter { it.isNotBlank() },
            album = album?.name,
            durationMs = duration?.takeIf { it > 0 }?.times(1000),
        )

    private fun EventWithSong.toListen(): PeekCompanionApi.Listen? {
        val song = songs.lastOrNull() ?: return null
        if (!YOUTUBE_VIDEO_ID.matches(song.song.id)) return null
        val artists = song.artists.map { it.name }.filter { it.isNotBlank() }
        if (artists.isEmpty() || song.song.title.isBlank()) return null
        return PeekCompanionApi.Listen(
            videoId = song.song.id,
            title = song.song.title,
            artists = artists,
            album = song.song.albumName,
            durationMs =
                song.song.duration
                    .takeIf { it > 0 }
                    ?.times(1000L),
            listenedAt = event.timestamp.toInstant(TimeZone.UTC).toString(),
            playedMs = event.playTime,
        )
    }

    private val ACCOUNT_INTERVAL = 6.hours
    private val ACCOUNT_RETRY = 30.minutes
    private val HISTORY_INTERVAL = 15.minutes
    private val PLAYLISTS_INTERVAL = 6.hours
    private val PLAYLISTS_RETRY = 30.minutes
    private val RATING_SETTLE = 30.seconds

    // Local files and uploads have other ids; Music Companion can only match YouTube Music tracks
    private val YOUTUBE_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
}
