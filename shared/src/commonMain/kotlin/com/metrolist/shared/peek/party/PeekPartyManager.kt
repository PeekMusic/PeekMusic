/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.listentogether.ListenTogetherConnectionState
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.listentogether.network.UserInfo
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.friends.PeekFriendsManager
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What the user plays on this device; null in [PeekPartyManager] while nothing here can be listened in on. */
data class PeekNowPlaying(
    val song: SongItem?,
    val isPlaying: Boolean,
)

/** What plays while nobody in the party picks anything. */
sealed interface PeekPartyFiller {
    data object OwnQueue : PeekPartyFiller

    data class FromPlaylist(
        val playlist: PeekPartyPlaylist,
    ) : PeekPartyFiller

    /** The music stops once the party's songs are over. */
    data object OnlyPicked : PeekPartyFiller
}

data class PeekPartyPlaylist(
    val id: String,
    val title: String,
    val songCount: Int,
)

/** What the party connection reports to [PeekPartyManager]. */
sealed interface PeekPartyMessage {
    data class Requested(
        val request: PeekPartyRequest,
    ) : PeekPartyMessage

    data object Declined : PeekPartyMessage

    data object AskFailed : PeekPartyMessage

    data object ListeningEnded : PeekPartyMessage

    data class Song(
        val result: PeekPartySongResult,
    ) : PeekPartyMessage

    data class BecameHost(
        val note: PeekHostNote,
    ) : PeekPartyMessage
}

/** Something to tell the user. */
sealed interface PeekPartyEvent {
    /** The friend's app did not answer, or listening in is not possible right now. */
    data class ListenFailed(
        val friendCode: String,
    ) : PeekPartyEvent

    data class ListeningEnded(
        val hostName: String,
    ) : PeekPartyEvent

    data class PartyDeclined(
        val hostName: String,
    ) : PeekPartyEvent

    /** The host could not be asked for a party just now. */
    data class PartyAskFailed(
        val hostName: String,
    ) : PeekPartyEvent

    /** Listening in became a party, for the host and for everyone who listens. */
    data object BecameParty : PeekPartyEvent

    data class Song(
        val result: PeekPartySongResult,
    ) : PeekPartyEvent

    data class BecameHost(
        val note: PeekHostNote,
    ) : PeekPartyEvent

    /** The party runs with the host's own queue instead of this playlist. */
    data class PlaylistFailed(
        val title: String,
    ) : PeekPartyEvent

    /** Starting or joining a party did not work. */
    data object Failed : PeekPartyEvent
}

/** Something the user wants to do in PeekParty that waits for their name, see [PeekPartyManager.answerName]. */
class PeekNameRequest internal constructor(
    internal val proceed: () -> Unit,
)

/**
 * PeekParty's two ways to hear music together: friends listen in on one person, or everyone is in a party. Rooms and
 * playback sync stay in [ListenTogetherManager]; this decides when to open, join and leave them.
 *
 * While [shareListening] is on, friends see what plays here and can listen in. Their first request opens a listening
 * room without asking; it closes when nobody listens any more or the user stops sharing.
 */
class PeekPartyManager(
    callerScope: CoroutineScope,
    private val friends: PeekFriendsManager,
    val rooms: StateFlow<ListenTogetherManager?>,
    private val openRooms: () -> ListenTogetherManager,
    nowPlaying: Flow<PeekNowPlaying?>,
    /** What the user heard last, newest first: a start for adding songs to a party. */
    val recentSongs: suspend () -> List<SongItem> = { emptyList() },
    /** The user's playlists that have songs, the ones changed last first. */
    val playlists: Flow<List<PeekPartyPlaylist>> = flowOf(emptyList()),
    private val playlistSongs: suspend (playlistId: String) -> List<SongItem> = { emptyList() },
    /** How many songs wait in the user's own queue. */
    val ownQueueSize: () -> Int = { 0 },
    private val answerTimeoutMs: Long = 30_000L,
    private val emptyRoomTimeoutMs: Long = 30_000L,
) {
    private val scope = CoroutineScope(callerScope.coroutineContext + SupervisorJob(callerScope.coroutineContext[Job]))

    private val _shareListening = MutableStateFlow(Settings.shared.peekShareListening)

    /** "Friends can listen in": off until the user turns it on. */
    val shareListening: StateFlow<Boolean> = _shareListening.asStateFlow()
    private val _waitingForFriend = MutableStateFlow<String?>(null)

    /** The friend code whose app was asked to let us listen in. */
    val waitingForFriend: StateFlow<String?> = _waitingForFriend.asStateFlow()
    private val _listeningTo = MutableStateFlow<String?>(null)

    /** The friend code this user listens in on; unknown (null) after the app restarted. */
    val listeningTo: StateFlow<String?> = _listeningTo.asStateFlow()
    private val _askedForParty = MutableStateFlow(false)

    /** True while the host we listen to has not answered our wish for a party. */
    val askedForParty: StateFlow<Boolean> = _askedForParty.asStateFlow()
    private val _partyRequests = MutableStateFlow<List<PeekPartyRequest>>(emptyList())

    /** Listeners who would like a party with this user. */
    val partyRequests: StateFlow<List<PeekPartyRequest>> = _partyRequests.asStateFlow()
    private val _nameRequest = MutableStateFlow<PeekNameRequest?>(null)

    /** Set while the user has to enter a name: rooms need one, and it can be cleared in the settings. */
    val nameRequest: StateFlow<PeekNameRequest?> = _nameRequest.asStateFlow()
    private val _events = MutableSharedFlow<PeekPartyEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<PeekPartyEvent> = _events.asSharedFlow()

    private var listenJob: Job? = null
    private var askJob: Job? = null

    /** Kept because the host is the first to leave a listening room that closes. */
    private var hostName = ""

    private val sharing: Flow<PeekNowPlaying?> =
        combine(
            _shareListening,
            friends.appearOffline,
            snapshotFlow { Settings.shared.listenTogetherEnabled },
            nowPlaying,
        ) { share, offline, enabled, playing -> playing.takeIf { share && !offline && enabled } }
            .distinctUntilChanged()

    private val isSharing = MutableStateFlow(false)

    init {
        scope.launch { sharing.collect { isSharing.value = it != null } }
        scope.launch {
            sharing.map { it.toStatus() }.distinctUntilChanged().collectLatest { status ->
                if (status.allowed) delay(STATUS_DELAY)
                friends.setListeningStatus(status)
            }
        }
        scope.launch {
            friends.listenRequests.collect {
                if (isSharing.value && _nameRequest.value == null) withName { scope.launch { openForListeners() } }
            }
        }
        scope.launch {
            rooms.filterNotNull().collectLatest { room ->
                coroutineScope {
                    launch { closeWhenNobodyListens(room) }
                    launch { room.peekPartyMessages.collect { handle(room, it) } }
                    launch {
                        var previous = PeekRoomKind.CLASSIC
                        room.peekRoomKind.collect { kind ->
                            if (kind != PeekRoomKind.LISTEN) {
                                resetAsking()
                                _listeningTo.value = null
                            }
                            if (previous == PeekRoomKind.LISTEN && kind == PeekRoomKind.PARTY) {
                                _events.tryEmit(PeekPartyEvent.BecameParty)
                            }
                            previous = kind
                        }
                    }
                    launch {
                        room.roomState.collect { state ->
                            val present = state?.users.orEmpty().mapTo(mutableSetOf()) { it.userId }
                            _partyRequests.update { requests -> requests.filter { it.userId in present } }
                            room.peekHostName().takeIf { it.isNotEmpty() }?.let { hostName = it }
                        }
                    }
                }
            }
        }
    }

    fun setShareListening(share: Boolean) {
        Settings.shared.peekShareListening = share
        _shareListening.value = share
    }

    /** Runs [action] once the user has a name. Without a room manager there is nothing to ask, it starts with one. */
    private fun withName(action: () -> Unit) {
        val name = rooms.value?.username?.value
        if (name == null || name.isNotBlank()) action() else _nameRequest.value = PeekNameRequest(action)
    }

    /** Goes on with what waited for [name]; a blank one drops it. */
    fun answerName(name: String) {
        val request = _nameRequest.getAndUpdate { null } ?: return
        if (name.isBlank()) return
        rooms.value?.setUsername(name)
        request.proceed()
    }

    /** Listens in on a friend. Leaves another person's listening room first; the caller asks before leaving a party. */
    fun listenTo(friendCode: String) = withName { listenWithName(friendCode) }

    private fun listenWithName(friendCode: String) {
        cancelListenTo()
        _waitingForFriend.value = friendCode
        listenJob =
            scope.launch {
                try {
                    if (!requestAndJoin(friendCode)) _events.tryEmit(PeekPartyEvent.ListenFailed(friendCode))
                } finally {
                    _waitingForFriend.compareAndSet(friendCode, null)
                }
            }
    }

    fun cancelListenTo() {
        listenJob?.cancel()
        listenJob = null
        _waitingForFriend.value = null
    }

    private suspend fun requestAndJoin(friendCode: String): Boolean =
        coroutineScope {
            val answer = async(start = CoroutineStart.UNDISPATCHED) { friends.listenReady.first { it.friendCode == friendCode } }
            try {
                if (!friends.requestListen(friendCode)) return@coroutineScope false
                val roomCode = withTimeoutOrNull(answerTimeoutMs.milliseconds) { answer.await() }?.roomCode ?: return@coroutineScope false
                if (!join(roomCode)) return@coroutineScope false
                // A rejected join is reported by the room manager.
                val room = rooms.value ?: return@coroutineScope true
                room.roomRequestPending.first { !it }
                if (room.isInRoom.value) _listeningTo.value = friendCode
                true
            } finally {
                answer.cancel()
            }
        }

    /** False while in a party, which the user has to leave first. */
    private suspend fun join(roomCode: String): Boolean {
        val room = openRooms()
        leaveListening(room)
        return room.joinRoom(roomCode)
    }

    fun joinParty(roomCode: String) =
        withName {
            cancelListenTo()
            scope.launch { if (!join(roomCode)) _events.tryEmit(PeekPartyEvent.Failed) }
        }

    /** Starts a party and invites [invited]. People who listen in on this user come along. */
    fun startParty(
        invited: Collection<String> = emptyList(),
        filler: PeekPartyFiller = PeekPartyFiller.OwnQueue,
    ) = withName { startWithName(invited, filler) }

    private fun startWithName(
        invited: Collection<String>,
        filler: PeekPartyFiller,
    ) {
        cancelListenTo()
        scope.launch {
            val room = openRooms()
            if (room.isInRoom.value && room.peekSilentRoom) {
                room.answerPartyRequest(userId = "", accept = true)
            } else {
                leaveListening(room)
                if (!room.createPeekRoom(PeekRoomKind.PARTY)) {
                    _events.tryEmit(PeekPartyEvent.Failed)
                    return@launch
                }
            }
            val started =
                withTimeoutOrNull(answerTimeoutMs.milliseconds) {
                    combine(room.isInRoom, room.peekRoomKind) { inRoom, kind -> inRoom && kind != PeekRoomKind.LISTEN }.first { it }
                } != null
            if (!started) return@launch
            invited.forEach(friends::inviteToParty)
            setFiller(room, filler)
        }
    }

    private suspend fun setFiller(
        room: ListenTogetherManager,
        filler: PeekPartyFiller,
    ) {
        when (filler) {
            PeekPartyFiller.OwnQueue -> {
                Unit
            }

            PeekPartyFiller.OnlyPicked -> {
                room.setPartyFiller(emptyList(), title = null, onlyPicked = true)
            }

            is PeekPartyFiller.FromPlaylist -> {
                val songs = playlistSongs(filler.playlist.id)
                if (songs.isEmpty()) {
                    _events.tryEmit(PeekPartyEvent.PlaylistFailed(filler.playlist.title))
                } else {
                    room.setPartyFiller(songs, filler.playlist.title, onlyPicked = false)
                }
            }
        }
    }

    /** Asks the host we listen to for a party. The server passes on one wish every 30 seconds. */
    fun askForParty() {
        val room = rooms.value ?: return
        if (_askedForParty.value) return
        _askedForParty.value = true
        room.askForParty()
        askJob?.cancel()
        askJob =
            scope.launch {
                delay(ASK_AGAIN_AFTER)
                _askedForParty.value = false
            }
    }

    fun answerPartyRequest(
        userId: String,
        accept: Boolean,
    ) {
        _partyRequests.update { requests -> requests.filterNot { it.userId == userId } }
        rooms.value?.answerPartyRequest(userId, accept)
    }

    private fun handle(
        room: ListenTogetherManager,
        message: PeekPartyMessage,
    ) {
        when (message) {
            is PeekPartyMessage.Requested -> {
                _partyRequests.update { requests -> requests.filterNot { it.userId == message.request.userId } + message.request }
            }

            PeekPartyMessage.Declined -> {
                resetAsking()
                _events.tryEmit(PeekPartyEvent.PartyDeclined(room.peekHostName()))
            }

            PeekPartyMessage.AskFailed -> {
                resetAsking()
                _events.tryEmit(PeekPartyEvent.PartyAskFailed(room.peekHostName()))
            }

            PeekPartyMessage.ListeningEnded -> {
                _events.tryEmit(PeekPartyEvent.ListeningEnded(hostName))
            }

            is PeekPartyMessage.Song -> {
                _events.tryEmit(PeekPartyEvent.Song(message.result))
            }

            is PeekPartyMessage.BecameHost -> {
                _events.tryEmit(PeekPartyEvent.BecameHost(message.note))
            }
        }
    }

    private fun resetAsking() {
        askJob?.cancel()
        askJob = null
        _askedForParty.value = false
        _partyRequests.value = emptyList()
    }

    /** A friend wants to listen in and no room is open yet: opens one without bothering the user. */
    private suspend fun openForListeners() {
        if (!isSharing.value) return
        val room = openRooms()
        if (!room.createPeekRoom(PeekRoomKind.LISTEN)) return
        val opened = withTimeoutOrNull(answerTimeoutMs.milliseconds) { room.isInRoom.first { it } } != null
        // The friend gave up by now; an attempt that never ends would block the user's own party.
        if (!opened && room.peekSilentRoom) room.leaveRoomAndWait()
    }

    private suspend fun closeWhenNobodyListens(room: ListenTogetherManager) {
        combine(room.isInRoom, room.role, room.peekRoomKind) { inRoom, role, kind ->
            inRoom && role == ListenTogetherRoomRole.HOST && kind == PeekRoomKind.LISTEN
        }.distinctUntilChanged().collectLatest { hosting ->
            if (!hosting) return@collectLatest
            combine(isSharing, room.connectionState, room.roomState) { sharing, connection, _ ->
                when {
                    !sharing || connection == ListenTogetherConnectionState.ERROR -> RoomNeed.NONE
                    room.peekListeners().isEmpty() -> RoomNeed.MAYBE
                    else -> RoomNeed.LISTENERS
                }
            }.distinctUntilChanged().collectLatest { need ->
                if (need == RoomNeed.LISTENERS) return@collectLatest
                // The friend who asked still has to join, and a listener may just have lost the connection.
                if (need == RoomNeed.MAYBE) delay(emptyRoomTimeoutMs.milliseconds)
                room.leaveRoom()
            }
        }
    }

    /** Leaves a listening room, on either side. A party stays: leaving that is the user's decision. */
    private suspend fun leaveListening(room: ListenTogetherManager) {
        if (room.peekSilentRoom || room.peekRoomKind.value == PeekRoomKind.LISTEN) room.leaveRoomAndWait()
    }

    private fun PeekNowPlaying?.toStatus(): PeekListeningStatus =
        PeekListeningStatus(
            allowed = this != null,
            // Friends cannot play files from this device.
            track =
                this?.song?.takeUnless { it.isLocal }?.let { song ->
                    PeekListeningTrack(song.id, song.title, song.artists.joinToString(", ") { it.name }, song.thumbnail)
                },
            isPlaying = this?.isPlaying == true,
        )

    private enum class RoomNeed { NONE, MAYBE, LISTENERS }

    private companion object {
        /** Skipping through songs reports only the one that stays. */
        val STATUS_DELAY = 500.milliseconds
        val ASK_AGAIN_AFTER = 31.seconds
    }
}

/** Everyone connected to the room except this user. */
fun ListenTogetherManager.peekListeners(): List<UserInfo> =
    roomState.value
        ?.users
        .orEmpty()
        .filter { it.isConnected && it.userId != userId.value }

fun ListenTogetherManager.peekHostName(): String =
    roomState.value
        ?.let { state -> state.users.firstOrNull { it.userId == state.hostId } }
        ?.username
        .orEmpty()
