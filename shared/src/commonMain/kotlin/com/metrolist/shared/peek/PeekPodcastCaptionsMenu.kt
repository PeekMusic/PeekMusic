/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class)

package com.metrolist.shared.peek

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_podcast_captions
import com.metrolist.shared.generated.resources.peek_podcast_captions_language
import com.metrolist.shared.generated.resources.peek_podcast_captions_unavailable
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.ExpressiveSwitch
import com.metrolist.shared.ui.components.Material3MenuGroup
import com.metrolist.shared.ui.components.Material3MenuItemData
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.player.LocalPlayerPlatform
import com.metrolist.shared.ui.utils.verticalScrollWithDrag
import com.metrolist.shared.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource

/**
 * Simplified subtitle sheet for podcasts: only an on/off toggle and the episode's YouTube caption languages, without
 * music-lyrics features such as Peek/Lyrics switching, sources, offset or translation.
 */
@Composable
internal fun PeekPodcastCaptionsSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val song = uiState.currentSong ?: return onDismiss()
    LaunchedEffect(song.id) { viewModel.loadPodcastCaptionTracks(song.id) }
    var captionsEnabled by remember(song.id) { mutableStateOf(Settings.shared.peekPodcastCaptionsEnabled) }

    fun setCaptionsEnabled(enabled: Boolean) {
        captionsEnabled = enabled
        Settings.shared.peekPodcastCaptionsEnabled = enabled
        if (enabled) viewModel.loadPodcastCaptions(song.id)
    }

    LocalPlayerPlatform.current.ModalSheet(
        onDismissRequest = onDismiss,
        sheetMaxWidth = BottomSheetDefaults.SheetMaxWidth,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .verticalScrollWithDrag(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Material3MenuGroup(
                items =
                    listOf(
                        Material3MenuItemData(
                            title = { Text(stringResource(Res.string.peek_podcast_captions)) },
                            icon = { Icon(MetrolistIcons.Filled.ClosedCaption, contentDescription = null) },
                            onClick = { setCaptionsEnabled(!captionsEnabled) },
                            trailingContent = {
                                ExpressiveSwitch(
                                    checked = captionsEnabled,
                                    onCheckedChange = ::setCaptionsEnabled,
                                )
                            },
                        ),
                    ),
            )

            Text(
                text = stringResource(Res.string.peek_podcast_captions_language),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            when {
                uiState.isPodcastCaptionTracksLoading && uiState.podcastCaptionTracks.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }

                uiState.podcastCaptionTracks.isEmpty() -> {
                    Text(
                        text = stringResource(Res.string.peek_podcast_captions_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                }

                else -> {
                    Material3MenuGroup(
                        items =
                            uiState.podcastCaptionTracks.map { track ->
                                val selected = captionsEnabled && track.vssId == uiState.selectedPodcastCaptionTrackVssId
                                Material3MenuItemData(
                                    title = { Text(track.name) },
                                    onClick = {
                                        captionsEnabled = true
                                        viewModel.selectPodcastCaptionTrack(song.id, track)
                                        onDismiss()
                                    },
                                    trailingContent =
                                        if (selected) {
                                            {
                                                Icon(
                                                    imageVector = MetrolistIcons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                )
                            },
                    )
                }
            }
        }
    }
}
