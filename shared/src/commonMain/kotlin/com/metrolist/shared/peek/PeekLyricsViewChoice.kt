/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.peek

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.lyrics
import com.metrolist.shared.generated.resources.peek_lyrics_view_off
import com.metrolist.shared.generated.resources.peek_title
import org.jetbrains.compose.resources.stringResource

/** What the player shows of the lyrics: the full lyrics view, the Peek line, or nothing. */
enum class PeekLyricsView {
    LYRICS,
    PEEK,
    OFF,
}

/** Lyrics / Peek / Off as connected buttons that bounce like the player's. */
@Composable
fun PeekLyricsViewChoice(
    selected: PeekLyricsView,
    onSelect: (PeekLyricsView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels =
        mapOf(
            PeekLyricsView.LYRICS to stringResource(Res.string.lyrics),
            PeekLyricsView.PEEK to stringResource(Res.string.peek_title),
            PeekLyricsView.OFF to stringResource(Res.string.peek_lyrics_view_off),
        )
    val views = PeekLyricsView.entries
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        views.forEachIndexed { index, view ->
            ToggleButton(
                checked = view == selected,
                onCheckedChange = { onSelect(view) },
                shapes =
                    when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        views.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                interactionSource = rememberPeekPressSource(),
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(labels.getValue(view), maxLines = 1)
            }
        }
    }
}
