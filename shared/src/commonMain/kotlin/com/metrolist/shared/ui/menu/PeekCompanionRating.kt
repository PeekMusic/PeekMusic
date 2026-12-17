/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.peek_companion_choose
import com.metrolist.shared.generated.resources.peek_companion_choose_description
import com.metrolist.shared.generated.resources.peek_companion_not_in_catalog
import com.metrolist.shared.generated.resources.peek_companion_rate
import com.metrolist.shared.generated.resources.peek_companion_rating_failed
import com.metrolist.shared.generated.resources.peek_companion_rating_none
import com.metrolist.shared.generated.resources.peek_companion_rating_remove
import com.metrolist.shared.generated.resources.peek_companion_rating_value
import com.metrolist.shared.generated.resources.peek_companion_unavailable
import com.metrolist.shared.generated.resources.save
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.ui.components.PlayerMenuAction
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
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

/** Rates [song] on Music Companion, asking first which catalogue song it is when the match is not certain. */
@Composable
fun PeekCompanionRatingDialog(
    song: SongItem,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var state by remember(song.id) { mutableStateOf<PeekCompanion.SongState>(PeekCompanion.SongState.Loading) }
    var draft by remember(song.id) { mutableStateOf<Double?>(null) }
    var saving by remember(song.id) { mutableStateOf(false) }
    var failed by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        val loaded = PeekCompanion.songState(song)
        state = loaded
        draft = (loaded as? PeekCompanion.SongState.Matched)?.song?.rating?.takeIf { it >= 0 }
    }

    fun save(
        matched: PeekCompanionApi.Song,
        rating: Double?,
    ) {
        saving = true
        failed = false
        scope.launch {
            val saved = PeekCompanion.rate(song, matched, rating)
            saving = false
            if (saved == null) failed = true else onDismiss()
        }
    }

    val current = state
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                stringResource(
                    if (current is PeekCompanion.SongState.Ambiguous) Res.string.peek_companion_choose else Res.string.peek_companion_rate,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (current) {
                    PeekCompanion.SongState.Loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }

                    is PeekCompanion.SongState.Matched -> {
                        Text(
                            draft?.let { stringResource(Res.string.peek_companion_rating_value, formatRating(it)) }
                                ?: stringResource(Res.string.peek_companion_rating_none),
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                        Slider(
                            value = (draft ?: 0.0).toFloat(),
                            onValueChange = { draft = (it * 2).roundToInt() / 2.0 },
                            valueRange = 0f..10f,
                            // Half steps as on Music Companion
                            steps = 19,
                            enabled = !saving,
                        )
                        if (failed) {
                            Text(
                                stringResource(Res.string.peek_companion_rating_failed),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    is PeekCompanion.SongState.Ambiguous -> {
                        Text(stringResource(Res.string.peek_companion_choose_description), style = MaterialTheme.typography.bodyMedium)
                        current.candidates.forEach { candidate ->
                            CandidateRow(candidate) {
                                state = PeekCompanion.SongState.Loading
                                scope.launch {
                                    val chosen = PeekCompanion.choose(song, candidate)
                                    state = chosen
                                    draft = (chosen as? PeekCompanion.SongState.Matched)?.song?.rating?.takeIf { it >= 0 }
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
            if (current is PeekCompanion.SongState.Matched) {
                TextButton(onClick = { save(current.song, draft) }, enabled = !saving && draft != null && draft != current.song.rating) {
                    Text(stringResource(Res.string.save))
                }
            }
        },
        dismissButton = {
            if (current is PeekCompanion.SongState.Matched && current.song.rating != null) {
                TextButton(onClick = { save(current.song, null) }, enabled = !saving) {
                    Text(stringResource(Res.string.peek_companion_rating_remove))
                }
            } else {
                TextButton(onClick = onDismiss, enabled = !saving) {
                    Text(stringResource(Res.string.close))
                }
            }
        },
    )
}

@Composable
private fun CandidateRow(
    candidate: PeekCompanionApi.Song,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(candidate.title) },
        supportingContent = {
            Text(listOfNotNull(candidate.artists.joinToString().ifBlank { null }, candidate.album).joinToString(" · "))
        },
        leadingContent =
            candidate.imageUrl?.let { url ->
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

private fun formatRating(rating: Double): String = if (rating % 1.0 == 0.0) rating.toInt().toString() else rating.toString()
