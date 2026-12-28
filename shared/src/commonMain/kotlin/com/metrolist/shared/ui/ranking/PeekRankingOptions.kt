package com.metrolist.shared.ui.ranking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.automatic
import com.metrolist.shared.generated.resources.filter_all
import com.metrolist.shared.generated.resources.none
import com.metrolist.shared.generated.resources.peek_ranking_background
import com.metrolist.shared.generated.resources.peek_ranking_background_color
import com.metrolist.shared.generated.resources.peek_ranking_background_cover
import com.metrolist.shared.generated.resources.peek_ranking_blur
import com.metrolist.shared.generated.resources.peek_ranking_color_number
import com.metrolist.shared.generated.resources.peek_ranking_format
import com.metrolist.shared.generated.resources.peek_ranking_format_jpeg_hint
import com.metrolist.shared.generated.resources.peek_ranking_format_png_hint
import com.metrolist.shared.generated.resources.peek_ranking_name
import com.metrolist.shared.generated.resources.peek_ranking_name_other
import com.metrolist.shared.generated.resources.peek_ranking_neon_color
import com.metrolist.shared.generated.resources.peek_ranking_range
import com.metrolist.shared.generated.resources.peek_ranking_range_from
import com.metrolist.shared.generated.resources.peek_ranking_range_to
import com.metrolist.shared.generated.resources.peek_ranking_rival_type
import com.metrolist.shared.generated.resources.peek_ranking_style
import com.metrolist.shared.generated.resources.peek_ranking_style_expressive
import com.metrolist.shared.generated.resources.peek_ranking_style_glass
import com.metrolist.shared.generated.resources.peek_ranking_style_liquid
import com.metrolist.shared.generated.resources.peek_ranking_style_neon
import com.metrolist.shared.generated.resources.peek_ranking_top_10
import com.metrolist.shared.generated.resources.peek_ranking_type_ep
import com.metrolist.shared.generated.resources.peek_ranking_type_single
import com.metrolist.shared.ui.components.Artwork
import com.metrolist.shared.ui.components.ExpressiveFilterChip
import com.metrolist.shared.ui.components.ExpressiveSwitch
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.carouselScroll
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

internal enum class PeekRankingSongs { ALL, TOP_10, RANGE }

internal enum class PeekRankingName { ACCOUNT, OTHER, NONE }

internal enum class PeekRankingBackgroundKind { AUTOMATIC, COLOR, COVER }

/** The options each artist has for themselves when several get their own images. */
internal data class PeekRankingLook(
    val background: PeekRankingBackgroundKind = PeekRankingBackgroundKind.AUTOMATIC,
    /** Null for the first color there is. */
    val color: Color? = null,
    val blur: Int = 0,
    val thoughts: String = "",
    /** What to compare with, by its ID; null for the closest one. */
    val better: String? = null,
    val worse: String? = null,
) {
    companion object {
        private const val FIELDS = 7

        val MapSaver: Saver<Map<String, PeekRankingLook>, Any> =
            listSaver(
                save = { looks ->
                    looks.flatMap { (id, look) ->
                        listOf(id, look.background.name, look.color?.toArgb(), look.blur, look.thoughts, look.better, look.worse)
                    }
                },
                restore = { fields ->
                    fields.chunked(FIELDS).associate {
                        it[0] as String to
                            PeekRankingLook(
                                background = PeekRankingBackgroundKind.valueOf(it[1] as String),
                                color = (it[2] as Int?)?.let(::Color),
                                blur = it[3] as Int,
                                thoughts = it[4] as String,
                                better = it[5] as String?,
                                worse = it[6] as String?,
                            )
                    }
                },
            )
    }
}

@Composable
internal fun OptionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = MdSpacing.sm, bottom = MdSpacing.xs),
    )
}

/** One choice out of a few under a [title]. */
@Composable
internal fun <T> ChipChoice(
    title: String?,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    if (title != null) OptionTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
        options.forEach { (option, label) ->
            ExpressiveFilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
internal fun StyleChoice(
    selected: PeekRankingStyle,
    onSelect: (PeekRankingStyle) -> Unit,
    neonAccent: Color,
    onNeonAccentChange: (Color) -> Unit,
) {
    ChipChoice(
        stringResource(Res.string.peek_ranking_style),
        listOf(
            PeekRankingStyle.EXPRESSIVE to stringResource(Res.string.peek_ranking_style_expressive),
            PeekRankingStyle.GLASS to stringResource(Res.string.peek_ranking_style_glass),
            PeekRankingStyle.NEON to stringResource(Res.string.peek_ranking_style_neon),
            PeekRankingStyle.LIQUID to stringResource(Res.string.peek_ranking_style_liquid),
        ),
        selected,
        onSelect,
    )
    if (selected == PeekRankingStyle.NEON) {
        OptionTitle(stringResource(Res.string.peek_ranking_neon_color))
        ColorChoice(PeekRankingNeonAccents, neonAccent, { it }, onNeonAccentChange)
    }
}

@Composable
internal fun SongChoice(
    title: String,
    selection: PeekRankingSongs,
    total: Int,
    from: String,
    to: String,
    onSelect: (PeekRankingSongs) -> Unit,
    onFromChange: (String) -> Unit,
    onToChange: (String) -> Unit,
) {
    ChipChoice(
        title,
        listOfNotNull(
            PeekRankingSongs.ALL to stringResource(Res.string.filter_all),
            (PeekRankingSongs.TOP_10 to stringResource(Res.string.peek_ranking_top_10)).takeIf { total > 10 },
            PeekRankingSongs.RANGE to stringResource(Res.string.peek_ranking_range),
        ),
        selection,
        onSelect,
    )
    if (selection == PeekRankingSongs.RANGE) {
        Row(Modifier.padding(vertical = MdSpacing.xs), horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
            PlaceField(stringResource(Res.string.peek_ranking_range_from), from, onFromChange, Modifier.weight(1f))
            PlaceField(stringResource(Res.string.peek_ranking_range_to), to, onToChange, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PlaceField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it in '0'..'9' }.take(4)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
internal fun NameChoice(
    account: String?,
    selected: PeekRankingName,
    onSelect: (PeekRankingName) -> Unit,
    other: String,
    onOtherChange: (String) -> Unit,
) {
    ChipChoice(
        stringResource(Res.string.peek_ranking_name),
        listOfNotNull(
            account?.let { PeekRankingName.ACCOUNT to "@$it" },
            PeekRankingName.OTHER to stringResource(Res.string.peek_ranking_name_other),
            PeekRankingName.NONE to stringResource(Res.string.none),
        ),
        selected,
        onSelect,
    )
    if (selected == PeekRankingName.OTHER) {
        OutlinedTextField(
            value = other,
            onValueChange = { onOtherChange(it.take(40)) },
            label = { Text(stringResource(Res.string.peek_ranking_name_other)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = MdSpacing.xs),
        )
    }
}

/** [palette] is what the cover offers, or the fixed colors when several artists share an image, which then has no cover. */
@Composable
internal fun BackgroundChoice(
    look: PeekRankingLook,
    style: PeekRankingStyle,
    palette: List<Color>,
    hasCover: Boolean,
    onChange: (PeekRankingLook) -> Unit,
) {
    ChipChoice(
        stringResource(Res.string.peek_ranking_background),
        listOfNotNull(
            PeekRankingBackgroundKind.AUTOMATIC to stringResource(Res.string.automatic),
            PeekRankingBackgroundKind.COLOR to stringResource(Res.string.peek_ranking_background_color),
            (PeekRankingBackgroundKind.COVER to stringResource(Res.string.peek_ranking_background_cover)).takeIf { hasCover },
        ),
        look.background,
    ) { onChange(look.copy(background = it)) }
    when (look.background) {
        PeekRankingBackgroundKind.AUTOMATIC -> {}

        PeekRankingBackgroundKind.COLOR -> {
            Box(Modifier.padding(top = MdSpacing.xs)) {
                ColorChoice(palette, look.color ?: palette.firstOrNull(), style::background) { onChange(look.copy(color = it)) }
            }
        }

        PeekRankingBackgroundKind.COVER -> {
            val label = stringResource(Res.string.peek_ranking_blur)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = look.blur.toFloat(),
                    onValueChange = { onChange(look.copy(blur = it.roundToInt())) },
                    valueRange = 0f..PeekRankingBackground.MAX_BLUR.toFloat(),
                    modifier = Modifier.weight(1f).semantics { contentDescription = label },
                )
                Text(
                    look.blur.toString(),
                    Modifier.width(28.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Round colors to pick from, each shown as [display] turns it out. */
@Composable
private fun ColorChoice(
    colors: List<Color>,
    selected: Color?,
    display: (Color) -> Color,
    onSelect: (Color) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
    ) {
        colors.forEachIndexed { index, color ->
            val shown = display(color)
            val isSelected = color == selected
            val description = stringResource(Res.string.peek_ranking_color_number, index + 1)
            Box(
                Modifier
                    .size(48.dp)
                    .tvFocusHighlight(CircleShape)
                    .clip(CircleShape)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(color) }
                    .semantics { contentDescription = description }
                    .padding(4.dp)
                    .background(shown, CircleShape)
                    .border(
                        if (isSelected) 3.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(
                        MetrolistIcons.Filled.Check,
                        contentDescription = null,
                        tint = if (shown.luminance() > 0.3f) Color.Black else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Things rated better or worse next to each other, the closest first. */
@Composable
internal fun RivalChoice(
    title: String,
    rivals: List<PeekRankingRival>,
    selected: PeekRankingRival?,
    isAlbum: Boolean,
    onSelect: (PeekRankingRival) -> Unit,
) {
    if (rivals.isEmpty()) return
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = MdSpacing.xs),
    )
    val state = rememberLazyListState()
    LazyRow(Modifier.carouselScroll(state), state, horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
        items(rivals, key = { it.id }) { rival ->
            val isSelected = rival.id == selected?.id
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .width(96.dp)
                    .tvFocusHighlight(shape)
                    .clip(shape)
                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(rival) }
                    .padding(MdSpacing.xs),
            ) {
                val color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                Artwork(
                    thumbnail = rival.imageUrl,
                    icon = if (isAlbum) MetrolistIcons.Filled.Album else MetrolistIcons.Filled.Person,
                    modifier = Modifier.size(80.dp),
                    iconSize = 32.dp,
                    cornerRadius = 12.dp,
                    shape = if (isAlbum) RoundedCornerShape(12.dp) else CircleShape,
                )
                Text(
                    rival.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val type =
                    when (rival.albumType) {
                        "ep" -> stringResource(Res.string.peek_ranking_type_ep)
                        "single" -> stringResource(Res.string.peek_ranking_type_single)
                        else -> null
                    }
                val average = rival.average.toOneDecimal()
                Text(
                    if (type == null) average else stringResource(Res.string.peek_ranking_rival_type, average, type),
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun FormatChoice(
    selected: PeekRankingFormat,
    summary: String,
    onSelect: (PeekRankingFormat) -> Unit,
) {
    ChipChoice(
        stringResource(Res.string.peek_ranking_format),
        PeekRankingFormat.entries.map { it to it.name },
        selected,
        onSelect,
    )
    val hint =
        when (selected) {
            PeekRankingFormat.JPEG -> Res.string.peek_ranking_format_jpeg_hint
            PeekRankingFormat.PNG -> Res.string.peek_ranking_format_png_hint
        }
    Text(
        "$summary · ${stringResource(hint)}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = MdSpacing.xs),
    )
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        ExpressiveSwitch(checked, onCheckedChange = null)
    }
}
