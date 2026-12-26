/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.copy
import com.metrolist.shared.generated.resources.peek_companion_connect
import com.metrolist.shared.generated.resources.peek_companion_connect_description
import com.metrolist.shared.generated.resources.peek_companion_connected_as
import com.metrolist.shared.generated.resources.peek_companion_disconnect
import com.metrolist.shared.generated.resources.peek_companion_disconnect_confirm
import com.metrolist.shared.generated.resources.peek_companion_disconnect_description
import com.metrolist.shared.generated.resources.peek_companion_friend_link
import com.metrolist.shared.generated.resources.peek_companion_friend_link_description
import com.metrolist.shared.generated.resources.peek_companion_overview
import com.metrolist.shared.generated.resources.peek_companion_pair_denied
import com.metrolist.shared.generated.resources.peek_companion_pair_expired
import com.metrolist.shared.generated.resources.peek_companion_pair_failed
import com.metrolist.shared.generated.resources.peek_companion_pair_instructions
import com.metrolist.shared.generated.resources.peek_companion_pair_open
import com.metrolist.shared.generated.resources.peek_companion_pair_title
import com.metrolist.shared.generated.resources.peek_companion_pair_waiting
import com.metrolist.shared.generated.resources.peek_companion_permission_allowed
import com.metrolist.shared.generated.resources.peek_companion_permission_friends
import com.metrolist.shared.generated.resources.peek_companion_permission_history
import com.metrolist.shared.generated.resources.peek_companion_permission_not_allowed
import com.metrolist.shared.generated.resources.peek_companion_permission_ratings
import com.metrolist.shared.generated.resources.peek_companion_permissions
import com.metrolist.shared.generated.resources.peek_companion_permissions_hint
import com.metrolist.shared.generated.resources.peek_companion_title
import com.metrolist.shared.generated.resources.peek_companion_unavailable
import com.metrolist.shared.generated.resources.peek_rating_playlists
import com.metrolist.shared.generated.resources.peek_rating_playlists_description
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.peek.PEEK_RATING_PLAYLIST_MIN_SONGS
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val SettingsPlatform.peekCompanionPlatform: String
    get() =
        when (this) {
            SettingsPlatform.ANDROID -> "android"
            SettingsPlatform.DESKTOP -> "desktop"
            SettingsPlatform.IOS -> "ios"
        }

/** PeekMusic: the Music Companion link, pairing by code and unpairing. */
@Composable
internal fun SettingsUiRegistryBuilder.peekCompanionPage(
    host: SharedIntegrationsHost,
    onConnect: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Account changes must rebuild the registry that owns these rows.
    val account by PeekCompanion.account.collectAsState()
    val connected = account
    page(
        id = SettingsPageId.MUSIC_COMPANION,
        title = stringResource(Res.string.peek_companion_title),
        subtitle =
            settingsPageSubtitle(
                stringResource(Res.string.peek_companion_overview),
                integrationStatus(connected != null, connected?.username.orEmpty(), requiresAccount = true),
            ),
        icon = MetrolistIcons.Outlined.Star,
        tone = SettingsTone.GOLD,
    ) {
        group("peekCompanionAccount", "") {
            if (connected == null) {
                action(
                    id = "peekCompanionConnect",
                    title = stringResource(Res.string.peek_companion_connect),
                    description = stringResource(Res.string.peek_companion_connect_description),
                    onClick = onConnect,
                )
            } else {
                action(
                    id = "peekCompanionDisconnect",
                    title = stringResource(Res.string.peek_companion_connected_as, connected.username),
                    description = stringResource(Res.string.peek_companion_disconnect_description),
                    valueLabel = stringResource(Res.string.peek_companion_disconnect),
                    confirmationMessage = stringResource(Res.string.peek_companion_disconnect_confirm),
                ) { PeekCompanion.unpair() }
            }
        }
        if (connected != null) {
            if (connected.canRate) {
                group("peekCompanionPlaylists", "") {
                    switch(
                        id = "peekRatingPlaylists",
                        title = stringResource(Res.string.peek_rating_playlists),
                        description = stringResource(Res.string.peek_rating_playlists_description, PEEK_RATING_PLAYLIST_MIN_SONGS),
                        checked = Settings.shared.peekRatingPlaylistsEnabled,
                    ) {
                        Settings.shared.peekRatingPlaylistsEnabled = it
                        PeekCompanion.refreshRatingPlaylists()
                    }
                }
            }
            if (connected.seesFriends) {
                val title = stringResource(Res.string.peek_companion_friend_link)
                val unavailable = stringResource(Res.string.peek_companion_unavailable)
                group("peekCompanionFriends", "") {
                    action(
                        id = "peekCompanionFriendLink",
                        title = title,
                        description = stringResource(Res.string.peek_companion_friend_link_description),
                        valueLabel = stringResource(if (host.onShareText != null) Res.string.share else Res.string.copy),
                    ) {
                        scope.launch {
                            val link = PeekCompanion.friendLink()
                            when {
                                link == null -> host.onMessage(unavailable)
                                host.onShareText != null -> host.onShareText(link)
                                else -> host.onCopyText(title, link)
                            }
                        }
                    }
                }
            }
            val allowed = stringResource(Res.string.peek_companion_permission_allowed)
            val notAllowed = stringResource(Res.string.peek_companion_permission_not_allowed)
            group("peekCompanionPermissions", stringResource(Res.string.peek_companion_permissions)) {
                action(
                    id = "peekCompanionRatings",
                    title = stringResource(Res.string.peek_companion_permission_ratings),
                    valueLabel = if (connected.canRate) allowed else notAllowed,
                    enabled = false,
                ) {}
                action(
                    id = "peekCompanionHistory",
                    title = stringResource(Res.string.peek_companion_permission_history),
                    valueLabel = if (connected.sendsHistory) allowed else notAllowed,
                    enabled = false,
                ) {}
                action(
                    id = "peekCompanionFriendRatings",
                    title = stringResource(Res.string.peek_companion_permission_friends),
                    description = stringResource(Res.string.peek_companion_permissions_hint),
                    valueLabel = if (connected.seesFriends) allowed else notAllowed,
                    enabled = false,
                ) {}
            }
        }
    }
}

/** Shows the pairing code until the user confirms it on Music Companion, then closes itself. */
@Composable
internal fun PeekCompanionPairingDialog(
    platform: SettingsPlatform,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val pairing by PeekCompanion.pairing.collectAsState()
    val account by PeekCompanion.account.collectAsState()
    LaunchedEffect(Unit) {
        if (PeekCompanion.pairing.value !is PeekCompanion.Pairing.Waiting) PeekCompanion.startPairing(platform.peekCompanionPlatform)
    }
    LaunchedEffect(account) { if (account != null) onDismiss() }
    val dismiss = {
        PeekCompanion.cancelPairing()
        onDismiss()
    }
    val state = pairing
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(Res.string.peek_companion_pair_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                when (state) {
                    is PeekCompanion.Pairing.Waiting -> {
                        Text(stringResource(Res.string.peek_companion_pair_instructions), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            state.userCode,
                            style = MaterialTheme.typography.headlineMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            state.verificationUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { onOpenUrl(state.verificationUrlComplete) }) {
                            Text(stringResource(Res.string.peek_companion_pair_open))
                        }
                        Text(
                            stringResource(Res.string.peek_companion_pair_waiting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    PeekCompanion.Pairing.Denied -> {
                        Text(stringResource(Res.string.peek_companion_pair_denied))
                    }

                    PeekCompanion.Pairing.Expired -> {
                        Text(stringResource(Res.string.peek_companion_pair_expired))
                    }

                    PeekCompanion.Pairing.Failed -> {
                        Text(stringResource(Res.string.peek_companion_pair_failed))
                    }

                    PeekCompanion.Pairing.Idle, PeekCompanion.Pairing.Starting -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            val ended =
                state == PeekCompanion.Pairing.Denied ||
                    state == PeekCompanion.Pairing.Expired ||
                    state == PeekCompanion.Pairing.Failed
            if (ended) {
                TextButton(onClick = { PeekCompanion.startPairing(platform.peekCompanionPlatform) }) {
                    Text(stringResource(Res.string.retry))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) {
                Text(stringResource(if (state is PeekCompanion.Pairing.Waiting) Res.string.cancel else Res.string.close))
            }
        },
    )
}
