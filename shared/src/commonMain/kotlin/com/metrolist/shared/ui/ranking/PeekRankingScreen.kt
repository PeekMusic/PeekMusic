@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.ranking

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.artists
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.filter_all
import com.metrolist.shared.generated.resources.n_artist
import com.metrolist.shared.generated.resources.n_song
import com.metrolist.shared.generated.resources.peek_companion_title
import com.metrolist.shared.generated.resources.peek_ranking_album_review
import com.metrolist.shared.generated.resources.peek_ranking_artist_ranking
import com.metrolist.shared.generated.resources.peek_ranking_cover_page
import com.metrolist.shared.generated.resources.peek_ranking_failed
import com.metrolist.shared.generated.resources.peek_ranking_legend_1
import com.metrolist.shared.generated.resources.peek_ranking_legend_3
import com.metrolist.shared.generated.resources.peek_ranking_legend_5
import com.metrolist.shared.generated.resources.peek_ranking_legend_7
import com.metrolist.shared.generated.resources.peek_ranking_legend_9
import com.metrolist.shared.generated.resources.peek_ranking_page
import com.metrolist.shared.generated.resources.peek_ranking_range
import com.metrolist.shared.generated.resources.peek_ranking_range_from
import com.metrolist.shared.generated.resources.peek_ranking_range_to
import com.metrolist.shared.generated.resources.peek_ranking_saved
import com.metrolist.shared.generated.resources.peek_ranking_show_name
import com.metrolist.shared.generated.resources.peek_ranking_songs_each
import com.metrolist.shared.generated.resources.peek_ranking_style
import com.metrolist.shared.generated.resources.peek_ranking_style_expressive
import com.metrolist.shared.generated.resources.peek_ranking_style_glass
import com.metrolist.shared.generated.resources.peek_ranking_style_liquid
import com.metrolist.shared.generated.resources.peek_ranking_style_neon
import com.metrolist.shared.generated.resources.peek_ranking_title
import com.metrolist.shared.generated.resources.peek_ranking_top_10
import com.metrolist.shared.generated.resources.peek_ranking_top_songs
import com.metrolist.shared.generated.resources.peek_ranking_tracklist
import com.metrolist.shared.generated.resources.peek_ratings_sort_rating
import com.metrolist.shared.generated.resources.save
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.generated.resources.songs
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekRatingGroup
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.components.ExpressiveFilterChip
import com.metrolist.shared.ui.components.ExpressiveSwitch
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.AdaptiveWidthBreakpoint
import com.metrolist.shared.ui.navigation.NavigationBackHandler
import com.metrolist.shared.ui.navigation.widthBreakpoint
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.configurePreparedArtwork
import com.metrolist.shared.ui.utils.toImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.seconds

/** The images of a ranking. They are drawn one at a time, because all pages of a long ranking would not fit in memory. */
class PeekRankingImages internal constructor(
    val name: String,
    val count: Int,
    private val render: (Int) -> ImageBitmap,
) {
    suspend fun image(index: Int): ImageBitmap = withContext(Dispatchers.Default) { render(index) }
}

/** How this device saves and shares ranking images. Both throw when it did not work. */
class PeekRankingExport(
    val save: suspend (PeekRankingImages) -> Unit,
    val share: suspend (PeekRankingImages) -> Unit,
)

private enum class PeekRankingSongs { ALL, TOP_10, RANGE }

/** PeekMusic: makes images of the user's ranking of an album, an artist or several artists together, as the Music Companion website does. */
@Composable
internal fun PeekRankingScreen(
    groups: List<PeekRatingGroup>,
    isAlbum: Boolean,
    export: PeekRankingExport,
    onNavigateBack: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
) {
    val ranking = remember(groups, isAlbum) { PeekRanking(groups, isAlbum) }
    val total = ranking.places
    var style by rememberSaveable { mutableStateOf(PeekRankingStyle.EXPRESSIVE) }
    var selection by rememberSaveable { mutableStateOf(PeekRankingSongs.ALL) }
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf(minOf(10, total).toString()) }
    var withCover by rememberSaveable { mutableStateOf(true) }
    var withName by rememberSaveable { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    val range =
        when (selection) {
            PeekRankingSongs.ALL -> {
                1..total
            }

            PeekRankingSongs.TOP_10 -> {
                1..10
            }

            PeekRankingSongs.RANGE -> {
                val first = (from.toIntOrNull() ?: 1).coerceIn(1, total)
                first..(to.toIntOrNull() ?: total).coerceIn(first, total)
            }
        }
    val selected = remember(ranking, range) { ranking.select(range) }
    val pages = remember(ranking, selected, withCover) { ranking.pages(selected, withCover) }
    val artwork = rememberRankingArtwork(ranking.imageUrls)
    val account by PeekCompanion.account.collectAsState()
    val texts = rankingTexts(ranking, range, selected.size)
    val textStyle = MaterialTheme.typography.bodyLarge
    val songCovers = rememberSongCovers(pages, style)
    val username = account?.username?.takeIf { withName }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val renderer =
        remember(ranking, selected, texts, username, artwork, songCovers, style, measurer, textStyle) {
            if (artwork == null || songCovers == null) return@remember null
            PeekRankingRenderer.create(
                style = style,
                content =
                    PeekRankingContent(
                        ranking = ranking,
                        texts = texts,
                        songCount = selected.size,
                        username = username,
                        artworks = artwork.images,
                        songCovers = songCovers,
                        colors = artwork.colors,
                        edges = artwork.edges,
                    ),
                measurer = measurer,
                textStyle = TextStyle(fontFamily = textStyle.fontFamily, localeList = textStyle.localeList),
            )
        }

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    fun export(saved: Boolean) {
        val renderer = renderer ?: return
        val shown = pages
        busy = true
        scope.launch {
            val message =
                try {
                    val images = PeekRankingImages(ranking.name, shown.size) { renderer.render(shown[it]) }
                    if (saved) {
                        export.save(images)
                        getPluralString(Res.plurals.peek_ranking_saved, shown.size, shown.size)
                    } else {
                        export.share(images)
                        null
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    getString(Res.string.peek_ranking_failed)
                } finally {
                    busy = false
                }
            if (message != null) snackbar.showSnackbar(message)
        }
    }

    NavigationBackHandler(enabled = true, onBack = onNavigateBack)
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(Res.string.peek_ranking_title)) },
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
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth.widthBreakpoint >= AdaptiveWidthBreakpoint.MEDIUM
            val previewHeight = maxHeight * 0.6f
            val pager: @Composable (Modifier) -> Unit = { PagePreview(pages, renderer, it) }
            val options: @Composable () -> Unit = {
                StyleSelection(style) { style = it }
                if (!isAlbum && total > 1) {
                    val title = stringResource(if (ranking.isShared) Res.string.peek_ranking_songs_each else Res.string.songs)
                    SongSelection(title, selection, total, from, to, { selection = it }, { from = it }, { to = it })
                }
                SwitchRow(stringResource(Res.string.peek_ranking_cover_page), withCover) { withCover = it }
                if (withCover && account != null) SwitchRow(stringResource(Res.string.peek_ranking_show_name), withName) { withName = it }
            }
            val buttons: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth().padding(top = MdSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs),
                ) {
                    val enabled = renderer != null && !busy
                    FilledTonalButton(
                        onClick = { export(saved = true) },
                        modifier = Modifier.weight(1f),
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        ButtonContent(MetrolistIcons.Filled.Download, stringResource(Res.string.save))
                    }
                    Button(
                        onClick = { export(saved = false) },
                        modifier = Modifier.weight(1f),
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        ButtonContent(MetrolistIcons.Filled.Share, stringResource(Res.string.share))
                    }
                }
            }
            val bottom = contentPadding.calculateBottomPadding() + MdSpacing.sm
            if (isWide) {
                Row(
                    Modifier.fillMaxSize().padding(start = MdSpacing.md, end = MdSpacing.md, bottom = bottom),
                    horizontalArrangement = Arrangement.spacedBy(MdSpacing.md),
                ) {
                    pager(Modifier.weight(1f))
                    Column(Modifier.width(320.dp)) {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { options() }
                        buttons()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(start = MdSpacing.sm, end = MdSpacing.sm, bottom = bottom)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        pager(Modifier.heightIn(max = previewHeight))
                        options()
                    }
                    buttons()
                }
            }
            if (busy) ContainedLoadingIndicator(Modifier.align(Alignment.Center))
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 56.dp))
        }
    }
}

/** The images as they will be saved, one per page. */
@Composable
private fun PagePreview(
    pages: List<PeekRankingPage>,
    renderer: PeekRankingRenderer?,
    modifier: Modifier,
) {
    val state = rememberPagerState { pages.size }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state, Modifier.weight(1f, fill = false), pageSpacing = MdSpacing.sm) { index ->
            val description = stringResource(Res.string.peek_ranking_page, index + 1, pages.size)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .aspectRatio(PEEK_RANKING_WIDTH.toFloat() / PEEK_RANKING_HEIGHT)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .semantics { contentDescription = description },
                    contentAlignment = Alignment.Center,
                ) {
                    val page = pages.getOrNull(index)
                    var image by remember { mutableStateOf<ImageBitmap?>(null) }
                    LaunchedEffect(renderer, page) {
                        // The old image stays until the new one is ready
                        if (renderer != null && page != null) image = withContext(Dispatchers.Default) { renderer.render(page) }
                    }
                    val shown = image
                    if (shown == null) {
                        ContainedLoadingIndicator()
                    } else {
                        Image(shown, contentDescription = null, modifier = Modifier.fillMaxSize(), filterQuality = FilterQuality.High)
                    }
                }
            }
        }
        if (pages.size > 1) {
            Text(
                "${state.currentPage + 1} / ${pages.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = MdSpacing.xs),
            )
        }
    }
}

@Composable
private fun OptionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = MdSpacing.sm, bottom = MdSpacing.xs),
    )
}

@Composable
private fun StyleSelection(
    selected: PeekRankingStyle,
    onSelect: (PeekRankingStyle) -> Unit,
) {
    OptionTitle(stringResource(Res.string.peek_ranking_style))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
        PeekRankingStyle.entries.forEach { style ->
            ExpressiveFilterChip(
                selected = style == selected,
                onClick = { onSelect(style) },
                label = {
                    Text(
                        stringResource(
                            when (style) {
                                PeekRankingStyle.EXPRESSIVE -> Res.string.peek_ranking_style_expressive
                                PeekRankingStyle.GLASS -> Res.string.peek_ranking_style_glass
                                PeekRankingStyle.NEON -> Res.string.peek_ranking_style_neon
                                PeekRankingStyle.LIQUID -> Res.string.peek_ranking_style_liquid
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun SongSelection(
    title: String,
    selection: PeekRankingSongs,
    total: Int,
    from: String,
    to: String,
    onSelect: (PeekRankingSongs) -> Unit,
    onFromChange: (String) -> Unit,
    onToChange: (String) -> Unit,
) {
    OptionTitle(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs)) {
        PeekRankingSongs.entries.filter { it != PeekRankingSongs.TOP_10 || total > 10 }.forEach { option ->
            ExpressiveFilterChip(
                selected = option == selection,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                PeekRankingSongs.ALL -> Res.string.filter_all
                                PeekRankingSongs.TOP_10 -> Res.string.peek_ranking_top_10
                                PeekRankingSongs.RANGE -> Res.string.peek_ranking_range
                            },
                        ),
                    )
                },
            )
        }
    }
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
private fun SwitchRow(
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

@Composable
private fun ButtonContent(
    icon: ImageVector,
    label: String,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(label)
}

@Composable
private fun artistTexts(
    ranking: PeekRanking,
    range: IntRange,
): PeekRankingArtistTexts {
    val artists = stringResource(Res.string.artists)
    val songs = stringResource(Res.string.songs)
    val rating = stringResource(Res.string.peek_ratings_sort_rating)
    val artistCount = pluralStringResource(Res.plurals.n_artist, ranking.artists.size, ranking.artists.size)
    val songCounts = ranking.counts(range).map { pluralStringResource(Res.plurals.n_song, it, it) }
    return remember(artists, songs, rating, artistCount, songCounts) {
        PeekRankingArtistTexts(artists, songs, rating, artistCount, songCounts)
    }
}

@Composable
private fun rankingTexts(
    ranking: PeekRanking,
    range: IntRange,
    count: Int,
): PeekRankingTexts {
    val isAlbum = ranking.isAlbum
    val brand = stringResource(Res.string.peek_companion_title)
    val heading = stringResource(if (isAlbum) Res.string.peek_ranking_tracklist else Res.string.peek_ranking_top_songs)
    val kind = stringResource(if (isAlbum) Res.string.peek_ranking_album_review else Res.string.peek_ranking_artist_ranking)
    val songCount = pluralStringResource(Res.plurals.n_song, count, count)
    val legend =
        listOf(
            1.0 to stringResource(Res.string.peek_ranking_legend_1),
            3.0 to stringResource(Res.string.peek_ranking_legend_3),
            5.0 to stringResource(Res.string.peek_ranking_legend_5),
            7.0 to stringResource(Res.string.peek_ranking_legend_7),
            9.0 to stringResource(Res.string.peek_ranking_legend_9),
        )
    val shared = if (ranking.isShared) artistTexts(ranking, range) else null
    return remember(brand, heading, kind, songCount, legend, shared) { PeekRankingTexts(brand, heading, kind, songCount, legend, shared) }
}

/** The covers, null for those that are missing, with the colors made from the first one. */
private class RankingArtwork(
    val images: List<ImageBitmap?>,
    val edges: PeekRankingEdges?,
    val colors: PeekRankingColors,
)

/** Null while the covers load. */
@Composable
private fun rememberRankingArtwork(urls: List<String?>): RankingArtwork? {
    val context = LocalPlatformContext.current
    var artwork by remember(urls) { mutableStateOf<RankingArtwork?>(null) }
    LaunchedEffect(urls) {
        val size = if (urls.size == 1) 1024 else 576
        val images = coroutineScope { urls.map { url -> async { url?.let { loadCover(context, it, size) } } }.awaitAll() }
        val image = images.first()
        artwork =
            withContext(Dispatchers.Default) {
                val edges = image?.let(PeekRankingEdges::from)
                RankingArtwork(images, edges, PeekRankingColors.from(image, edges))
            }
    }
    return artwork
}

/** The covers of all songs on [pages] for the styles that show them; null while they load. */
@Composable
private fun rememberSongCovers(
    pages: List<PeekRankingPage>,
    style: PeekRankingStyle,
): Map<String, ImageBitmap>? {
    val context = LocalPlatformContext.current
    val urls =
        remember(pages, style.showsSongCovers) {
            if (style.showsSongCovers) {
                pages.filterIsInstance<PeekRankingPage.Songs>().flatMap { it.songs }.mapNotNullTo(mutableSetOf()) { it.imageUrl }
            } else {
                emptySet()
            }
        }
    var covers by remember { mutableStateOf(emptyMap<String, ImageBitmap>()) }
    var loaded by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(urls) {
        val found =
            coroutineScope {
                (urls - covers.keys).map { url -> async { loadCover(context, url, SONG_COVER_SIZE)?.let { url to it } } }.awaitAll()
            }
        covers = covers + found.filterNotNull()
        loaded = urls
    }
    return covers.takeIf { loaded.containsAll(urls) }
}

private const val SONG_COVER_SIZE = 144

private suspend fun loadCover(
    context: PlatformContext,
    url: String,
    size: Int,
): ImageBitmap? =
    try {
        withTimeoutOrNull(15.seconds) {
            SingletonImageLoader
                .get(context)
                .execute(
                    ImageRequest
                        .Builder(context)
                        .data(url)
                        .size(size)
                        .configurePreparedArtwork()
                        .build(),
                ).image
                ?.toImageBitmap()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
