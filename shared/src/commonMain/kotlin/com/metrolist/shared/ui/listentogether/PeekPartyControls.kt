/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.loading
import com.metrolist.shared.generated.resources.next
import com.metrolist.shared.generated.resources.pause
import com.metrolist.shared.generated.resources.peek_party_back_to_live
import com.metrolist.shared.generated.resources.peek_party_paused
import com.metrolist.shared.generated.resources.peek_party_skip_unvote
import com.metrolist.shared.generated.resources.peek_party_skip_vote
import com.metrolist.shared.generated.resources.play
import com.metrolist.shared.generated.resources.previous
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.peek.party.PeekPause
import com.metrolist.shared.peek.party.PeekRoomKind
import com.metrolist.shared.peek.party.PeekSkipVotes
import com.metrolist.shared.ui.components.playerAccentContainerColor
import com.metrolist.shared.ui.components.playerControlBlend
import com.metrolist.shared.ui.components.playerControlContentColor
import com.metrolist.shared.ui.components.playerInactiveControlContainerColor
import com.metrolist.shared.ui.components.playerOnAccentContentColor
import com.metrolist.shared.ui.haptics.HapticEvent
import com.metrolist.shared.ui.haptics.rememberMetrolistHaptics
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.tv.tvFocusHighlight
import org.jetbrains.compose.resources.stringResource

private val PEEK_SIDE_BUTTON_WIDTH = 64.dp
private val PEEK_SIDE_BUTTON_MAX_WIDTH = 88.dp
private val PEEK_COMPACT_HEIGHT = 48.dp

/** The room whose controls replace the player's own: a party, or whoever the user listens in on. */
@Composable
fun peekControlsRoom(): ListenTogetherManager? {
    val party = LocalPeekParty.current ?: return null
    val room by party.rooms.collectAsState()
    val manager = room ?: return null
    val inRoom by manager.isInRoom.collectAsState()
    val kind by manager.peekRoomKind.collectAsState()
    val role by manager.role.collectAsState()
    val listeningIn = kind == PeekRoomKind.LISTEN && role == ListenTogetherRoomRole.GUEST
    return manager.takeIf { inRoom && (kind == PeekRoomKind.PARTY || listeningIn) }
}

/** Whether the user is in a party, as its host or as a guest. Listening in does not count. */
@Composable
fun peekIsInParty(): Boolean = peekControlsRoom()?.run { peekRoomKind.collectAsState().value == PeekRoomKind.PARTY } == true

/** The votes for the current song; null where nobody votes on skipping. */
@Composable
internal fun peekSkipVotes(manager: ListenTogetherManager): PeekSkipVotes? {
    val votes by manager.peekSkipVotes.collectAsState()
    val room by manager.roomState.collectAsState()
    return votes?.let { if (it.trackId == room?.currentTrack?.id) it else PeekSkipVotes() }
}

/** The player's buttons in a party: the host goes back and skips, everyone else votes to skip and pauses just their device. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeekPartyControls(
    manager: ListenTogetherManager,
    isPlaying: Boolean,
    isLoading: Boolean,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
    playPauseFocusRequester: FocusRequester? = null,
) {
    val haptics = rememberMetrolistHaptics()
    val kind by manager.peekRoomKind.collectAsState()
    val role by manager.role.collectAsState()
    val userId by manager.userId.collectAsState()
    val pause by manager.peekPause.collectAsState()
    val votes = peekSkipVotes(manager)
    val isHost = role == ListenTogetherRoomRole.HOST

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        if (kind == PeekRoomKind.PARTY) {
            PeekSideButton(
                description = stringResource(Res.string.previous),
                height = height,
                enabled = isHost,
                onClick = {
                    haptics.perform(HapticEvent.PRESS)
                    onSkipPrevious()
                },
            ) { Icon(MetrolistIcons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(28.dp)) }
        }
        val playShape = RoundedCornerShape(if (height < PEEK_COMPACT_HEIGHT) 14.dp else 22.dp)
        Button(
            onClick = {
                haptics.toggle(!isPlaying)
                onTogglePlay()
            },
            shapes = ButtonDefaults.shapes(shape = playShape),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = playerAccentContainerColor(),
                    contentColor = playerOnAccentContentColor(),
                ),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier =
                Modifier
                    .weight(1f)
                    .height(height)
                    .tvFocusHighlight(playShape, scale = 1f)
                    .then(playPauseFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
        ) {
            if (isLoading && pause != PeekPause.HERE) {
                val loadingText = stringResource(Res.string.loading)
                LoadingIndicator(
                    color = LocalContentColor.current,
                    modifier = Modifier.size(28.dp).semantics { contentDescription = loadingText },
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isPlaying) MetrolistIcons.Rounded.Pause else MetrolistIcons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        stringResource(
                            when {
                                isPlaying -> Res.string.pause
                                pause == PeekPause.HERE -> Res.string.peek_party_back_to_live
                                pause == PeekPause.BY_HOST && !isHost -> Res.string.peek_party_paused
                                else -> Res.string.play
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (isHost) {
            PeekSideButton(
                description = stringResource(Res.string.next),
                height = height,
                onClick = {
                    haptics.perform(HapticEvent.PRESS)
                    if (!manager.endLastSong()) onSkipNext()
                },
            ) { PeekSkipContent(votes) }
        } else if (votes != null) {
            val voted = userId in votes.userIds
            PeekSideButton(
                description = stringResource(if (voted) Res.string.peek_party_skip_unvote else Res.string.peek_party_skip_vote),
                height = height,
                checked = voted,
                onClick = {
                    haptics.toggle(!voted)
                    manager.toggleSkipVote()
                },
            ) { PeekSkipContent(votes) }
        }
    }
}

@Composable
private fun PeekSkipContent(votes: PeekSkipVotes?) {
    Icon(MetrolistIcons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(28.dp))
    if (votes == null || votes.userIds.isEmpty()) return
    Text(
        "${votes.userIds.size}/${votes.needed}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
private fun PeekSideButton(
    description: String,
    height: Dp,
    onClick: () -> Unit,
    enabled: Boolean = true,
    checked: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val highlighted = checked == true
    Button(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(shape = CircleShape),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (highlighted) playerAccentContainerColor() else playerInactiveControlContainerColor(),
                contentColor = if (highlighted) playerOnAccentContentColor() else playerControlContentColor(),
                disabledContainerColor = playerInactiveControlContainerColor(),
                disabledContentColor = playerControlContentColor().copy(alpha = 0.38f),
            ),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier =
            Modifier
                .height(height)
                .widthIn(min = height.coerceIn(PEEK_SIDE_BUTTON_WIDTH, PEEK_SIDE_BUTTON_MAX_WIDTH))
                .tvFocusHighlight(CircleShape, scale = 1f)
                .then(if (highlighted) Modifier else Modifier.playerControlBlend())
                .semantics {
                    contentDescription = description
                    if (checked != null) toggleableState = ToggleableState(checked)
                },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { content() }
    }
}
