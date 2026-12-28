package com.metrolist.shared.utils

internal expect fun systemCountryCode(): String

/** PeekMusic: Unicode NFKD normalization for DirectCanvasProvider, which runs on iOS here. */
internal expect fun normalizeNfkd(value: String): String
