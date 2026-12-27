/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.done
import com.metrolist.shared.generated.resources.peek_party_ask
import com.metrolist.shared.generated.resources.peek_party_ask_failed
import com.metrolist.shared.generated.resources.peek_party_ask_hint
import com.metrolist.shared.generated.resources.peek_party_asked
import com.metrolist.shared.generated.resources.peek_party_declined
import com.metrolist.shared.generated.resources.peek_party_failed
import com.metrolist.shared.generated.resources.peek_party_filler_playlist_failed
import com.metrolist.shared.generated.resources.peek_party_is_party_now
import com.metrolist.shared.generated.resources.peek_party_listen_failed
import com.metrolist.shared.generated.resources.peek_party_listeners
import com.metrolist.shared.generated.resources.peek_party_listeners_hint
import com.metrolist.shared.generated.resources.peek_party_listening_ended
import com.metrolist.shared.generated.resources.peek_party_listening_to
import com.metrolist.shared.generated.resources.peek_party_name_hint
import com.metrolist.shared.generated.resources.peek_party_name_title
import com.metrolist.shared.generated.resources.peek_party_not_now
import com.metrolist.shared.generated.resources.peek_party_paused_all
import com.metrolist.shared.generated.resources.peek_party_paused_here
import com.metrolist.shared.generated.resources.peek_party_paused_here_listening
import com.metrolist.shared.generated.resources.peek_party_request_text
import com.metrolist.shared.generated.resources.peek_party_request_title
import com.metrolist.shared.generated.resources.peek_party_song_added
import com.metrolist.shared.generated.resources.peek_party_song_failed
import com.metrolist.shared.generated.resources.peek_party_song_full
import com.metrolist.shared.generated.resources.peek_party_song_known
import com.metrolist.shared.generated.resources.peek_party_song_only_here
import com.metrolist.shared.generated.resources.peek_party_song_playing
import com.metrolist.shared.generated.resources.peek_party_song_too_many
import com.metrolist.shared.generated.resources.peek_party_songs_added
import com.metrolist.shared.generated.resources.peek_party_start
import com.metrolist.shared.generated.resources.peek_party_stop_listening
import com.metrolist.shared.generated.resources.username
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.peek.friends.PeekFriendsManager
import com.metrolist.shared.peek.friends.displayName
import com.metrolist.shared.peek.party.PeekPartyEvent
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPartySongResult
import com.metrolist.shared.peek.party.PeekPause
import com.metrolist.shared.peek.party.PeekRoomKind
import com.metrolist.shared.peek.party.peekHostName
import com.metrolist.shared.peek.party.peekListeners
import com.metrolist.shared.peek.peekAccountUsername
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.icons.MetrolistIcons
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** False for a host whose room is open but whom nobody hears. */
@Composable
internal fun peekListeningVisible(manager: ListenTogetherManager): Boolean {
    val inRoom by manager.isInRoom.collectAsState()
    val kind by manager.peekRoomKind.collectAsState()
    val role by manager.role.collectAsState()
    val room by manager.roomState.collectAsState()
    if (!inRoom || kind != PeekRoomKind.LISTEN || room == null) return false
    return role == ListenTogetherRoomRole.GUEST || manager.peekListeners().isNotEmpty()
}

/** Whom the user listens in on, or who listens in on the user; nothing while neither happens. */
@Composable
internal fun PeekListeningCard(
    manager: ListenTogetherManager,
    party: PeekPartyManager,
    modifier: Modifier = Modifier,
) {
    if (!peekListeningVisible(manager)) return
    val role by manager.role.collectAsState()
    if (role == ListenTogetherRoomRole.HOST) {
        val listeners = manager.peekListeners()
        PeekListeningRow(
            title = stringResource(Res.string.peek_party_listeners, listeners.joinToString(", ") { it.username }),
            hint = stringResource(Res.string.peek_party_listeners_hint),
            modifier = modifier,
        ) {
            Button(onClick = { party.startParty() }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.peek_party_start))
            }
        }
    } else {
        val asked by party.askedForParty.collectAsState()
        val pause by manager.peekPause.collectAsState()
        PeekListeningRow(
            title =
                when (pause) {
                    PeekPause.HERE -> stringResource(Res.string.peek_party_paused_here)
                    PeekPause.BY_HOST -> stringResource(Res.string.peek_party_paused_all, manager.peekHostName())
                    PeekPause.NONE -> stringResource(Res.string.peek_party_listening_to, manager.peekHostName())
                },
            hint =
                when {
                    pause == PeekPause.HERE -> stringResource(Res.string.peek_party_paused_here_listening)
                    asked -> stringResource(Res.string.peek_party_asked, manager.peekHostName())
                    else -> stringResource(Res.string.peek_party_ask_hint)
                },
            modifier = modifier,
        ) {
            if (!asked) {
                Button(onClick = party::askForParty, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.peek_party_ask))
                }
            }
            IconButton(onClick = manager::leaveRoom, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    MetrolistIcons.AutoMirrored.Outlined.Logout,
                    contentDescription = stringResource(Res.string.peek_party_stop_listening),
                )
            }
        }
    }
}

@Composable
private fun PeekListeningRow(
    title: String,
    hint: String,
    modifier: Modifier,
    actions: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(hint, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
    }
}

/** How much room the bar of [PeekPlayerListening] takes above the player. */
@Stable
class PeekPlayerListeningState {
    internal var height by mutableIntStateOf(0)
}

@Composable
fun rememberPeekPlayerListeningState(): PeekPlayerListeningState = remember { PeekPlayerListeningState() }

/** Moves the player below [PeekPlayerListening], which already keeps clear of the status bar. */
@Composable
fun Modifier.belowPeekPlayerListening(state: PeekPlayerListeningState): Modifier =
    if (state.height == 0) {
        this
    } else {
        padding(top = with(LocalDensity.current) { state.height.toDp() })
            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
    }

/** The party or whoever listens in, at the top of the player in every layout. */
@Composable
fun PeekPlayerListening(
    state: PeekPlayerListeningState,
    modifier: Modifier = Modifier,
) {
    val party = LocalPeekParty.current ?: return
    val room by party.rooms.collectAsState()
    val manager = room ?: return
    val inParty = peekPartyVisible(manager)
    if (!inParty && !peekListeningVisible(manager)) return
    DisposableEffect(state) { onDispose { state.height = 0 } }
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier =
            modifier
                .fillMaxWidth()
                .onSizeChanged { state.height = it.height }
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        val width = Modifier.widthIn(max = 640.dp)
        if (inParty) PeekPartyBar(manager, party, width) else PeekListeningCard(manager, party, width)
    }
    if (inParty) {
        val top = with(LocalDensity.current) { state.height.toDp() }
        PeekReactions(manager, modifier.zIndex(1f).padding(top = top).padding(24.dp))
    }
}

private suspend fun songMessage(result: PeekPartySongResult): String =
    when (result) {
        is PeekPartySongResult.Added -> {
            if (result.count == 1) {
                getString(Res.string.peek_party_song_added, result.title)
            } else {
                getPluralString(Res.plurals.peek_party_songs_added, result.count, result.count)
            }
        }

        is PeekPartySongResult.AlreadyThere -> {
            getString(Res.string.peek_party_song_known, result.title)
        }

        PeekPartySongResult.PlaysNow -> {
            getString(Res.string.peek_party_song_playing)
        }

        PeekPartySongResult.TooMany -> {
            getString(Res.string.peek_party_song_too_many)
        }

        PeekPartySongResult.QueueFull -> {
            getString(Res.string.peek_party_song_full)
        }

        PeekPartySongResult.OnlyHere -> {
            getString(Res.string.peek_party_song_only_here)
        }

        PeekPartySongResult.Failed -> {
            getString(Res.string.peek_party_song_failed)
        }
    }

/** Messages about listening in and the party's songs, a listener's wish for a party and a missing name, anywhere in the app. */
@Composable
fun PeekPartyGlobalEvents(
    party: PeekPartyManager,
    friends: PeekFriendsManager,
    onMessage: suspend (String) -> Unit,
) {
    val requests by party.partyRequests.collectAsState()
    val nameRequest by party.nameRequest.collectAsState()
    val currentOnMessage by rememberUpdatedState(onMessage)
    LaunchedEffect(party) {
        party.events.collect { event ->
            currentOnMessage(
                when (event) {
                    is PeekPartyEvent.ListenFailed -> {
                        val name =
                            friends.friends.value
                                .firstOrNull { it.code == event.friendCode }
                                ?.displayName ?: event.friendCode
                        getString(Res.string.peek_party_listen_failed, name)
                    }

                    is PeekPartyEvent.ListeningEnded -> {
                        getString(Res.string.peek_party_listening_ended, event.hostName)
                    }

                    is PeekPartyEvent.PartyDeclined -> {
                        getString(Res.string.peek_party_declined, event.hostName)
                    }

                    is PeekPartyEvent.PartyAskFailed -> {
                        getString(Res.string.peek_party_ask_failed, event.hostName)
                    }

                    PeekPartyEvent.BecameParty -> {
                        getString(Res.string.peek_party_is_party_now)
                    }

                    is PeekPartyEvent.Song -> {
                        songMessage(event.result)
                    }

                    is PeekPartyEvent.PlaylistFailed -> {
                        getString(Res.string.peek_party_filler_playlist_failed, event.title)
                    }

                    is PeekPartyEvent.BecameHost -> {
                        getString(event.note.text, event.note.previousHost)
                    }

                    PeekPartyEvent.Failed -> {
                        getString(Res.string.peek_party_failed)
                    }
                },
            )
        }
    }
    PopupContent(nameRequest) { PeekNameDialog(onAnswer = party::answerName) }
    PopupContent(requests.firstOrNull()) { request ->
        AlertDialog(
            onDismissRequest = { party.answerPartyRequest(request.userId, accept = false) },
            title = { Text(stringResource(Res.string.peek_party_request_title, request.username)) },
            text = { Text(stringResource(Res.string.peek_party_request_text)) },
            confirmButton = {
                Button(
                    onClick = { party.answerPartyRequest(request.userId, accept = true) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(Res.string.peek_party_start)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { party.answerPartyRequest(request.userId, accept = false) },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(Res.string.peek_party_not_now)) }
            },
        )
    }
}

/** Asks for the name others see; a blank answer cancels. */
@Composable
private fun PeekNameDialog(onAnswer: (String) -> Unit) {
    var name by remember { mutableStateOf(peekAccountUsername()) }
    AlertDialog(
        onDismissRequest = { onAnswer("") },
        title = { Text(stringResource(Res.string.peek_party_name_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.username)) },
                supportingText = { Text(stringResource(Res.string.peek_party_name_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onAnswer(name) }),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onAnswer(name) }, enabled = name.isNotBlank(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.done))
            }
        },
        dismissButton = {
            TextButton(onClick = { onAnswer("") }, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
