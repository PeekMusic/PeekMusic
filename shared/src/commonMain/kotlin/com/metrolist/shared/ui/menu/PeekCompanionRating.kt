/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.menu

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.peek_companion_choose
import com.metrolist.shared.generated.resources.peek_companion_choose_description
import com.metrolist.shared.generated.resources.peek_companion_choose_external_description
import com.metrolist.shared.generated.resources.peek_companion_community
import com.metrolist.shared.generated.resources.peek_companion_ignore
import com.metrolist.shared.generated.resources.peek_companion_ignore_failed
import com.metrolist.shared.generated.resources.peek_companion_ignored
import com.metrolist.shared.generated.resources.peek_companion_not_in_catalog
import com.metrolist.shared.generated.resources.peek_companion_other_ratings
import com.metrolist.shared.generated.resources.peek_companion_rate
import com.metrolist.shared.generated.resources.peek_companion_rating_decrease
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_0
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_1
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_10
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_2
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_3
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_4
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_5
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_6
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_7
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_8
import com.metrolist.shared.generated.resources.peek_companion_rating_desc_9
import com.metrolist.shared.generated.resources.peek_companion_rating_failed
import com.metrolist.shared.generated.resources.peek_companion_rating_increase
import com.metrolist.shared.generated.resources.peek_companion_rating_out_of
import com.metrolist.shared.generated.resources.peek_companion_rating_remove
import com.metrolist.shared.generated.resources.peek_companion_rating_zero_note
import com.metrolist.shared.generated.resources.peek_companion_show_again
import com.metrolist.shared.generated.resources.peek_companion_unavailable
import com.metrolist.shared.generated.resources.save
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.settings.displayNames
import com.metrolist.shared.ui.components.PlayerMenuAction
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.utils.toPolygonShape
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** PeekMusic: the player menu entry for Music Companion, shown only while a paired account may rate. */
@Composable
fun peekCompanionRateMenuAction(
    song: SongItem?,
    onOpen: () -> Unit,
): PlayerMenuAction? {
    val account by PeekCompanion.account.collectAsState()
    if (song == null || account?.canRate != true) return null
    return PlayerMenuAction(MetrolistIcons.Outlined.Star, stringResource(Res.string.peek_companion_rate), onClick = onOpen)
}

/**
 * Rates [song] on Music Companion with the website's rating panel, asking first which catalogue song it is
 * when the match is not certain. A page that knows the catalogue song passes it as [rated].
 */
@Composable
fun PeekCompanionRatingDialog(
    song: SongItem,
    rated: PeekCompanionApi.Song? = null,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var state by remember(song.id) { mutableStateOf(rated?.let { PeekCompanion.SongState.Matched(it) } ?: PeekCompanion.SongState.Loading) }
    var draft by remember(song.id) { mutableStateOf(rated?.rating) }
    var saving by remember(song.id) { mutableStateOf(false) }
    var failure by remember(song.id) { mutableStateOf<StringResource?>(null) }
    val revision by PeekCompanion.revision.collectAsState()
    LaunchedEffect(song.id, revision) {
        if (rated != null || saving) return@LaunchedEffect
        val loaded = PeekCompanion.songState(song)
        // What the user is choosing right now stays
        if (draft == state.storedRating()) draft = loaded.storedRating()
        state = loaded
    }

    fun save(
        matched: PeekCompanionApi.Song,
        rating: Double?,
    ) {
        saving = true
        failure = null
        scope.launch {
            val saved = PeekCompanion.rate(song, matched, rating)
            saving = false
            if (saved == null) failure = Res.string.peek_companion_rating_failed else onDismiss()
        }
    }

    fun setHidden(
        matched: PeekCompanionApi.Song,
        hidden: Boolean,
    ) {
        saving = true
        failure = null
        scope.launch {
            val saved = PeekCompanion.setHidden(song, matched, hidden)
            saving = false
            // Stays open, so a slip can be taken back right away
            if (saved == null) failure = Res.string.peek_companion_ignore_failed else state = saved
        }
    }

    val current = state
    val ignored = (current as? PeekCompanion.SongState.Matched)?.song?.hidden == true
    val canRate = current is PeekCompanion.SongState.Matched && !ignored
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            if (current is PeekCompanion.SongState.Ambiguous || current is PeekCompanion.SongState.External) {
                Text(stringResource(Res.string.peek_companion_choose))
            } else {
                SongHeader(song)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (current) {
                    PeekCompanion.SongState.Loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }

                    is PeekCompanion.SongState.Matched -> {
                        if (ignored) {
                            Text(stringResource(Res.string.peek_companion_ignored), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            RatingPanel(value = draft, onValueChange = { draft = it }, enabled = !saving)
                        }
                        TextButton(onClick = { setHidden(current.song, !ignored) }, enabled = !saving) {
                            Icon(
                                if (ignored) MetrolistIcons.Filled.Visibility else MetrolistIcons.Filled.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(stringResource(if (ignored) Res.string.peek_companion_show_again else Res.string.peek_companion_ignore))
                        }
                        OtherRatings(current.song.songId)
                        failure?.let {
                            Text(
                                stringResource(it),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    is PeekCompanion.SongState.Ambiguous -> {
                        Text(stringResource(Res.string.peek_companion_choose_description), style = MaterialTheme.typography.bodyMedium)
                        current.candidates.forEach { candidate ->
                            CandidateRow(candidate.title, candidate.artists, candidate.album, candidate.imageUrl) {
                                state = PeekCompanion.SongState.Loading
                                scope.launch {
                                    val chosen = PeekCompanion.choose(song, candidate)
                                    state = chosen
                                    draft = chosen.storedRating()
                                }
                            }
                        }
                    }

                    is PeekCompanion.SongState.External -> {
                        Text(
                            stringResource(Res.string.peek_companion_choose_external_description),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        current.candidates.forEach { candidate ->
                            CandidateRow(candidate.title, candidate.artists, candidate.album, candidate.imageUrl) {
                                state = PeekCompanion.SongState.Loading
                                scope.launch {
                                    val chosen = PeekCompanion.chooseExternal(song, candidate)
                                    state = chosen
                                    draft = chosen.storedRating()
                                }
                            }
                        }
                    }

                    PeekCompanion.SongState.NotInCatalog -> {
                        Text(stringResource(Res.string.peek_companion_not_in_catalog))
                    }

                    PeekCompanion.SongState.Unavailable -> {
                        Text(stringResource(Res.string.peek_companion_unavailable))
                    }
                }
            }
        },
        confirmButton = {
            if (current is PeekCompanion.SongState.Matched && !ignored) {
                TextButton(onClick = { save(current.song, draft) }, enabled = !saving && draft != null && draft != current.storedRating()) {
                    Text(stringResource(Res.string.save))
                }
            }
        },
        dismissButton = {
            Row {
                if (current is PeekCompanion.SongState.Matched && !ignored && current.storedRating() != null) {
                    TextButton(
                        onClick = { save(current.song, null) },
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(Res.string.peek_companion_rating_remove))
                    }
                }
                TextButton(onClick = onDismiss, enabled = !saving) {
                    Text(stringResource(if (canRate) Res.string.cancel else Res.string.close))
                }
            }
        },
    )
}

private fun PeekCompanion.SongState.storedRating(): Double? = (this as? PeekCompanion.SongState.Matched)?.song?.rating?.takeIf { it >= 0 }

@Composable
private fun SongHeader(song: SongItem) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(
            model = song.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artists.displayNames(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Music Companion's rating panel: score in a cookie shape with half steps, description, slider and quick picks. */
@Composable
private fun RatingPanel(
    value: Double?,
    onValueChange: (Double) -> Unit,
    enabled: Boolean,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val tone = value?.let { ratingTone(it, dark) }
    val shapeColor by animateColorAsState(tone?.background ?: MaterialTheme.colorScheme.surfaceContainerHigh)
    val shapeContent by animateColorAsState(tone?.content ?: MaterialTheme.colorScheme.onSurfaceVariant)
    val rotation by animateFloatAsState(
        ((value ?: 0.0) * 20).toFloat(),
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
    )
    val cookie = MaterialShapes.Cookie9Sided.toPolygonShape()

    fun step(delta: Double) {
        val base = value ?: 5.0
        onValueChange((((base + delta) * 2).roundToInt() / 2.0).coerceIn(0.0, 10.0))
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            StepButton(
                MetrolistIcons.Filled.Remove,
                stringResource(Res.string.peek_companion_rating_decrease),
                enabled && (value == null || value > 0),
            ) { step(-0.5) }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(112.dp)) {
                Box(Modifier.matchParentSize().rotate(rotation).background(shapeColor, cookie))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        value?.let(::formatRating) ?: "—",
                        color = shapeContent,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 34.sp,
                    )
                    Text(
                        stringResource(Res.string.peek_companion_rating_out_of),
                        color = shapeContent.copy(alpha = 0.76f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            StepButton(
                MetrolistIcons.Filled.Add,
                stringResource(Res.string.peek_companion_rating_increase),
                enabled && (value == null || value < 10),
            ) { step(0.5) }
        }

        if (value != null) {
            Text(
                ratingDescription(value),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        val accent = tone?.accent ?: MaterialTheme.colorScheme.primary
        Slider(
            value = (value ?: 0.0).toFloat(),
            onValueChange = { onValueChange((it * 2).roundToInt() / 2.0) },
            valueRange = 0f..10f,
            // Half steps as on Music Companion
            steps = 19,
            enabled = enabled,
            colors =
                SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    activeTickColor = accent.contentColor(),
                    inactiveTrackColor = accent.copy(alpha = 0.25f),
                    inactiveTickColor = accent,
                ),
        )

        if (value == 0.0) {
            Text(
                stringResource(Res.string.peek_companion_rating_zero_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0..5, 6..10).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { number ->
                        QuickPick(number, value, dark, enabled, Modifier.weight(1f)) { onValueChange(number.toDouble()) }
                    }
                    // Keeps both rows' pills the same width
                    if (row.count() < 6) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** The community score and friends' ratings in one line; nothing while there are none, also without the permission. */
@Composable
private fun OtherRatings(songId: String) {
    var others by remember(songId) { mutableStateOf<PeekCompanionApi.OtherRatings?>(null) }
    LaunchedEffect(songId) { others = PeekCompanion.otherRatings(songId) }
    val community = others?.community
    val friends = others?.friends.orEmpty()
    if (community == null && friends.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(Res.string.peek_companion_other_ratings),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            community?.let { OtherRating(stringResource(Res.string.peek_companion_community), it.score) }
            friends.forEach { OtherRating(it.username, it.rating) }
        }
    }
}

@Composable
private fun OtherRating(
    name: String,
    rating: Double,
) {
    val tone = ratingTone(rating, MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .clip(CircleShape)
                .background(tone.background)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) {},
    ) {
        Text(name, color = tone.content, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Text(formatPeekRating(rating), color = tone.content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        modifier = Modifier.size(42.dp),
    ) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun QuickPick(
    number: Int,
    value: Double?,
    dark: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    // A half rating such as 7.5 lights up both neighbours, as on Music Companion
    val active = value != null && (number == floor(value).toInt() || number == ceil(value).toInt())
    val tone = ratingTone(number.toDouble(), dark)
    val background by animateColorAsState(if (active) tone.background else MaterialTheme.colorScheme.surfaceContainerHigh)
    val content by animateColorAsState(if (active) tone.content else MaterialTheme.colorScheme.onSurfaceVariant)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(background)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Text(
            number.toString(),
            color = content,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun ratingDescription(rating: Double): String =
    stringResource(
        when (floor(rating).toInt()) {
            0 -> Res.string.peek_companion_rating_desc_0
            1 -> Res.string.peek_companion_rating_desc_1
            2 -> Res.string.peek_companion_rating_desc_2
            3 -> Res.string.peek_companion_rating_desc_3
            4 -> Res.string.peek_companion_rating_desc_4
            5 -> Res.string.peek_companion_rating_desc_5
            6 -> Res.string.peek_companion_rating_desc_6
            7 -> Res.string.peek_companion_rating_desc_7
            8 -> Res.string.peek_companion_rating_desc_8
            9 -> Res.string.peek_companion_rating_desc_9
            else -> Res.string.peek_companion_rating_desc_10
        },
    )

internal class RatingTone(
    val background: Color,
    val content: Color,
    val accent: Color,
)

/** Music Companion's rating colours (`src/utils/ratingPalette.ts`), so a score looks the same in both apps. */
internal fun ratingTone(
    rating: Double,
    dark: Boolean,
): RatingTone =
    when {
        rating >= 9 -> {
            if (dark) {
                RatingTone(Color(0xFF15472B), Color(0xFFA7F3C4), Color(0xFF6EE7A0))
            } else {
                RatingTone(Color(0xFFD2F5DE), Color(0xFF0B4D26), Color(0xFF1B874B))
            }
        }

        rating >= 7.5 -> {
            if (dark) {
                RatingTone(Color(0xFF373580), Color(0xFFE2DFFF), Color(0xFFC3C0FF))
            } else {
                RatingTone(Color(0xFFE2DFFF), Color(0xFF1F1E73), Color(0xFF4A48A8))
            }
        }

        rating >= 6 -> {
            if (dark) {
                RatingTone(Color(0xFF164552), Color(0xFFB5EBF5), Color(0xFF75D5E8))
            } else {
                RatingTone(Color(0xFFD6F0F5), Color(0xFF0A4B5C), Color(0xFF1B7B93))
            }
        }

        rating >= 4 -> {
            if (dark) {
                RatingTone(Color(0xFF57370A), Color(0xFFFFDCA3), Color(0xFFFFB74D))
            } else {
                RatingTone(Color(0xFFFFEAC4), Color(0xFF5E3800), Color(0xFFB26A00))
            }
        }

        else -> {
            if (dark) {
                RatingTone(Color(0xFF69191E), Color(0xFFFFDAD6), Color(0xFFFFB4AB))
            } else {
                RatingTone(Color(0xFFFFDAD6), Color(0xFF690005), Color(0xFFBA1A1A))
            }
        }
    }

private fun Color.contentColor(): Color = if (luminance() > 0.5f) Color.Black else Color.White

@Composable
private fun CandidateRow(
    title: String,
    artists: List<String>,
    album: String?,
    imageUrl: String?,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = {
            Text(listOfNotNull(artists.joinToString().ifBlank { null }, album).joinToString(" · "))
        },
        leadingContent =
            imageUrl?.let { url ->
                {
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
            },
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
    )
}

private fun formatRating(rating: Double): String = formatPeekRating(rating)

/** A Music Companion rating as the website shows it: 7, 7.5. */
fun formatPeekRating(rating: Double): String = if (rating % 1.0 == 0.0) rating.toInt().toString() else rating.toString()
