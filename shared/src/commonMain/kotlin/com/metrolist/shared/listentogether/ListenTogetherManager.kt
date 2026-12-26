package com.metrolist.shared.listentogether

import androidx.compose.runtime.snapshotFlow
import com.metrolist.shared.BuildConfig
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.listen_together_location_custom
import com.metrolist.shared.generated.resources.listen_together_location_poland
import com.metrolist.shared.listentogether.network.ApproveJoinPayload
import com.metrolist.shared.listentogether.network.ApproveSuggestionPayload
import com.metrolist.shared.listentogether.network.BufferCompletePayload
import com.metrolist.shared.listentogether.network.BufferReadyPayload
import com.metrolist.shared.listentogether.network.BufferWaitPayload
import com.metrolist.shared.listentogether.network.ClientCapabilities
import com.metrolist.shared.listentogether.network.CreateRoomPayload
import com.metrolist.shared.listentogether.network.ErrorPayload
import com.metrolist.shared.listentogether.network.HostChangedPayload
import com.metrolist.shared.listentogether.network.JoinApprovedPayload
import com.metrolist.shared.listentogether.network.JoinRejectedPayload
import com.metrolist.shared.listentogether.network.JoinRequestPayload
import com.metrolist.shared.listentogether.network.JoinRoomPayload
import com.metrolist.shared.listentogether.network.KickUserPayload
import com.metrolist.shared.listentogether.network.KickedPayload
import com.metrolist.shared.listentogether.network.ListenTogetherMessageCodec
import com.metrolist.shared.listentogether.network.MessageTypes
import com.metrolist.shared.listentogether.network.PingPayload
import com.metrolist.shared.listentogether.network.PlaybackActionPayload
import com.metrolist.shared.listentogether.network.PlaybackActions
import com.metrolist.shared.listentogether.network.PongPayload
import com.metrolist.shared.listentogether.network.ProtocolFeatures
import com.metrolist.shared.listentogether.network.ReconnectPayload
import com.metrolist.shared.listentogether.network.ReconnectedPayload
import com.metrolist.shared.listentogether.network.RejectJoinPayload
import com.metrolist.shared.listentogether.network.RejectSuggestionPayload
import com.metrolist.shared.listentogether.network.RejectionReasons
import com.metrolist.shared.listentogether.network.RoomCreatedPayload
import com.metrolist.shared.listentogether.network.RoomState
import com.metrolist.shared.listentogether.network.ServerCapabilities
import com.metrolist.shared.listentogether.network.ServerClock
import com.metrolist.shared.listentogether.network.ServerRestartingPayload
import com.metrolist.shared.listentogether.network.SuggestTrackPayload
import com.metrolist.shared.listentogether.network.SuggestionApprovedPayload
import com.metrolist.shared.listentogether.network.SuggestionReceivedPayload
import com.metrolist.shared.listentogether.network.SuggestionRejectedPayload
import com.metrolist.shared.listentogether.network.SuggestionSubmittedPayload
import com.metrolist.shared.listentogether.network.SyncStatePayload
import com.metrolist.shared.listentogether.network.TrackInfo
import com.metrolist.shared.listentogether.network.TransferHostPayload
import com.metrolist.shared.listentogether.network.UserDisconnectedPayload
import com.metrolist.shared.listentogether.network.UserInfo
import com.metrolist.shared.listentogether.network.UserJoinedPayload
import com.metrolist.shared.listentogether.network.UserLeftPayload
import com.metrolist.shared.listentogether.network.UserReconnectedPayload
import com.metrolist.shared.listentogether.network.createListenTogetherMessageCodec
import com.metrolist.shared.listentogether.network.isAllowedListenTogetherServerUrl
import com.metrolist.shared.listentogether.network.roomStateHash
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekFork
import com.metrolist.shared.peek.friends.PeekFriendMessages
import com.metrolist.shared.peek.friends.PeekFriendsCodec
import com.metrolist.shared.peek.friends.PeekFriendsManager
import com.metrolist.shared.peek.party.PeekAnswerPartyRequest
import com.metrolist.shared.peek.party.PeekCreatePartyRoom
import com.metrolist.shared.peek.party.PeekCrossfade
import com.metrolist.shared.peek.party.PeekHostNote
import com.metrolist.shared.peek.party.PeekOwnPause
import com.metrolist.shared.peek.party.PeekPartyMessage
import com.metrolist.shared.peek.party.PeekPartyMessages
import com.metrolist.shared.peek.party.PeekPartyQueue
import com.metrolist.shared.peek.party.PeekPartyQueueEntry
import com.metrolist.shared.peek.party.PeekPartyQueueKeeper
import com.metrolist.shared.peek.party.PeekPartyRequest
import com.metrolist.shared.peek.party.PeekPartyState
import com.metrolist.shared.peek.party.PeekPause
import com.metrolist.shared.peek.party.PeekReact
import com.metrolist.shared.peek.party.PeekReaction
import com.metrolist.shared.peek.party.PeekReactionReceived
import com.metrolist.shared.peek.party.PeekRoomKind
import com.metrolist.shared.peek.party.PeekSkipVotes
import com.metrolist.shared.peek.party.PeekSkipVoting
import com.metrolist.shared.peek.party.PeekStartSync
import com.metrolist.shared.peek.party.peekPause
import com.metrolist.shared.settings.ContentUndoHints
import com.metrolist.shared.settings.ContentUndoPage
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.utils.ShareUrls
import com.metrolist.shared.utils.redactDiagnosticText
import com.metrolist.shared.youtube.playback.PlaybackEventKind
import com.metrolist.shared.youtube.playback.PlaybackEventLog
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.url
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.send
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import com.metrolist.shared.listentogether.toSongItem as trackInfoToSongItem

private fun defaultListenTogetherReconnectDelayMillis(attempt: Int): Long {
    val base = (1_000L shl minOf(attempt - 1, 6)).coerceAtMost(60_000L)
    return base + Random.nextLong((base / 5).coerceAtLeast(1L))
}

class ListenTogetherManager(
    private val callerScope: CoroutineScope,
    private val httpClientProvider: () -> HttpClient,
    playback: ListenTogetherPlayback,
    private val resolver: ListenTogetherTrackResolver,
    private val monotonicClockMs: () -> Long,
    private val wallClockMs: () -> Long,
    private val timestampFormatter: (Long) -> String,
    private val presentationText: ListenTogetherPresentationText = ListenTogetherPresentationText { it.name },
    private val logger: ListenTogetherLogger = ListenTogetherLogger { _, _ -> },
    private val sessionPersistenceEnabled: Boolean = true,
    private val reconnectDelayMillis: (attempt: Int) -> Long = ::defaultListenTogetherReconnectDelayMillis,
    private val roomRequestTimeoutMs: Long = ROOM_REQUEST_TIMEOUT_MS,
    private val codecDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val peekPartyRooms: Boolean = false, // PeekMusic: the platform handles PeekParty's room kinds
) {
    constructor(
        callerScope: CoroutineScope,
        httpClient: HttpClient,
        playback: ListenTogetherPlayback,
        resolver: ListenTogetherTrackResolver,
        monotonicClockMs: () -> Long,
        wallClockMs: () -> Long,
        timestampFormatter: (Long) -> String,
        presentationText: ListenTogetherPresentationText = ListenTogetherPresentationText { it.name },
        logger: ListenTogetherLogger = ListenTogetherLogger { _, _ -> },
        sessionPersistenceEnabled: Boolean = true,
        reconnectDelayMillis: (attempt: Int) -> Long = ::defaultListenTogetherReconnectDelayMillis,
        roomRequestTimeoutMs: Long = ROOM_REQUEST_TIMEOUT_MS,
        codecDispatcher: CoroutineDispatcher = Dispatchers.Default,
        peekPartyRooms: Boolean = false,
    ) : this(
        callerScope = callerScope,
        httpClientProvider = { httpClient },
        playback = playback,
        resolver = resolver,
        monotonicClockMs = monotonicClockMs,
        wallClockMs = wallClockMs,
        timestampFormatter = timestampFormatter,
        presentationText = presentationText,
        logger = logger,
        sessionPersistenceEnabled = sessionPersistenceEnabled,
        reconnectDelayMillis = reconnectDelayMillis,
        roomRequestTimeoutMs = roomRequestTimeoutMs,
        codecDispatcher = codecDispatcher,
        peekPartyRooms = peekPartyRooms,
    )

    private companion object {
        const val DEFAULT_SERVER_URL = PeekFork.LISTEN_TOGETHER_SERVER_URL
        const val MAX_RECONNECT_ATTEMPTS = 15
        const val MAX_LOG_ENTRIES = 500
        const val OUTGOING_CAPACITY = 64
        const val INITIAL_PING_INTERVAL_MS = 2_000L
        const val STEADY_PING_INTERVAL_MS = 15_000L
        const val PONG_TIMEOUT_MS = 45_000L
        const val INITIAL_CLOCK_SAMPLE_COUNT = 5
        const val CAPABILITY_TIMEOUT_MS = 5_000L
        const val CLOSE_REASON_TIMEOUT_MS = 1_000L
        const val SEND_TIMEOUT_MS = 5_000L
        const val ROOM_REQUEST_TIMEOUT_MS = 5 * 60_000L
        const val PLAYER_OBSERVER_INTERVAL_MS = 800L

        // A cold resolve waits for a PO token and can exceed 10 s; a load failure still ends the wait early.
        const val READY_TIMEOUT_MS = 30_000L

        // PeekMusic
        const val PRELOADED_START_TIMEOUT_MS = 5_000L
        const val REACTION_INTERVAL_MS = 600L
        const val REACTION_BURST_MS = 4 * REACTION_INTERVAL_MS
        const val BARRIER_TIMEOUT_MS = 25_000L
        const val MAX_TRACKED_REQUESTS = 128
        const val SYNC_RETRY_DELAY_MS = 1_100L
        val BACKGROUND_REQUEST_TYPES =
            setOf(MessageTypes.PLAYBACK_ACTION, MessageTypes.BUFFER_READY, MessageTypes.REQUEST_SYNC, MessageTypes.PING) +
                PeekFriendMessages.AUTHENTICATE // PeekMusic: a failed party sign-in for friends never interrupts the party
        const val SESSION_SEPARATOR = "\n---\n"
        const val LIST_SEPARATOR = "\n"
    }

    private sealed interface PendingAction {
        data object Create : PendingAction

        data class Join(
            val roomCode: String,
        ) : PendingAction

        // PeekMusic: a listening room or a party
        data class CreatePeekRoom(
            val kind: PeekRoomKind,
        ) : PendingAction
    }

    private data class OutgoingMessage(
        val session: DefaultClientWebSocketSession,
        val bytes: ByteArray,
        val delivered: CompletableDeferred<Boolean> = CompletableDeferred(),
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is OutgoingMessage) return false

            if (session != other.session) return false
            if (!bytes.contentEquals(other.bytes)) return false
            if (delivered != other.delivered) return false

            return true
        }

        override fun hashCode(): Int {
            var result = session.hashCode()
            result = 31 * result + bytes.contentHashCode()
            result = 31 * result + delivered.hashCode()
            return result
        }
    }

    /** A sent ping and, when it reported a position, the guest timeline it described. */
    private data class OutstandingPing(
        val clientTime: Long,
        val position: Long? = null,
        val positionCapturedAt: Long = 0L,
        val playbackGeneration: Long = 0L,
    )

    private data class PendingBarrier(
        val trackId: String,
        val position: Long,
        val effectiveAtServerTime: Long?,
        val playing: Boolean,
        val generation: Long,
        val ready: Boolean = true,
    )

    private data class PendingSuggestion(
        val track: TrackInfo,
        var sentGeneration: Long = -1L,
    )

    private class QueueImportJob(
        val owner: PendingListenTogetherQueue,
        val job: Job,
    )

    // PeekMusic: a guest can pause just this device
    private val peekOwnPause = PeekOwnPause(playback)
    private val playback: ListenTogetherPlayback = peekOwnPause
    private val managerJob = SupervisorJob(callerScope.coroutineContext[Job])
    private val scope = CoroutineScope(callerScope.coroutineContext + managerJob)
    private val codec = PeekFriendsCodec(createListenTogetherMessageCodec()) // PeekMusic: also carries PeekParty friends
    private val serverClock = ServerClock(monotonicClockMs)
    private val revisionFilter = PlaybackRevisionFilter()
    private val outgoing = Channel<OutgoingMessage>(OUTGOING_CAPACITY)
    private val encodeMutex = Mutex()

    private val _connectionState = MutableStateFlow(ListenTogetherConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ListenTogetherConnectionState> = _connectionState.asStateFlow()
    private val _roomState = MutableStateFlow<RoomState?>(null)
    val roomState: StateFlow<RoomState?> = _roomState.asStateFlow()
    private val _role = MutableStateFlow(ListenTogetherRoomRole.NONE)
    val role: StateFlow<ListenTogetherRoomRole> = _role.asStateFlow()
    private val _userId = MutableStateFlow<String?>(null)
    val userId: StateFlow<String?> = _userId.asStateFlow()
    private val _username = MutableStateFlow(Settings.shared.listenTogetherUsername)
    val username: StateFlow<String> = _username.asStateFlow()
    private val _serverUrl =
        MutableStateFlow(
            Settings.shared.listenTogetherServerUrl.takeIf(::isAllowedListenTogetherServerUrl) ?: DEFAULT_SERVER_URL,
        )
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()
    private val _isInRoom = MutableStateFlow(false)
    val isInRoom: StateFlow<Boolean> = _isInRoom.asStateFlow()
    private val _roomRequestPending = MutableStateFlow(false)
    val roomRequestPending: StateFlow<Boolean> = _roomRequestPending.asStateFlow()
    private val _persistedRoomSession = MutableStateFlow(false)
    val persistedRoomSession: StateFlow<Boolean> = _persistedRoomSession.asStateFlow()
    private val _joinRequestPending = MutableStateFlow(false)
    val joinRequestPending: StateFlow<Boolean> = _joinRequestPending.asStateFlow()
    private val _joinRequestSubmitted = MutableStateFlow(false)
    val joinRequestSubmitted: StateFlow<Boolean> = _joinRequestSubmitted.asStateFlow()
    private val _roomAuthenticated = MutableStateFlow(false)
    val roomAuthenticated: StateFlow<Boolean> = _roomAuthenticated.asStateFlow()
    private val _failedRoomTrack = MutableStateFlow<TrackInfo?>(null)
    val failedRoomTrack: StateFlow<TrackInfo?> = _failedRoomTrack.asStateFlow()
    private val _submittedSuggestions = MutableStateFlow<Map<String, TrackInfo>>(emptyMap())
    val submittedSuggestions: StateFlow<Map<String, TrackInfo>> = _submittedSuggestions.asStateFlow()
    private val _pendingJoinRequests = MutableStateFlow<List<ListenTogetherJoinRequest>>(emptyList())
    val pendingJoinRequests: StateFlow<List<ListenTogetherJoinRequest>> = _pendingJoinRequests.asStateFlow()
    private val autoApprovingSuggestions = mutableMapOf<String, ListenTogetherSuggestion>()
    private val _pendingSuggestions = MutableStateFlow<List<ListenTogetherSuggestion>>(emptyList())
    val pendingSuggestions: StateFlow<List<ListenTogetherSuggestion>> = _pendingSuggestions.asStateFlow()
    private val _pendingQueueImport = MutableStateFlow<PendingListenTogetherQueue?>(null)
    val pendingQueueImport: StateFlow<PendingListenTogetherQueue?> = _pendingQueueImport.asStateFlow()
    private val _blockedUsernames = MutableStateFlow(parseSet(Settings.shared.listenTogetherBlockedUsers))
    val blockedUsernames: StateFlow<Set<String>> = _blockedUsernames.asStateFlow()
    private val _autoApproveJoinRequests = MutableStateFlow(Settings.shared.listenTogetherAutoApproveJoinRequests)
    val autoApproveJoinRequests: StateFlow<Boolean> = _autoApproveJoinRequests.asStateFlow()
    private val _autoApproveSongSuggestions = MutableStateFlow(Settings.shared.listenTogetherAutoApproveSongSuggestions)
    val autoApproveSongSuggestions: StateFlow<Boolean> = _autoApproveSongSuggestions.asStateFlow()
    private val _syncHostVolume = MutableStateFlow(Settings.shared.listenTogetherSyncHostVolume)
    val syncHostVolume: StateFlow<Boolean> = _syncHostVolume.asStateFlow()
    private val _logs = MutableStateFlow<List<ListenTogetherLogEntry>>(emptyList())
    val logs: StateFlow<List<ListenTogetherLogEntry>> = _logs.asStateFlow()
    private val _events = MutableSharedFlow<ListenTogetherEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<ListenTogetherEvent> = _events.asSharedFlow()

    // PeekMusic: PeekParty room kinds, see PeekPartyManager
    private val _peekRoomKind = MutableStateFlow(PeekRoomKind.CLASSIC)
    val peekRoomKind: StateFlow<PeekRoomKind> = _peekRoomKind.asStateFlow()
    private val _peekPartyMessages = MutableSharedFlow<PeekPartyMessage>(extraBufferCapacity = 16)
    val peekPartyMessages: SharedFlow<PeekPartyMessage> = _peekPartyMessages.asSharedFlow()
    private val _peekCrossfadeMs = MutableStateFlow(0L)

    /** How long songs overlap in this room, for everyone; 0 while someone's app cannot do that. */
    val peekCrossfadeMs: StateFlow<Long> = _peekCrossfadeMs.asStateFlow()
    private val _peekReactions = MutableSharedFlow<PeekReactionReceived>(extraBufferCapacity = 16)

    /** Reactions of everyone in the party, the user's own too. */
    val peekReactions: SharedFlow<PeekReactionReceived> = _peekReactions.asSharedFlow()
    private var peekReactedUntil = 0L
    private val peekStart = PeekStartSync(monotonicClockMs)
    private var peekStartJob: Job? = null
    private val peekQueue =
        PeekPartyQueueKeeper(
            scope = scope,
            playback = playback,
            crossfadeMs = { _peekCrossfadeMs.value },
            send = { type, payload -> launchSend(type, payload) },
            report = { _peekPartyMessages.tryEmit(PeekPartyMessage.Song(it)) },
        )

    /** The songs everyone in the party added; null in rooms without a shared queue. */
    val peekPartyQueue: StateFlow<PeekPartyQueue?> = peekQueue.queue
    private val peekSkip =
        PeekSkipVoting { launchSend(PeekPartyMessages.VOTE_SKIP, it) }

    /** Who wants to skip the current song; null in rooms that do not vote on it. */
    val peekSkipVotes: StateFlow<PeekSkipVotes?> = peekSkip.votes

    /** Whether this guest can pause just this device, see [playHere]. */
    val peekCanPauseHere: StateFlow<Boolean> =
        combine(_role, _isInRoom, _peekRoomKind) { role, inRoom, kind ->
            role == ListenTogetherRoomRole.GUEST && inRoom && kind != PeekRoomKind.CLASSIC
        }.stateIn(scope, SharingStarted.Eagerly, false)
    val peekPause: StateFlow<PeekPause> =
        peekPause(peekOwnPause.paused, _roomState, _peekRoomKind, playback.readiness)
            .stateIn(scope, SharingStarted.Eagerly, PeekPause.NONE)
    private val _peekHostNote = MutableStateFlow<PeekHostNote?>(null)

    /** Set when the user became the party's host, until they saw it. */
    val peekHostNote: StateFlow<PeekHostNote?> = _peekHostNote.asStateFlow()
    private var peekLastLeft: UserInfo? = null

    /** The user did not open this room, a friend listens in: its notices and errors stay in the log. */
    @Volatile
    var peekSilentRoom = false
        private set
    private var requestedPeekKind = PeekRoomKind.CLASSIC

    private val _servers = MutableStateFlow(buildServers())
    val servers: StateFlow<List<ListenTogetherServer>> = _servers.asStateFlow()

    val isGuestPlaybackLocked: Boolean
        get() = listenTogetherControls(Settings.shared.listenTogetherEnabled, _role.value, _isInRoom.value).playbackLocked

    private val hasLoadedRoomTrack: Boolean
        get() {
            val trackId = _roomState.value?.currentTrack?.id ?: return false
            return trackId == playback.currentSong.value?.id && playback.readiness.value != PlaybackReadiness.FAILED
        }

    val hasPersistedSession: Boolean
        get() = !sessionToken.isNullOrBlank()

    private var socket: DefaultClientWebSocketSession? = null
    private var connectJob: Job? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private var remotePlaybackJob: Job? = null
    private val activeQueueImport = MutableStateFlow<QueueImportJob?>(null)
    private var sameTrackChangeJob: Job? = null
    private var readinessRecoveryJob: Job? = null
    private var driftJob: Job? = null
    private var roomRequestTimeoutJob: Job? = null
    private var roomRequestGeneration = 0L

    @Volatile
    private var closed = false

    private var applyingRemoteState = false

    // A promoted host must adopt the room track before local playback can replace it.
    private var hostPlaybackReady = false
    private val canPublishHostPlayback: Boolean
        get() = hostPlaybackReady && _role.value == ListenTogetherRoomRole.HOST && _isInRoom.value && !applyingRemoteState

    @Volatile
    private var pendingAction: PendingAction? = null

    @Volatile
    private var awaitingRoomResponse = false

    @Volatile
    private var requestedRoomCode: String? = null
    private var sessionToken: String? = null
    private var sessionStartedAt = 0L

    private var reconnectAttempts = 0
    private var sessionReconnectRejected = false
    private var sessionClearedWhileLocked = false
    private var pingSequence = 0L
    private var lastPongSequence = 0L
    private val outstandingPings = LinkedHashMap<Long, OutstandingPing>()
    private val pendingHostQueues = ArrayDeque<List<TrackInfo>>()
    private var connectionGeneration = 0L
    private var authenticatedConnectionGeneration = -1L
    private var playbackGeneration = 0L
    private var loadingTrackId: String? = null
    private var handoffSelection: Long? = null
    private var loadingQueue: List<TrackInfo>? = null
    private var sameTrackChangeGeneration = 0L
    private var pendingCanonicalQueue: List<TrackInfo>? = null
    private var pendingBarrier: PendingBarrier? = null
    private var lastQueueSnapshot: List<TrackInfo>? = null
    private var lastQueueTitle: String? = null
    private var upcomingQueueInput: List<SongItem>? = null
    private var upcomingCurrentId: String? = null
    private var upcomingCurrentIndex: Int? = null
    private var upcomingTrackInfo = emptyList<TrackInfo>()
    private var publishedQueueInput: List<TrackInfo>? = null
    private var publishedQueue = emptyList<TrackInfo>()
    private var lastVolume: Float? = null
    private var lastTrackId: String? = null
    private var lastTrackInstanceId: Long? = null
    private var lastPlaying: Boolean? = null
    private var lastPositionBucket: Long? = null
    private var driftGeneration = 0L

    // The newest change_track revision; readiness acknowledges it even when the host restarts the
    // same track while it is still loading.
    private var latestTrackRevision = 0L

    @Volatile
    private var serverFeatures: Set<String> = emptySet()
    private var requestSequence = 0L
    private val requestTypes = LinkedHashMap<Long, String>()
    private val suggestionRequests = mutableMapOf<Long, String>()
    private val suggestionDecisionRequests = mutableMapOf<Long, String>()
    private val outgoingSuggestions = mutableMapOf<String, PendingSuggestion>()
    private val suggestionSendMutex = Mutex()
    private var hostSequence = 0L

    @Volatile
    private var restartDelayMs: Long? = null

    init {
        if (sessionPersistenceEnabled) restoreSession()
        scope.launch {
            for (message in outgoing) {
                if (!Settings.shared.listenTogetherEnabled || socket !== message.session) {
                    message.delivered.complete(false)
                    continue
                }
                val delivered =
                    try {
                        message.session.send(Frame.Binary(true, message.bytes))
                        true
                    } catch (cancelled: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        false
                    } catch (error: Exception) {
                        PlaybackEventLog.error(
                            PlaybackEventKind.SYNC,
                            "ListenTogether",
                            "WebSocket message send failed",
                            error,
                        )
                        false
                    }
                message.delivered.complete(delivered)
                if (!delivered) log(ListenTogetherLogLevel.ERROR, "Outgoing message failed")
            }
        }
        startHostObserver()
        startGuestRecoveryObserver()
        scope.launch {
            // PeekMusic: also while disconnected, so a party song never plays twice.
            playback.currentSong.collect { if (canPublishHostPlayback) peekQueue.onSongStarted(it) }
        }
        scope.launch {
            delay(500.milliseconds)
            if (hasPersistedSession) connect()
        }
    }

    /** Reloads the saved servers and room after credentials that were locked at construction became readable. */
    fun restoreAfterCredentialRecovery() {
        synchronized(participationLock) {
            _servers.value = buildServers()
            if (closed || hasActiveOrPendingRoom || hasPersistedSession) return
            _serverUrl.value =
                Settings.shared.listenTogetherServerUrl.takeIf(::isAllowedListenTogetherServerUrl) ?: DEFAULT_SERVER_URL
            if (!sessionPersistenceEnabled) return
            if (sessionClearedWhileLocked || !Settings.shared.listenTogetherEnabled) {
                // Clearing the session could not reach it while the credentials were locked.
                sessionClearedWhileLocked = false
                Settings.shared.listenTogetherDesktopSession = ""
                return
            }
            restoreSession()
        }
        if (hasPersistedSession) connect()
    }

    fun setEnabled(enabled: Boolean) {
        Settings.shared.listenTogetherEnabled = enabled
        if (!enabled) disconnectIntegration()
    }

    private fun disconnectIntegration() {
        synchronized(participationLock) {
            if (Settings.shared.listenTogetherEnabled) return
            val session = socket
            socket = null
            ++connectionGeneration
            connectJob?.cancel()
            connectJob = null
            pingJob?.cancel()
            pingJob = null
            cleanupRoom(clearSession = true)
            _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
            session?.cancel()
        }
    }

    fun connect() {
        if (!Settings.shared.listenTogetherEnabled || !playbackParticipationAllowed || closed || connectJob?.isActive == true ||
            socket != null || (!hasPendingRoomRequest && !hasPersistedSession && !_isInRoom.value)
        ) {
            return
        }
        val generation = ++connectionGeneration
        _connectionState.value =
            if (reconnectAttempts > 0) {
                ListenTogetherConnectionState.RECONNECTING
            } else {
                ListenTogetherConnectionState.CONNECTING
            }
        connectJob =
            scope.launch {
                var protocolRejected = false
                var transport: DefaultClientWebSocketSession? = null
                try {
                    if (!Settings.shared.listenTogetherEnabled) return@launch
                    val session = httpClientProvider().webSocketSession { url(_serverUrl.value) }
                    transport = session
                    if (!Settings.shared.listenTogetherEnabled || closed || generation != connectionGeneration) {
                        session.close()
                        return@launch
                    }
                    codec.compressionEnabled = false
                    val capabilities =
                        encode(
                            MessageTypes.CLIENT_CAPABILITIES,
                            ClientCapabilities(
                                supportsProtobuf = true,
                                supportsCompression = true,
                                clientVersion = BuildConfig.APP_VERSION,
                                features =
                                    ProtocolFeatures.supported +
                                        PeekPartyMessages.features.filter { peekPartyRooms },
                            ),
                        )
                    session.send(Frame.Binary(true, capabilities))
                    val serverCapabilities =
                        withTimeoutOrNull(CAPABILITY_TIMEOUT_MS.milliseconds) {
                            val frame = session.incoming.receive() as? Frame.Binary ?: return@withTimeoutOrNull null
                            withContext(codecDispatcher) { runCatching { codec.decodeServerCapabilities(frame.data) }.getOrNull() }
                        }
                    if (!Settings.shared.listenTogetherEnabled || closed || generation != connectionGeneration) return@launch
                    if (serverCapabilities?.supportsProtobuf != true) {
                        protocolRejected = true
                        clearRoomRequest()
                        log(ListenTogetherLogLevel.ERROR, "Server protocol is incompatible")
                        _connectionState.value = ListenTogetherConnectionState.ERROR
                        emitFailure(ListenTogetherText.CONNECTION_FAILED)
                        session.close(CloseReason(CloseReason.Codes.PROTOCOL_ERROR, "Capability negotiation failed"))
                        return@launch
                    }
                    codec.compressionEnabled = serverCapabilities.supportsCompression
                    serverFeatures = serverCapabilities.features.toSet()
                    socket = session
                    reconnectJob?.cancel()
                    reconnectJob = null
                    if (sessionToken == null) {
                        reconnectAttempts = 0
                        sessionReconnectRejected = false
                    }
                    _connectionState.value = ListenTogetherConnectionState.CONNECTED
                    serverClock.reset()
                    pingSequence = 0L
                    synchronized(participationLock) {
                        lastPongSequence = 0L
                        outstandingPings.clear()
                    }
                    log(ListenTogetherLogLevel.INFO, "Transport connected")
                    startPing(session)
                    // PeekMusic: let PeekParty friends see which party this connection is in.
                    PeekFriendsManager.partySignIn()?.let { send(PeekFriendMessages.AUTHENTICATE, it) }
                    sendPendingAction()
                    for (frame in session.incoming) {
                        if (generation != connectionGeneration || socket !== session) break
                        if (frame is Frame.Binary) handleBinary(frame.data, generation)
                    }
                    if (generation == connectionGeneration && socket === session) {
                        val reason = withTimeoutOrNull(CLOSE_REASON_TIMEOUT_MS.milliseconds) { session.closeReason.await() }
                        log(ListenTogetherLogLevel.WARNING, "Transport closed: ${reason ?: "no close frame"}")
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    if (transport != null) {
                        PlaybackEventLog.error(
                            PlaybackEventKind.SYNC,
                            "ListenTogether",
                            "WebSocket connection or session failed",
                            error,
                        )
                    }
                    log(ListenTogetherLogLevel.ERROR, "Transport connection failed: ${transportFailureSummary(error)}")
                } finally {
                    transport?.cancel()
                    if (generation == connectionGeneration) {
                        connectJob = null
                        if (!protocolRejected) handleDisconnect(generation)
                    }
                }
            }
    }

    fun createRoom(overrideUsername: String? = null): Boolean = requestNewRoom(PendingAction.Create, overrideUsername)

    /** PeekMusic: opens a listening room or a party. A server without room kinds makes the party a classic room. */
    fun createPeekRoom(kind: PeekRoomKind): Boolean = requestNewRoom(PendingAction.CreatePeekRoom(kind))

    private fun requestNewRoom(
        action: PendingAction,
        overrideUsername: String? = null,
    ): Boolean {
        val username = overrideUsername?.trim() ?: _username.value
        val requestGeneration =
            synchronized(participationLock) {
                if (!Settings.shared.listenTogetherEnabled) return false
                if (!playbackParticipationAllowed || hasActiveOrPendingRoom || username.isBlank() || closed) return false
                if (overrideUsername != null) setUsername(username)
                pendingAction = action
                peekSilentRoom = action == PendingAction.CreatePeekRoom(PeekRoomKind.LISTEN)
                awaitingRoomResponse = false
                requestedRoomCode = null
                ++roomRequestGeneration
            }
        startRoomRequestTimeout(requestGeneration)
        if (socket != null) scope.launch { sendPendingAction() } else connect()
        return true
    }

    fun joinRoom(
        roomCode: String,
        overrideUsername: String? = null,
    ): Boolean {
        val username = overrideUsername?.trim() ?: _username.value
        val requestGeneration =
            synchronized(participationLock) {
                if (!Settings.shared.listenTogetherEnabled) return false
                if (!playbackParticipationAllowed || hasActiveOrPendingRoom || username.isBlank() || closed) return false
                val code = sanitizeRoomCode(roomCode)
                if (code.isBlank()) return false
                if (overrideUsername != null) setUsername(username)
                pendingAction = PendingAction.Join(code)
                peekSilentRoom = false
                _joinRequestPending.value = true
                awaitingRoomResponse = false
                requestedRoomCode = code
                ++roomRequestGeneration
            }
        startRoomRequestTimeout(requestGeneration)
        if (socket != null) scope.launch { sendPendingAction() } else connect()
        return true
    }

    fun cancelJoinRequest() {
        synchronized(participationLock) {
            if (!_joinRequestPending.value || _isInRoom.value) return
            clearRoomRequest()
            disconnectIfIdle()
        }
    }

    private fun disconnectIfIdle() {
        synchronized(participationLock) {
            if (_isInRoom.value || hasPendingRoomRequest) return
            val session = socket
            val connection = connectJob
            ++connectionGeneration
            socket = null
            connectJob = null
            reconnectJob?.cancel()
            reconnectJob = null
            pingJob?.cancel()
            pingJob = null
            reconnectAttempts = 0
            _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
            session?.cancel()
            connection?.cancel()
        }
    }

    fun retryConnection() {
        if (_connectionState.value != ListenTogetherConnectionState.ERROR || !_isInRoom.value) return
        reconnectAttempts = 0
        reconnectJob?.cancel()
        reconnectJob = null
        connect()
    }

    fun retryRoomTrack() {
        if (!_roomAuthenticated.value || hostPlaybackReady) return
        val state = _roomState.value ?: return
        val track = state.currentTrack ?: return
        startRemotePlayback(track, state.queue, state.position, state.isPlaying, state.lastUpdate, barrier = false)
    }

    fun leaveRoom() {
        scope.launch { leaveRoomAndWait() }
    }

    suspend fun leaveRoomAndWait() {
        val session = socket
        val connection = connectJob
        ++connectionGeneration
        clearRoomRequest()
        val leaveSent = runCatching { send(MessageTypes.LEAVE_ROOM) }.getOrDefault(false)
        if (socket === session) socket = null
        closeTransport(session, connection, "User disconnected".takeIf { leaveSent })
        if (connectJob === connection) connectJob = null
        cleanupRoom(clearSession = true)
        _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
    }

    fun requestSync() {
        if (
            socket == null ||
            !_isInRoom.value ||
            _role.value != ListenTogetherRoomRole.GUEST ||
            authenticatedConnectionGeneration != connectionGeneration
        ) {
            return
        }
        launchSend(MessageTypes.REQUEST_SYNC)
    }

    fun approveJoin(userId: String) {
        launchSend(MessageTypes.APPROVE_JOIN, ApproveJoinPayload(userId)) {
            _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == userId }
        }
    }

    fun rejectJoin(
        userId: String,
        reason: String? = null,
    ) {
        launchSend(MessageTypes.REJECT_JOIN, RejectJoinPayload(userId, reason)) {
            _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == userId }
        }
    }

    fun transferHost(userId: String) {
        if (_role.value != ListenTogetherRoomRole.HOST || userId == _userId.value) return
        val room = _roomState.value ?: return
        if (room.users.none { it.userId == userId && it.isConnected }) return
        launchSend(MessageTypes.TRANSFER_HOST, TransferHostPayload(userId))
    }

    fun kickUser(
        userId: String,
        reason: String? = null,
    ) = launchSend(MessageTypes.KICK_USER, KickUserPayload(userId, reason))

    fun approveSuggestion(suggestionId: String) {
        synchronized(participationLock) { autoApprovingSuggestions.remove(suggestionId) }
        sendSuggestionApproval(suggestionId)
    }

    private fun sendSuggestionApproval(suggestionId: String) {
        launchSend(MessageTypes.APPROVE_SUGGESTION, ApproveSuggestionPayload(suggestionId)) {
            if (ProtocolFeatures.REQUEST_ID !in serverFeatures) {
                _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == suggestionId }
            }
        }
    }

    fun rejectSuggestion(
        suggestionId: String,
        reason: String? = null,
    ) {
        synchronized(participationLock) { autoApprovingSuggestions.remove(suggestionId) }
        launchSend(MessageTypes.REJECT_SUGGESTION, RejectSuggestionPayload(suggestionId, reason)) {
            if (ProtocolFeatures.REQUEST_ID !in serverFeatures) {
                _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == suggestionId }
            }
        }
    }

    fun suggestTrack(song: SongItem) {
        suggestTrack(song.toTrackInfo())
    }

    /** PeekMusic: asks the host this user listens to for a party. */
    fun askForParty() = launchSend(PeekPartyMessages.REQUEST_PARTY)

    /** PeekMusic: an empty [userId] starts the party without having been asked. */
    fun answerPartyRequest(
        userId: String,
        accept: Boolean,
    ) = launchSend(PeekPartyMessages.ANSWER_PARTY_REQUEST, PeekAnswerPartyRequest(userId, accept))

    /** PeekMusic: adds songs to the party with this user's vote. False when the room has no shared queue. */
    fun addToParty(songs: List<SongItem>): Boolean =
        _isInRoom.value &&
            peekQueue.add(songs, socket != null && authenticatedConnectionGeneration == connectionGeneration) { it.toTrackInfo() }

    /** PeekMusic: the host's choice of what plays after the party's songs. With [onlyPicked] nothing else does. */
    suspend fun setPartyFiller(
        songs: List<SongItem>,
        title: String?,
        onlyPicked: Boolean,
    ) {
        if (_role.value != ListenTogetherRoomRole.HOST || _peekRoomKind.value != PeekRoomKind.PARTY) return
        peekQueue.setFiller(songs, title, onlyPicked)
    }

    /** PeekMusic: who added this song to the party, also while it plays. */
    fun peekPickedBy(trackId: String): PeekPartyQueueEntry? = peekQueue.pickedBy(trackId)

    /** PeekMusic: [vote] false takes the vote back. */
    fun voteInParty(
        entryId: String,
        vote: Boolean,
    ) = peekQueue.vote(entryId, vote)

    /** PeekMusic: for whoever added the song, and for the host. */
    fun removeFromParty(entryId: String) = peekQueue.remove(entryId)

    /** PeekMusic: votes for skipping the current song, or takes the vote back. The host skips without asking. */
    fun toggleSkipVote() {
        if (!_isInRoom.value || playback.ended) return
        peekSkip.toggle(_roomState.value?.currentTrack?.id ?: return, _userId.value)
    }

    /** PeekMusic: the host skips in a party. Where nothing comes next this ends the song, and false leaves it to the player. */
    fun endLastSong(): Boolean {
        val queue = playback.currentQueueSnapshot()
        val duration = playback.durationMs.value
        if (_role.value != ListenTogetherRoomRole.HOST || _peekRoomKind.value != PeekRoomKind.PARTY) return false
        if (queue.currentIndex < queue.displayedItems.lastIndex || duration <= 0L || playback.ended) return false
        scope.launch { playback.seekToFromRemote(duration) }
        return true
    }

    /** PeekMusic: the host's app skips once enough people in the party voted for it. */
    private fun skipWhenAgreed() {
        if (_role.value != ListenTogetherRoomRole.HOST || !hostPlaybackReady || playback.ended) return
        val trackId = playback.currentSong.value?.id ?: return
        if (!peekSkip.claimSkip(trackId)) return
        if (!endLastSong()) scope.launch { playback.skipToNextFromRemote() }
    }

    /** PeekMusic: pauses only this guest's device, or goes back to what everyone hears. */
    fun playHere(playing: Boolean) {
        if (!peekCanPauseHere.value) return
        if (playing) {
            peekOwnPause.end()
            requestSync()
        } else {
            scope.launch { peekOwnPause.pause() }
        }
    }

    /** PeekMusic: reactions work in parties on a server that knows them. */
    val peekCanReact: Boolean
        get() = _peekRoomKind.value == PeekRoomKind.PARTY && PeekPartyMessages.REACTIONS_FEATURE in serverFeatures

    fun react(reaction: PeekReaction) {
        // The server drops more than this, so the others would not see them.
        val now = monotonicClockMs()
        val usedUntil = maxOf(peekReactedUntil, now)
        if (!peekCanReact || usedUntil - now > REACTION_BURST_MS) return
        peekReactedUntil = usedUntil + REACTION_INTERVAL_MS
        _peekReactions.tryEmit(PeekReactionReceived(_userId.value ?: return, reaction))
        launchSend(PeekPartyMessages.REACT, PeekReact(reaction))
    }

    /** PeekMusic: the crossfade this user set for themself. */
    private val ownPeekCrossfade: PeekCrossfade
        get() {
            val settings = Settings.shared
            return PeekCrossfade(if (settings.crossfadeEnabled) (settings.crossfadeDuration * 1_000f).toLong() else 0L)
        }

    /** PeekMusic: the host's crossfade counts for everyone. The server forgets it with the host and with a restart. */
    private fun announcePeekCrossfade() {
        if (_role.value != ListenTogetherRoomRole.HOST || _peekRoomKind.value == PeekRoomKind.CLASSIC) return
        if (PeekPartyMessages.CROSSFADE_FEATURE in serverFeatures) launchSend(PeekPartyMessages.SET_CROSSFADE, ownPeekCrossfade)
    }

    fun dismissPeekHostNote() {
        _peekHostNote.value = null
    }

    fun suggestTrack(track: TrackInfo) {
        if (_role.value != ListenTogetherRoomRole.GUEST || !_isInRoom.value) return
        if (addToParty(listOf(track.toSongItem()))) return // PeekMusic
        if (_peekRoomKind.value == PeekRoomKind.LISTEN) return // PeekMusic: listening in leaves the friend's queue alone
        // The server deduplicates pending suggestions and returns the existing ID, so a decision lost
        // in transit never blocks suggesting the track again.
        synchronized(participationLock) { outgoingSuggestions.getOrPut(track.id) { PendingSuggestion(track) } }
        sendPendingSuggestions()
    }

    private fun sendPendingSuggestions() {
        scope.launch {
            suggestionSendMutex.withLock {
                val pending = synchronized(participationLock) { outgoingSuggestions.values.toList() }
                for (suggestion in pending) {
                    if (_role.value != ListenTogetherRoomRole.GUEST || !_isInRoom.value || socket == null ||
                        authenticatedConnectionGeneration != connectionGeneration
                    ) {
                        return@withLock
                    }
                    val generation = connectionGeneration
                    if (synchronized(participationLock) {
                            outgoingSuggestions[suggestion.track.id] !== suggestion || suggestion.sentGeneration == generation
                        }
                    ) {
                        continue
                    }
                    if (!send(MessageTypes.SUGGEST_TRACK, SuggestTrackPayload(suggestion.track))) return@withLock
                    synchronized(participationLock) {
                        if (outgoingSuggestions[suggestion.track.id] === suggestion) {
                            if (ProtocolFeatures.SUGGESTION_ACK in serverFeatures) {
                                suggestion.sentGeneration = generation
                            } else {
                                outgoingSuggestions.remove(suggestion.track.id)
                            }
                        }
                    }
                }
            }
        }
    }

    fun sendSeek(positionMs: Long) {
        if (!canPublishHostPlayback) return
        launchPlaybackAction(
            PlaybackActionPayload(PlaybackActions.SEEK, playback.currentSong.value?.id, positionMs, hostSequence = nextHostSequence()),
        )
    }

    fun prepareQueueImport(
        title: String,
        songs: List<SongItem>,
    ) {
        _pendingQueueImport.value = PendingListenTogetherQueue(title, songs.distinctBy { it.id })
    }

    fun cancelQueueImport() {
        val pending = _pendingQueueImport.value ?: return
        val active = activeQueueImport.getAndUpdate { if (it?.owner === pending) null else it }
        if (active != null && active.owner === pending) {
            active.job.cancel()
        }
        _pendingQueueImport.update { if (it === pending) null else it }
    }

    fun addPendingQueueImport() {
        val pending = _pendingQueueImport.value ?: return
        scope.launch {
            when (_role.value) {
                ListenTogetherRoomRole.HOST -> pending.songs.forEach { playback.addToQueueFromRemote(it) }

                ListenTogetherRoomRole.GUEST -> if (!addToParty(pending.songs)) pending.songs.forEach(::suggestTrack)

                // PeekMusic
                ListenTogetherRoomRole.NONE -> return@launch
            }
            _pendingQueueImport.update { if (it === pending) null else it }
        }
    }

    fun replaceWithPendingQueueImport() {
        if (_role.value != ListenTogetherRoomRole.HOST) return
        val pending = _pendingQueueImport.value ?: return
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    if (pending.songs.isNotEmpty()) {
                        val selectedTrackId = playback.playQueueFromRemote(pending.songs, title = pending.title)
                        if (selectedTrackId == null || !awaitReady(selectedTrackId)) {
                            emitFailure(ListenTogetherText.TRACK_LOAD_FAILED)
                            return@launch
                        }
                        currentCoroutineContext().ensureActive()
                        if (_role.value != ListenTogetherRoomRole.HOST || !_isInRoom.value) return@launch
                        playback.setPlayingFromRemote(true)
                    }
                    _pendingQueueImport.update { if (it === pending) null else it }
                } finally {
                    val active = activeQueueImport.value
                    if (active?.job === currentCoroutineContext()[Job]) activeQueueImport.compareAndSet(active, null)
                }
            }
        val active = QueueImportJob(pending, job)
        activeQueueImport.getAndUpdate { active }?.job?.cancel()
        job.start()
    }

    fun setUsername(value: String) {
        _username.value = value.trim()
        Settings.shared.listenTogetherUsername = _username.value
    }

    fun setServerUrl(value: String) {
        val normalized = value.trim().ifBlank { DEFAULT_SERVER_URL }
        if (!isAllowedListenTogetherServerUrl(normalized)) return
        synchronized(participationLock) {
            if (closed || normalized == _serverUrl.value) return
            val session = socket
            val connection = connectJob
            ++connectionGeneration
            socket = null
            connectJob = null
            pingJob?.cancel()
            pingJob = null
            cleanupRoom(clearSession = true)
            serverFeatures = emptySet()
            requestTypes.clear()
            outstandingPings.clear()
            restartDelayMs = null
            _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
            _serverUrl.value = normalized
            Settings.shared.listenTogetherServerUrl = normalized
            session?.cancel()
            connection?.cancel()
        }
    }

    fun addCustomServer(value: String) {
        val normalized = value.trim()
        if (!isAllowedListenTogetherServerUrl(normalized)) return
        val values = parseSet(Settings.shared.listenTogetherCustomServers) + normalized
        Settings.shared.listenTogetherCustomServers = persistSet(values)
        _servers.value = buildServers()
        setServerUrl(normalized)
    }

    fun removeCustomServer(value: String) {
        val values = parseSet(Settings.shared.listenTogetherCustomServers).filterNot { it == value }.toSet()
        Settings.shared.listenTogetherCustomServers = persistSet(values)
        Settings.shared.listenTogetherServerMetadata = Json.encodeToString(customServerMetadata() - value)
        if (_serverUrl.value == value) setServerUrl(DEFAULT_SERVER_URL)
        _servers.value = buildServers()
    }

    fun updateCustomServerMetadata(
        url: String,
        name: String,
        operator: String,
    ): Boolean {
        if (_servers.value.none { it.url == url && it.isCustom } || name.isBlank() || operator.isBlank()) return false
        val metadata = customServerMetadata() + (url to ListenTogetherServerMetadata(name.trim(), operator.trim()))
        Settings.shared.listenTogetherServerMetadata = Json.encodeToString(metadata)
        _servers.value = buildServers()
        return true
    }

    fun setAutoApproveJoinRequests(enabled: Boolean) {
        _autoApproveJoinRequests.value = enabled
        Settings.shared.listenTogetherAutoApproveJoinRequests = enabled
    }

    fun setAutoApproveSongSuggestions(enabled: Boolean) {
        _autoApproveSongSuggestions.value = enabled
        Settings.shared.listenTogetherAutoApproveSongSuggestions = enabled
    }

    fun setSyncHostVolume(enabled: Boolean) {
        _syncHostVolume.value = enabled
        Settings.shared.listenTogetherSyncHostVolume = enabled
    }

    fun blockUser(username: String) {
        val updated = ListenTogetherModeration.add(username, _blockedUsernames.value)
        val added = updated != _blockedUsernames.value
        _blockedUsernames.value = updated
        Settings.shared.listenTogetherBlockedUsers = persistSet(_blockedUsernames.value)
        _pendingJoinRequests.value =
            _pendingJoinRequests.value.filterNot {
                ListenTogetherModeration.isBlocked(it.username, _blockedUsernames.value)
            }
        if (added) ContentUndoHints.request(ContentUndoPage.BLOCKED_USERS)
    }

    fun blockUser(user: UserInfo) {
        blockUser(user.username)
        if (_role.value == ListenTogetherRoomRole.HOST) kickUser(user.userId, RejectionReasons.BLOCKED_BY_HOST)
    }

    fun unblockUser(username: String) {
        _blockedUsernames.value = ListenTogetherModeration.remove(username, _blockedUsernames.value)
        Settings.shared.listenTogetherBlockedUsers = persistSet(_blockedUsernames.value)
    }

    fun roomLink(useParty: Boolean = false): String? = _roomState.value?.roomCode?.let { ShareUrls.party(it, useParty) }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun close() {
        val shouldClose =
            synchronized(participationLock) {
                if (closed) return@synchronized false
                closed = true
                true
            }
        if (!shouldClose) return
        val restorePlaybackSpeed = _isInRoom.value
        val session = socket
        socket = null
        ++connectionGeneration
        cleanupRoom(clearSession = false)
        _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
        val _ = runCatching { session?.cancel() }
        outgoing.close()
        managerJob.cancel()
        if (restorePlaybackSpeed) {
            callerScope.launch {
                playback.setPlaybackSpeedFromRemote(Settings.shared.playbackSpeed.coerceIn(0.5f, 2f))
            }
        }
    }

    private var restoredRoomCode: String? = null
    private val hostPublicationMutex = Mutex()
    private val participationLock = SynchronizedObject()

    @Volatile private var playbackParticipationAllowed = true

    init {
        scope.launch {
            snapshotFlow { Settings.shared.listenTogetherEnabled }.collect { enabled ->
                if (!enabled) disconnectIntegration()
            }
        }
        // PeekMusic
        scope.launch {
            snapshotFlow { ownPeekCrossfade }.collect { announcePeekCrossfade() }
        }
    }

    val hasActiveOrPendingRoom: Boolean
        get() =
            _isInRoom.value || hasPendingRoomRequest ||
                (hasPersistedSession && _connectionState.value != ListenTogetherConnectionState.ERROR) ||
                reconnectJob?.isActive == true

    val hasPendingRoomRequest: Boolean
        get() = pendingAction != null || awaitingRoomResponse

    val pendingRoomCode: String?
        get() = requestedRoomCode

    fun setPlaybackParticipationAllowed(allowed: Boolean): Boolean =
        synchronized(participationLock) {
            if (!allowed && hasActiveOrPendingRoom) return@synchronized false
            playbackParticipationAllowed = allowed
            true
        }

    fun publishHostPlaybackChange(
        trackChanged: Boolean,
        seekPositionMs: Long? = null,
    ) {
        scope.launch {
            publishHostPlayback(trackChanged)
            seekPositionMs?.let(::sendSeek)
        }
    }

    private fun startGuestRecoveryObserver() {
        scope.launch {
            combine(_role, _isInRoom, _connectionState) { role, inRoom, connection ->
                role == ListenTogetherRoomRole.GUEST && inRoom && connection == ListenTogetherConnectionState.CONNECTED
            }.distinctUntilChanged().collectLatest { active ->
                if (!active) return@collectLatest
                var failedTrackId: String? = null
                var retryCount = 0
                combine(playback.readiness, _roomState.map { it?.currentTrack?.id }.distinctUntilChanged()) { readiness, trackId ->
                    trackId to (readiness == PlaybackReadiness.FAILED)
                }.distinctUntilChanged().collectLatest recovery@{ (trackId, failed) ->
                    if (trackId != failedTrackId) {
                        failedTrackId = trackId
                        retryCount = 0
                    }
                    if (!failed || trackId == null) return@recovery
                    while (retryCount < 3) {
                        delay(PLAYER_OBSERVER_INTERVAL_MS.milliseconds)
                        remotePlaybackJob?.join()
                        if (playback.readiness.value != PlaybackReadiness.FAILED) return@recovery
                        val state = _roomState.value ?: return@recovery
                        val track = state.currentTrack ?: return@recovery
                        retryCount++
                        startRemotePlayback(
                            track = track,
                            queue = state.queue,
                            position = state.position,
                            playing = state.isPlaying,
                            effectiveAtServerTime = state.lastUpdate,
                            barrier = false,
                        )
                    }
                }
            }
        }
    }

    private fun startHostObserver() {
        scope.launch {
            combine(_role, _isInRoom, _connectionState) { role, inRoom, connection ->
                role == ListenTogetherRoomRole.HOST && inRoom && connection == ListenTogetherConnectionState.CONNECTED
            }.distinctUntilChanged().collectLatest { active ->
                if (!active) return@collectLatest
                observeHostPlayback(
                    changes =
                        combine(
                            playback.currentSong,
                            playback.playing,
                            playback.queue,
                            playback.volume,
                            playback.connected,
                        ) { _, playing, _, _, _ -> playing },
                    intervalMs = PLAYER_OBSERVER_INTERVAL_MS,
                    publish = { publishHostPlayback() },
                )
            }
        }
    }

    private suspend fun publishHostPlayback(forceTrackChange: Boolean = false) =
        hostPublicationMutex.withLock {
            if (!canPublishHostPlayback) return@withLock
            if (!playback.connected.value) return@withLock
            if (
                socket == null ||
                _connectionState.value != ListenTogetherConnectionState.CONNECTED ||
                authenticatedConnectionGeneration != connectionGeneration
            ) {
                return@withLock
            }
            if (abs(playback.playbackSpeed() - 1f) > 0.001f) playback.setPlaybackSpeedFromRemote(1f)
            peekQueue.arrange() // PeekMusic: the party's songs come before the host's own
            val song = playback.currentSong.value
            val trackId = song?.id
            val instanceId = playback.playbackInstanceId()
            val playing = playback.playing.value
            val position = playback.currentPositionMs()
            // Sends below can wait on delivery, so the server must age the position from when it was read.
            val capturedAt = serverClock.serverTimeNow()
            val observedSequence = nextHostSequence()
            val positionBucket = position / 3_000L
            val upcoming = publishedUpcomingTrackInfo()
            val previousTrackId = lastTrackId ?: _roomState.value?.currentTrack?.id
            _roomState.value =
                _roomState.value?.copy(
                    currentTrack = song?.toTrackInfo(),
                    isPlaying = playing,
                    position = position,
                    lastUpdate = serverClock.serverTimeNow() ?: wallClockMs(),
                    volume = playback.volume.value,
                    queue = upcoming,
                    queueTitle = playback.currentQueueTitle(),
                )
            if (trackId == null && previousTrackId != null) {
                if (sendPlaybackAction(
                        PlaybackActionPayload(
                            PlaybackActions.PAUSE,
                            previousTrackId,
                            position,
                            hostSequence = observedSequence,
                            capturedAtServerTime = capturedAt,
                        ),
                    )
                ) {
                    lastTrackId = null
                    lastTrackInstanceId = null
                    lastPlaying = false
                    lastPositionBucket = null
                }
            } else if (trackId != null &&
                (
                    trackId != lastTrackId || (instanceId != null && instanceId != lastTrackInstanceId) ||
                        (forceTrackChange && instanceId == null)
                )
            ) {
                peekSkip.onTrackChanged() // PeekMusic
                if (
                    sendPlaybackAction(
                        PlaybackActionPayload(
                            action = PlaybackActions.CHANGE_TRACK,
                            trackId = trackId,
                            position = position,
                            trackInfo = song.toTrackInfo(),
                            queue = upcoming,
                            queueTitle = playback.currentQueueTitle(),
                            replaceQueue = true,
                            capturedAtServerTime = capturedAt,
                        ),
                    )
                ) {
                    lastQueueSnapshot = upcoming
                    lastTrackId = trackId
                    lastTrackInstanceId = instanceId
                    lastPlaying = null
                    lastPositionBucket = null
                }
            }
            sendQueueSnapshot(upcoming)
            val volume = playback.volume.value
            if (lastVolume == null || abs(lastVolume!! - volume) > 0.01f) {
                if (sendPlaybackAction(PlaybackActionPayload(PlaybackActions.SET_VOLUME, volume = volume))) {
                    lastVolume = volume
                }
            }
            if (trackId != null && lastPlaying != playing) {
                if (
                    sendPlaybackAction(
                        PlaybackActionPayload(
                            if (playing) PlaybackActions.PLAY else PlaybackActions.PAUSE,
                            trackId,
                            position,
                            hostSequence = observedSequence,
                            capturedAtServerTime = capturedAt,
                        ),
                    )
                ) {
                    lastPlaying = playing
                }
            } else if (trackId != null && playing && lastPositionBucket != positionBucket) {
                if (
                    sendPlaybackAction(
                        PlaybackActionPayload(
                            PlaybackActions.PLAY,
                            trackId,
                            position,
                            hostSequence = observedSequence,
                            capturedAtServerTime = capturedAt,
                        ),
                    )
                ) {
                    lastPositionBucket = positionBucket
                }
            }
        }

    private fun publishedUpcomingTrackInfo(): List<TrackInfo> {
        val upcoming = currentUpcomingTrackInfo()
        if (upcoming !== publishedQueueInput) {
            publishedQueueInput = upcoming
            publishedQueue = publishableQueue(upcoming)
        }
        return publishedQueue
    }

    private fun currentUpcomingTrackInfo(): List<TrackInfo> {
        val snapshot = playback.currentQueueSnapshot()
        val queue = snapshot.displayedItems
        val currentId = playback.currentSong.value?.id
        val currentIndex = snapshot.currentIndex
        if (queue == upcomingQueueInput && currentId == upcomingCurrentId && currentIndex == upcomingCurrentIndex) {
            return upcomingTrackInfo
        }
        val index =
            currentIndex.takeIf { it in queue.indices && (currentId == null || queue[it].id == currentId) }
                ?: queue.indexOfFirst { it.id == currentId }
        upcomingQueueInput = queue
        upcomingCurrentId = currentId
        upcomingCurrentIndex = currentIndex
        upcomingTrackInfo = queue.drop(if (index >= 0) index + 1 else 0).map { it.toTrackInfo() }
        return upcomingTrackInfo
    }

    private suspend fun sendQueueSnapshot(queue: List<TrackInfo> = publishedUpcomingTrackInfo()) {
        val title = playback.currentQueueTitle()
        if (queue == lastQueueSnapshot && title == lastQueueTitle) return
        if (
            sendPlaybackAction(
                PlaybackActionPayload(
                    PlaybackActions.SYNC_QUEUE,
                    trackId = playback.currentSong.value?.id,
                    queue = queue,
                    queueTitle = title,
                ),
            )
        ) {
            lastQueueSnapshot = queue
            lastQueueTitle = title
        }
    }

    private fun startPing(session: DefaultClientWebSocketSession) {
        pingJob?.cancel()
        pingJob =
            scope.launch {
                while (socket === session) {
                    val pongTimedOut =
                        synchronized(participationLock) {
                            outstandingPings.values.firstOrNull()?.let { monotonicClockMs() - it.clientTime >= PONG_TIMEOUT_MS } == true
                        }
                    if (pongTimedOut) {
                        log(ListenTogetherLogLevel.WARNING, presentationText.text(ListenTogetherText.CONNECTION_FAILED))
                        session.cancel()
                        return@launch
                    }
                    send(MessageTypes.PING, pingPayload())
                    val interval =
                        if (serverClock.sampleCount() < INITIAL_CLOCK_SAMPLE_COUNT) {
                            INITIAL_PING_INTERVAL_MS
                        } else {
                            STEADY_PING_INTERVAL_MS
                        }
                    delay(interval.milliseconds)
                }
            }
    }

    private fun pingPayload(): PingPayload {
        val ping = buildPingPayload()
        synchronized(participationLock) {
            outstandingPings[ping.sequence] =
                OutstandingPing(
                    ping.clientTime,
                    ping.position.takeIf { ping.hasPosition },
                    ping.positionCapturedAtServerTime,
                    playbackGeneration,
                )
            if (outstandingPings.size > MAX_TRACKED_REQUESTS) outstandingPings.remove(outstandingPings.keys.first())
        }
        return ping
    }

    private fun buildPingPayload(): PingPayload {
        val ping = PingPayload(monotonicClockMs(), ++pingSequence)
        val state = _roomState.value
        if (_role.value != ListenTogetherRoomRole.GUEST || !_isInRoom.value || state == null) return ping
        val withCanary =
            if (ProtocolFeatures.DESYNC_CANARY in serverFeatures) {
                ping.copy(hasStateHash = true, stateHash = roomStateHash(playback.currentSong.value?.id, currentUpcomingTrackInfo()))
            } else {
                ping
            }
        val serverNow = serverClock.serverTimeNow()
        val settled =
            loadingTrackId == null && pendingBarrier == null && hasLoadedRoomTrack && driftJob?.isActive != true &&
                !peekOwnPause.paused.value // PeekMusic
        if (ProtocolFeatures.DRIFT_REPORT !in serverFeatures || serverNow == null || !settled || !state.isPlaying) return withCanary
        return withCanary.copy(
            hasPosition = true,
            trackId = playback.currentSong.value?.id,
            position = playback.currentPositionMs(),
            positionCapturedAtServerTime = serverNow,
        )
    }

    private fun nextHostSequence(): Long = synchronized(participationLock) { ++hostSequence }

    private suspend fun sendPendingAction() {
        val action = pendingAction
        val peekKind = (action as? PendingAction.CreatePeekRoom)?.kind ?: PeekRoomKind.CLASSIC
        val knowsPeekKinds = PeekPartyMessages.FEATURE in serverFeatures
        if (peekKind == PeekRoomKind.LISTEN && !knowsPeekKinds) {
            clearRoomRequest()
            disconnectIfIdle()
            return
        }
        if (action != null) requestedPeekKind = if (knowsPeekKinds) peekKind else PeekRoomKind.CLASSIC
        val delivered =
            when {
                action is PendingAction.CreatePeekRoom && knowsPeekKinds -> {
                    send(PeekPartyMessages.CREATE_PARTY_ROOM, PeekCreatePartyRoom(_username.value, peekKind))
                }

                action is PendingAction.CreatePeekRoom -> {
                    send(MessageTypes.CREATE_ROOM, CreateRoomPayload(_username.value))
                }

                action is PendingAction.Create -> {
                    send(MessageTypes.CREATE_ROOM, CreateRoomPayload(_username.value))
                }

                action is PendingAction.Join -> {
                    send(MessageTypes.JOIN_ROOM, JoinRoomPayload(action.roomCode, _username.value))
                }

                sessionToken != null -> {
                    send(MessageTypes.RECONNECT, ReconnectPayload(sessionToken!!))
                }

                else -> {
                    true
                }
            }
        if (delivered && pendingAction == action) {
            synchronized(participationLock) {
                if (pendingAction == action) {
                    pendingAction = null
                    awaitingRoomResponse = action != null
                    _joinRequestSubmitted.value = action is PendingAction.Join
                }
            }
        }
    }

    private fun startRoomRequestTimeout(requestGeneration: Long) {
        synchronized(participationLock) {
            roomRequestTimeoutJob?.cancel()
            _roomRequestPending.value = true
        }
        roomRequestTimeoutJob =
            scope.launch {
                delay(roomRequestTimeoutMs.coerceAtLeast(1L).milliseconds)
                val (session, connection, reconnect) =
                    synchronized(participationLock) {
                        if (roomRequestGeneration != requestGeneration || !hasPendingRoomRequest) {
                            return@launch
                        }
                        val expiredSession = socket
                        val expiredConnection = connectJob
                        val expiredReconnect = reconnectJob
                        socket = null
                        connectJob = null
                        reconnectJob = null
                        ++connectionGeneration
                        pendingAction = null
                        _joinRequestPending.value = false
                        _joinRequestSubmitted.value = false
                        awaitingRoomResponse = false
                        _roomRequestPending.value = false
                        requestedRoomCode = null
                        roomRequestTimeoutJob = null
                        ++roomRequestGeneration
                        _connectionState.value = ListenTogetherConnectionState.ERROR
                        Triple(expiredSession, expiredConnection, expiredReconnect)
                    }
                session?.cancel()
                withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) { reconnect?.cancelAndJoin() }
                withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) { connection?.cancelAndJoin() }
                emitFailure(ListenTogetherText.CONNECTION_FAILED)
            }
    }

    private fun handleDisconnect(generation: Long) {
        synchronized(participationLock) {
            if (generation != connectionGeneration || closed) return
            socket = null
            authenticatedConnectionGeneration = -1L
            _roomAuthenticated.value = false
            pingJob?.cancel()
            pingJob = null
            cancelDrift()
            cancelRemotePlayback(keepHostSelection = true)
            _connectionState.value = ListenTogetherConnectionState.DISCONNECTED
            if (awaitingRoomResponse && requestedRoomCode != null) {
                pendingAction = PendingAction.Join(requestedRoomCode!!)
                awaitingRoomResponse = false
                _joinRequestSubmitted.value = false
            }
            val shouldReconnect = sessionToken != null || _isInRoom.value || pendingAction != null
            if (!shouldReconnect) {
                clearRoomRequest()
                _connectionState.value = ListenTogetherConnectionState.ERROR
                emitFailure(ListenTogetherText.CONNECTION_FAILED)
                return
            }
            if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                if (sessionReconnectRejected) cleanupRoom(clearSession = true)
                _connectionState.value = ListenTogetherConnectionState.ERROR
                emitFailure(ListenTogetherText.CONNECTION_FAILED)
                return
            }
            val announcedDelay = restartDelayMs
            restartDelayMs = null
            if (announcedDelay == null) reconnectAttempts++
            val attempt = reconnectAttempts.coerceAtLeast(1)
            val delayMs = (announcedDelay ?: reconnectDelayMillis(attempt)).coerceAtLeast(0L)
            _connectionState.value = ListenTogetherConnectionState.RECONNECTING
            _events.tryEmit(ListenTogetherEvent.Reconnecting(attempt, MAX_RECONNECT_ATTEMPTS))
            reconnectJob?.cancel()
            reconnectJob =
                scope.launch {
                    delay(delayMs.milliseconds)
                    connect()
                }
        }
    }

    internal suspend fun handleBinary(
        data: ByteArray,
        expectedConnectionGeneration: Long? = null,
    ) {
        if (!Settings.shared.listenTogetherEnabled) return
        val generation = expectedConnectionGeneration ?: connectionGeneration
        if (generation != connectionGeneration) return
        val decoded =
            try {
                withContext(codecDispatcher) { codec.decodeEnvelope(data) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                log(ListenTogetherLogLevel.WARNING, "Invalid protocol envelope")
                return
            }
        if (generation != connectionGeneration) return
        val type = decoded.type
        val payload =
            try {
                withContext(codecDispatcher) { codec.decodePayload(type, decoded.payload) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                log(ListenTogetherLogLevel.WARNING, "Invalid protocol payload")
                return
            }
        if (generation != connectionGeneration || !Settings.shared.listenTogetherEnabled) return
        val requestType = takeRequestType(decoded.requestId)
        val suggestedTrackId = synchronized(participationLock) { suggestionRequests.remove(decoded.requestId) }
        val decidedSuggestionId = synchronized(participationLock) { suggestionDecisionRequests.remove(decoded.requestId) }
        if (type in PeekPartyMessages.all) return handlePeekParty(type, payload) // PeekMusic
        when (type) {
            MessageTypes.ACK -> {
                if (decidedSuggestionId != null) {
                    _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == decidedSuggestionId }
                    val automatic = synchronized(participationLock) { autoApprovingSuggestions.remove(decidedSuggestionId) }
                    if (automatic != null && requestType == MessageTypes.APPROVE_SUGGESTION &&
                        _role.value == ListenTogetherRoomRole.HOST && _isInRoom.value
                    ) {
                        _events.emit(ListenTogetherEvent.SuggestionAutoApproved(automatic))
                    }
                }
            }

            MessageTypes.SERVER_RESTARTING -> {
                val restart = payload as? ServerRestartingPayload ?: return
                val eta = restart.etaMs.coerceIn(0L, 60_000L)
                restartDelayMs = eta + Random.nextLong(eta / 2 + 1)
                log(ListenTogetherLogLevel.INFO, "Server restarting; reconnecting in ${restartDelayMs}ms")
            }

            MessageTypes.SUGGESTION_SUBMITTED -> {
                if (payload is SuggestionSubmittedPayload && _role.value == ListenTogetherRoomRole.GUEST) {
                    synchronized(participationLock) { outgoingSuggestions.remove(payload.trackInfo.id) }
                    // A resubmission after a lost decision gets a new ID; drop the stale entry for the same track.
                    _submittedSuggestions.value = _submittedSuggestions.value.filterValues { it.id != payload.trackInfo.id } +
                        (payload.suggestionId to payload.trackInfo)
                    emitNotice(ListenTogetherText.SUGGESTION_SUBMITTED)
                }
            }

            MessageTypes.ROOM_CREATED -> {
                handleRoomCreated(payload as? RoomCreatedPayload ?: return)
            }

            MessageTypes.JOIN_REQUEST -> {
                handleJoinRequest(payload as? JoinRequestPayload ?: return)
            }

            MessageTypes.JOIN_APPROVED -> {
                handleJoinApproved(payload as? JoinApprovedPayload ?: return)
            }

            MessageTypes.JOIN_REJECTED -> {
                if (claimRoomRequest()) {
                    emitFailure(ListenTogetherText.JOIN_REJECTED, (payload as? JoinRejectedPayload)?.reason)
                    disconnectIfIdle()
                }
            }

            MessageTypes.USER_JOINED -> {
                handleUserJoined(payload as? UserJoinedPayload ?: return)
            }

            MessageTypes.USER_LEFT -> {
                handleUserLeft(payload as? UserLeftPayload ?: return)
            }

            MessageTypes.HOST_CHANGED -> {
                handleHostChanged(payload as? HostChangedPayload ?: return)
            }

            MessageTypes.SYNC_PLAYBACK -> {
                handlePlaybackAction(payload as? PlaybackActionPayload ?: return)
            }

            MessageTypes.SYNC_STATE -> {
                handleSyncState(payload as? SyncStatePayload ?: return)
            }

            MessageTypes.PONG -> {
                handlePong(payload as? PongPayload ?: return)
            }

            MessageTypes.BUFFER_WAIT -> {
                if (payload is BufferWaitPayload) {
                    log(ListenTogetherLogLevel.DEBUG, presentationText.text(ListenTogetherText.BUFFER_WAIT))
                }
            }

            MessageTypes.BUFFER_COMPLETE -> {
                if (payload is BufferCompletePayload) completeBarrier(payload.trackId)
            }

            MessageTypes.RECONNECTED -> {
                handleReconnected(payload as? ReconnectedPayload ?: return)
            }

            MessageTypes.USER_RECONNECTED -> {
                updateConnected(payload as? UserReconnectedPayload ?: return, true)
            }

            MessageTypes.USER_DISCONNECTED -> {
                updateConnected(payload as? UserDisconnectedPayload ?: return, false)
            }

            MessageTypes.SUGGESTION_RECEIVED -> {
                handleSuggestion(payload as? SuggestionReceivedPayload ?: return)
            }

            MessageTypes.SUGGESTION_APPROVED -> {
                if (payload is SuggestionApprovedPayload) {
                    val autoApproved = synchronized(participationLock) { autoApprovingSuggestions.remove(payload.suggestionId) }
                    if (autoApproved != null && _role.value == ListenTogetherRoomRole.HOST && _isInRoom.value) {
                        _events.emit(ListenTogetherEvent.SuggestionAutoApproved(autoApproved))
                    }
                    if (payload.suggestionId in _submittedSuggestions.value) {
                        _submittedSuggestions.value -= payload.suggestionId
                        emitNotice(ListenTogetherText.SUGGESTION_APPROVED)
                    }
                    _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == payload.suggestionId }
                }
            }

            MessageTypes.SUGGESTION_REJECTED -> {
                if (payload is SuggestionRejectedPayload) {
                    synchronized(participationLock) { autoApprovingSuggestions.remove(payload.suggestionId) }
                    if (payload.suggestionId in _submittedSuggestions.value) {
                        _submittedSuggestions.value -= payload.suggestionId
                        emitNotice(ListenTogetherText.SUGGESTION_REJECTED)
                    }
                    _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == payload.suggestionId }
                }
            }

            MessageTypes.KICKED -> {
                val reason = (payload as? KickedPayload)?.reason
                // PeekMusic: a listening room closes when its host stops, which is no kick for whoever listened.
                val listening = _peekRoomKind.value == PeekRoomKind.LISTEN
                cleanupRoom(clearSession = true)
                if (listening) {
                    log(ListenTogetherLogLevel.INFO, "Listening in ended: ${reason.orEmpty()}")
                    if (!peekSilentRoom) _peekPartyMessages.tryEmit(PeekPartyMessage.ListeningEnded)
                } else {
                    emitFailure(ListenTogetherText.KICKED, reason)
                }
            }

            MessageTypes.ERROR -> {
                val error = payload as? ErrorPayload ?: return
                if (requestType == PeekPartyMessages.REQUEST_PARTY || requestType == PeekPartyMessages.ANSWER_PARTY_REQUEST) {
                    log(ListenTogetherLogLevel.WARNING, "$requestType rejected: ${error.code}")
                    if (requestType == PeekPartyMessages.REQUEST_PARTY) _peekPartyMessages.tryEmit(PeekPartyMessage.AskFailed)
                    return
                }
                if (requestType != null && requestType in PeekPartyMessages.partyCommands) {
                    log(ListenTogetherLogLevel.WARNING, "$requestType rejected: ${error.code}")
                    peekQueue.onError(requestType, error.code)
                    return
                }
                if (decidedSuggestionId != null) {
                    synchronized(participationLock) { autoApprovingSuggestions.remove(decidedSuggestionId) }
                    if (error.code == "suggestion_not_found") {
                        _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == decidedSuggestionId }
                    }
                }
                if (suggestedTrackId != null) {
                    synchronized(participationLock) { outgoingSuggestions.remove(suggestedTrackId) }
                    if (error.code == "duplicate_suggestion") {
                        emitNotice(ListenTogetherText.SUGGESTION_SUBMITTED)
                        return
                    }
                }
                if (isBackgroundRequestError(requestType, error)) {
                    log(ListenTogetherLogLevel.WARNING, "$requestType rejected: ${error.code}")
                    if (error.code == "sync_rate_limited") {
                        scope.launch {
                            delay(SYNC_RETRY_DELAY_MS.milliseconds)
                            requestSync()
                        }
                    }
                    return
                }
                if (sessionToken != null && error.code == "session_not_found") {
                    sessionReconnectRejected = true
                    val session = socket
                    socket = null
                    pingJob?.cancel()
                    pingJob = null
                    session?.cancel()
                    connectJob?.cancel()
                } else {
                    val failedRoomRequest = hasPendingRoomRequest
                    val userNotFound = error.code == "user_not_found" || error.message == "User not found in room"
                    // Without request IDs, a missing guest is still distinct from a lost host session (not_in_room).
                    val missingTarget =
                        requestType == MessageTypes.TRANSFER_HOST ||
                            (requestType == null && _roomAuthenticated.value && _role.value == ListenTogetherRoomRole.HOST)
                    if (
                        (userNotFound && !missingTarget) ||
                        error.code == "session_not_found" ||
                        error.code == "session_expired" ||
                        error.code == "room_not_found" ||
                        error.code == "not_in_room" ||
                        error.message == "You are not in a room"
                    ) {
                        cleanupRoom(clearSession = true)
                    } else {
                        clearRoomRequest()
                    }
                    val key = if (error.code == "queue_too_large") ListenTogetherText.QUEUE_TOO_LARGE else ListenTogetherText.SERVER_ERROR
                    emitFailure(key, error.message)
                    if (failedRoomRequest || !hasPersistedSession) {
                        disconnectIfIdle()
                    } else if (!_roomAuthenticated.value) {
                        socket?.cancel()
                        connectJob?.cancel()
                    }
                }
            }

            MessageTypes.SERVER_CAPABILITIES -> {
                val capabilities = payload as? ServerCapabilities ?: return
                if (capabilities.supportsProtobuf) {
                    codec.compressionEnabled = capabilities.supportsCompression
                } else {
                    log(ListenTogetherLogLevel.ERROR, "Server protocol became incompatible")
                    val session = socket
                    socket = null
                    ++connectionGeneration
                    _roomAuthenticated.value = false
                    pingJob?.cancel()
                    clearRoomRequest()
                    _connectionState.value = ListenTogetherConnectionState.ERROR
                    emitFailure(ListenTogetherText.CONNECTION_FAILED)
                    val _ =
                        runCatching {
                            session?.close(CloseReason(CloseReason.Codes.PROTOCOL_ERROR, "Protobuf support required"))
                        }
                }
            }
        }
    }

    /** PeekMusic: room kinds and the wish for a party. */
    private fun handlePeekParty(
        type: String,
        payload: Any?,
    ) {
        when (payload) {
            is PeekPartyState -> {
                // Before the kind, whose observers read it.
                peekSilentRoom = payload.kind == PeekRoomKind.LISTEN && _role.value == ListenTogetherRoomRole.HOST
                peekQueue.onPartyState(payload.sharedQueue)
                peekSkip.onPartyState(payload.skipVotes)
                _peekCrossfadeMs.value = 0L
                _peekRoomKind.value = payload.kind
                announcePeekCrossfade()
            }

            is PeekCrossfade -> {
                _peekCrossfadeMs.value = payload.durationMs
            }

            is PeekReactionReceived -> {
                if (payload.reaction != null) _peekReactions.tryEmit(payload)
            }

            is PeekPartyQueue -> {
                val hosting = _role.value == ListenTogetherRoomRole.HOST
                peekQueue.receive(payload, hosting)
                if (hosting) scope.launch { publishHostPlayback() }
            }

            is PeekSkipVotes -> {
                peekSkip.receive(payload)
                skipWhenAgreed()
            }

            is PeekPartyRequest -> {
                if (_role.value == ListenTogetherRoomRole.HOST) _peekPartyMessages.tryEmit(PeekPartyMessage.Requested(payload))
            }

            null -> {
                if (type == PeekPartyMessages.PARTY_DECLINED) _peekPartyMessages.tryEmit(PeekPartyMessage.Declined)
            }
        }
    }

    private fun handleRoomCreated(payload: RoomCreatedPayload) {
        if (!claimRoomRequest()) return
        _peekRoomKind.value = requestedPeekKind
        sessionToken = payload.sessionToken
        _persistedRoomSession.value = !sessionToken.isNullOrBlank()
        restoredRoomCode = payload.roomCode
        sessionStartedAt = wallClockMs()
        _userId.value = payload.userId
        hostPlaybackReady = true
        _role.value = ListenTogetherRoomRole.HOST
        authenticatedConnectionGeneration = connectionGeneration
        _roomAuthenticated.value = true
        resetHostObservation()
        revisionFilter.reset()
        _roomState.value =
            RoomState(
                roomCode = payload.roomCode,
                hostId = payload.userId,
                users = listOf(UserInfo(payload.userId, _username.value, true)),
                currentTrack = playback.currentSong.value?.toTrackInfo(),
                isPlaying = playback.playing.value,
                position = playback.currentPositionMs(),
                lastUpdate = wallClockMs(),
                volume = playback.volume.value,
                queue = currentUpcomingTrackInfo(),
                queueTitle = playback.currentQueueTitle(),
            )
        persistSession()
        markRoomActive()
        emitNotice(ListenTogetherText.ROOM_CREATED)
    }

    private fun handleJoinRequest(payload: JoinRequestPayload) {
        if (_role.value != ListenTogetherRoomRole.HOST) return
        if (ListenTogetherModeration.isBlocked(payload.username, _blockedUsernames.value)) {
            rejectJoin(payload.userId, RejectionReasons.USER_IS_BLOCKED)
        } else if (_autoApproveJoinRequests.value) {
            approveJoin(payload.userId)
        } else {
            _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == payload.userId } +
                ListenTogetherJoinRequest(payload.userId, payload.username)
        }
    }

    private suspend fun handleJoinApproved(payload: JoinApprovedPayload) {
        if (!claimRoomRequest()) return
        cancelRemotePlayback()
        sessionToken = payload.sessionToken
        _persistedRoomSession.value = !sessionToken.isNullOrBlank()
        restoredRoomCode = payload.roomCode
        sessionStartedAt = wallClockMs()
        _userId.value = payload.userId
        hostPlaybackReady = false
        _role.value = ListenTogetherRoomRole.GUEST
        authenticatedConnectionGeneration = connectionGeneration
        _roomAuthenticated.value = true
        revisionFilter.reset(payload.state.revision)
        _roomState.value = payload.state
        persistSession()
        markRoomActive()
        emitNotice(ListenTogetherText.JOINED_ROOM)
        applyRoomState(payload.state, barrier = false)
    }

    private fun handleUserJoined(payload: UserJoinedPayload) {
        _roomState.value =
            _roomState.value?.let { state ->
                state.copy(
                    users = state.users.filterNot { it.userId == payload.userId } + UserInfo(payload.userId, payload.username, false),
                )
            }
        _pendingJoinRequests.value = _pendingJoinRequests.value.filterNot { it.userId == payload.userId }
        log(ListenTogetherLogLevel.INFO, presentationText.text(ListenTogetherText.USER_JOINED))
    }

    private fun handleUserLeft(payload: UserLeftPayload) {
        peekLastLeft = UserInfo(payload.userId, payload.username, false) // PeekMusic: the host's name for the next one
        _roomState.value = _roomState.value?.let { it.copy(users = it.users.filterNot { user -> user.userId == payload.userId }) }
        log(ListenTogetherLogLevel.INFO, presentationText.text(ListenTogetherText.USER_LEFT))
    }

    private suspend fun handleHostChanged(payload: HostChangedPayload) {
        val becameHost = _userId.value == payload.newHostId
        // PeekMusic: a pause for this device alone must not stop everyone once this user is the host.
        if (becameHost) peekOwnPause.end()
        val peekNote = if (becameHost && _peekRoomKind.value == PeekRoomKind.PARTY) peekHostNote() else null
        _peekHostNote.value = peekNote
        if (becameHost || _role.value == ListenTogetherRoomRole.HOST) cancelRemotePlayback()
        hostPlaybackReady = false
        _roomState.value =
            _roomState.value?.let { state ->
                state.copy(
                    hostId = payload.newHostId,
                    users = state.users.map { it.copy(isHost = it.userId == payload.newHostId) },
                )
            }
        if (!becameHost) synchronized(participationLock) { autoApprovingSuggestions.clear() }
        _role.value = if (becameHost) ListenTogetherRoomRole.HOST else ListenTogetherRoomRole.GUEST
        announcePeekCrossfade() // PeekMusic
        if (becameHost) {
            _roomState.value?.let { applyRoomState(it, barrier = false) }
        } else {
            persistSession()
        }
        if (peekNote != null) {
            _peekPartyMessages.tryEmit(PeekPartyMessage.BecameHost(peekNote))
            return
        }
        emitNotice(if (becameHost) ListenTogetherText.BECAME_HOST else ListenTogetherText.HOST_CHANGED)
    }

    /** PeekMusic: before the room knows its new host. */
    private fun peekHostNote(): PeekHostNote {
        val state = _roomState.value
        val previous = state?.users?.firstOrNull { it.userId == state.hostId }
        val left = previous?.isConnected != true
        return PeekHostNote((previous ?: peekLastLeft?.takeIf { it.userId == state?.hostId })?.username.orEmpty(), left)
    }

    private suspend fun handlePlaybackAction(payload: PlaybackActionPayload) {
        if (hasOlderRevisionTimestamp(payload.revision, payload.serverTime)) return
        if (!revisionFilter.accept(payload.revision)) {
            log(ListenTogetherLogLevel.DEBUG, "Stale playback revision ignored")
            return
        }
        if (
            payload.action == PlaybackActions.QUEUE_ADD ||
            payload.action == PlaybackActions.QUEUE_REMOVE ||
            payload.action == PlaybackActions.QUEUE_CLEAR ||
            payload.action == PlaybackActions.SYNC_QUEUE
        ) {
            hostPublicationMutex.withLock {
                val previous = _roomState.value
                _roomState.value = _roomState.value?.let { ListenTogetherProtocolReducer.reduce(it, payload) }
                // Reapplying host acknowledgements could undo newer local queue edits.
                val legacyEchoIndex =
                    if (_role.value == ListenTogetherRoomRole.HOST && payload.originUserId == null &&
                        payload.action == PlaybackActions.SYNC_QUEUE
                    ) {
                        synchronized(participationLock) {
                            pendingHostQueues.indexOf(payload.queue.orEmpty()).also { index ->
                                repeat(index + 1) { pendingHostQueues.removeFirst() }
                            }
                        }
                    } else {
                        -1
                    }
                val ownEcho =
                    _role.value == ListenTogetherRoomRole.HOST &&
                        (payload.originUserId == _userId.value || legacyEchoIndex >= 0)
                if (ownEcho) _roomState.value = _roomState.value?.copy(queue = currentUpcomingTrackInfo())
                if (_isInRoom.value && _role.value != ListenTogetherRoomRole.NONE && !ownEcho) {
                    val published = lastQueueSnapshot
                    val canonical =
                        if (_role.value == ListenTogetherRoomRole.HOST && payload.revision == 0L &&
                            payload.action != PlaybackActions.SYNC_QUEUE && previous != null && published != null
                        ) {
                            ListenTogetherProtocolReducer.reduce(previous.copy(queue = published), payload).queue
                        } else {
                            _roomState.value?.queue.orEmpty()
                        }
                    applyCanonicalQueue(canonical)
                    if (_role.value == ListenTogetherRoomRole.HOST) {
                        _roomState.value = _roomState.value?.copy(queue = currentUpcomingTrackInfo())
                    }
                }
            }
            return
        }
        _roomState.value = _roomState.value?.let { ListenTogetherProtocolReducer.reduce(it, payload) }
        if (_role.value != ListenTogetherRoomRole.GUEST) return
        if (payload.action == PlaybackActions.CHANGE_TRACK) peekSkip.onTrackChanged() // PeekMusic
        when (payload.action) {
            PlaybackActions.PLAY -> {
                if (updatePendingBarrier(payload, playing = true)) return
                if (loadingTrackId == null && hasLoadedRoomTrack) {
                    playInSync(payload.position, payload.serverTime) // PeekMusic
                }
            }

            PlaybackActions.PAUSE -> {
                if (updatePendingBarrier(payload, playing = false)) return
                cancelDrift()
                if (loadingTrackId == null && hasLoadedRoomTrack) {
                    payload.position?.let { playback.seekToFromRemote(it) }
                }
                playback.setPlayingFromRemote(false)
            }

            PlaybackActions.SEEK -> {
                if (updatePendingBarrier(payload)) return
                if (loadingTrackId == null && hasLoadedRoomTrack) {
                    payload.position?.let { syncPosition(it, payload.serverTime, _roomState.value?.isPlaying == true) }
                }
            }

            PlaybackActions.CHANGE_TRACK -> {
                payload.trackInfo?.let { track ->
                    latestTrackRevision = payload.revision
                    if (startPreloadedSong(track, payload)) return@let // PeekMusic
                    if (
                        (track.id == playback.currentSong.value?.id && playback.readiness.value != PlaybackReadiness.FAILED) ||
                        track.id == loadingTrackId
                    ) {
                        if (payload.replaceQueue || payload.revision > 0L) applyCanonicalQueue(_roomState.value?.queue.orEmpty())
                        if (loadingTrackId == null) acknowledgeSameTrackChange(track, payload)
                        return@let
                    }
                    startRemotePlayback(
                        track = track,
                        queue = payload.queue.orEmpty().takeIf { payload.replaceQueue || payload.revision > 0L },
                        position = payload.position ?: 0L,
                        playing = false,
                        effectiveAtServerTime = payload.serverTime,
                        barrier = true,
                    )
                }
            }

            PlaybackActions.SKIP_NEXT -> {
                if (loadingTrackId != null || !hasLoadedRoomTrack) return
                cancelRemotePlayback()
                playback.skipToNextFromRemote()
            }

            PlaybackActions.SKIP_PREV -> {
                if (loadingTrackId != null || !hasLoadedRoomTrack) return
                cancelRemotePlayback()
                playback.skipToPreviousFromRemote()
            }

            PlaybackActions.SET_VOLUME -> {
                applyHostVolume(payload.volume)
            }
        }
    }

    private suspend fun handleSyncState(payload: SyncStatePayload) {
        if (hasOlderRevisionTimestamp(payload.revision, payload.lastUpdate)) return
        if (!revisionFilter.accept(payload.revision)) return
        _roomState.value =
            _roomState.value?.copy(
                currentTrack = payload.currentTrack,
                isPlaying = payload.isPlaying,
                position = payload.position,
                lastUpdate = payload.lastUpdate,
                queue = payload.queue ?: _roomState.value?.queue.orEmpty(),
                volume = payload.volume ?: _roomState.value?.volume ?: 1f,
                revision = maxOf(_roomState.value?.revision ?: 0L, payload.revision),
                queueTitle = payload.queueTitle,
            )
        if (_role.value == ListenTogetherRoomRole.HOST && !hostPlaybackReady && loadingTrackId != null) {
            if (replacedByHost()) return
            if (loadingTrackId == payload.currentTrack?.id) {
                payload.queue?.let { applyCanonicalQueue(it) }
            } else {
                cancelRemotePlayback()
                _roomState.value?.let { applyRoomState(it, barrier = false) }
            }
            return
        }
        if (_role.value != ListenTogetherRoomRole.GUEST) return
        val track = payload.currentTrack
        if (track == null) {
            _failedRoomTrack.value = null
            cancelRemotePlayback()
            playback.setPlayingFromRemote(false)
            payload.queue?.let { applyCanonicalQueue(it) }
            applyHostVolume(payload.volume)
            return
        }
        if (hasLoadedRoomTrack || loadingTrackId == track.id) {
            payload.queue?.let { applyCanonicalQueue(it) }
            if (!updatePendingBarrier(track.id, payload.position, payload.lastUpdate, payload.isPlaying) && loadingTrackId == null) {
                if (payload.isPlaying) {
                    playInSync(payload.position, payload.lastUpdate) // PeekMusic
                } else {
                    syncPosition(payload.position, payload.lastUpdate, playing = false)
                    playback.setPlayingFromRemote(false)
                }
            }
        } else {
            startRemotePlayback(track, payload.queue, payload.position, payload.isPlaying, payload.lastUpdate, barrier = false)
        }
        applyHostVolume(payload.volume)
    }

    private fun handlePong(payload: PongPayload) {
        if (payload.sequence == 0L && payload.clientTime == 0L && payload.serverReceiveTime == 0L && payload.serverSendTime == 0L) {
            // Legacy servers answer with an empty pong without a clock sample.
            synchronized(participationLock) { outstandingPings.clear() }
            return
        }
        val ping =
            synchronized(participationLock) {
                if (payload.sequence <= lastPongSequence) return
                val tracked = outstandingPings[payload.sequence] ?: return
                if (tracked.clientTime != payload.clientTime) return
                lastPongSequence = payload.sequence
                outstandingPings.keys.removeAll { it <= payload.sequence }
                tracked
            }
        val previousSampleCount = serverClock.sampleCount()
        val firstSample = serverClock.recordSample(payload.clientTime, payload.serverReceiveTime, payload.serverSendTime)
        if (serverClock.sampleCount() == previousSampleCount) return
        if (payload.driftValid) correctReportedDrift(ping, payload.driftMs)
        if (
            firstSample &&
            _isInRoom.value &&
            _role.value == ListenTogetherRoomRole.GUEST &&
            authenticatedConnectionGeneration == connectionGeneration
        ) {
            requestSync()
        }
    }

    private fun correctReportedDrift(
        ping: OutstandingPing,
        driftMs: Long,
    ) {
        val position = ping.position ?: return
        val state = _roomState.value ?: return
        if (_role.value != ListenTogetherRoomRole.GUEST || !_isInRoom.value || !state.isPlaying) return
        if (loadingTrackId != null || pendingBarrier != null || !hasLoadedRoomTrack) return
        val generation = ping.playbackGeneration

        // A host action after the ping (a seek can arrive before its pong) starts a newer timeline.
        fun current() =
            generation == playbackGeneration &&
                ping.positionCapturedAt >= (_roomState.value?.lastUpdate ?: Long.MAX_VALUE)
        if (ping.positionCapturedAt <= 0L || !current()) return
        // Anchor the host timeline at the ping's capture time; local corrections made while the pong
        // was in flight must not be applied twice.
        scope.launch {
            if (!current() || loadingTrackId != null) return@launch
            syncPosition(position - driftMs, ping.positionCapturedAt, true)
        }
    }

    internal suspend fun handleReconnected(payload: ReconnectedPayload) {
        val sameHost =
            payload.isHost && _role.value == ListenTogetherRoomRole.HOST &&
                _roomState.value?.roomCode == payload.roomCode && _userId.value == payload.userId
        cancelRemotePlayback(keepHostSelection = sameHost)
        synchronized(participationLock) {
            if (closed) return
            if (!payload.isHost || _roomState.value?.roomCode != payload.roomCode) autoApprovingSuggestions.clear()
            restoredRoomCode = payload.roomCode
            _userId.value = payload.userId
            if (!payload.isHost || (_roomState.value != null && !sameHost)) hostPlaybackReady = false
            _role.value = if (payload.isHost) ListenTogetherRoomRole.HOST else ListenTogetherRoomRole.GUEST
            // Clear before publications can see authentication, so markers they add afterwards survive.
            if (payload.isHost) pendingHostQueues.clear()
            authenticatedConnectionGeneration = connectionGeneration
            _roomAuthenticated.value = true
            revisionFilter.reset(payload.state.revision)
            _roomState.value = payload.state
            persistSession()
            markRoomActive()
            reconnectAttempts = 0
            sessionReconnectRejected = false
        }
        emitNotice(ListenTogetherText.RECONNECTED)
        if (hostPlaybackReady) {
            syncHostReconnectedPlayback(payload.state)
        } else {
            applyRoomState(payload.state, barrier = false)
            if (!payload.isHost) sendPendingSuggestions()
        }
    }

    private suspend fun syncHostReconnectedPlayback(roomState: RoomState) {
        val resumed =
            hostPublicationMutex.withLock {
                resetHostObservation(clearPendingQueues = false)
                val song = playback.currentSong.value
                val trackId = song?.id
                if (trackId == null || trackId != roomState.currentTrack?.id) {
                    return@withLock false
                }
                val playing = playback.playing.value
                val position = playback.currentPositionMs()
                val capturedAt = serverClock.serverTimeNow()
                val positionBucket = position / 3_000L
                val upcoming = publishedUpcomingTrackInfo()
                val volume = playback.volume.value
                lastTrackId = trackId
                lastTrackInstanceId = playback.playbackInstanceId()
                lastPlaying = playing
                lastPositionBucket = positionBucket
                lastQueueSnapshot = roomState.queue
                lastVolume = roomState.volume
                _roomState.value =
                    _roomState.value?.copy(
                        currentTrack = song.toTrackInfo(),
                        isPlaying = playing,
                        position = position,
                        lastUpdate = capturedAt ?: wallClockMs(),
                        volume = volume,
                        queue = upcoming,
                        queueTitle = playback.currentQueueTitle(),
                    )
                sendPlaybackAction(
                    PlaybackActionPayload(
                        action = if (playing) PlaybackActions.PLAY else PlaybackActions.PAUSE,
                        trackId = trackId,
                        position = position,
                        hostSequence = nextHostSequence(),
                        capturedAtServerTime = capturedAt,
                    ),
                )
                sendQueueSnapshot(upcoming)
                true
            }
        // The host observer started before authentication and skipped publishing, and a paused
        // player emits nothing new, so publish a track change made while disconnected now.
        if (!resumed) publishHostPlayback()
    }

    private fun updateConnected(
        payload: Any,
        connected: Boolean,
    ) {
        val id =
            when (payload) {
                is UserReconnectedPayload -> payload.userId
                is UserDisconnectedPayload -> payload.userId
                else -> return
            }
        _roomState.value =
            _roomState.value?.let { state ->
                state.copy(users = state.users.map { if (it.userId == id) it.copy(isConnected = connected) else it })
            }
    }

    private fun handleSuggestion(payload: SuggestionReceivedPayload) {
        if (_role.value != ListenTogetherRoomRole.HOST) return
        val suggestion =
            ListenTogetherSuggestion(
                payload.suggestionId,
                payload.fromUserId,
                payload.fromUsername,
                payload.trackInfo,
            )
        _pendingSuggestions.value = _pendingSuggestions.value.filterNot { it.id == payload.suggestionId } + suggestion
        if (_autoApproveSongSuggestions.value) {
            synchronized(participationLock) { autoApprovingSuggestions[payload.suggestionId] = suggestion }
            sendSuggestionApproval(payload.suggestionId)
        }
        log(ListenTogetherLogLevel.INFO, presentationText.text(ListenTogetherText.SUGGESTION_RECEIVED))
    }

    private suspend fun applyRoomState(
        state: RoomState,
        barrier: Boolean,
    ) {
        if (_role.value == ListenTogetherRoomRole.NONE) return
        val adopting = _role.value == ListenTogetherRoomRole.HOST
        if (adopting) {
            resetHostObservation()
            _failedRoomTrack.value = null
            if (replacedByHost()) return awaitHostPlayback(waitForPause = false)
            handoffSelection = playback.playbackSelectionGeneration
        }
        val track = state.currentTrack
        val loaded = hasLoadedRoomTrack && (!adopting || playback.readiness.value == PlaybackReadiness.READY)
        if (track != null && (loaded || loadingTrackId == track.id)) {
            applyCanonicalQueue(state.queue)
            if (!updatePendingBarrier(track.id, state.position, state.lastUpdate, state.isPlaying) && loadingTrackId == null) {
                syncPosition(state.position, state.lastUpdate, state.isPlaying)
                playback.setPlayingFromRemote(state.isPlaying)
            }
        } else if (track != null) {
            startRemotePlayback(track, state.queue, state.position, state.isPlaying, state.lastUpdate, barrier)
        } else {
            if (_role.value == ListenTogetherRoomRole.GUEST) applyCanonicalQueue(state.queue)
            playback.setPlayingFromRemote(false)
        }
        applyHostVolume(state.volume)
        if (adopting && loaded) completeHostHandoff()
        if (adopting && track == null) awaitHostPlayback()
    }

    private fun awaitHostPlayback(waitForPause: Boolean = true) {
        // An idle room or a failed load can leave an unrelated song selected. Wait for a new play.
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob =
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                if (waitForPause) playback.actualPlaying.first { !it }
                playback.actualPlaying.first { it }
                completeHostHandoff()
            }
    }

    private fun completeHostHandoff() {
        if (_role.value != ListenTogetherRoomRole.HOST || !_roomAuthenticated.value || hostPlaybackReady) return
        // Sending CHANGE_TRACK for the inherited song would reset the server position to zero.
        lastTrackId = _roomState.value?.currentTrack?.id
        lastTrackInstanceId = playback.playbackInstanceId()
        _failedRoomTrack.value = null
        hostPlaybackReady = true
        handoffSelection = null
        persistSession()
        publishHostPlaybackChange(trackChanged = false)
        skipWhenAgreed() // PeekMusic: people may have voted in the meantime
    }

    private fun replacedByHost(): Boolean = handoffSelection != null && playback.playbackSelectionGeneration != handoffSelection

    private fun startRemotePlayback(
        track: TrackInfo,
        queue: List<TrackInfo>?,
        position: Long,
        playing: Boolean,
        effectiveAtServerTime: Long?,
        barrier: Boolean,
    ) {
        remotePlaybackJob?.cancel()
        cancelSameTrackChange()
        readinessRecoveryJob?.cancel()
        cancelDrift()
        val generation = ++playbackGeneration
        pendingBarrier = null
        pendingCanonicalQueue = null
        loadingTrackId = track.id
        _failedRoomTrack.value = null
        val currentStateQueue = _roomState.value?.takeIf { it.currentTrack?.id == track.id }?.queue
        val effectiveQueue = if (queue == null) null else currentStateQueue ?: queue
        loadingQueue = effectiveQueue
        handoffSelection = if (_role.value == ListenTogetherRoomRole.HOST) playback.playbackSelectionGeneration else null

        fun superseded() = generation != playbackGeneration || replacedByHost()

        remotePlaybackJob =
            scope.launch {
                try {
                    if (superseded()) return@launch
                    playback.setPlayingFromRemote(false)
                    val queuedSong = playback.currentQueueSnapshot().displayedItems.firstOrNull { it.id == track.id }
                    val currentSong =
                        queuedSong?.let { track.mergeInto(it) }
                            ?: resolver.resolve(track)
                    if (superseded()) return@launch
                    if (currentSong == null) return@launch recoverFromLoadFailure(track.id)
                    applyingRemoteState = true
                    val songs =
                        if (effectiveQueue == null) {
                            listOf(currentSong)
                        } else {
                            listOf(currentSong) + effectiveQueue.map { it.toSongItem() }
                        }
                    val selectedTrackId =
                        playback.playQueueFromRemote(
                            songs,
                            startIndex = 0,
                            title = _roomState.value?.queueTitle,
                            expectedSelection = handoffSelection,
                        ) {
                            if (generation == playbackGeneration && handoffSelection != null) handoffSelection = it
                        }
                    val ready = selectedTrackId == track.id && awaitReady(track.id, ::superseded)
                    if (superseded()) return@launch
                    if (!ready) return@launch recoverFromLoadFailure(track.id)
                    val latest = _roomState.value?.takeIf { it.currentTrack?.id == track.id }
                    val latestPosition = latest?.position ?: position
                    val latestTime = latest?.lastUpdate ?: effectiveAtServerTime
                    val latestPlaying = latest?.isPlaying ?: playing
                    if (barrier) {
                        pendingBarrier = PendingBarrier(track.id, latestPosition, latestTime, latestPlaying, generation)
                        playback.seekToFromRemote(adjustedPosition(latestPosition, latestTime, latestPlaying))
                        // Restarts of this track that arrive during a send skip their own acknowledgement.
                        do {
                            val revision = latestTrackRevision
                            if (!send(MessageTypes.BUFFER_READY, BufferReadyPayload(track.id, revision))) break
                        } while (latestTrackRevision != revision && generation == playbackGeneration)
                        loadingTrackId = null
                        loadingQueue = null
                        applyPendingCanonicalQueue()
                        startBarrierTimeout(track.id)
                    } else {
                        loadingTrackId = null
                        loadingQueue = null
                        applyPendingCanonicalQueue()
                        if (superseded()) return@launch
                        // PeekMusic: a guest starts together with the host
                        if (latestPlaying && _role.value == ListenTogetherRoomRole.GUEST) {
                            playInSync(latestPosition, latestTime)
                        } else {
                            syncPosition(latestPosition, latestTime, latestPlaying)
                            if (superseded()) return@launch
                            playback.setPlayingFromRemote(latestPlaying)
                        }
                        if (superseded()) return@launch
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (!superseded()) recoverFromLoadFailure(track.id)
                    return@launch
                } finally {
                    if (generation == playbackGeneration) {
                        applyingRemoteState = false
                        loadingTrackId = null
                        loadingQueue = null
                        remotePlaybackJob = null
                        if (replacedByHost()) awaitHostPlayback(waitForPause = false)
                    }
                }
                if (!barrier && generation == playbackGeneration) completeHostHandoff()
            }
    }

    private fun acknowledgeSameTrackChange(
        track: TrackInfo,
        payload: PlaybackActionPayload,
    ) {
        val generation = playbackGeneration
        val pending = pendingBarrier?.takeIf { it.trackId == track.id && it.generation == generation }
        val roomState = _roomState.value?.takeIf { it.currentTrack?.id == track.id }
        val position = roomState?.position ?: payload.position ?: 0L
        val effectiveAtServerTime = roomState?.lastUpdate ?: payload.serverTime
        val playing = roomState?.isPlaying ?: false
        if (pending != null) {
            pendingBarrier = pending.copy(position = position, effectiveAtServerTime = effectiveAtServerTime, playing = playing)
            // The server waits for readiness at the new revision; an earlier acknowledgement no longer counts.
            if (pending.ready) scope.launch { send(MessageTypes.BUFFER_READY, BufferReadyPayload(track.id, latestTrackRevision)) }
            return
        }

        cancelSameTrackChange()
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob = null
        pendingBarrier = PendingBarrier(track.id, position, effectiveAtServerTime, playing, generation, ready = false)
        val requestGeneration = sameTrackChangeGeneration
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    if (!awaitReady(track.id)) {
                        if (generation == playbackGeneration && requestGeneration == sameTrackChangeGeneration) {
                            recoverFromLoadFailure(track.id)
                        }
                        return@launch
                    }
                    if (
                        generation != playbackGeneration ||
                        requestGeneration != sameTrackChangeGeneration ||
                        _role.value != ListenTogetherRoomRole.GUEST ||
                        !_isInRoom.value ||
                        playback.currentSong.value?.id != track.id
                    ) {
                        if (generation == playbackGeneration && pendingBarrier?.trackId == track.id && pendingBarrier?.ready == false) {
                            pendingBarrier = null
                        }
                        return@launch
                    }
                    val latest =
                        pendingBarrier?.takeIf { it.trackId == track.id && it.generation == generation && !it.ready } ?: return@launch
                    cancelDrift()
                    playback.seekToFromRemote(adjustedPosition(latest.position, latest.effectiveAtServerTime, latest.playing))
                    if (
                        generation != playbackGeneration ||
                        requestGeneration != sameTrackChangeGeneration ||
                        _role.value != ListenTogetherRoomRole.GUEST ||
                        !_isInRoom.value ||
                        playback.currentSong.value?.id != track.id
                    ) {
                        if (generation == playbackGeneration && pendingBarrier?.trackId == track.id && pendingBarrier?.ready == false) {
                            pendingBarrier = null
                        }
                        return@launch
                    }
                    val readyPending =
                        pendingBarrier?.takeIf { it.trackId == track.id && it.generation == generation && !it.ready }
                            ?: return@launch
                    pendingBarrier = readyPending.copy(ready = true)
                    playback.setPlayingFromRemote(false)
                    send(MessageTypes.BUFFER_READY, BufferReadyPayload(track.id, latestTrackRevision))
                    startBarrierTimeout(track.id)
                } finally {
                    if (sameTrackChangeJob === coroutineContext[Job]) sameTrackChangeJob = null
                }
            }
        sameTrackChangeJob = job
        job.start()
    }

    private suspend fun awaitReady(
        trackId: String,
        superseded: () -> Boolean = { false },
    ): Boolean =
        withTimeoutOrNull(READY_TIMEOUT_MS.milliseconds) {
            while (
                playback.currentSong.value?.id != trackId ||
                playback.readiness.value != PlaybackReadiness.READY
            ) {
                if (superseded() || playback.readiness.value == PlaybackReadiness.FAILED) return@withTimeoutOrNull false
                delay(50.milliseconds)
            }
            true
        } == true

    private suspend fun recoverFromLoadFailure(trackId: String) {
        if (loadingTrackId != trackId && pendingBarrier?.trackId != trackId) return
        playback.setPlayingFromRemote(false)
        _failedRoomTrack.value = _roomState.value?.currentTrack?.takeIf { it.id == trackId }
        emitFailure(ListenTogetherText.TRACK_LOAD_FAILED)
        pendingBarrier = null
        loadingTrackId = null
        loadingQueue = null
        pendingCanonicalQueue = null
        if (_role.value == ListenTogetherRoomRole.HOST) return awaitHostPlayback()
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob =
            scope.launch {
                delay(1_000.milliseconds)
                if (_role.value == ListenTogetherRoomRole.GUEST && _isInRoom.value) requestSync()
            }
    }

    private fun startBarrierTimeout(trackId: String) {
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob =
            scope.launch {
                delay(BARRIER_TIMEOUT_MS.milliseconds)
                if (pendingBarrier?.trackId == trackId) {
                    pendingBarrier = null
                    requestSync()
                }
            }
    }

    private suspend fun completeBarrier(trackId: String) {
        val pending = pendingBarrier?.takeIf { it.trackId == trackId && it.generation == playbackGeneration && it.ready }
        if (pending == null) return
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob = null
        pendingBarrier = null
        if (pending.playing) {
            playInSync(pending.position, pending.effectiveAtServerTime) // PeekMusic
        } else {
            cancelDrift()
            playback.seekToFromRemote(adjustedPosition(pending.position, pending.effectiveAtServerTime, false))
            playback.setPlayingFromRemote(false)
        }
    }

    private suspend fun applyCanonicalQueue(queue: List<TrackInfo>) {
        val canonical = canonicalUpcomingQueue(queue)
        // An idle room has no loaded track, so the guest loading guard would defer the clear forever
        // and leave a queue from an earlier session saved on disk. Handle that confirmed clear first.
        if (clearIdleGuestQueue(canonical)) return
        if (loadingTrackId != null || (_role.value == ListenTogetherRoomRole.GUEST && !hasLoadedRoomTrack)) {
            pendingCanonicalQueue = canonical.takeIf { it != loadingQueue }
            return
        }
        val currentId = playback.currentSong.value?.id
        val snapshot = playback.currentQueueSnapshot()
        val currentQueue = snapshot.displayedItems
        val currentIndex =
            snapshot.currentIndex.takeIf { it in currentQueue.indices && currentQueue[it].id == currentId }
                ?: currentQueue.indexOfFirst { it.id == currentId }
        val localUpcoming = if (currentId == null) currentQueue else currentQueue.drop(currentIndex + 1)
        val published = lastQueueSnapshot
        val target =
            if (_role.value == ListenTogetherRoomRole.HOST && published != null && currentUpcomingTrackInfo() != published) {
                reconcileHostQueue(published, currentUpcomingTrackInfo(), canonical)
            } else {
                canonical
            }
        val localById = localUpcoming.groupBy { it.id }.mapValues { (_, songs) -> ArrayDeque(songs) }
        val merged = target.map { track -> track.mergeInto(localById[track.id]?.removeFirstOrNull()) }
        // An idle room with no playable tracks is an explicit clear even when the live queue is already empty;
        // a queue saved from an earlier session must not survive it.
        if (merged != localUpcoming || (merged.isEmpty() && currentId == null)) {
            playback.replaceUpcomingQueueFromRemote(merged)
        }
        if (!hostPlaybackReady) playback.setQueueTitleFromRemote(_roomState.value?.queueTitle)
        if (_role.value == ListenTogetherRoomRole.HOST) {
            lastQueueSnapshot = canonical
        }
    }

    private suspend fun clearIdleGuestQueue(queue: List<TrackInfo>): Boolean {
        if (_role.value != ListenTogetherRoomRole.GUEST || queue.isNotEmpty()) return false
        if (loadingTrackId != null || _roomState.value?.currentTrack != null) return false
        // Always issue the clear: the platform call also removes persisted state when nothing is loaded,
        // so a queue saved by an earlier session cannot come back after a restart.
        playback.replaceUpcomingQueueFromRemote(emptyList())
        playback.setQueueTitleFromRemote(_roomState.value?.queueTitle)
        return true
    }

    private suspend fun applyPendingCanonicalQueue() {
        val pending = pendingCanonicalQueue ?: return
        pendingCanonicalQueue = null
        applyCanonicalQueue(pending)
    }

    private fun hasOlderRevisionTimestamp(
        revision: Long,
        timestamp: Long?,
    ): Boolean {
        val state = _roomState.value ?: return false
        return revision > 0L && revision == state.revision && timestamp != null && timestamp < state.lastUpdate
    }

    private suspend fun syncPosition(
        position: Long,
        effectiveAtServerTime: Long?,
        playing: Boolean,
    ) {
        val target = adjustedPosition(position, effectiveAtServerTime, playing)
        when (
            val correction =
                driftCorrection(
                    playback.currentPositionMs(),
                    target,
                    playing,
                    effectiveAtServerTime != null && serverClock.serverTimeNow() != null,
                    settling = _peekRoomKind.value != PeekRoomKind.CLASSIC && peekStart.settling, // PeekMusic
                )
        ) {
            DriftCorrection.None -> {
                cancelDrift()
            }

            is DriftCorrection.Seek -> {
                cancelDrift()
                playback.seekToFromRemote(correction.positionMs)
            }

            is DriftCorrection.Soft -> {
                startDrift(position, effectiveAtServerTime ?: return, correction)
            }
        }
    }

    /** PeekMusic: plays along with the host. In PeekParty a start aims at where the host is once it is heard. */
    private suspend fun playInSync(
        position: Long?,
        effectiveAt: Long?,
    ) {
        val starting =
            _peekRoomKind.value != PeekRoomKind.CLASSIC && !playback.playing.value && !peekOwnPause.paused.value &&
                !peekStart.justStarted
        if (!starting || position == null || effectiveAt == null || serverClock.serverTimeNow() == null) {
            position?.let { syncPosition(it, effectiveAt, true) }
            playback.setPlayingFromRemote(true)
            return
        }
        cancelDrift()
        playback.seekToFromRemote(adjustedPosition(position, effectiveAt, true) + peekStart.leadMs(preloaded = false))
        playback.setPlayingFromRemote(true)
        settleStart(preloaded = false)
    }

    /** PeekMusic: measures how well a start met the host, for this song and for the next start. */
    private fun settleStart(preloaded: Boolean) {
        peekStart.onStart(preloaded)
        val generation = playbackGeneration
        peekStartJob?.cancel()
        peekStartJob =
            scope.launch {
                delay(PeekStartSync.MEASURE_AFTER_MS.milliseconds)
                val room = _roomState.value ?: return@launch
                if (generation != playbackGeneration || _role.value != ListenTogetherRoomRole.GUEST || loadingTrackId != null) return@launch
                if (!room.isPlaying || !playback.playing.value || !hasLoadedRoomTrack || serverClock.serverTimeNow() == null) return@launch
                peekStart.learn(adjustedPosition(room.position, room.lastUpdate, true) - playback.currentPositionMs())
                syncPosition(room.position, room.lastUpdate, true)
            }
    }

    /** PeekMusic: a guest in PeekParty has the next song ready, so it starts right with the host's instead of loading first. */
    private suspend fun startPreloadedSong(
        track: TrackInfo,
        payload: PlaybackActionPayload,
    ): Boolean {
        if (_peekRoomKind.value == PeekRoomKind.CLASSIC || loadingTrackId != null) return false
        // Without a gap between two songs the player may have moved on by itself already.
        val alreadyOn = playback.currentSong.value?.id == track.id
        if (alreadyOn && playback.readiness.value != PlaybackReadiness.READY) return false
        if (!alreadyOn) {
            val position = adjustedPosition(payload.position ?: 0L, payload.serverTime, true) + peekStart.leadMs(preloaded = true)
            if (!playback.startPreloadedFromRemote(track.id, position, _peekCrossfadeMs.value)) return false
        }
        cancelRemotePlayback()
        _failedRoomTrack.value = null
        val generation = playbackGeneration
        loadingTrackId = track.id
        pendingCanonicalQueue = canonicalUpcomingQueue(_roomState.value?.queue.orEmpty())
        remotePlaybackJob =
            scope.launch {
                val ready =
                    withTimeoutOrNull(PRELOADED_START_TIMEOUT_MS.milliseconds) {
                        awaitReady(track.id) { generation != playbackGeneration }
                    } == true
                if (generation != playbackGeneration) return@launch
                val room = _roomState.value
                loadingTrackId = null
                if (!ready) {
                    startRemotePlayback(track, room?.queue.orEmpty(), room?.position ?: 0L, false, room?.lastUpdate, barrier = true)
                    return@launch
                }
                applyPendingCanonicalQueue()
                settleStart(preloaded = true)
                if (room?.isPlaying == true) playInSync(room.position, room.lastUpdate)
            }
        return true
    }

    private fun adjustedPosition(
        position: Long,
        effectiveAtServerTime: Long?,
        playing: Boolean,
    ): Long = serverClock.positionAt(position, effectiveAtServerTime, playing, playback.durationMs.value)

    private fun startDrift(
        anchor: Long,
        effectiveAt: Long,
        correction: DriftCorrection.Soft,
    ) {
        // A newer anchor or direction replaces the running correction; the old job's cleanup sees the
        // generation change and leaves the new speed alone.
        driftJob?.cancel()
        val generation = ++driftGeneration
        driftJob =
            scope.launch {
                try {
                    playback.setPlaybackSpeedFromRemote(correction.speed)
                    val deadline = monotonicClockMs() + correction.durationMs
                    while (monotonicClockMs() < deadline) {
                        val drift = adjustedPosition(anchor, effectiveAt, true) - playback.currentPositionMs()
                        if (abs(drift) < 50L || (drift > 0) != (correction.speed > 1f)) break
                        delay(100.milliseconds)
                    }
                } finally {
                    if (generation == driftGeneration) {
                        playback.setPlaybackSpeedFromRemote(1f)
                        driftJob = null
                    }
                }
            }
    }

    private fun cancelDrift() {
        if (driftJob == null) return
        val generation = ++driftGeneration
        driftJob?.cancel()
        driftJob = null
        scope.launch {
            if (generation == driftGeneration) playback.setPlaybackSpeedFromRemote(1f)
        }
    }

    internal fun setGuestRoomStateForTesting(inRoom: Boolean = true) {
        _role.value = ListenTogetherRoomRole.GUEST
        _isInRoom.value = inRoom
    }

    internal suspend fun applyHostVolume(volume: Float?) {
        if (!_syncHostVolume.value || _role.value != ListenTogetherRoomRole.GUEST || !_isInRoom.value) return
        if (playback.volume.value <= 0.01f) return
        playback.setVolumeFromRemote(volume?.coerceIn(0f, 1f) ?: return)
    }

    private fun updatePendingBarrier(
        payload: PlaybackActionPayload,
        playing: Boolean? = null,
    ): Boolean =
        updatePendingBarrier(
            trackId = payload.trackId ?: playback.currentSong.value?.id,
            position = payload.position,
            effectiveAtServerTime = payload.serverTime,
            playing = playing,
        )

    private fun updatePendingBarrier(
        trackId: String?,
        position: Long?,
        effectiveAtServerTime: Long?,
        playing: Boolean?,
    ): Boolean {
        val pending = pendingBarrier ?: return false
        val activeTrackId = playback.currentSong.value?.id ?: loadingTrackId
        if (pending.trackId != trackId || (activeTrackId != null && activeTrackId != pending.trackId)) return false
        pendingBarrier =
            pending.copy(
                position = position ?: pending.position,
                effectiveAtServerTime = effectiveAtServerTime ?: pending.effectiveAtServerTime,
                playing = playing ?: pending.playing,
            )
        return true
    }

    private fun cancelSameTrackChange() {
        sameTrackChangeGeneration++
        sameTrackChangeJob?.cancel()
        sameTrackChangeJob = null
        if (pendingBarrier?.ready == false) pendingBarrier = null
    }

    private fun cancelRemotePlayback(keepHostSelection: Boolean = false) {
        remotePlaybackJob?.cancel()
        cancelSameTrackChange()
        cancelDrift()
        remotePlaybackJob = null
        readinessRecoveryJob?.cancel()
        readinessRecoveryJob = null
        ++playbackGeneration
        if (!keepHostSelection) handoffSelection = null
        loadingTrackId = null
        loadingQueue = null
        pendingCanonicalQueue = null
        pendingBarrier = null
        applyingRemoteState = false
    }

    private fun markRoomActive() {
        _isInRoom.value = true
        scope.launch { playback.setPlaybackSpeedFromRemote(1f) }
    }

    private fun cleanupRoom(clearSession: Boolean) {
        if (clearSession) {
            sessionToken = null
            restoredRoomCode = null
            sessionStartedAt = 0L
            _persistedRoomSession.value = false
        }
        val wasInRoom = _isInRoom.value
        clearRoomRequest()
        reconnectJob?.cancel()
        reconnectJob = null
        cancelRemotePlayback()
        activeQueueImport.getAndUpdate { null }?.job?.cancel()
        cancelDrift()
        _roomState.value = null
        _peekRoomKind.value = PeekRoomKind.CLASSIC
        peekQueue.clear()
        peekSkip.onPartyState(voting = false)
        _peekCrossfadeMs.value = 0L
        peekStartJob?.cancel()
        peekOwnPause.end()
        _peekHostNote.value = null
        peekLastLeft = null
        hostPlaybackReady = false
        _role.value = ListenTogetherRoomRole.NONE
        _userId.value = null
        authenticatedConnectionGeneration = -1L
        _roomAuthenticated.value = false
        _isInRoom.value = false
        _joinRequestPending.value = false
        _joinRequestSubmitted.value = false
        _pendingJoinRequests.value = emptyList()
        synchronized(participationLock) { autoApprovingSuggestions.clear() }
        _pendingSuggestions.value = emptyList()
        _submittedSuggestions.value = emptyMap()
        synchronized(participationLock) {
            outgoingSuggestions.clear()
            suggestionRequests.clear()
            suggestionDecisionRequests.clear()
        }
        _failedRoomTrack.value = null
        _pendingQueueImport.value = null
        reconnectAttempts = 0
        sessionReconnectRejected = false
        resetHostObservation()
        revisionFilter.reset()
        serverClock.reset()
        if (wasInRoom) {
            scope.launch {
                playback.setPlaybackSpeedFromRemote(Settings.shared.playbackSpeed.coerceIn(0.5f, 2f))
            }
        }
        if (clearSession && sessionPersistenceEnabled) {
            if (Settings.shared.credentialsPending) sessionClearedWhileLocked = true
            Settings.shared.listenTogetherDesktopSession = ""
        }
        if (clearSession) disconnectIfIdle()
    }

    private fun clearRoomRequest() {
        synchronized(participationLock) {
            roomRequestTimeoutJob?.cancel()
            roomRequestTimeoutJob = null
            pendingAction = null
            _joinRequestPending.value = false
            _joinRequestSubmitted.value = false
            awaitingRoomResponse = false
            _roomRequestPending.value = false
            requestedRoomCode = null
            ++roomRequestGeneration
        }
    }

    private fun claimRoomRequest(): Boolean =
        synchronized(participationLock) {
            if (!hasPendingRoomRequest) {
                false
            } else {
                roomRequestTimeoutJob?.cancel()
                roomRequestTimeoutJob = null
                pendingAction = null
                _joinRequestPending.value = false
                _joinRequestSubmitted.value = false
                _roomRequestPending.value = false
                awaitingRoomResponse = false
                requestedRoomCode = null
                ++roomRequestGeneration
                true
            }
        }

    private fun launchPlaybackAction(payload: PlaybackActionPayload) {
        scope.launch { sendPlaybackAction(payload) }
    }

    private suspend fun sendPlaybackAction(payload: PlaybackActionPayload): Boolean {
        if (socket == null || authenticatedConnectionGeneration != connectionGeneration) return false
        if (ProtocolFeatures.ORIGIN_TAG !in serverFeatures &&
            payload.action == PlaybackActions.SYNC_QUEUE
        ) {
            synchronized(participationLock) {
                pendingHostQueues.addLast(payload.queue.orEmpty())
                if (pendingHostQueues.size > MAX_TRACKED_REQUESTS) pendingHostQueues.removeFirst()
            }
        }
        return send(
            MessageTypes.PLAYBACK_ACTION,
            payload.copy(capturedAtServerTime = payload.capturedAtServerTime ?: serverClock.serverTimeNow()),
        )
    }

    private fun launchSend(
        type: String,
        payload: Any? = null,
        onDelivered: () -> Unit = {},
    ) {
        if (socket == null || authenticatedConnectionGeneration != connectionGeneration) return
        val generation = connectionGeneration
        scope.launch {
            if (generation == connectionGeneration && send(type, payload) && generation == connectionGeneration) onDelivered()
        }
    }

    private suspend fun closeTransport(
        session: DefaultClientWebSocketSession?,
        connection: Job?,
        closeMessage: String?,
    ) {
        if (session != null) {
            val closedCleanly =
                closeMessage?.let { message ->
                    withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) {
                        runCatching { session.close(CloseReason(CloseReason.Codes.NORMAL, message)) }.isSuccess
                    }
                } == true
            if (!closedCleanly) session.cancel()
        }
        withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) { connection?.cancelAndJoin() }
    }

    private suspend fun encode(
        type: String,
        payload: Any?,
        requestId: Long = 0L,
        compressionEnabled: Boolean = codec.compressionEnabled,
    ): ByteArray =
        withContext(codecDispatcher) {
            // PeekMusic: the wrapper also encodes PeekParty friend messages
            PeekFriendsCodec(
                createListenTogetherMessageCodec(),
            ).apply { this.compressionEnabled = compressionEnabled }.encode(type, payload, requestId)
        }

    private suspend fun send(
        type: String,
        payload: Any? = null,
    ): Boolean {
        val session = socket ?: return false
        val generation = connectionGeneration
        val compressionEnabled = codec.compressionEnabled
        val requestId = if (ProtocolFeatures.REQUEST_ID in serverFeatures) trackRequest(type) else 0L
        if (requestId != 0L && payload is SuggestTrackPayload) {
            synchronized(participationLock) { suggestionRequests[requestId] = payload.trackInfo.id }
        }
        val decisionId =
            when (payload) {
                is ApproveSuggestionPayload -> payload.suggestionId
                is RejectSuggestionPayload -> payload.suggestionId
                else -> null
            }
        if (requestId != 0L && decisionId != null) {
            synchronized(participationLock) { suggestionDecisionRequests[requestId] = decisionId }
        }
        val message =
            encodeMutex.withLock {
                if (generation != connectionGeneration || socket !== session) return false
                val bytes =
                    try {
                        encode(type, payload, requestId, compressionEnabled)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        log(ListenTogetherLogLevel.ERROR, "Protocol encoding failed")
                        return false
                    }
                if (generation != connectionGeneration || socket !== session) return false
                OutgoingMessage(session, bytes).also {
                    if (outgoing.trySend(it).isFailure) {
                        log(ListenTogetherLogLevel.ERROR, "Outgoing queue full")
                        socket = null
                        session.cancel()
                        return false
                    }
                }
            }
        val delivered =
            withTimeoutOrNull(SEND_TIMEOUT_MS.milliseconds) {
                message.delivered.await()
            } == true
        if (!delivered && socket === session) {
            socket = null
            session.cancel()
        }
        return delivered
    }

    private fun trackRequest(type: String): Long =
        synchronized(participationLock) {
            val id = ++requestSequence
            requestTypes[id] = type
            if (requestTypes.size > MAX_TRACKED_REQUESTS) {
                val oldest = requestTypes.keys.first()
                requestTypes.remove(oldest)
                suggestionRequests.remove(oldest)
                suggestionDecisionRequests.remove(oldest)
            }
            id
        }

    private fun takeRequestType(requestId: Long): String? =
        if (requestId == 0L) null else synchronized(participationLock) { requestTypes.remove(requestId) }

    private fun isBackgroundRequestError(
        requestType: String?,
        error: ErrorPayload,
    ): Boolean = requestType in BACKGROUND_REQUEST_TYPES && error.code != "queue_too_large"

    private fun resetHostObservation(clearPendingQueues: Boolean = true) {
        if (clearPendingQueues) synchronized(participationLock) { pendingHostQueues.clear() }
        lastTrackId = null
        lastTrackInstanceId = null
        lastPlaying = null
        lastPositionBucket = null
        lastQueueSnapshot = null
        lastQueueTitle = null
        lastVolume = null
    }

    private fun persistSession() {
        if (!sessionPersistenceEnabled) return
        val token = sessionToken ?: return
        val roomCode = restoredRoomCode ?: return
        Settings.shared.listenTogetherDesktopSession =
            listOf(
                token,
                roomCode,
                _username.value,
                hostPlaybackReady.toString(),
                sessionStartedAt.toString(),
                _serverUrl.value,
            ).joinToString(SESSION_SEPARATOR)
    }

    private fun restoreSession() {
        val fields = Settings.shared.listenTogetherDesktopSession.split(SESSION_SEPARATOR)
        if (fields.size != 6) return
        val restoredUrl = fields[5].takeIf(::isAllowedListenTogetherServerUrl) ?: return
        sessionToken = fields[0].takeIf { it.isNotBlank() }
        restoredRoomCode = fields[1].takeIf { it.isNotBlank() }
        _persistedRoomSession.value = !sessionToken.isNullOrBlank() && !restoredRoomCode.isNullOrBlank()
        if (sessionToken == null || restoredRoomCode == null) {
            sessionToken = null
            restoredRoomCode = null
            _persistedRoomSession.value = false
            return
        }
        if (_username.value.isBlank()) _username.value = fields[2]
        hostPlaybackReady = fields[3].toBoolean()
        sessionStartedAt = fields[4].toLongOrNull() ?: 0L
        _serverUrl.value = restoredUrl
    }

    private fun emitNotice(key: ListenTogetherText) {
        if (!peekSilentRoom) _events.tryEmit(ListenTogetherEvent.Notice(key))
        log(ListenTogetherLogLevel.INFO, presentationText.text(key))
    }

    private fun emitFailure(
        key: ListenTogetherText,
        reason: String? = null,
    ) {
        if (!peekSilentRoom) _events.tryEmit(ListenTogetherEvent.Failure(key, reason))
        log(ListenTogetherLogLevel.ERROR, reason?.let { "${presentationText.text(key)}: $it" } ?: presentationText.text(key))
    }

    private fun log(
        level: ListenTogetherLogLevel,
        message: String,
    ) {
        val entry = ListenTogetherLogEntry(timestampFormatter(wallClockMs()), level, message)
        _logs.value = (_logs.value + entry).takeLast(MAX_LOG_ENTRIES)
        logger.log(level, message)
    }

    private fun SongItem.toTrackInfo(): TrackInfo =
        TrackInfo(
            id = id,
            title = title,
            artist = artists.joinToString(", ") { it.name },
            album = album?.name,
            duration = (duration ?: 0L) * 1_000L,
            thumbnail = thumbnail,
        )

    private fun TrackInfo.toSongItem(): SongItem = trackInfoToSongItem(omitNonPositiveDuration = true)

    private fun customServerMetadata(): Map<String, ListenTogetherServerMetadata> =
        runCatching { Json.decodeFromString<Map<String, ListenTogetherServerMetadata>>(Settings.shared.listenTogetherServerMetadata) }
            .getOrDefault(emptyMap())

    private fun buildServers(): List<ListenTogetherServer> {
        val metadata = customServerMetadata()
        return listOf(
            ListenTogetherServer(
                PeekFork.LISTEN_TOGETHER_SERVER_NAME,
                DEFAULT_SERVER_URL,
                PeekFork.LISTEN_TOGETHER_SERVER_LOCATION,
                PeekFork.LISTEN_TOGETHER_SERVER_OPERATOR,
            ),
        ) +
            parseSet(Settings.shared.listenTogetherCustomServers)
                .filter(::isAllowedListenTogetherServerUrl)
                .filterNot { it == DEFAULT_SERVER_URL }
                .map { url ->
                    val entry = metadata[url]
                    ListenTogetherServer(entry?.name, url, Res.string.listen_together_location_custom, entry?.operator, isCustom = true)
                }
    }

    private fun sanitizeRoomCode(value: String): String = value.filter { it.isLetterOrDigit() }.take(8).uppercase()

    private fun parseSet(raw: String): Set<String> =
        raw
            .split(LIST_SEPARATOR)
            .map(String::trim)
            .filter(String::isNotBlank)
            .toSet()

    private fun persistSet(values: Set<String>): String = values.sorted().joinToString(LIST_SEPARATOR)
}

internal fun ListenTogetherMessageCodec.decodeServerCapabilities(data: ByteArray): ServerCapabilities? {
    val (type, payloadBytes) = decode(data)
    if (type != MessageTypes.SERVER_CAPABILITIES) return null
    return decodePayload(type, payloadBytes) as? ServerCapabilities
}

/** Exception chain for the shareable connection log, e.g. "SSLHandshakeException: ... <- EOFException: ...". */
internal fun transportFailureSummary(error: Throwable): String =
    redactDiagnosticText(
        generateSequence(error) { current -> current.cause?.takeUnless { it === current } }
            .take(4)
            .joinToString(" <- ") { current ->
                val type = current::class.simpleName ?: "Throwable"
                current.message?.let { "$type: $it" } ?: type
            },
    )
