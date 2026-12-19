/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.desktop.peek

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.utils.ComposeTrayManager
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.peek.PeekLyricsLine
import com.metrolist.shared.settings.Settings

/**
 * PeekMusic's Peek in the desktop full player, in place of upstream's ActiveLyricsLine: the same line as on Android
 * (adlibs, gap ring, loading and missing states), hidden while the lyrics panel shows the full text. A tap opens the panel.
 * In the miniplayer it stays visible and a tap brings the main window back with the panel open.
 */
@Composable
internal fun DesktopPeekLyricsLine(
    textColor: Color,
    modifier: Modifier = Modifier,
    withBackground: Boolean = false,
    onOpenCaptionsMenu: (() -> Unit)? = null,
    inMiniplayer: Boolean = false,
) {
    val currentTrack = PlayerState.currentTrack
    val isPodcast = currentTrack?.isPodcast == true
    val showPeek = if (isPodcast) Settings.shared.peekPodcastCaptionsEnabled else Settings.shared.showLyricsOnPlayer
    LaunchedEffect(showPeek, currentTrack?.id, isPodcast, Settings.shared.lyricsProviderOrder, Settings.shared.lyricsEnabledProviders) {
        if (showPeek && currentTrack != null) LyricsState.fetchLyrics(currentTrack)
    }
    val castState by PlayerState.castManager.state.collectAsState()
    val openPanel = {
        if (inMiniplayer) ComposeTrayManager.showWindow()
        if (!UiState.showLyricsDrawer) LyricsState.toggleLyricsDrawer()
    }
    val onTap = if (isPodcast) ({ onOpenCaptionsMenu?.invoke() ?: Unit }) else openPanel
    val isMatchingTrack = currentTrack?.id != null && currentTrack.id == LyricsState.currentLyricsSongId
    PeekLyricsLine(
        positionFlow = PlayerState.playbackPosition,
        positionReader = PlayerState::currentMediaPositionMs,
        playbackSpeed =
            PlayerState.player.playbackSpeed
                .collectAsState()
                .value,
        lyrics = if (isMatchingTrack) LyricsState.currentLyricsEntries else emptyList(),
        songId = currentTrack?.id,
        timingOffsetMs = if (isMatchingTrack) LyricsState.currentLyricsOffsetMs else 0,
        isPlaying = PlayerState.isPlaying,
        isLoading = LyricsState.isLyricsLoading,
        textColor = textColor,
        isCasting = castState.isConnected,
        onShowLyrics = onTap,
        onReload = { currentTrack?.let { LyricsState.fetchLyrics(it, skipCache = true) } },
        onSearchLyrics = onTap,
        modifier = modifier,
        matchesPlayback = inMiniplayer || ((isPodcast || !UiState.showLyricsDrawer) && !UiState.videoFullscreenObscuresPlayer),
        withBackground = withBackground,
        isPodcast = isPodcast,
    )
}
