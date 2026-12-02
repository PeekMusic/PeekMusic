package com.metrolist.shared.ui.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber

private const val PLAYER_LANDSCAPE_LOCK_NOTIFICATION = "com.peekmusic.playerLandscapeLockChanged"
private const val PLAYER_BARS_HIDDEN_NOTIFICATION = "com.peekmusic.playerBarsHiddenChanged"

@Composable
internal actual fun MobilePlayerWindowEffects(
    hideSystemBars: Boolean,
    lockLandscape: Boolean,
) {
    LaunchedEffect(lockLandscape) {
        postBoolNotification(PLAYER_LANDSCAPE_LOCK_NOTIFICATION, lockLandscape)
    }
    LaunchedEffect(hideSystemBars) {
        postBoolNotification(PLAYER_BARS_HIDDEN_NOTIFICATION, hideSystemBars)
    }
    DisposableEffect(Unit) {
        onDispose {
            postBoolNotification(PLAYER_LANDSCAPE_LOCK_NOTIFICATION, false)
            postBoolNotification(PLAYER_BARS_HIDDEN_NOTIFICATION, false)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun postBoolNotification(
    name: String,
    value: Boolean,
) {
    NSNotificationCenter.defaultCenter.postNotificationName(
        name,
        `object` = NSNumber(bool = value),
    )
}
