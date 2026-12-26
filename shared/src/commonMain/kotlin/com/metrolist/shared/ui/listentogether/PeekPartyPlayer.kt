/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_party_add_song
import com.metrolist.shared.generated.resources.peek_party_alone
import com.metrolist.shared.generated.resources.peek_party_people
import com.metrolist.shared.generated.resources.peek_party_people_show
import com.metrolist.shared.generated.resources.peek_party_picked_by
import com.metrolist.shared.generated.resources.peek_party_picked_by_you
import com.metrolist.shared.generated.resources.peek_party_you
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekRoomKind
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.ui.icons.MetrolistIcons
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

/** The party in the player: who is there, whose song plays and the way to add one. */
@Composable
internal fun PeekPartyBar(
    manager: ListenTogetherManager,
    party: PeekPartyManager,
    modifier: Modifier = Modifier,
) {
    val room by manager.roomState.collectAsState()
    val userId by manager.userId.collectAsState()
    val queue by manager.peekPartyQueue.collectAsState()
    val people = room?.users.orEmpty().filter { it.isConnected }
    val others = people.filterNot { it.userId == userId }
    val names = (listOf(stringResource(Res.string.peek_party_you)) + others.map { it.username }).joinToString(", ")
    val pickedBy = peekPickedBy(manager, room?.currentTrack?.id)
    val showLabel = stringResource(Res.string.peek_party_people_show)
    var showPeople by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    Surface(
        onClick = { showPeople = true },
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier =
            modifier.fillMaxWidth().semantics {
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
                people.take(AVATARS_SHOWN).forEach { PeekInitial(it.username) }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (others.isEmpty()) stringResource(Res.string.peek_party_alone) else names,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pickedBy ?: pluralStringResource(Res.plurals.peek_party_people, people.size, people.size),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (queue != null) {
                IconButton(onClick = { adding = true }, shapes = IconButtonDefaults.shapes()) {
                    Icon(MetrolistIcons.Default.Add, contentDescription = stringResource(Res.string.peek_party_add_song))
                }
            }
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
