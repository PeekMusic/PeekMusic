package com.metrolist.desktop.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.shared.peek.PeekSubtitleOverlay

// PeekMusic: same look and timing as the Peek, so this only passes the player state on.
@Composable
fun SubtitleOverlay(
    offset: IntOffset,
    onOffsetChange: (IntOffset) -> Unit,
    isCasting: Boolean,
    isBuffering: Boolean,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 120.dp,
) {
    PeekSubtitleOverlay(
        positionFlow = PlayerState.playbackPosition,
        positionReader = PlayerState::currentMediaPositionMs,
        playbackSpeed =
            PlayerState.player.playbackSpeed
                .collectAsState()
                .value,
        lyrics = LyricsState.currentLyricsEntries,
        songId = PlayerState.currentTrack?.id,
        timingOffsetMs = LyricsState.currentLyricsOffsetMs,
        isPlaying = PlayerState.isPlaying,
        isCasting = isCasting,
        isBuffering = isBuffering,
        offset = offset,
        onOffsetChange = onOffsetChange,
        modifier = modifier,
        bottomPadding = bottomPadding,
        maxWidth = 800.dp,
    )
}
