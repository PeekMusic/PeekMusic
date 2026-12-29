@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.album
import com.metrolist.shared.generated.resources.albums
import com.metrolist.shared.generated.resources.artists
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.chip_content_description
import com.metrolist.shared.generated.resources.filter_all
import com.metrolist.shared.generated.resources.more_options
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.generated.resources.peek_companion_unavailable
import com.metrolist.shared.generated.resources.peek_library_cover_ratings
import com.metrolist.shared.generated.resources.peek_ranking_create
import com.metrolist.shared.generated.resources.peek_ratings_average
import com.metrolist.shared.generated.resources.peek_ratings_bar_description
import com.metrolist.shared.generated.resources.peek_ratings_empty
import com.metrolist.shared.generated.resources.peek_ratings_no_results
import com.metrolist.shared.generated.resources.peek_ratings_not_found
import com.metrolist.shared.generated.resources.peek_ratings_search
import com.metrolist.shared.generated.resources.peek_ratings_search_failed
import com.metrolist.shared.generated.resources.peek_ratings_skipped
import com.metrolist.shared.generated.resources.peek_ratings_sort_average
import com.metrolist.shared.generated.resources.peek_ratings_sort_count
import com.metrolist.shared.generated.resources.peek_ratings_sort_rating
import com.metrolist.shared.generated.resources.peek_ratings_sort_recent
import com.metrolist.shared.generated.resources.peek_ratings_title
import com.metrolist.shared.generated.resources.play
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.shuffle
import com.metrolist.shared.generated.resources.songs
import com.metrolist.shared.generated.resources.sort_by_name
import com.metrolist.shared.generated.resources.title
import com.metrolist.shared.generated.resources.view_album
import com.metrolist.shared.generated.resources.view_artist
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.SortDirection
import com.metrolist.shared.peek.PEEK_RATINGS_COLLECTION
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekCompanionApi
import com.metrolist.shared.peek.PeekRatedSongs
import com.metrolist.shared.peek.PeekRatingGroup
import com.metrolist.shared.peek.PeekSongLookup
import com.metrolist.shared.peek.PeekSongLookup.Companion.missKey
import com.metrolist.shared.peek.rememberPeekPressSource
import com.metrolist.shared.peek.toSongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.Artwork
import com.metrolist.shared.ui.components.CollapsingTopAppBar
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.components.ExpressiveFilterChip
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
import com.metrolist.shared.ui.navigation.NavigationBackHandler
import com.metrolist.shared.ui.navigation.navigationPopupSource
import com.metrolist.shared.ui.navigation.widthBreakpoint
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.playback.listState
import com.metrolist.shared.ui.ranking.PeekRankingArtistPicker
import com.metrolist.shared.ui.ranking.PeekRankingExport
import com.metrolist.shared.ui.ranking.PeekRankingScreen
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.DragScrollableColumn
import com.metrolist.shared.ui.utils.carouselScroll
import com.metrolist.shared.ui.utils.desktopArrowScroll
import com.metrolist.shared.utils.containsNormalized
import com.metrolist.shared.utils.normalizeForSearch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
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
    ALBUM(SortDirection.ASCENDING),
}

private enum class PeekRatingGroupSort(
    val defaultDirection: SortDirection,
) {
    AVERAGE(SortDirection.DESCENDING),
    COUNT(SortDirection.DESCENDING),
    NAME(SortDirection.ASCENDING),
}

private enum class PeekRatingsView { SONGS, ARTISTS, ALBUMS }

/** PeekMusic: every song the user rated on Music Companion, to look through, play and rate again. */
@Composable
fun PeekRatingsScreen(
    onSongMenu: (SongItem) -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    rankingExport: PeekRankingExport? = null,
) {
    val playback = LocalPlaybackController.current
    val ratings by PeekCompanion.ratings.collectAsState()
    val ratedAlbums by PeekCompanion.ratedAlbums.collectAsState()
    val songs by PeekRatedSongs.songs.collectAsState()
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var view by rememberSaveable { mutableStateOf(PeekRatingsView.SONGS) }
    var openGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var makingImage by rememberSaveable { mutableStateOf(false) }
    var choosingArtists by rememberSaveable { mutableStateOf(false) }
    var chosenArtists by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var rating by remember { mutableStateOf<PeekCompanionApi.RatedSong?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val title = stringResource(Res.string.peek_ratings_title)

    LaunchedEffect(attempt) {
        loadFailed = false
        launch { PeekCompanion.loadRatedAlbums() }
        loadFailed = !PeekCompanion.loadRatings()
    }
    // Rating a song again changes the list, but not which videos are known
    val ratedIds = remember(ratings) { ratings?.mapTo(mutableSetOf()) { it.songId to it.videoId } }
    LaunchedEffect(ratedIds) { ratings?.let { PeekRatedSongs.prepare(it) } }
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

    val rated = ratings.orEmpty()
    val groups =
        remember(rated, ratedAlbums, view) {
            when (view) {
                PeekRatingsView.SONGS -> emptyList()
                PeekRatingsView.ARTISTS -> PeekRatingGroup.byArtist(rated)
                PeekRatingsView.ALBUMS -> PeekRatingGroup.byAlbum(rated, ratedAlbums)
            }
        }
    val openGroup = groups.find { it.id == openGroupId }
    NavigationBackHandler(enabled = openGroup != null) { openGroupId = null }

    // Kept here so that a list is where it was after looking at one of its artists or albums
    val songsState = rememberLazyListState()
    val artistsState = rememberLazyListState()
    val albumsState = rememberLazyListState()
    val viewPicker: @Composable () -> Unit = {
        ViewPicker(view) {
            view = it
            query = ""
        }
    }

    val pickerState = rememberSaveableStateHolder()
    val rankingGroups =
        remember(groups, openGroup, choosingArtists, chosenArtists) {
            if (choosingArtists) chosenArtists.mapNotNull { id -> groups.find { it.id == id } } else listOfNotNull(openGroup)
        }
    if (makingImage && rankingGroups.isNotEmpty() && rankingExport != null) {
        val isAlbum = view == PeekRatingsView.ALBUMS
        val rivals =
            remember(groups, isAlbum) {
                if (isAlbum) PeekRatingGroup.byAlbum(rated, ratedAlbums, withSingles = true) else groups
            }
        PeekRankingScreen(
            groups = rankingGroups,
            rivals = rivals,
            isAlbum = isAlbum,
            export = rankingExport,
            onNavigateBack = { makingImage = false },
            modifier = modifier,
            contentPadding = contentPadding,
        )
        return
    }
    if (choosingArtists && rankingExport != null) {
        // Search and position stay while the image is open
        pickerState.SaveableStateProvider("artists") {
            PeekRankingArtistPicker(
                artists = groups,
                selected = chosenArtists,
                onSelectedChange = { chosenArtists = it },
                onContinue = { makingImage = true },
                onNavigateBack = {
                    choosingArtists = false
                    chosenArtists = emptyList()
                },
                modifier = modifier,
                contentPadding = contentPadding,
            )
        }
        return
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(
        modifier
            .fillMaxSize()
            .then(if (onNavigateBack != null) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier),
    ) {
        if (onNavigateBack != null) {
            CollapsingTopAppBar(
                title = openGroup?.name ?: title,
                navigationIcon = {
                    IconButton(
                        onClick = { if (openGroup != null) openGroupId = null else onNavigateBack() },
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
            val listModifier = if (isWide) Modifier.widthIn(max = 840.dp) else Modifier.fillMaxWidth()
            val listPadding =
                PaddingValues(
                    start = if (isWide) 0.dp else MdSpacing.sm,
                    top = MdSpacing.xs,
                    end = if (isWide) 0.dp else MdSpacing.sm,
                    bottom = contentPadding.calculateBottomPadding() + MdSpacing.sm,
                )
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

                openGroup != null -> {
                    key(openGroup.id) {
                        RatedSongList(
                            rated = openGroup.songs,
                            songs = songs,
                            title = openGroup.name,
                            initialSort = PeekRatingsSort.ALBUM,
                            query = "",
                            state = rememberLazyListState(),
                            modifier = listModifier,
                            contentPadding = listPadding,
                            albumHeaders = view == PeekRatingsView.ARTISTS,
                            album = openGroup.takeIf { view == PeekRatingsView.ALBUMS },
                            onSongMenu = onSongMenu,
                            onRate = { rating = it },
                            cover = { GroupCover(openGroup, view, Modifier.size(96.dp)) },
                            intro = {
                                // Without an app bar this is the only way back and the only place for the name
                                if (onNavigateBack == null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { openGroupId = null }, shapes = IconButtonDefaults.shapes()) {
                                            Icon(
                                                MetrolistIcons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(Res.string.back),
                                            )
                                        }
                                        Text(
                                            openGroup.name,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            },
                            search = {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
                                    if (rankingExport != null) {
                                        CreateImageButton { makingImage = true }
                                    }
                                    GroupPageButton(openGroup, view, songs, onArtistClick, onAlbumClick)
                                }
                            },
                        )
                    }
                }

                view == PeekRatingsView.SONGS -> {
                    RatedSongList(
                        rated = rated,
                        songs = songs,
                        title = title,
                        initialSort = PeekRatingsSort.RATING,
                        query = query,
                        state = songsState,
                        modifier = listModifier,
                        contentPadding = listPadding,
                        albumHeaders = false,
                        album = null,
                        onSongMenu = onSongMenu,
                        onRate = { rating = it },
                        cover = { RatingsCover(Modifier.size(96.dp)) },
                        intro = viewPicker,
                        search = { InlineSearchField(query, { query = it }, stringResource(Res.string.peek_ratings_search)) },
                    )
                }

                else -> {
                    key(view) {
                        RatingGroupList(
                            groups = groups,
                            view = view,
                            query = query,
                            onQueryChange = { query = it },
                            state = if (view == PeekRatingsView.ARTISTS) artistsState else albumsState,
                            modifier = listModifier,
                            contentPadding = listPadding,
                            intro = viewPicker,
                            onOpen = { openGroupId = it.id },
                            onCreateImage = { choosingArtists = true }.takeIf { view == PeekRatingsView.ARTISTS && rankingExport != null },
                        )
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

@Composable
private fun RatedSongList(
    rated: List<PeekCompanionApi.RatedSong>,
    songs: Map<String, SongItem>,
    title: String,
    initialSort: PeekRatingsSort,
    query: String,
    state: LazyListState,
    modifier: Modifier,
    contentPadding: PaddingValues,
    albumHeaders: Boolean,
    album: PeekRatingGroup?,
    onSongMenu: (SongItem) -> Unit,
    onRate: (PeekCompanionApi.RatedSong) -> Unit,
    cover: @Composable () -> Unit,
    intro: @Composable () -> Unit,
    search: @Composable () -> Unit,
) {
    val playback = LocalPlaybackController.current
    val playing by remember(playback) { playback.listState }.collectAsState(playback.state.value.listState())
    val searching by PeekRatedSongs.searching.collectAsState()
    var sort by rememberSaveable { mutableStateOf(initialSort) }
    var direction by rememberSaveable { mutableStateOf(sort.defaultDirection) }
    var chosenRatings by rememberSaveable { mutableStateOf(emptyList<Double>()) }
    val ratings = remember(rated) { rated.map { it.rating }.distinct().sortedDescending() }
    // Rating the last song of a value again takes the value away
    val filter = remember(ratings, chosenRatings) { chosenRatings.filterTo(mutableSetOf()) { it in ratings } }
    val shown =
        remember(rated, query, sort, direction, filter) {
            val term = query.trim().normalizeForSearch()
            rated
                .filter { filter.isEmpty() || it.rating in filter }
                .filter { song ->
                    term.isEmpty() || song.title.containsNormalized(term) || song.artists.any { it.containsNormalized(term) } ||
                        song.album?.containsNormalized(term) == true
                }.sortedWith(sort.comparator(direction))
        }
    val misses = remember(Settings.shared.peekRatingPlaylistMisses) { PeekSongLookup.storedMisses(PeekSongLookup.currentWeek()) }

    fun play(index: Int?) = PeekRatedSongs.play(playback, shown, index, title, album)

    DragScrollableColumn(
        state = state,
        modifier = modifier.desktopArrowScroll(state),
        contentPadding = contentPadding,
    ) {
        item(key = "peek_ratings_header") {
            Column(
                Modifier.fillMaxWidth().padding(bottom = MdSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
            ) {
                intro()
                RatingSummary(rated, filter.mapTo(mutableSetOf()) { it.toInt() }, cover) { value ->
                    val ofBar = ratings.filter { it.toInt() == value }
                    chosenRatings = if (filter == ofBar.toSet()) emptyList() else ofBar
                }
                if (ratings.size > 1) {
                    RatingFilter(ratings, filter) { chosenRatings = it.toList() }
                }
                search()
                HeaderPlaybackButtons(
                    onPlayAll = { play(null) },
                    onShuffle = { PeekRatedSongs.shuffle(playback, shown, title, album) },
                    playLabel = stringResource(Res.string.play),
                    shuffleLabel = stringResource(Res.string.shuffle),
                    buttonHeight = ButtonDefaults.MediumContainerHeight,
                    modifier = Modifier.fillMaxWidth(),
                    playFirst = true,
                    tonalShuffle = true,
                    enabled = if (album != null) shown.isNotEmpty() else shown.any { it.songId in songs },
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
                                    PeekRatingsSort.ALBUM -> Res.string.album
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
                if (shown.isEmpty()) NoResults()
            }
        }
        itemsIndexed(shown, key = { _, song -> song.songId }) { index, song ->
            val known = songs[song.songId]
            // Shown as Music Companion names it, so list, search and sorting agree
            val display = remember(song, known) { song.toSongItem(known?.id ?: song.songId).withArtwork(known) }
            val current = known != null && known.id == playing.currentSongId
            Column {
                val albumTitle = song.album
                if (albumHeaders && sort == PeekRatingsSort.ALBUM && albumTitle != null &&
                    shown.getOrNull(index - 1)?.albumId != song.albumId
                ) {
                    Text(
                        albumTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .padding(
                                    start = MdSpacing.xs,
                                    top = MdSpacing.sm,
                                    bottom = MdSpacing.xs,
                                ).semantics { heading() },
                    )
                }
                SongListItem(
                    song = display,
                    onClick = { play(index) },
                    onShowMenu = { if (known != null) onSongMenu(known) else onRate(song) },
                    isCurrent = current,
                    isPlaying = current && playing.isPlaying,
                    clickableMetadata = false,
                    modifier = Modifier.alpha(if (known == null && song.missKey() in misses) 0.45f else 1f),
                    trailingContent = {
                        if (searching == song.songId) {
                            ContainedLoadingIndicator(Modifier.size(36.dp))
                        } else {
                            RatingPill(song.rating, Modifier.clickable(role = Role.Button) { onRate(song) })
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

/** Artists or albums with the average of their rated songs. */
@Composable
private fun RatingGroupList(
    groups: List<PeekRatingGroup>,
    view: PeekRatingsView,
    query: String,
    onQueryChange: (String) -> Unit,
    state: LazyListState,
    modifier: Modifier,
    contentPadding: PaddingValues,
    intro: @Composable () -> Unit,
    onOpen: (PeekRatingGroup) -> Unit,
    onCreateImage: (() -> Unit)?,
) {
    var sort by rememberSaveable { mutableStateOf(PeekRatingGroupSort.AVERAGE) }
    var direction by rememberSaveable { mutableStateOf(sort.defaultDirection) }
    val shown =
        remember(groups, query, sort, direction) {
            val term = query.trim().normalizeForSearch()
            groups
                .filter { group ->
                    term.isEmpty() || group.name.containsNormalized(term) ||
                        (view == PeekRatingsView.ALBUMS && group.artists.any { it.containsNormalized(term) })
                }.sortedWith(sort.comparator(direction))
        }
    DragScrollableColumn(
        state = state,
        modifier = modifier.desktopArrowScroll(state),
        contentPadding = contentPadding,
    ) {
        item(key = "peek_ratings_header") {
            Column(
                Modifier.fillMaxWidth().padding(bottom = MdSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(MdSpacing.sm),
            ) {
                intro()
                InlineSearchField(query, onQueryChange, stringResource(Res.string.peek_ratings_search))
                if (onCreateImage != null) CreateImageButton(onCreateImage)
                SortSplitButton(
                    options = PeekRatingGroupSort.entries,
                    selectedOption = sort,
                    optionLabel = {
                        stringResource(
                            when (it) {
                                PeekRatingGroupSort.AVERAGE -> Res.string.peek_ratings_sort_average
                                PeekRatingGroupSort.COUNT -> Res.string.peek_ratings_sort_count
                                PeekRatingGroupSort.NAME -> Res.string.sort_by_name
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
                if (shown.isEmpty()) NoResults()
            }
        }
        items(shown, key = { it.id }) { group ->
            val count = pluralStringResource(Res.plurals.n_song, group.count, group.count)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { onOpen(group) }
                        .padding(MdSpacing.xs),
            ) {
                GroupCover(group, view, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        group.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (view == PeekRatingsView.ALBUMS) "${group.artists.take(2).joinToString()} • $count" else count,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RatingPill(group.average.roundedToTenth())
            }
        }
    }
}

@Composable
private fun CreateImageButton(onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
        Icon(MetrolistIcons.Outlined.Image, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.peek_ranking_create))
    }
}

@Composable
private fun ViewPicker(
    selected: PeekRatingsView,
    onSelect: (PeekRatingsView) -> Unit,
) {
    val views = PeekRatingsView.entries
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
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
                Text(
                    stringResource(
                        when (view) {
                            PeekRatingsView.SONGS -> Res.string.songs
                            PeekRatingsView.ARTISTS -> Res.string.artists
                            PeekRatingsView.ALBUMS -> Res.string.albums
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun GroupCover(
    group: PeekRatingGroup,
    view: PeekRatingsView,
    modifier: Modifier,
) {
    val artist = view == PeekRatingsView.ARTISTS
    Artwork(
        thumbnail = group.imageUrl,
        icon = if (artist) MetrolistIcons.Filled.Person else MetrolistIcons.Filled.Album,
        modifier = modifier,
        iconSize = 28.dp,
        cornerRadius = 12.dp,
        shape = if (artist) CircleShape else RoundedCornerShape(12.dp),
    )
}

@Composable
private fun RatingsCover(modifier: Modifier) {
    val customCover = Settings.shared.collectionCovers[PEEK_RATINGS_COLLECTION]
    val coverModifier = modifier.clip(RoundedCornerShape(20.dp))
    if (customCover != null) {
        PlaylistCoverImage(customCover, coverModifier)
    } else {
        Image(painterResource(Res.drawable.peek_library_cover_ratings), contentDescription = null, modifier = coverModifier)
    }
}

/** Opens the normal artist or album page once one of the songs told us its ID on YouTube Music. */
@Composable
private fun GroupPageButton(
    group: PeekRatingGroup,
    view: PeekRatingsView,
    songs: Map<String, SongItem>,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (String) -> Unit,
) {
    val artist = view == PeekRatingsView.ARTISTS
    val pageId =
        remember(group, songs) {
            group.songs.firstNotNullOfOrNull { song ->
                val known = songs[song.songId]
                if (artist) {
                    known?.artists?.firstOrNull { it.name.equals(group.name, ignoreCase = true) }?.id
                } else {
                    known?.album?.takeIf { it.name.equals(group.name, ignoreCase = true) }?.id
                }
            }
        }
    if (pageId != null) {
        FilledTonalButton(
            onClick = { if (artist) onArtistClick(pageId) else onAlbumClick(pageId) },
            shapes = ButtonDefaults.shapes(),
        ) {
            Text(stringResource(if (artist) Res.string.view_artist else Res.string.view_album))
        }
    }
}

@Composable
private fun NoResults() {
    Text(stringResource(Res.string.peek_ratings_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun Double.roundedToTenth(): Double = (this * 10).roundToInt() / 10.0

private fun PeekRatingGroupSort.comparator(direction: SortDirection): Comparator<PeekRatingGroup> {
    val order: Comparator<PeekRatingGroup> =
        when (this) {
            PeekRatingGroupSort.AVERAGE -> compareBy { it.average }
            PeekRatingGroupSort.COUNT -> compareBy { it.count }
            PeekRatingGroupSort.NAME -> compareBy { it.name.normalizeForSearch() }
        }
    val directed = if (direction == SortDirection.DESCENDING) order.reversed() else order
    return if (this == PeekRatingGroupSort.AVERAGE) {
        compareByDescending<PeekRatingGroup> { it.count >= PeekRatingGroup.MIN_SONGS_TO_RANK }.then(directed).thenByDescending { it.count }
    } else {
        directed.thenByDescending { it.average }
    }
}

private fun SongItem.withArtwork(known: SongItem?): SongItem = if (thumbnail == null) copy(thumbnail = known?.thumbnail) else this

private fun PeekRatingsSort.comparator(direction: SortDirection): Comparator<PeekCompanionApi.RatedSong> {
    val order: Comparator<PeekCompanionApi.RatedSong> =
        when (this) {
            PeekRatingsSort.RATING -> {
                compareBy { it.rating }
            }

            PeekRatingsSort.RECENT -> {
                compareBy { it.ratedAt ?: Instant.DISTANT_PAST }
            }

            PeekRatingsSort.TITLE -> {
                compareBy { it.title.normalizeForSearch() }
            }

            PeekRatingsSort.ALBUM -> {
                compareBy(
                    { it.album?.normalizeForSearch().orEmpty() },
                    { it.albumId },
                    { it.discNumber },
                    { it.trackNumber },
                )
            }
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
    selected: Set<Int>,
    cover: @Composable () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    // A half rating belongs to the whole number below it, so 7 stands for 7 and 7.5
    val counts = remember(rated) { IntArray(11).also { counts -> rated.forEach { counts[it.rating.toInt().coerceIn(0, 10)]++ } } }
    // Music Companion leaves a 0 out of averages and counts
    val scored = remember(rated) { rated.filter { it.rating > 0 } }
    Column(verticalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MdSpacing.sm)) {
            cover()
            Column {
                Text(
                    pluralStringResource(Res.plurals.n_song, scored.size, scored.size),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (scored.isNotEmpty()) {
                    val average = (scored.sumOf { it.rating } / scored.size).roundedToTenth()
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
                val active = selected.isEmpty() || value in selected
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
                                this.selected = value in selected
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
                        fontWeight = if (value in selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/** One chip for each rating the user gave, so that 8 and 8.5 can be told apart; several can be chosen. */
@Composable
private fun RatingFilter(
    ratings: List<Double>,
    selected: Set<Double>,
    onSelect: (Set<Double>) -> Unit,
) {
    val scrollState = rememberScrollState()
    Row(
        Modifier.fillMaxWidth().carouselScroll(scrollState).horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs),
    ) {
        RatingChip(stringResource(Res.string.filter_all), selected.isEmpty()) { onSelect(emptySet()) }
        ratings.forEach { rating ->
            RatingChip(formatPeekRating(rating), rating in selected) {
                onSelect(if (rating in selected) selected - rating else selected + rating)
            }
        }
    }
}

@Composable
private fun RatingChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(Res.string.chip_content_description, text)
    ExpressiveFilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun RatingPill(
    rating: Double,
    clickModifier: Modifier = Modifier,
) {
    val tone = ratingTone(rating, MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .clip(CircleShape)
                .background(tone.background)
                .then(clickModifier)
                .widthIn(min = 44.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(formatPeekRating(rating), color = tone.content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

private val BarHeight = 72.dp
