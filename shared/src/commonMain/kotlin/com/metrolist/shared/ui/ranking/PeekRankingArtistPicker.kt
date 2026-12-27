@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.ranking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.n_selected
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.generated.resources.peek_ranking_choose_artists
import com.metrolist.shared.generated.resources.peek_ranking_choose_artists_hint
import com.metrolist.shared.generated.resources.peek_ranking_create
import com.metrolist.shared.generated.resources.peek_ratings_no_results
import com.metrolist.shared.generated.resources.peek_ratings_search
import com.metrolist.shared.peek.PeekRatingGroup
import com.metrolist.shared.ui.components.Artwork
import com.metrolist.shared.ui.components.InlineSearchField
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.NavigationBackHandler
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.DragScrollableColumn
import com.metrolist.shared.ui.utils.desktopArrowScroll
import com.metrolist.shared.utils.containsNormalized
import com.metrolist.shared.utils.normalizeForSearch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** PeekMusic: picks the artists who share one ranking image, by their ID and in the order they appear in it. */
@Composable
internal fun PeekRankingArtistPicker(
    artists: List<PeekRatingGroup>,
    selected: List<String>,
    onSelectedChange: (List<String>) -> Unit,
    onContinue: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    // Those with many ratings make the best images
    val sorted =
        remember(artists) {
            artists.sortedWith(compareByDescending<PeekRatingGroup> { it.count }.thenBy { it.name.normalizeForSearch() })
        }
    val shown =
        remember(sorted, query) {
            val term = query.trim().normalizeForSearch()
            if (term.isEmpty()) sorted else sorted.filter { it.name.containsNormalized(term) }
        }

    NavigationBackHandler(enabled = true, onBack = onNavigateBack)
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopAppBar(
            title = { Text(stringResource(Res.string.peek_ranking_choose_artists)) },
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.tvFocusHighlight(CircleShape),
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
            },
        )
        Box(Modifier.weight(1f).widthIn(max = 840.dp).fillMaxWidth()) {
            DragScrollableColumn(
                state = state,
                modifier = Modifier.fillMaxSize().desktopArrowScroll(state),
                contentPadding = PaddingValues(horizontal = MdSpacing.sm, vertical = MdSpacing.xs),
            ) {
                item(key = "peek_ranking_picker_header") {
                    Column(Modifier.padding(bottom = MdSpacing.xs), verticalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
                        Text(
                            stringResource(Res.string.peek_ranking_choose_artists_hint, PeekRanking.MAX_ARTISTS),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        InlineSearchField(query, { query = it }, stringResource(Res.string.peek_ratings_search))
                        if (shown.isEmpty()) {
                            Text(stringResource(Res.string.peek_ratings_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(shown, key = { it.id }) { artist ->
                    val checked = artist.id in selected
                    ArtistRow(artist, checked, enabled = checked || selected.size < PeekRanking.MAX_ARTISTS) {
                        onSelectedChange(if (checked) selected - artist.id else selected + artist.id)
                    }
                }
            }
        }
        Row(
            Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .padding(
                    start = MdSpacing.sm,
                    top = MdSpacing.xs,
                    end = MdSpacing.sm,
                    bottom = contentPadding.calculateBottomPadding() + MdSpacing.sm,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm),
        ) {
            Text(
                pluralStringResource(Res.plurals.n_selected, selected.size, selected.size),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onContinue, enabled = selected.isNotEmpty(), shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.peek_ranking_create))
            }
        }
    }
}

@Composable
private fun ArtistRow(
    artist: PeekRatingGroup,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
                .alpha(if (enabled) 1f else 0.45f)
                .padding(MdSpacing.xs),
    ) {
        Artwork(
            thumbnail = artist.imageUrl,
            icon = MetrolistIcons.Filled.Person,
            modifier = Modifier.size(56.dp),
            iconSize = 28.dp,
            cornerRadius = 12.dp,
            shape = CircleShape,
        )
        Column(Modifier.weight(1f)) {
            Text(
                artist.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(Res.plurals.n_song, artist.count, artist.count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
