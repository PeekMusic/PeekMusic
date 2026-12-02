package com.metrolist.shared.ui.mobile

import androidx.compose.runtime.Composable

@Composable
internal expect fun MobilePlayerWindowEffects(
    hideSystemBars: Boolean,
    lockLandscape: Boolean,
)
