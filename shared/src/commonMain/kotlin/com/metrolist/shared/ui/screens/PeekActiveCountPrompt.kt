/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.peek_active_count_message
import com.metrolist.shared.generated.resources.peek_active_count_no
import com.metrolist.shared.generated.resources.peek_active_count_title
import com.metrolist.shared.generated.resources.privacy_policy
import com.metrolist.shared.peek.PeekActiveCount
import com.metrolist.shared.peek.PeekFork
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.AlertDialog
import com.metrolist.shared.ui.components.PopupVisibility
import com.metrolist.shared.ui.settings.SettingsPlatform
import com.metrolist.shared.ui.settings.peekCompanionPlatform
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.hours

/** Asks once whether this device may be counted, and reports it while the app is open. Nothing is sent before the answer. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PeekActiveCountPrompt(platform: SettingsPlatform) {
    if (!PeekActiveCount.isAvailable) return
    val settings = Settings.shared
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = settings.peekActiveCountEnabled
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

    // Closing the dialog without an answer asks again on the next launch.
    var closed by remember { mutableStateOf(false) }

    fun answer(allowed: Boolean) {
        settings.peekActiveCountEnabled = allowed
        settings.peekActiveCountAsked = true
    }

    val uriHandler = LocalUriHandler.current
    PopupVisibility(visible = !settings.peekActiveCountAsked && !closed) {
        AlertDialog(
            onDismissRequest = { closed = true },
            title = { Text(stringResource(Res.string.peek_active_count_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.peek_active_count_message))
                    TextButton(
                        onClick = { val _ = runCatching { uriHandler.openUri(PeekFork.PRIVACY_URL) } },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(Res.string.privacy_policy))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { answer(true) }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { answer(false) }, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.peek_active_count_no))
                }
            },
        )
    }
}
