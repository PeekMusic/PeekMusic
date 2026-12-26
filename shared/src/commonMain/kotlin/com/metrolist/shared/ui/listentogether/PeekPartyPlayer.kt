/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.peek_party_add_song
import com.metrolist.shared.generated.resources.peek_party_alone
import com.metrolist.shared.generated.resources.peek_party_host_given
import com.metrolist.shared.generated.resources.peek_party_host_left
import com.metrolist.shared.generated.resources.peek_party_host_now
import com.metrolist.shared.generated.resources.peek_party_paused_all
import com.metrolist.shared.generated.resources.peek_party_paused_all_you
import com.metrolist.shared.generated.resources.peek_party_paused_here
import com.metrolist.shared.generated.resources.peek_party_paused_here_party
import com.metrolist.shared.generated.resources.peek_party_people
import com.metrolist.shared.generated.resources.peek_party_people_show
import com.metrolist.shared.generated.resources.peek_party_picked_by
import com.metrolist.shared.generated.resources.peek_party_picked_by_you
import com.metrolist.shared.generated.resources.peek_party_reactions
import com.metrolist.shared.generated.resources.peek_party_skip_missing
import com.metrolist.shared.generated.resources.peek_party_skipping
import com.metrolist.shared.generated.resources.peek_party_you
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.peek.party.PeekHostNote
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPause
import com.metrolist.shared.peek.party.PeekRoomKind
import com.metrolist.shared.peek.party.peekHostName
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.ui.icons.MetrolistIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val AVATARS_SHOWN = 3

@Composable
internal fun peekPartyVisible(manager: ListenTogetherManager): Boolean {
    val inRoom by manager.isInRoom.collectAsState()
    val kind by manager.peekRoomKind.collectAsState()
    val room by manager.roomState.collectAsState()
    return inRoom && kind == PeekRoomKind.PARTY && room != null
}

/** Whose song [trackId] was in the party; null for the host's own queue, or when the user joined after it started. */
@Composable
internal fun peekPickedBy(
    manager: ListenTogetherManager,
    trackId: String?,
): String? {
    val userId by manager.userId.collectAsState()
    val entry = trackId?.let(manager::peekPickedBy) ?: return null
    return if (entry.userId == userId) {
        stringResource(Res.string.peek_party_picked_by_you)
    } else {
        stringResource(Res.string.peek_party_picked_by, entry.username)
    }
}

private data class PeekBarStatus(
    /** Whose initials are shown. */
    val names: List<String>,
    val title: String,
    val text: String,
)

/** What matters most right now: votes to skip, a pause, a new role, or else who is there and whose song plays. */
@Composable
private fun peekBarStatus(manager: ListenTogetherManager): PeekBarStatus {
    val room by manager.roomState.collectAsState()
    val userId by manager.userId.collectAsState()
    val pause by manager.peekPause.collectAsState()
    val hostNote by manager.peekHostNote.collectAsState()
    val votes = peekSkipVotes(manager)
    val people = room?.users.orEmpty().filter { it.isConnected }
    val others = people.filterNot { it.userId == userId }
    val you = stringResource(Res.string.peek_party_you)
    val everyone = (listOf(you) + others.map { it.username }).joinToString(", ")
    val names = people.map { it.username }
    val note = hostNote
    return when {
        votes != null && votes.userIds.isNotEmpty() -> {
            val voters = votes.userIds.mapNotNull { id -> people.firstOrNull { it.userId == id } }
            PeekBarStatus(
                names = voters.map { it.username },
                title =
                    if (votes.missing > 0) {
                        pluralStringResource(Res.plurals.peek_party_skip_missing, votes.missing, votes.missing)
                    } else {
                        stringResource(Res.string.peek_party_skipping)
                    },
                text = voters.joinToString(", ") { if (it.userId == userId) you else it.username },
            )
        }

        pause == PeekPause.HERE -> {
            PeekBarStatus(names, stringResource(Res.string.peek_party_paused_here), stringResource(Res.string.peek_party_paused_here_party))
        }

        pause == PeekPause.BY_HOST && others.isNotEmpty() -> {
            val title =
                if (room?.hostId == userId) {
                    stringResource(Res.string.peek_party_paused_all_you)
                } else {
                    stringResource(Res.string.peek_party_paused_all, manager.peekHostName())
                }
            PeekBarStatus(names, title, everyone)
        }

        note != null -> {
            PeekBarStatus(names, stringResource(note.text, note.previousHost), "")
        }

        else -> {
            PeekBarStatus(
                names = names,
                title = if (others.isEmpty()) stringResource(Res.string.peek_party_alone) else everyone,
                text =
                    peekPickedBy(manager, room?.currentTrack?.id)
                        ?: pluralStringResource(Res.plurals.peek_party_people, people.size, people.size),
            )
        }
    }
}

internal val PeekHostNote.text: StringResource
    get() =
        when {
            previousHost.isEmpty() -> Res.string.peek_party_host_now
            left -> Res.string.peek_party_host_left
            else -> Res.string.peek_party_host_given
        }

/** The party in the player: who is there, whose song plays, and what everyone should know right now. */
@Composable
internal fun PeekPartyBar(
    manager: ListenTogetherManager,
    party: PeekPartyManager,
    modifier: Modifier = Modifier,
) {
    val status = peekBarStatus(manager)
    val queue by manager.peekPartyQueue.collectAsState()
    val hostNote by manager.peekHostNote.collectAsState()
    val showLabel = stringResource(Res.string.peek_party_people_show)
    var showPeople by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var reacting by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxWidth()) {
        Surface(
            onClick = { showPeople = true },
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.extraLarge,
            modifier =
                Modifier.fillMaxWidth().semantics {
                    onClick(showLabel) {
                        showPeople = true
                        true
                    }
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                    status.names.take(AVATARS_SHOWN).forEach { PeekInitial(it) }
                }
                Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(
                        status.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (status.text.isEmpty()) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (status.text.isNotEmpty()) {
                        Text(status.text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (hostNote != null) {
                    TextButton(
                        onClick = manager::dismissPeekHostNote,
                        colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current),
                        shapes = ButtonDefaults.shapes(),
                    ) { Text(stringResource(Res.string.ok)) }
                } else {
                    if (manager.peekCanReact) {
                        IconToggleButton(
                            checked = reacting,
                            onCheckedChange = { reacting = it },
                            shapes = IconButtonDefaults.toggleableShapes(),
                        ) {
                            Icon(MetrolistIcons.Outlined.AddReaction, contentDescription = stringResource(Res.string.peek_party_reactions))
                        }
                    }
                }
                if (hostNote == null && queue != null) {
                    IconButton(onClick = { adding = true }, shapes = IconButtonDefaults.shapes()) {
                        Icon(MetrolistIcons.Default.Add, contentDescription = stringResource(Res.string.peek_party_add_song))
                    }
                }
            }
        }
        AnimatedVisibility(reacting && manager.peekCanReact) {
            PeekReactionButtons(manager::react, Modifier.padding(top = 8.dp))
        }
    }
    if (showPeople) PeekPeopleSheet(manager) { showPeople = false }
    if (adding) PeekAddSongSheet(party, manager) { adding = false }
}

@Composable
private fun PeekInitial(name: String) {
    val ring = MaterialTheme.colorScheme.primaryContainer
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(2.dp, ring, CircleShape),
    ) {
        Text(
            name
                .firstOrNull()
                ?.uppercaseChar()
                ?.toString()
                .orEmpty(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/** Who is in the party, friends to invite and the way out, without leaving the player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeekPeopleSheet(
    manager: ListenTogetherManager,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        PeekPeopleContent(
            manager,
            onLeave = {
                onDismiss()
                manager.leaveRoom()
            },
        )
    }
}

@Composable
internal fun PeekPeopleContent(
    manager: ListenTogetherManager,
    onLeave: () -> Unit,
) {
    val room by manager.roomState.collectAsState()
    val state = room ?: return
    val role by manager.role.collectAsState()
    val userId by manager.userId.collectAsState()
    val authenticated by manager.roomAuthenticated.collectAsState()
    val isHost = role == ListenTogetherRoomRole.HOST
    val people = state.users.count { it.isConnected }
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
    ) {
        Text(
            pluralStringResource(Res.plurals.peek_party_people, people, people),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() },
        )
        ConnectedUsersCard(
            users = state.users,
            hostId = state.hostId,
            isHost = isHost,
            currentUserId = userId,
            onTransferHost = if (isHost && authenticated) manager::transferHost else null,
            onKick = manager::kickUser,
            onBlock = manager::blockUser,
        )
        LocalPeekFriends.current?.let { PeekInviteFriendsCard(it, state.roomCode) }
        LeaveRoomButton(isHost = false, onClick = onLeave) // The party goes on with a new host.
    }
}
