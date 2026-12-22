/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalUriHandler
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_not_now
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.continue_action
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.peek_active_count_no
import com.metrolist.shared.generated.resources.peek_companion_connect
import com.metrolist.shared.generated.resources.peek_companion_connected_as
import com.metrolist.shared.ui.onboarding.OnboardingPage
import com.metrolist.shared.ui.onboarding.OnboardingPageContent
import com.metrolist.shared.ui.settings.PeekCompanionPairingDialog
import com.metrolist.shared.ui.settings.SettingsPlatform
import org.jetbrains.compose.resources.stringResource

/** Texts and buttons of the pages in [PeekOnboarding.closingPages], the same on every platform. */
@Composable
fun peekClosingPageContent(
    page: OnboardingPage,
    step: Int,
    stepCount: Int,
    onConnect: () -> Unit,
    onNext: () -> Unit,
    onBack: (() -> Unit)?,
): OnboardingPageContent {
    val account by PeekCompanion.account.collectAsState()
    val connected = account
    val primaryLabel: String
    val secondaryLabel: String?
    val onPrimary: () -> Unit
    val onSecondary: (() -> Unit)?
    var description = page.peekDescription()
    if (page == OnboardingPage.PEEK_COMPANION) {
        val leave = {
            PeekNews.markSeen()
            onNext()
        }
        if (connected == null) {
            primaryLabel = stringResource(Res.string.peek_companion_connect)
            secondaryLabel = stringResource(Res.string.action_not_now)
            onPrimary = onConnect
            onSecondary = leave
        } else {
            description = stringResource(Res.string.peek_companion_connected_as, connected.username)
            primaryLabel = stringResource(Res.string.continue_action)
            secondaryLabel = null
            onPrimary = leave
            onSecondary = null
        }
    } else {
        primaryLabel = stringResource(Res.string.ok)
        secondaryLabel = stringResource(Res.string.peek_active_count_no)
        onPrimary = {
            PeekActiveCount.answer(true)
            onNext()
        }
        onSecondary = {
            PeekActiveCount.answer(false)
            onNext()
        }
    }
    return OnboardingPageContent(
        page = page,
        title = page.peekTitle(),
        description = description,
        icon = page.peekIcon(),
        step = step,
        stepCount = stepCount,
        primaryLabel = primaryLabel,
        secondaryLabel = secondaryLabel,
        isWorking = false,
        error = null,
        backLabel = stringResource(Res.string.back),
        onPrimary = onPrimary,
        onSecondary = onSecondary,
        onBack = onBack,
    )
}

/** The pairing dialog over the Music Companion page while [connecting]. */
@Composable
fun PeekOnboardingPairing(
    page: OnboardingPage,
    platform: SettingsPlatform,
    connecting: Boolean,
    onClose: () -> Unit,
) {
    if (page != OnboardingPage.PEEK_COMPANION || !connecting) return
    val uriHandler = LocalUriHandler.current
    PeekCompanionPairingDialog(
        platform = platform,
        onOpenUrl = { url -> val _ = runCatching { uriHandler.openUri(url) } },
        onDismiss = onClose,
    )
}
