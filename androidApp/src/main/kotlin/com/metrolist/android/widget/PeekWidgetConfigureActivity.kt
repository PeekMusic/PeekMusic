/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.metrolist.android.ui.theme.MetrolistTheme
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.done
import com.metrolist.shared.generated.resources.lyrics_text_position_center
import com.metrolist.shared.generated.resources.lyrics_text_position_left
import com.metrolist.shared.generated.resources.peek_widget_alignment
import com.metrolist.shared.generated.resources.peek_widget_colors
import com.metrolist.shared.generated.resources.peek_widget_colors_cover
import com.metrolist.shared.generated.resources.peek_widget_colors_custom
import com.metrolist.shared.generated.resources.peek_widget_colors_system
import com.metrolist.shared.generated.resources.peek_widget_custom_color
import com.metrolist.shared.generated.resources.peek_widget_custom_color_description
import com.metrolist.shared.generated.resources.peek_widget_opacity
import com.metrolist.shared.generated.resources.peek_widget_opacity_value
import com.metrolist.shared.generated.resources.peek_widget_player_setting_hint
import com.metrolist.shared.generated.resources.peek_widget_settings_title
import com.metrolist.shared.generated.resources.peek_widget_show_romanization
import com.metrolist.shared.generated.resources.peek_widget_show_translation
import com.metrolist.shared.generated.resources.peek_widget_text_size
import com.metrolist.shared.generated.resources.peek_widget_text_size_large
import com.metrolist.shared.generated.resources.peek_widget_text_size_normal
import com.metrolist.shared.generated.resources.small
import com.metrolist.shared.ui.settings.ThemeSeedColorSetting
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.android.ext.android.inject
import kotlin.math.roundToInt

/** Opened when the Peek widget is placed or long-pressed → settings; every change applies to that widget at once. */
class PeekWidgetConfigureActivity : ComponentActivity() {
    private val peekWidgetManager: PeekWidgetManager by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId =
            intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // The launcher keeps the widget even when this screen is left with back.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        enableEdgeToEdge()
        setContent {
            MetrolistTheme {
                val scope = rememberCoroutineScope()
                var config by remember { mutableStateOf(PeekWidgetConfigStore.get(appWidgetId)) }
                PeekWidgetSettings(
                    config = config,
                    onChange = { updated ->
                        config = updated
                        PeekWidgetConfigStore.set(appWidgetId, updated)
                        scope.launch { peekWidgetManager.refreshWidget(appWidgetId) }
                    },
                    onDone = ::finish,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeekWidgetSettings(
    config: PeekWidgetConfig,
    onChange: (PeekWidgetConfig) -> Unit,
    onDone: () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(Res.string.peek_widget_settings_title)) }) },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.peek_widget_opacity), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(Res.string.peek_widget_opacity_value, config.opacityPercent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = config.opacityPercent.toFloat(),
                    onValueChange = { onChange(config.copy(opacityPercent = (it / 5f).roundToInt() * 5)) },
                    valueRange = 0f..100f,
                    steps = 19,
                )
            }
            ChoiceSetting(
                title = Res.string.peek_widget_text_size,
                options =
                    listOf(
                        PeekWidgetTextSize.SMALL to Res.string.small,
                        PeekWidgetTextSize.NORMAL to Res.string.peek_widget_text_size_normal,
                        PeekWidgetTextSize.LARGE to Res.string.peek_widget_text_size_large,
                    ),
                selected = config.textSize,
                onSelect = { onChange(config.copy(textSize = it)) },
            )
            ChoiceSetting(
                title = Res.string.peek_widget_alignment,
                options =
                    listOf(
                        PeekWidgetAlignment.CENTER to Res.string.lyrics_text_position_center,
                        PeekWidgetAlignment.START to Res.string.lyrics_text_position_left,
                    ),
                selected = config.alignment,
                onSelect = { onChange(config.copy(alignment = it)) },
            )
            ChoiceSetting(
                title = Res.string.peek_widget_colors,
                options =
                    listOf(
                        PeekWidgetColorSource.COVER to Res.string.peek_widget_colors_cover,
                        PeekWidgetColorSource.SYSTEM to Res.string.peek_widget_colors_system,
                        PeekWidgetColorSource.CUSTOM to Res.string.peek_widget_colors_custom,
                    ),
                selected = config.colorSource,
                onSelect = { onChange(config.copy(colorSource = it)) },
            )
            if (config.colorSource == PeekWidgetColorSource.CUSTOM) {
                ThemeSeedColorSetting(
                    title = stringResource(Res.string.peek_widget_custom_color),
                    description = stringResource(Res.string.peek_widget_custom_color_description),
                    selectedValue = config.customColor,
                    onColorSelected = { onChange(config.copy(customColor = it)) },
                )
            }
            SwitchSetting(
                title = Res.string.peek_widget_show_romanization,
                checked = config.showRomanization,
                onCheckedChange = { onChange(config.copy(showRomanization = it)) },
            )
            SwitchSetting(
                title = Res.string.peek_widget_show_translation,
                checked = config.showTranslation,
                onCheckedChange = { onChange(config.copy(showTranslation = it)) },
            )
            Button(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(Res.string.done))
            }
        }
    }
}

@Composable
private fun <T> ChoiceSetting(
    title: StringResource,
    options: List<Pair<T, StringResource>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                ) {
                    Text(stringResource(label))
                }
            }
        }
    }
}

@Composable
private fun SwitchSetting(
    title: StringResource,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.peek_widget_player_setting_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
