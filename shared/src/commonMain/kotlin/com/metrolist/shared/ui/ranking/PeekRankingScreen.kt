@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.ranking

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.album
import com.metrolist.shared.generated.resources.artist
import com.metrolist.shared.generated.resources.artists
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.copied
import com.metrolist.shared.generated.resources.peek_companion_title
import com.metrolist.shared.generated.resources.peek_ranking_album_name
import com.metrolist.shared.generated.resources.peek_ranking_album_review
import com.metrolist.shared.generated.resources.peek_ranking_artist_ranking
import com.metrolist.shared.generated.resources.peek_ranking_artists
import com.metrolist.shared.generated.resources.peek_ranking_artists_apart
import com.metrolist.shared.generated.resources.peek_ranking_artists_together
import com.metrolist.shared.generated.resources.peek_ranking_better
import com.metrolist.shared.generated.resources.peek_ranking_comparison
import com.metrolist.shared.generated.resources.peek_ranking_copy
import com.metrolist.shared.generated.resources.peek_ranking_cover_page
import com.metrolist.shared.generated.resources.peek_ranking_failed
import com.metrolist.shared.generated.resources.peek_ranking_image_count
import com.metrolist.shared.generated.resources.peek_ranking_legend_1
import com.metrolist.shared.generated.resources.peek_ranking_legend_3
import com.metrolist.shared.generated.resources.peek_ranking_legend_5
import com.metrolist.shared.generated.resources.peek_ranking_legend_7
import com.metrolist.shared.generated.resources.peek_ranking_legend_9
import com.metrolist.shared.generated.resources.peek_ranking_page
import com.metrolist.shared.generated.resources.peek_ranking_saved
import com.metrolist.shared.generated.resources.peek_ranking_songs_each
import com.metrolist.shared.generated.resources.peek_ranking_thoughts
import com.metrolist.shared.generated.resources.peek_ranking_thoughts_hint
import com.metrolist.shared.generated.resources.peek_ranking_title
import com.metrolist.shared.generated.resources.peek_ranking_top_songs
import com.metrolist.shared.generated.resources.peek_ranking_tracklist
import com.metrolist.shared.generated.resources.peek_ranking_worse
import com.metrolist.shared.generated.resources.peek_ratings_sort_rating
import com.metrolist.shared.generated.resources.save
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.generated.resources.songs
import com.metrolist.shared.peek.PeekCompanion
import com.metrolist.shared.peek.PeekRatingGroup
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.navigation.AdaptiveWidthBreakpoint
import com.metrolist.shared.ui.navigation.NavigationBackHandler
import com.metrolist.shared.ui.navigation.widthBreakpoint
import com.metrolist.shared.ui.theme.MdSpacing
import com.metrolist.shared.ui.tv.tvFocusHighlight
import com.metrolist.shared.ui.utils.carouselScroll
import com.metrolist.shared.ui.utils.verticalScrollWithDrag
import com.metrolist.shared.utils.isDesktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

enum class PeekRankingFormat(
    val mimeType: String,
    val extension: String,
    internal val scale: Int,
) {
    JPEG("image/jpeg", "jpg", 1),
    PNG("image/png", "png", 2),
}

/** One finished image; [name] is the artist or album it shows. */
class PeekRankingImage(
    val name: String,
    val bitmap: ImageBitmap,
) {
    /** [name] as the start of a file name that every system accepts. */
    val fileName: String get() = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().take(60)
}

/** The images of one or more rankings. They are drawn one at a time, because all pages of a long ranking would not fit in memory. */
class PeekRankingImages internal constructor(
    val count: Int,
    val format: PeekRankingFormat,
    private val render: suspend (Int) -> PeekRankingImage,
) {
    suspend fun image(index: Int): PeekRankingImage = render(index)
}

/**
 * How this device passes on ranking images. All of these throw when it did not work.
 * [save] returns false when the user changed their mind. [share] is null without a share menu, [copy] with one.
 */
class PeekRankingExport(
    val save: suspend (PeekRankingImages) -> Boolean,
    val share: (suspend (PeekRankingImages) -> Unit)? = null,
    val copy: (suspend (PeekRankingImage) -> Unit)? = null,
    val savedMessage: PluralStringResource = Res.plurals.peek_ranking_saved,
)

/**
 * PeekMusic: makes images of the user's ranking of an album, an artist or several artists, as the Music Companion website does.
 * [rivals] are all albums or artists the images can be compared with.
 */
@Composable
internal fun PeekRankingScreen(
    groups: List<PeekRatingGroup>,
    rivals: List<PeekRatingGroup>,
    isAlbum: Boolean,
    export: PeekRankingExport,
    onNavigateBack: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues,
) {
    val account by PeekCompanion.account.collectAsState()
    val username = account?.username
    var style by rememberSaveable { mutableStateOf(PeekRankingStyle.EXPRESSIVE) }
    var neonAccent by rememberSaveable { mutableIntStateOf(0) }
    var wantsApart by rememberSaveable { mutableStateOf(false) }
    var shownArtist by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by rememberSaveable { mutableStateOf(PeekRankingSongs.ALL) }
    var from by rememberSaveable { mutableStateOf("1") }
    var to by rememberSaveable { mutableStateOf("10") }
    var withCover by rememberSaveable { mutableStateOf(true) }
    var nameChoice by rememberSaveable { mutableStateOf(PeekRankingName.ACCOUNT) }
    var otherName by rememberSaveable { mutableStateOf("") }
    var albumName by rememberSaveable { mutableStateOf(groups.first().name) }
    var withComparison by rememberSaveable { mutableStateOf(true) }
    var format by rememberSaveable { mutableStateOf(PeekRankingFormat.JPEG) }
    var looks by rememberSaveable(stateSaver = PeekRankingLook.MapSaver) { mutableStateOf(emptyMap()) }
    var isExporting by remember { mutableStateOf(false) }
    // The image being drawn and how many there will be
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val isApart = groups.size > PeekRanking.MAX_ARTISTS || (wantsApart && groups.size > 1)
    // The artists of each set of images
    val sets = remember(groups, isApart) { if (isApart) groups.map(::listOf) else listOf(groups) }
    val shownSet = sets.find { it.singleOrNull()?.id == shownArtist } ?: sets.first()
    val setRivals =
        remember(sets, rivals, isAlbum) {
            sets.associate { set -> set.id to set.singleOrNull()?.let { PeekRankingRivals(it, isAlbum, rivals) } }
        }
    val places =
        when (selection) {
            PeekRankingSongs.ALL -> PeekRankingPlaces()
            PeekRankingSongs.TOP_10 -> PeekRankingPlaces(last = 10)
            PeekRankingSongs.RANGE -> PeekRankingPlaces(from.toIntOrNull() ?: 1, to.toIntOrNull())
        }

    fun request(set: List<PeekRatingGroup>): PeekRankingRequest {
        val look = looks[set.id] ?: PeekRankingLook()
        return PeekRankingRequest(
            groups = set,
            isAlbum = isAlbum,
            albumName = albumName.trim().ifEmpty { null },
            style = style,
            neonAccent = PeekRankingNeonAccents[neonAccent],
            places = places,
            withCover = withCover,
            username =
                when (nameChoice) {
                    PeekRankingName.ACCOUNT -> username
                    PeekRankingName.OTHER -> otherName.trim().ifEmpty { null }
                    PeekRankingName.NONE -> null
                },
            background =
                when (look.background) {
                    PeekRankingBackgroundKind.AUTOMATIC -> PeekRankingBackground.Automatic
                    PeekRankingBackgroundKind.COLOR -> PeekRankingBackground.Solid(look.color)
                    PeekRankingBackgroundKind.COVER -> PeekRankingBackground.Picture(look.blur)
                },
            thoughts = look.thoughts.trim().ifEmpty { null },
            comparison = setRivals[set.id]?.takeIf { withComparison }?.comparison(look),
        )
    }

    val request = request(shownSet)
    val plan = remember(request) { PeekRankingPlan(request) }
    val look = looks[shownSet.id] ?: PeekRankingLook()
    val context = LocalPlatformContext.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val bodyStyle = MaterialTheme.typography.bodyLarge
    val textStyle = remember(bodyStyle) { TextStyle(fontFamily = bodyStyle.fontFamily, localeList = bodyStyle.localeList) }
    val wording = rankingWording(isAlbum)
    val studio = remember(context, measurer, textStyle, wording) { PeekRankingStudio(context, measurer, textStyle, wording) }
    var prepared by remember { mutableStateOf<PeekRankingPrepared?>(null) }
    LaunchedEffect(studio, plan) {
        // The old images stay until the new ones are ready; fast changes such as typing are drawn once
        if (prepared != null) delay(REDRAW_DELAY)
        prepared = studio.prepare(plan)
    }
    val imageCount = remember(sets, shownSet, request) { sets.sumOf { PeekRankingPlan(request(it)).pages.size } }

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val shownPlan = prepared?.plan ?: plan
    val pager = rememberPagerState { shownPlan.pages.size }

    /** Draws [pages], all of them by default, for [use], which returns the message to show afterwards. */
    fun export(
        pages: List<Pair<PeekRankingPlan, PeekRankingPage>> =
            sets.map { PeekRankingPlan(request(it)) }.flatMap { plan -> plan.pages.map { plan to it } },
        use: suspend (PeekRankingImages) -> String?,
    ) {
        val chosenFormat = format
        isExporting = true
        scope.launch {
            val message =
                try {
                    val exportStudio = PeekRankingStudio(context, measurer, textStyle, wording, chosenFormat.scale)
                    var current: PeekRankingPrepared? = null
                    val images =
                        PeekRankingImages(pages.size, chosenFormat) { index ->
                            progress = index + 1 to pages.size
                            val (plan, page) = pages[index]
                            val ready = current?.takeIf { it.plan === plan } ?: exportStudio.prepare(plan).also { current = it }
                            val bitmap = withContext(Dispatchers.Default) { ready.renderer.render(page, chosenFormat.scale) }
                            PeekRankingImage(plan.ranking.name, bitmap)
                        }
                    use(images)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    getString(Res.string.peek_ranking_failed)
                } finally {
                    isExporting = false
                    progress = null
                }
            if (message != null) snackbar.showSnackbar(message)
        }
    }

    fun change(look: PeekRankingLook) {
        looks = looks + (shownSet.id to look)
    }

    NavigationBackHandler(enabled = true, onBack = onNavigateBack)
    Column(modifier.fillMaxSize().imePadding()) {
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
            val previewHeight = maxHeight * 0.48f
            val isTyping = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val options: @Composable () -> Unit = {
                StyleChoice(style, { style = it }, PeekRankingNeonAccents[neonAccent]) {
                    neonAccent = PeekRankingNeonAccents.indexOf(it)
                }
                if (groups.size in 2..PeekRanking.MAX_ARTISTS) {
                    ChipChoice(
                        stringResource(Res.string.peek_ranking_artists),
                        listOf(
                            false to stringResource(Res.string.peek_ranking_artists_together),
                            true to stringResource(Res.string.peek_ranking_artists_apart),
                        ),
                        isApart,
                    ) { wantsApart = it }
                }
                val total = remember(groups) { groups.maxOf { it.count } }
                if (!isAlbum && total > 1) {
                    val title = stringResource(if (groups.size > 1) Res.string.peek_ranking_songs_each else Res.string.songs)
                    SongChoice(title, selection, total, from, to, { selection = it }, { from = it }, { to = it })
                }
                SwitchRow(stringResource(Res.string.peek_ranking_cover_page), withCover) { withCover = it }
                if (withCover) NameChoice(username, nameChoice, { nameChoice = it }, otherName) { otherName = it }
                if (isAlbum) {
                    OutlinedTextField(
                        value = albumName,
                        onValueChange = { albumName = it.take(100) },
                        label = { Text(stringResource(Res.string.peek_ranking_album_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(vertical = MdSpacing.xs),
                    )
                }
                if (isApart) {
                    // The options below are each artist's own
                    Box(Modifier.padding(top = MdSpacing.sm)) {
                        ChipChoice(null, groups.map { it.id to it.name }, shownSet.id) { shownArtist = it }
                    }
                }
                val isShared = shownSet.size > 1
                val palette = if (isShared) SharedPalette else prepared?.palette.orEmpty()
                BackgroundChoice(look, style, palette, hasCover = !isShared && shownSet.first().imageUrl != null) { change(it) }
                if (!isShared) {
                    OptionTitle(stringResource(Res.string.peek_ranking_thoughts))
                    OutlinedTextField(
                        value = look.thoughts,
                        onValueChange = { change(look.copy(thoughts = it.take(MAX_THOUGHTS))) },
                        placeholder = { Text(stringResource(Res.string.peek_ranking_thoughts_hint)) },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val rivalChoice = setRivals[shownSet.id]
                    val comparison = rivalChoice?.comparison(look)
                    if (comparison != null) {
                        SwitchRow(stringResource(Res.string.peek_ranking_comparison), withComparison) { withComparison = it }
                    }
                    if (comparison != null && withComparison) {
                        val choose: (PeekRankingLook) -> Unit = {
                            change(it)
                            // The comparison is on the last page
                            scope.launch { pager.animateScrollToPage(pager.pageCount - 1) }
                        }
                        RivalChoice(stringResource(Res.string.peek_ranking_better), rivalChoice.better, comparison.better, isAlbum) {
                            choose(look.copy(better = it.id))
                        }
                        RivalChoice(stringResource(Res.string.peek_ranking_worse), rivalChoice.worse, comparison.worse, isAlbum) {
                            choose(look.copy(worse = it.id))
                        }
                    }
                }
                FormatChoice(format, pluralStringResource(Res.plurals.peek_ranking_image_count, imageCount, imageCount)) { format = it }
            }
            val buttons: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth().padding(top = MdSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(MdSpacing.xs),
                ) {
                    val enabled = prepared != null && !isExporting
                    FilledTonalButton(
                        onClick = {
                            export { images ->
                                if (export.save(images)) getPluralString(export.savedMessage, images.count, images.count) else null
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = enabled,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        ButtonContent(MetrolistIcons.Filled.Download, stringResource(Res.string.save))
                    }
                    export.share?.let { share ->
                        Button(
                            onClick = {
                                export { images ->
                                    share(images)
                                    null
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = enabled,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            ButtonContent(MetrolistIcons.Filled.Share, stringResource(Res.string.share))
                        }
                    }
                    export.copy?.let { copy ->
                        Button(
                            onClick = {
                                export(listOfNotNull(shownPlan.pages.getOrNull(pager.currentPage)?.let { shownPlan to it })) { images ->
                                    copy(images.image(0))
                                    getString(Res.string.copied)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            enabled = enabled,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            ButtonContent(MetrolistIcons.Filled.ContentCopy, stringResource(Res.string.peek_ranking_copy))
                        }
                    }
                }
            }
            val bottom = (if (isTyping) 0.dp else contentPadding.calculateBottomPadding()) + MdSpacing.sm
            if (isWide) {
                Row(
                    Modifier.fillMaxSize().padding(start = MdSpacing.md, end = MdSpacing.md, bottom = bottom),
                    horizontalArrangement = Arrangement.spacedBy(MdSpacing.md),
                ) {
                    PagePreview(pager, shownPlan.pages, prepared?.renderer, Modifier.weight(1f))
                    Column(Modifier.width(360.dp)) {
                        Column(Modifier.weight(1f, fill = false).verticalScrollWithDrag(rememberScrollState())) { options() }
                        buttons()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(start = MdSpacing.sm, end = MdSpacing.sm, bottom = bottom)) {
                    // Stays in view while the options scroll, but leaves its place to the keyboard
                    if (!isTyping) PagePreview(pager, shownPlan.pages, prepared?.renderer, Modifier.heightIn(max = previewHeight))
                    Column(Modifier.weight(1f).verticalScrollWithDrag(rememberScrollState())) { options() }
                    if (!isTyping) buttons()
                }
            }
            progress?.let { (drawn, total) ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(MdSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MdSpacing.xs),
                ) {
                    ContainedLoadingIndicator()
                    Text("$drawn / $total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + 56.dp))
        }
    }
}

/** Identifies the images of one artist or album, or those several artists share. */
private val List<PeekRatingGroup>.id: String get() = singleOrNull()?.id.orEmpty()

private fun PeekRankingRivals.comparison(look: PeekRankingLook): PeekRankingComparison? =
    PeekRankingComparison(
        better = better.find { it.id == look.better } ?: better.firstOrNull(),
        worse = worse.find { it.id == look.worse } ?: worse.firstOrNull(),
    ).takeIf { it.better != null || it.worse != null }

private const val REDRAW_DELAY = 150L
private const val MAX_THOUGHTS = 2000

/** The images as they will be saved, one per page. */
@Composable
private fun PagePreview(
    state: PagerState,
    pages: List<PeekRankingPage>,
    renderer: PeekRankingRenderer?,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val fling = PagerDefaults.flingBehavior(state)
        HorizontalPager(
            state,
            Modifier.weight(1f, fill = false).carouselScroll(state, fling),
            pageSpacing = MdSpacing.sm,
            flingBehavior = fling,
        ) { index ->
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
            Row(Modifier.padding(top = MdSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
                // A finger swipes, but a mouse needs something to click
                if (isDesktop) PageButton(MetrolistIcons.AutoMirrored.Filled.KeyboardArrowLeft, state, pages.size, step = -1)
                Text(
                    "${state.currentPage + 1} / ${pages.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isDesktop) PageButton(MetrolistIcons.AutoMirrored.Filled.KeyboardArrowRight, state, pages.size, step = 1)
            }
        }
    }
}

@Composable
private fun PageButton(
    icon: ImageVector,
    state: PagerState,
    count: Int,
    step: Int,
) {
    val scope = rememberCoroutineScope()
    val target = state.currentPage + step
    IconButton(
        onClick = { scope.launch { state.animateScrollToPage(target) } },
        enabled = target in 0 until count,
        shapes = IconButtonDefaults.shapes(),
    ) {
        Icon(icon, contentDescription = stringResource(Res.string.peek_ranking_page, target + 1, count))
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
private fun rankingWording(isAlbum: Boolean): PeekRankingWording {
    val brand = stringResource(Res.string.peek_companion_title)
    val heading = stringResource(if (isAlbum) Res.string.peek_ranking_tracklist else Res.string.peek_ranking_top_songs)
    val kind = stringResource(if (isAlbum) Res.string.peek_ranking_album_review else Res.string.peek_ranking_artist_ranking)
    val legend =
        listOf(
            1.0 to stringResource(Res.string.peek_ranking_legend_1),
            3.0 to stringResource(Res.string.peek_ranking_legend_3),
            5.0 to stringResource(Res.string.peek_ranking_legend_5),
            7.0 to stringResource(Res.string.peek_ranking_legend_7),
            9.0 to stringResource(Res.string.peek_ranking_legend_9),
        )
    val artists = stringResource(Res.string.artists)
    val songs = stringResource(Res.string.songs)
    val rating = stringResource(Res.string.peek_ratings_sort_rating)
    val thoughts = stringResource(Res.string.peek_ranking_thoughts)
    val comparison = stringResource(Res.string.peek_ranking_comparison)
    val better = stringResource(Res.string.peek_ranking_better)
    val worse = stringResource(Res.string.peek_ranking_worse)
    val current = stringResource(if (isAlbum) Res.string.album else Res.string.artist)
    // All of them change together, when the language does
    return remember(isAlbum, legend, thoughts, heading) {
        val words = PeekRankingWordTexts(thoughts, comparison, better, worse, current)
        PeekRankingWording(brand, heading, kind, legend, artists, songs, rating, words)
    }
}
