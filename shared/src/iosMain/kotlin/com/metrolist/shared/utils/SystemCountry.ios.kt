package com.metrolist.shared.utils

import platform.Foundation.NSLocale
import platform.Foundation.NSString
import platform.Foundation.countryCode
import platform.Foundation.currentLocale
import platform.Foundation.decomposedStringWithCompatibilityMapping

internal actual fun systemCountryCode(): String = NSLocale.currentLocale.countryCode.orEmpty()

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun normalizeNfkd(value: String): String = (value as NSString).decomposedStringWithCompatibilityMapping
