@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.more_options
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.generated.resources.peek_companion_unavailable
import com.metrolist.shared.generated.resources.peek_library_cover_ratings
import com.metrolist.shared.generated.resources.peek_ratings_average
import com.metrolist.shared.generated.resources.peek_ratings_bar_description
import com.metrolist.shared.generated.resources.peek_ratings_empty
import com.metrolist.shared.generated.resources.peek_ratings_no_results
import com.metrolist.shared.generated.resources.peek_ratings_not_found
import com.metrolist.shared.generated.resources.peek_ratings_search
import com.metrolist.shared.generated.resources.peek_ratings_search_failed
import com.metrolist.shared.generated.resources.peek_ratings_skipped
import com.metrolist.shared.generated.resources.peek_ratings_sort_rating
import com.metrolist.shared.generated.resources.peek_ratings_sort_recent
import com.metrolist.shared.generated.resources.peek_ratings_title
import com.metrolist.shared.generated.resources.play
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.shuffle
import com.metrolist.shared.generated.resources.title
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.SortDirection
import com.metrolist.shared.peek.PEEK_RATINGS_COLLECTION
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.peek.PeekRatedSongs
import com.metrolist.shared.peek.PeekSongLookup
import com.metrolist.shared.peek.PeekSongLookup.Companion.missKey
import com.metrolist.shared.peek.toSongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.CollapsingTopAppBar
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.components.HeaderPlaybackButtons
import com.metrolist.shared.ui.components.InlineSearchField
import com.metrolist.shared.ui.components.PlaylistCoverImage
import com.metrolist.shared.ui.components.PopupContent
import com.metrolist.shared.ui.components.SongListItem
import com.metrolist.shared.ui.components.SortSplitButton
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.menu.PeekCompanionRatingDialog
import com.metrolist.shared.ui.menu.formatPeekRating
import com.metrolist.shared.ui.menu.ratingTone
import com.metrolist.shared.ui.navigation.AdaptiveWidthBreakpoint
import com.metrolist.shared.ui.navigation.navigationPopupSource
import com.metrolist.shared.ui.navigation.widthBreakpoint
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.playback.listState
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.DragScrollableColumn
import com.metrolist.shared.ui.utils.desktopArrowScroll
import com.metrolist.shared.utils.containsNormalized
import com.metrolist.shared.utils.normalizeForSearch
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Instant

private enum class PeekRatingsSort(
    val defaultDirection: SortDirection,
) {
    RATING(SortDirection.DESCENDING),
    RECENT(SortDirection.DESCENDING),
    TITLE(SortDirection.ASCENDING),
}

/** PeekMusic: every song the user rated on Music Companion, to look through, play and rate again. */
@Composable
fun PeekRatingsScreen(
    onSongMenu: (SongItem) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val playback = LocalPlaybackController.current
    val playing by remember(playback) { playback.listState }.collectAsState(playback.state.value.listState())
    val ratings by PeekCompanion.ratings.collectAsState()
    val songs by PeekRatedSongs.songs.collectAsState()
    val searching by PeekRatedSongs.searching.collectAsState()
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(PeekRatingsSort.RATING) }
    var direction by rememberSaveable { mutableStateOf(sort.defaultDirection) }
    var bucket by rememberSaveable { mutableStateOf<Int?>(null) }
    var rating by remember { mutableStateOf<PeekCompanionApi.RatedSong?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val title = stringResource(Res.string.peek_ratings_title)

    LaunchedEffect(attempt) {
        loadFailed = false
        loadFailed = !PeekCompanion.loadRatings()
    }
    // Rating a song again changes the list, but not which videos are known
    val ratedIds = remember(ratings) { ratings?.mapTo(mutableSetOf()) { it.songId to it.videoId } }
    LaunchedEffect(ratedIds) { ratings?.let { PeekRatedSongs.prepare(it) } }

    val rated = ratings.orEmpty()
    val shown =
        remember(rated, query, sort, direction, bucket) {
            val term = query.trim().normalizeForSearch()
            rated
                .filter { bucket == null || it.rating.toInt() == bucket }
                .filter { song ->
                    term.isEmpty() || song.title.containsNormalized(term) || song.artists.any { it.containsNormalized(term) } ||
                        song.album?.containsNormalized(term) == true
                }.sortedWith(sort.comparator(direction))
        }

    LaunchedEffect(Unit) {
        PeekRatedSongs.problems.collectLatest { (song, problem) ->
            val message =
                when (problem) {
                    PeekRatedSongs.Problem.NOT_FOUND -> Res.string.peek_ratings_not_found
                    PeekRatedSongs.Problem.SKIPPED -> Res.string.peek_ratings_skipped
                    PeekRatedSongs.Problem.UNREACHABLE -> Res.string.peek_ratings_search_failed
                }
            snackbar.showSnackbar(getString(message, song))
        }
    }

    fun play(index: Int) = PeekRatedSongs.play(playback, shown, index, title)

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(
        modifier
            .fillMaxSize()
            .then(if (onNavigateBack != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier),
    ) {
        if (onNavigateBack != null) {
            CollapsingTopAppBar(
                title = title,
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.tvFocusHighlight(CircleShape),
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                scrollBehavior = scrollBehavior,
            )
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val isWide = maxWidth.widthBreakpoint >= AdaptiveWidthBreakpoint.MEDIUM
            when {
                ratings == null && loadFailed -> {
                    Message(stringResource(Res.string.peek_companion_unavailable)) {
                        Button(onClick = { attempt++ }, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.retry)) }
                    }
                }

                ratings == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
                }

                rated.isEmpty() -> {
                    Message(stringResource(Res.string.peek_ratings_empty))
                }

                else -> {
                    val listState = rememberLazyListState()
                    val misses =
                        remember(Settings.shared.peekRatingPlaylistMisses) {
                            PeekSongLookup.storedMisses(PeekSongLookup.currentWeek())
                        }
                    DragScrollableColumn(
                        state = listState,
                        modifier =
                            (if (isWide) Modifier.widthIn(max = 840.dp) else Modifier.fillMaxWidth())
                                .desktopArrowScroll(listState),
                        contentPadding =
                            PaddingValues(
                                start = if (isWide) 0.dp else MdSpacing.sm,
                                top = MdSpacing.xs,
                                end = if (isWide) 0.dp else MdSpacing.sm,
                                bottom = contentPadding.calculateBottomPadding() + MdSpacing.sm,
                            ),
                    ) {
                        item(key = "peek_ratings_header") {
                            Column(
                                Modifier.fillMaxWidth().padding(bottom = MdSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
                            ) {
                                RatingSummary(rated, bucket) { bucket = it.takeIf { it != bucket } }
                                InlineSearchField(query, { query = it }, stringResource(Res.string.peek_ratings_search))
                                HeaderPlaybackButtons(
                                    onPlayAll = { play(shown.indexOfFirst { it.songId in songs }.coerceAtLeast(0)) },
                                    onShuffle = {
                                        playback.shuffleQueue(
                                            shown.mapNotNull { songs[it.songId] }.distinctBy(SongItem::id),
                                            title,
                                        )
                                    },
                                    playLabel = stringResource(Res.string.play),
                                    shuffleLabel = stringResource(Res.string.shuffle),
                                    buttonHeight = ButtonDefaults.MediumContainerHeight,
                                    modifier = Modifier.fillMaxWidth(),
                                    playFirst = true,
                                    tonalShuffle = true,
                                    enabled = shown.any { it.songId in songs },
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SortSplitButton(
                                        options = PeekRatingsSort.entries,
                                        selectedOption = sort,
                                        optionLabel = {
                                            stringResource(
                                                when (it) {
                                                    PeekRatingsSort.RATING -> Res.string.peek_ratings_sort_rating
                                                    PeekRatingsSort.RECENT -> Res.string.peek_ratings_sort_recent
                                                    PeekRatingsSort.TITLE -> Res.string.title
                                                },
                                            )
                                        },
                                        onOptionSelected = {
                                            sort = it
                                            direction = it.defaultDirection
                                        },
                                        direction = direction,
                                        onDirectionChange = { direction = it },
                                        trailingContainerHeight = SplitButtonDefaults.SmallContainerHeight,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (shown.size != rated.size) {
                                        Text(
                                            pluralStringResource(Res.plurals.n_song, shown.size, shown.size),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (shown.isEmpty()) {
                                    Text(
                                        stringResource(Res.string.peek_ratings_no_results),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        itemsIndexed(shown, key = { _, song -> song.songId }) { index, song ->
                            val known = songs[song.songId]
                            // Shown as Music Companion names it, so list, search and sorting agree
                            val display = remember(song, known) { song.toSongItem(known?.id ?: song.songId).withArtwork(known) }
                            val current = known != null && known.id == playing.currentSongId
                            SongListItem(
                                song = display,
                                onClick = { play(index) },
                                onShowMenu = { if (known != null) onSongMenu(known) else rating = song },
                                isCurrent = current,
                                isPlaying = current && playing.isPlaying,
                                clickableMetadata = false,
                                modifier = Modifier.alpha(if (known == null && song.missKey() in misses) 0.45f else 1f),
                                trailingContent = {
                                    if (searching == song.songId) {
                                        ContainedLoadingIndicator(Modifier.size(36.dp))
                                    } else {
                                        RatingPill(song.rating) { rating = song }
                                    }
                                    if (known != null) {
                                        IconButton(
                                            modifier = Modifier.navigationPopupSource(),
                                            onClick = { onSongMenu(known) },
                                            shapes = IconButtonDefaults.shapes(),
                                        ) {
                                            Icon(
                                                MetrolistIcons.Default.MoreVert,
                                                contentDescription = stringResource(Res.string.more_options),
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.size(48.dp))
                                    }
                                },
                            )
                        }
                    }
                }
            }
            SnackbarHost(
                snackbar,
                Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
            )
        }
    }

    PopupContent(rating) { song ->
        PeekCompanionRatingDialog(
            song = song.toSongItem(songs[song.songId]?.id ?: song.songId).withArtwork(songs[song.songId]),
            onDismiss = { rating = null },
            rated =
                PeekCompanionApi.Song(
                    songId = song.songId,
                    title = song.title,
                    artists = song.artists,
                    album = song.album,
                    imageUrl = song.imageUrl,
                    durationMs = song.durationMs,
                    rating = song.rating,
                ),
        )
    }
}

private fun SongItem.withArtwork(known: SongItem?): SongItem = if (thumbnail == null) copy(thumbnail = known?.thumbnail) else this

private fun PeekRatingsSort.comparator(direction: SortDirection): Comparator<PeekCompanionApi.RatedSong> {
    val order: Comparator<PeekCompanionApi.RatedSong> =
        when (this) {
            PeekRatingsSort.RATING -> compareBy { it.rating }
            PeekRatingsSort.RECENT -> compareBy { it.ratedAt ?: Instant.DISTANT_PAST }
            PeekRatingsSort.TITLE -> compareBy { it.title.normalizeForSearch() }
        }
    val directed = if (direction == SortDirection.DESCENDING) order.reversed() else order
    return if (this == PeekRatingsSort.RATING) directed.thenByDescending { it.ratedAt ?: Instant.DISTANT_PAST } else directed
}

@Composable
private fun Message(
    text: String,
    action: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().padding(MdSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MdSpacing.sm, Alignment.CenterVertically),
    ) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        action()
    }
}

/** Count, average and how often each rating was given; tapping a bar shows only the songs with that rating. */
@Composable
private fun RatingSummary(
    rated: List<PeekCompanionApi.RatedSong>,
    selected: Int?,
    onSelect: (Int) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    // A half rating belongs to the whole number below it, so 7 stands for 7 and 7.5
    val counts = remember(rated) { IntArray(11).also { counts -> rated.forEach { counts[it.rating.toInt().coerceIn(0, 10)]++ } } }
    // Music Companion leaves a 0 out of averages and counts
    val scored = remember(rated) { rated.filter { it.rating > 0 } }
    Column(verticalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
            val customCover = Settings.shared.collectionCovers[PEEK_RATINGS_COLLECTION]
            val coverModifier = Modifier.size(96.dp).clip(RoundedCornerShape(20.dp))
            if (customCover != null) {
                PlaylistCoverImage(customCover, coverModifier)
            } else {
                Image(painterResource(Res.drawable.peek_library_cover_ratings), contentDescription = null, modifier = coverModifier)
            }
            Column {
                Text(
                    pluralStringResource(Res.plurals.n_song, scored.size, scored.size),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (scored.isNotEmpty()) {
                    val average = (scored.sumOf { it.rating } / scored.size * 10).roundToInt() / 10.0
                    Text(
                        stringResource(Res.string.peek_ratings_average, formatPeekRating(average)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            val highest = counts.max().coerceAtLeast(1)
            counts.forEachIndexed { value, count ->
                val description = stringResource(Res.string.peek_ratings_bar_description, value, count)
                val active = selected == null || selected == value
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = count > 0) { onSelect(value) }
                            .clearAndSetSemantics {
                                contentDescription = description
                                role = Role.Button
                                this.selected = selected == value
                                if (count > 0) {
                                    onClick {
                                        onSelect(value)
                                        true
                                    }
                                }
                            }.padding(vertical = 4.dp),
                ) {
                    Text(
                        if (count > 0) count.toString() else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                            .height(if (count == 0) 2.dp else (BarHeight * count / highest).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                if (count == 0) {
                                    MaterialTheme.colorScheme.outlineVariant
                                } else {
                                    ratingTone(value.toDouble(), dark).accent.copy(alpha = if (active) 1f else 0.3f)
                                },
                            ),
                    )
                    Text(
                        value.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected == value) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun RatingPill(
    rating: Double,
    onClick: () -> Unit,
) {
    val tone = ratingTone(rating, MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(tone.background)
                .clickable(role = Role.Button, onClick = onClick)
                .widthIn(min = 44.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(formatPeekRating(rating), color = tone.content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

private val BarHeight = 72.dp
