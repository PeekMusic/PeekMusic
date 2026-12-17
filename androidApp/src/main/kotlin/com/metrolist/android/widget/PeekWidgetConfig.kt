/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.settings.Settings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal enum class PeekWidgetTextSize(
    val scale: Float,
) {
    SMALL(0.85f),
    NORMAL(1f),
    LARGE(1.2f),
}

internal enum class PeekWidgetAlignment {
    CENTER,
    START,
}

internal enum class PeekWidgetColorSource {
    COVER,
    SYSTEM,
    CUSTOM,
}

/** One placed Peek widget's own look; romanization and translation can only be hidden, the player decides if they exist. */
@Serializable
internal data class PeekWidgetConfig(
    val opacityPercent: Int = 100,
    val textSize: PeekWidgetTextSize = PeekWidgetTextSize.NORMAL,
    val alignment: PeekWidgetAlignment = PeekWidgetAlignment.CENTER,
    val showRomanization: Boolean = true,
    val showTranslation: Boolean = true,
    val colorSource: PeekWidgetColorSource = PeekWidgetColorSource.COVER,
    /** Seed for [PeekWidgetColorSource.CUSTOM], stored like the app's own theme color. */
    val customColor: Long = 0L,
)

/** Per-widget settings, stored as one JSON map keyed by appWidgetId so backups carry them along. */
internal object PeekWidgetConfigStore {
    private val json = Json { ignoreUnknownKeys = true }

    fun get(appWidgetId: Int): PeekWidgetConfig = all()[appWidgetId.toString()] ?: PeekWidgetConfig()

    fun set(
        appWidgetId: Int,
        config: PeekWidgetConfig,
    ) {
        Settings.shared.peekWidgetConfigs = json.encodeToString(all() + (appWidgetId.toString() to config))
    }

    fun remove(appWidgetIds: IntArray) {
        val removed = appWidgetIds.map(Int::toString).toSet()
        val current = all()
        if (current.keys.none { it in removed }) return
        Settings.shared.peekWidgetConfigs = json.encodeToString(current - removed)
    }

    private fun all(): Map<String, PeekWidgetConfig> =
        runCatching { json.decodeFromString<Map<String, PeekWidgetConfig>>(Settings.shared.peekWidgetConfigs) }
            .getOrDefault(emptyMap())
}
