/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.ListenTogetherPlayback
import com.metrolist.shared.listentogether.PlaybackReadiness
import com.metrolist.shared.listentogether.network.RoomState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import kotlin.time.Duration.Companion.seconds

/** Why no music plays although a song is on. */
enum class PeekPause {
    NONE,

    /** The user paused only this device, the others go on. */
    HERE,

    /** The host paused for everyone. */
    BY_HOST,
}

/** This user became the host of a party. */
data class PeekHostNote(
    /** Empty when unknown. */
    val previousHost: String,
    /** False when the previous host handed over and stays. */
    val left: Boolean,
)

/** The player of someone who can pause just this device: until that ends, it stands still and only takes the room's next songs. */
internal class PeekOwnPause(
    private val player: ListenTogetherPlayback,
) : ListenTogetherPlayback by player {
    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    suspend fun pause() {
        _paused.value = true
        player.setPlayingFromRemote(false)
    }

    fun end() {
        _paused.value = false
    }

    override suspend fun setPlayingFromRemote(playing: Boolean) = player.setPlayingFromRemote(playing && !_paused.value)

    /** The host's position arrives every few seconds and would make the lyrics jump. Back to live asks for it again. */
    override suspend fun seekToFromRemote(positionMs: Long) {
        if (!_paused.value) player.seekToFromRemote(positionMs)
    }

    override suspend fun startPreloadedFromRemote(
        trackId: String,
        positionMs: Long,
        crossfadeMs: Long,
    ): Boolean =
        if (_paused.value) {
            player.startPreloadedFromRemote(trackId, positionMs = 0L, crossfadeMs = 0L)
        } else {
            player.startPreloadedFromRemote(trackId, positionMs, crossfadeMs)
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun peekPause(
    pausedHere: Flow<Boolean>,
    room: Flow<RoomState?>,
    kind: Flow<PeekRoomKind>,
    readiness: Flow<PlaybackReadiness>,
): Flow<PeekPause> =
    combine(pausedHere, room, kind, readiness) { here, state, roomKind, ready ->
        when {
            state == null || roomKind == PeekRoomKind.CLASSIC -> PeekPause.NONE
            here -> PeekPause.HERE
            ready == PlaybackReadiness.READY && state.isPausedInSong -> PeekPause.BY_HOST
            else -> PeekPause.NONE
        }
    }.distinctUntilChanged().transformLatest { pause ->
        if (pause == PeekPause.BY_HOST) {
            // Between two songs a room is paused for a moment too.
            emit(PeekPause.NONE)
            delay(PAUSED_AFTER)
        }
        emit(pause)
    }

private val RoomState.isPausedInSong: Boolean
    get() {
        val track = currentTrack ?: return false
        return !isPlaying && (track.duration <= 0L || position < track.duration - SONG_END_MS)
    }

private val PAUSED_AFTER = 1.5.seconds
private const val SONG_END_MS = 2_000L
