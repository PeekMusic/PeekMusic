package com.metrolist.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.ui.menu.formatPeekRating
import com.metrolist.shared.ui.menu.ratingTone

/** PeekMusic: a Music Companion rating in the color of its value. */
@Composable
internal fun PeekRatingPill(
    rating: Double,
    modifier: Modifier = Modifier,
    clickModifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    minWidth: Dp = 44.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
) {
    val tone = ratingTone(rating, MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(CircleShape)
                .background(tone.background)
                .then(clickModifier)
                .widthIn(min = minWidth)
                .padding(contentPadding),
    ) {
        Text(formatPeekRating(rating), color = tone.content, style = style, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/** The user's own rating of [song] beside the ⋮ button of a list row; nothing for songs without one. */
@Composable
internal fun PeekSongRating(song: SongItem) {
    val index by PeekCompanion.ratingIndex.collectAsState()
    val rating = remember(index, song) { index.ratingOf(song) } ?: return
    PeekRatingPill(
        rating,
        modifier = Modifier.padding(start = 8.dp),
        style = MaterialTheme.typography.labelMedium,
        minWidth = 32.dp,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    )
}
