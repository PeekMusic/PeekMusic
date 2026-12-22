/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_not_now
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.peek_active_count_message
import com.metrolist.shared.generated.resources.peek_active_count_no
import com.metrolist.shared.generated.resources.peek_active_count_title
import com.metrolist.shared.generated.resources.peek_companion_connect
import com.metrolist.shared.generated.resources.peek_companion_intro
import com.metrolist.shared.generated.resources.peek_companion_intro_history
import com.metrolist.shared.generated.resources.peek_companion_intro_later
import com.metrolist.shared.generated.resources.peek_companion_title
import com.metrolist.shared.generated.resources.peek_news_title
import com.metrolist.shared.generated.resources.privacy_policy
import com.metrolist.shared.peek.PeekActiveCount
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekFork
import com.metrolist.shared.peek.PeekNews
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.AlertDialog
import com.metrolist.shared.ui.components.PopupVisibility
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.settings.PeekCompanionPairingDialog
import com.metrolist.shared.ui.settings.SettingsPlatform
import com.metrolist.shared.ui.settings.peekCompanionPlatform
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.hours

private enum class NewsStep { COMPANION, ACTIVE_COUNT }

/**
 * One window after an update: introduces what is new once, then asks for the device count if that is still unanswered.
 * New users get both in onboarding instead. The introduction is temporary (see [PeekNews]); the consent question stays.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeekNewsPrompt(platform: SettingsPlatform) {
    ReportActiveDevice(platform)
    val account by PeekCompanion.account.collectAsState()
    var connecting by rememberSaveable { mutableStateOf(false) }
    // Closing the count question without an answer asks again on the next launch.
    var closed by remember { mutableStateOf(false) }
    val connected = account != null
    LaunchedEffect(connected) { if (connected) PeekNews.markSeen() }

    val step =
        when {
            closed -> null
            PeekNews.isUnseen && !connected -> NewsStep.COMPANION
            PeekActiveCount.isAvailable && !Settings.shared.peekActiveCountAsked -> NewsStep.ACTIVE_COUNT
            else -> null
        }
    // The closing animation still draws the last step.
    var shownStep by remember { mutableStateOf(step) }
    if (step != null) shownStep = step

    val uriHandler = LocalUriHandler.current

    fun openUrl(url: String) {
        val _ = runCatching { uriHandler.openUri(url) }
    }

    if (connecting) {
        PeekCompanionPairingDialog(platform = platform, onOpenUrl = ::openUrl, onDismiss = { connecting = false })
    }
    PopupVisibility(visible = step != null && !connecting) {
        when (shownStep) {
            NewsStep.COMPANION -> {
                AlertDialog(
                    onDismissRequest = {
                        PeekNews.markSeen()
                        closed = true
                    },
                    icon = { Icon(MetrolistIcons.Outlined.Star, contentDescription = null) },
                    title = { Text(stringResource(Res.string.peek_news_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(Res.string.peek_companion_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(stringResource(Res.string.peek_companion_intro))
                            Text(stringResource(Res.string.peek_companion_intro_history))
                            Text(stringResource(Res.string.peek_companion_intro_later))
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { connecting = true }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.peek_companion_connect))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = PeekNews::markSeen, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.action_not_now))
                        }
                    },
                )
            }

            NewsStep.ACTIVE_COUNT -> {
                AlertDialog(
                    onDismissRequest = { closed = true },
                    title = { Text(stringResource(Res.string.peek_active_count_title)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(Res.string.peek_active_count_message))
                            TextButton(onClick = { openUrl(PeekFork.PRIVACY_URL) }, shapes = ButtonDefaults.shapes()) {
                                Text(stringResource(Res.string.privacy_policy))
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { PeekActiveCount.answer(true) }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.ok))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { PeekActiveCount.answer(false) }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(Res.string.peek_active_count_no))
                        }
                    },
                )
            }

            null -> {}
        }
    }
}

/** Counts this device while the app is open, once the user agreed. */
@Composable
private fun ReportActiveDevice(platform: SettingsPlatform) {
    if (!PeekActiveCount.isAvailable) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = Settings.shared.peekActiveCountEnabled
    LaunchedEffect(lifecycle, enabled) {
        if (!enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // The desktop app can stay open for days.
            while (true) {
                PeekActiveCount.report(platform.peekCompanionPlatform)
                delay(1.hours)
            }
        }
    }
}
