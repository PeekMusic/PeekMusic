/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.invalid_room_code
import com.metrolist.shared.generated.resources.listen_together_waiting_for_approval
import com.metrolist.shared.generated.resources.peek_friends_connecting
import com.metrolist.shared.generated.resources.peek_friends_empty
import com.metrolist.shared.generated.resources.peek_friends_in_party
import com.metrolist.shared.generated.resources.peek_friends_invite_action
import com.metrolist.shared.generated.resources.peek_friends_invite_none
import com.metrolist.shared.generated.resources.peek_friends_invite_offline
import com.metrolist.shared.generated.resources.peek_friends_join
import com.metrolist.shared.generated.resources.peek_friends_offline
import com.metrolist.shared.generated.resources.peek_friends_online
import com.metrolist.shared.generated.resources.peek_friends_title
import com.metrolist.shared.generated.resources.peek_friends_your_code
import com.metrolist.shared.generated.resources.peek_party_code_field
import com.metrolist.shared.generated.resources.peek_party_code_hint
import com.metrolist.shared.generated.resources.peek_party_code_title
import com.metrolist.shared.generated.resources.peek_party_filler
import com.metrolist.shared.generated.resources.peek_party_filler_nothing
import com.metrolist.shared.generated.resources.peek_party_filler_nothing_desc
import com.metrolist.shared.generated.resources.peek_party_filler_own
import com.metrolist.shared.generated.resources.peek_party_filler_playlist
import com.metrolist.shared.generated.resources.peek_party_filler_playlist_desc
import com.metrolist.shared.generated.resources.peek_party_filler_playlist_none
import com.metrolist.shared.generated.resources.peek_party_friend_hears
import com.metrolist.shared.generated.resources.peek_party_intro
import com.metrolist.shared.generated.resources.peek_party_later
import com.metrolist.shared.generated.resources.peek_party_listen_in
import com.metrolist.shared.generated.resources.peek_party_manage_friends
import com.metrolist.shared.generated.resources.peek_party_running
import com.metrolist.shared.generated.resources.peek_party_share_listening
import com.metrolist.shared.generated.resources.peek_party_share_listening_desc
import com.metrolist.shared.generated.resources.peek_party_share_listening_offline
import com.metrolist.shared.generated.resources.peek_party_start
import com.metrolist.shared.generated.resources.peek_party_start_action
import com.metrolist.shared.generated.resources.peek_party_start_desc
import com.metrolist.shared.generated.resources.peek_party_waiting_for
import com.metrolist.shared.generated.resources.peek_party_who
import com.metrolist.shared.generated.resources.settings
import com.metrolist.shared.generated.resources.song_count
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.listentogether.parseListenTogetherInvitation
import com.metrolist.shared.peek.PeekFork
import com.metrolist.shared.peek.friends.PeekFriend
import com.metrolist.shared.peek.friends.PeekFriendsManager
import com.metrolist.shared.peek.friends.displayName
import com.metrolist.shared.peek.party.PeekFriendListening
import com.metrolist.shared.peek.party.PeekPartyFiller
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPartyPlaylist
import com.metrolist.shared.ui.components.ExpressiveSwitch
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.ui.components.PopupVisibility
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.utils.extractListenTogetherRoomCode
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** PeekMusic: listening in and parties; null where the platform only has the classic rooms (desktop and iOS for now). */
val LocalPeekParty = staticCompositionLocalOf<PeekPartyManager?> { null }

private const val ROOM_CODE_LENGTH = 8

/** False on a server without PeekParty's room kinds, which keeps the classic page. */
@Composable
internal fun peekPartyAvailable(
    friends: PeekFriendsManager,
    serverUrl: String,
): Boolean {
    val support by friends.partySupport.collectAsState()
    return support?.takeIf { it.first == serverUrl }?.second ?: (serverUrl == PeekFork.LISTEN_TOGETHER_SERVER_URL)
}

/** The PeekParty start page: who plays what, listening in, starting and joining a party. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeekPartyStartPage(
    manager: ListenTogetherManager,
    party: PeekPartyManager,
    friends: PeekFriendsManager,
    invitationCode: String?,
    onInvitationHandled: () -> Unit,
    onNavigateBack: (() -> Unit)?,
    onNavigateToSettings: () -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    onShareText: ((String) -> Unit)?,
    onDebugUpload: (() -> Unit)?,
    bottomInset: Dp,
) {
    val list by friends.friends.collectAsState()
    val listening by friends.friendsListening.collectAsState()
    val requestPending by manager.roomRequestPending.collectAsState()
    val waitingFor by party.waitingForFriend.collectAsState()
    val listeningTo by party.listeningTo.collectAsState()
    val joining by manager.joinRequestPending.collectAsState()
    val requests by friends.incomingRequests.collectAsState()
    val showsListening = peekListeningVisible(manager)
    val role by manager.role.collectAsState()
    var startWith by remember { mutableStateOf<Set<String>?>(null) }
    var showCode by remember { mutableStateOf(false) }
    var showFriends by remember { mutableStateOf(false) }

    // A link means in at once; it must not bring the user back after leaving.
    LaunchedEffect(invitationCode) {
        if (invitationCode.isNullOrBlank()) return@LaunchedEffect
        party.joinParty(invitationCode)
        onInvitationHandled()
    }

    ListenTogetherScaffold(
        onNavigateBack = onNavigateBack,
        title = "",
        actions = {
            IconButton(onClick = onNavigateToSettings, shapes = IconButtonDefaults.shapes()) {
                Icon(MetrolistIcons.Outlined.Settings, contentDescription = stringResource(Res.string.settings))
            }
        },
    ) { padding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp + bottomInset),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "header") {
                    HeroHeader(
                        compact = false,
                        onIconDoubleTap = onDebugUpload,
                        subtitle = stringResource(Res.string.peek_party_intro),
                    )
                }
                if (showsListening) item(key = "listening") { PeekListeningCard(manager, party) }
                if (waitingFor != null || joining) {
                    item(key = "waiting") {
                        PeekWaitingCard(
                            manager = manager,
                            party = party,
                            friendName = waitingFor?.let { code -> list.firstOrNull { it.code == code }?.displayName },
                        )
                    }
                }
                // People who listen in on the user come along, the card above has the button for that.
                if (!(showsListening && role == ListenTogetherRoomRole.HOST)) {
                    item(key = "start") {
                        Button(
                            onClick = { startWith = emptySet() },
                            enabled = !requestPending,
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) {
                            Icon(MetrolistIcons.Filled.Groups, contentDescription = null, modifier = Modifier.size(24.dp))
                            Text(
                                stringResource(Res.string.peek_party_start),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
                if (requests.isNotEmpty()) item(key = "requests") { PeekIncomingRequests(friends) }
                val parties = list.filter { it.roomCode != null }.groupBy { it.roomCode.orEmpty() }
                if (parties.isNotEmpty()) {
                    item(key = "parties") {
                        PeekRunningParties(parties, listening, enabled = !requestPending, onJoin = party::joinParty)
                    }
                }
                item(key = "friends") {
                    PeekFriendsToHear(
                        friends = list.filter { it.roomCode == null },
                        hasFriends = list.isNotEmpty(),
                        listening = listening,
                        listeningTo = listeningTo,
                        waitingFor = waitingFor,
                        onListen = party::listenTo,
                        onInvite = { startWith = setOf(it) },
                    )
                }
                item(key = "more") {
                    PeekPartyMore(party, friends, onEnterCode = { showCode = true }, onShowFriends = { showFriends = true })
                }
            }
        }
    }

    startWith?.let { preselected ->
        PeekStartPartySheet(
            party = party,
            friends = friends,
            preselected = preselected,
            onDismiss = { startWith = null },
            onStart = { invited, filler ->
                startWith = null
                party.startParty(invited, filler)
            },
        )
    }
    PopupVisibility(visible = showCode) {
        PeekEnterCodeDialog(
            onDismiss = { showCode = false },
            onJoin = { code ->
                showCode = false
                party.joinParty(code)
            },
        )
    }
    if (showFriends) {
        ModalBottomSheet(onDismissRequest = { showFriends = false }) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                peekFriendsItems(
                    friends = friends,
                    onJoinRoom = { code ->
                        showFriends = false
                        party.joinParty(code)
                    },
                    onCopyText = onCopyText,
                    onShareText = onShareText,
                )
            }
        }
    }
}

/** Shown until the friend's app or the party's server answers. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PeekWaitingCard(
    manager: ListenTogetherManager,
    party: PeekPartyManager,
    friendName: String?,
) {
    val waitingFor by party.waitingForFriend.collectAsState()
    val joining by manager.joinRequestPending.collectAsState()
    val waitsForHost by manager.joinRequestSubmitted.collectAsState()
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            LoadingIndicator(Modifier.size(32.dp))
            Text(
                text =
                    when {
                        friendName != null -> stringResource(Res.string.peek_party_waiting_for, friendName)
                        waitsForHost && waitingFor == null -> stringResource(Res.string.listen_together_waiting_for_approval)
                        else -> stringResource(Res.string.peek_friends_connecting)
                    },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(
                onClick = {
                    party.cancelListenTo()
                    if (joining) manager.cancelJoinRequest()
                },
                shapes = ButtonDefaults.shapes(),
            ) { Text(stringResource(Res.string.cancel)) }
        }
    }
}

@Composable
private fun PeekRunningParties(
    parties: Map<String, List<PeekFriend>>,
    listening: Map<String, PeekFriendListening>,
    enabled: Boolean,
    onJoin: (String) -> Unit,
) {
    SettingsSubScreenGroup(
        title = stringResource(Res.string.peek_party_running),
        horizontalPadding = 0.dp,
        items =
            parties.map { (roomCode, members) ->
                SettingsSubScreenItem(
                    title = members.joinToString(", ") { it.displayName },
                    description =
                        members.firstNotNullOfOrNull { listening[it.code]?.track }?.let { track ->
                            stringResource(Res.string.peek_party_friend_hears, track.title)
                        } ?: stringResource(Res.string.peek_friends_in_party),
                    leadingContent = { PeekFriendAvatar(members.first()) },
                    trailingContent = {
                        Button(onClick = { onJoin(roomCode) }, enabled = enabled, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.peek_friends_join))
                        }
                    },
                )
            },
    )
}

@Composable
private fun PeekFriendsToHear(
    friends: List<PeekFriend>,
    hasFriends: Boolean,
    listening: Map<String, PeekFriendListening>,
    listeningTo: String?,
    waitingFor: String?,
    onListen: (String) -> Unit,
    onInvite: (String) -> Unit,
) {
    if (!hasFriends) {
        SettingsSubScreenGroup(title = stringResource(Res.string.peek_friends_title)) {
            Text(
                stringResource(Res.string.peek_friends_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        return
    }
    if (friends.isEmpty()) return
    // Whoever can be heard comes first, then everyone who can be invited.
    val sorted =
        friends.sortedBy {
            if (listening[it.code] != null) {
                0
            } else if (it.online) {
                1
            } else {
                2
            }
        }
    SettingsSubScreenGroup(
        title = stringResource(Res.string.peek_friends_title),
        horizontalPadding = 0.dp,
        items =
            sorted.map { friend ->
                val heard = listening[friend.code]
                val track = heard?.track
                SettingsSubScreenItem(
                    title = friend.displayName,
                    description =
                        when {
                            track != null -> stringResource(Res.string.peek_party_friend_hears, track.title)
                            friend.online -> stringResource(Res.string.peek_friends_online)
                            else -> stringResource(Res.string.peek_friends_offline)
                        },
                    leadingContent = { PeekFriendAvatar(friend) },
                    trailingContent = {
                        if (heard?.canListen == true && friend.code != listeningTo) {
                            FilledTonalButton(
                                onClick = { onListen(friend.code) },
                                enabled = waitingFor == null,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Icon(MetrolistIcons.Filled.Headphones, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(stringResource(Res.string.peek_party_listen_in), modifier = Modifier.padding(start = 8.dp))
                            }
                        } else if (friend.online && friend.code != listeningTo) {
                            FilledTonalButton(onClick = { onInvite(friend.code) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(Res.string.peek_friends_invite_action))
                            }
                        }
                    },
                )
            },
    )
}

@Composable
private fun PeekPartyMore(
    party: PeekPartyManager,
    friends: PeekFriendsManager,
    onEnterCode: () -> Unit,
    onShowFriends: () -> Unit,
) {
    val share by party.shareListening.collectAsState()
    val appearOffline by friends.appearOffline.collectAsState()
    val ownCode by friends.friendCode.collectAsState()
    SettingsSubScreenGroup(
        horizontalPadding = 0.dp,
        items =
            listOf(
                SettingsSubScreenItem(
                    title = stringResource(Res.string.peek_party_code_title),
                    description = stringResource(Res.string.peek_party_code_hint),
                    leadingContent = { PeekRowIcon(MetrolistIcons.Outlined.Link) },
                    trailingContent = { PeekRowIcon(MetrolistIcons.AutoMirrored.Filled.KeyboardArrowRight) },
                    onClick = onEnterCode,
                ),
                SettingsSubScreenItem(
                    title = stringResource(Res.string.peek_party_manage_friends),
                    description = ownCode?.let { "${stringResource(Res.string.peek_friends_your_code)}: $it" },
                    leadingContent = { PeekRowIcon(MetrolistIcons.Filled.PersonAdd) },
                    trailingContent = { PeekRowIcon(MetrolistIcons.AutoMirrored.Filled.KeyboardArrowRight) },
                    onClick = onShowFriends,
                ),
                SettingsSubScreenItem(
                    title = stringResource(Res.string.peek_party_share_listening),
                    description =
                        stringResource(
                            if (share && appearOffline) {
                                Res.string.peek_party_share_listening_offline
                            } else {
                                Res.string.peek_party_share_listening_desc
                            },
                        ),
                    leadingContent = { PeekRowIcon(MetrolistIcons.Outlined.Headphones) },
                    trailingContent = { ExpressiveSwitch(checked = share, onCheckedChange = party::setShareListening) },
                    onClick = { party.setShareListening(!share) },
                ),
            ),
    )
}

@Composable
private fun PeekRowIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PeekStartPartySheet(
    party: PeekPartyManager,
    friends: PeekFriendsManager,
    preselected: Set<String>,
    onDismiss: () -> Unit,
    onStart: (Set<String>, PeekPartyFiller) -> Unit,
) {
    val list by friends.friends.collectAsState()
    val appearOffline by friends.appearOffline.collectAsState()
    val candidates = list.filter { it.online && it.roomCode == null }
    var chosen by remember { mutableStateOf(preselected) }
    val playlists by party.playlists.collectAsState(emptyList())
    val ownQueueSize = remember { party.ownQueueSize() }
    var filler by remember { mutableStateOf<PeekPartyFiller>(PeekPartyFiller.OwnQueue) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(Res.string.peek_party_start),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                PeekHint(stringResource(Res.string.peek_party_start_desc))
            }
            Text(
                stringResource(Res.string.peek_party_who),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (candidates.isEmpty()) {
                PeekHint(
                    stringResource(if (appearOffline) Res.string.peek_friends_invite_offline else Res.string.peek_friends_invite_none),
                )
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEach { friend ->
                        val selected = friend.code in chosen
                        FilterChip(
                            selected = selected,
                            onClick = { chosen = if (selected) chosen - friend.code else chosen + friend.code },
                            label = { Text(friend.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon =
                                if (selected) {
                                    { Icon(MetrolistIcons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
            PeekHint(stringResource(Res.string.peek_party_later))
            PeekFillerChoice(filler, ownQueueSize, playlists, onChoose = { filler = it })
            Button(
                onClick = { onStart(candidates.mapTo(mutableSetOf()) { it.code }.apply { retainAll(chosen) }, filler) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(Res.string.peek_party_start_action), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** What plays while nobody picks a song. The playlists open below their row. */
@Composable
internal fun PeekFillerChoice(
    chosen: PeekPartyFiller,
    ownQueueSize: Int,
    playlists: List<PeekPartyPlaylist>,
    onChoose: (PeekPartyFiller) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    val playlist = (chosen as? PeekPartyFiller.FromPlaylist)?.playlist
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(Res.string.peek_party_filler),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.selectableGroup()) {
            PeekFillerOption(
                title = stringResource(Res.string.peek_party_filler_own),
                hint = pluralStringResource(Res.plurals.song_count, ownQueueSize, ownQueueSize),
                selected = chosen == PeekPartyFiller.OwnQueue,
                shape = peekGroupShape(0, 3),
                onClick = {
                    picking = false
                    onChoose(PeekPartyFiller.OwnQueue)
                },
            )
            PeekFillerOption(
                title = stringResource(Res.string.peek_party_filler_playlist),
                hint =
                    when {
                        playlist != null -> playlist.label()
                        playlists.isEmpty() -> stringResource(Res.string.peek_party_filler_playlist_none)
                        else -> stringResource(Res.string.peek_party_filler_playlist_desc)
                    },
                selected = playlist != null,
                shape = peekGroupShape(1, 3),
                enabled = playlists.isNotEmpty(),
                onClick = { picking = !picking },
            )
            if (picking) {
                LazyColumn(Modifier.heightIn(max = 240.dp).padding(start = 16.dp)) {
                    items(playlists, key = { it.id }) { option ->
                        PeekFillerOption(
                            title = option.title,
                            hint = pluralStringResource(Res.plurals.song_count, option.songCount, option.songCount),
                            selected = option.id == playlist?.id,
                            shape = RoundedCornerShape(12.dp),
                            onClick = {
                                picking = false
                                onChoose(PeekPartyFiller.FromPlaylist(option))
                            },
                        )
                    }
                }
            }
            PeekFillerOption(
                title = stringResource(Res.string.peek_party_filler_nothing),
                hint = stringResource(Res.string.peek_party_filler_nothing_desc),
                selected = chosen == PeekPartyFiller.OnlyPicked,
                shape = peekGroupShape(2, 3),
                onClick = {
                    picking = false
                    onChoose(PeekPartyFiller.OnlyPicked)
                },
            )
        }
    }
}

@Composable
private fun PeekPartyPlaylist.label(): String = "$title · ${pluralStringResource(Res.plurals.song_count, songCount, songCount)}"

@Composable
private fun PeekFillerOption(
    title: String,
    hint: String,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = shape,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PeekHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PeekEnterCodeDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val submit = {
        val code = parsePartyCode(input)
        if (code != null) onJoin(code) else invalid = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.peek_party_code_title)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    invalid = false
                },
                label = { Text(stringResource(Res.string.peek_party_code_field)) },
                isError = invalid,
                supportingText = if (invalid) ({ Text(stringResource(Res.string.invalid_room_code)) }) else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = input.isNotBlank(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.peek_friends_join))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** A pasted link or a typed code, with or without a space in the middle. */
private fun parsePartyCode(input: String): String? {
    val text = input.trim()
    parseListenTogetherInvitation(text)?.let { return it }
    extractListenTogetherRoomCode(text)?.let { return it }
    return text
        .filterNot { it.isWhitespace() || it == '-' }
        .takeIf { code -> code.length == ROOM_CODE_LENGTH && code.all { it.isLetterOrDigit() } }
        ?.uppercase()
}
