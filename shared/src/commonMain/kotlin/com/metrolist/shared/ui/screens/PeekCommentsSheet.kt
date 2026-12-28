/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.metrolist.shared.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.metrolist.shared.api.lyrics.LyricsTranslationFailure
import com.metrolist.shared.api.lyrics.LyricsTranslationHttpException
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.peek_comments
import com.metrolist.shared.generated.resources.peek_comments_disabled
import com.metrolist.shared.generated.resources.peek_comments_empty
import com.metrolist.shared.generated.resources.peek_comments_failed
import com.metrolist.shared.generated.resources.peek_comments_from_video
import com.metrolist.shared.generated.resources.peek_comments_hearted
import com.metrolist.shared.generated.resources.peek_comments_likes
import com.metrolist.shared.generated.resources.peek_comments_more_replies
import com.metrolist.shared.generated.resources.peek_comments_newest
import com.metrolist.shared.generated.resources.peek_comments_next_song
import com.metrolist.shared.generated.resources.peek_comments_pinned
import com.metrolist.shared.generated.resources.peek_comments_replies
import com.metrolist.shared.generated.resources.peek_comments_show_original
import com.metrolist.shared.generated.resources.peek_comments_top
import com.metrolist.shared.generated.resources.peek_comments_translate
import com.metrolist.shared.generated.resources.peek_translation_failed
import com.metrolist.shared.generated.resources.peek_translation_rate_limited
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.show_less
import com.metrolist.shared.generated.resources.show_more
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekComment
import com.metrolist.shared.peek.PeekCommentSection
import com.metrolist.shared.peek.PeekComments
import com.metrolist.shared.peek.PeekIcons
import com.metrolist.shared.peek.playingVideoId
import com.metrolist.shared.peek.rememberPeekPressSource
import com.metrolist.shared.peek.shownVideoOf
import com.metrolist.shared.playback.PlaybackSeekSource
import com.metrolist.shared.ui.components.PlayerMenuAction
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.playback.PlaybackUiState
import com.metrolist.shared.ui.settings.SettingsPlatform
import com.metrolist.shared.ui.theme.currentAppLocaleList
import com.metrolist.shared.ui.utils.toLinkSegments
import com.metrolist.shared.utils.Logger
import com.metrolist.shared.utils.tryOpenUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

private const val COLLAPSED_LINES = 6

/** So many pages in a row may bring nothing new before the list ends. */
private const val MAX_EMPTY_PAGES = 3

/** So long closed comments can be opened again without loading them. */
private val KEEP_FOR = 30.minutes

/** "1:23" or "1:02:03", not as part of a longer number. */
private val TIMESTAMP = Regex("""(?<![\d:])(?:(\d{1,2}):)?(\d{1,3}):([0-5]\d)(?![\d:])""")

/** The menu entry that opens the comments of [song], null when it has none or they are turned off. */
@Composable
fun peekCommentsMenuAction(
    song: SongItem?,
    onDismiss: () -> Unit,
): PlayerMenuAction? {
    if (song == null || !PeekComments.isAvailable(song)) return null
    return PlayerMenuAction(PeekIcons.Forum, stringResource(Res.string.peek_comments)) {
        onDismiss()
        PeekComments.open(song)
    }
}

/** Shows the comments wherever they were opened from; each app has it once at its root. */
@Composable
fun PeekCommentsHost(platform: SettingsPlatform) {
    val playback = LocalPlaybackController.current
    val keptScope = rememberCoroutineScope()
    val kept = remember { KeptComments() }
    val song = PeekComments.song.collectAsState().value ?: return
    val languageTag = currentAppLocaleList()[0].toLanguageTag()
    val opened =
        remember(song.id, languageTag) {
            kept.last?.takeIf { it.canReopen(song, languageTag, playback.state.value) }
                ?: OpenComments(song, languageTag, keptScope).also {
                    kept.last?.cancel()
                    kept.last = it
                }
        }
    LaunchedEffect(opened) {
        if (opened.state == SectionState.Loading) opened.load(playback)
    }
    if (platform == SettingsPlatform.DESKTOP) {
        Dialog(onDismissRequest = PeekComments::close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.padding(24.dp).widthIn(max = 640.dp).fillMaxHeight(0.9f),
            ) {
                key(opened) { Comments(opened, playback, onClose = PeekComments::close, onShowVideo = PeekComments::close) }
            }
        }
    } else {
        val sheet = rememberModalBottomSheetState()
        val scope = rememberCoroutineScope()
        ModalBottomSheet(onDismissRequest = PeekComments::close, sheetState = sheet) {
            key(opened) {
                Comments(
                    opened,
                    playback,
                    onClose = null,
                    onShowVideo = {
                        scope.launch {
                            sheet.hide()
                            PeekComments.close()
                        }
                    },
                )
            }
        }
    }
}

/** The translation of one comment; kept with its list, so that scrolling away does not lose it. */
private class CommentTranslation(
    private val scope: CoroutineScope,
    private val comment: PeekComment,
) {
    private var translated by mutableStateOf<String?>(null)
    private var shown by mutableStateOf(false)
    var loading by mutableStateOf(false)
        private set
    var failure by mutableStateOf<StringResource?>(null)
        private set
    val text: String? get() = translated.takeIf { shown }

    fun toggle() {
        if (loading) return
        if (translated != null) {
            shown = !shown
            return
        }
        loading = true
        failure = null
        scope.launch {
            try {
                translated = PeekComments.translate(comment)
                shown = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Logger.w("PeekComments", "Translating a comment failed: ${error.message}")
                val rateLimited = (error as? LyricsTranslationHttpException)?.failure == LyricsTranslationFailure.RATE_LIMIT
                failure = if (rateLimited) Res.string.peek_translation_rate_limited else Res.string.peek_translation_failed
            } finally {
                loading = false
            }
        }
    }
}

/** A list of comments that grows page by page. */
private class CommentList(
    private val scope: CoroutineScope,
    private val languageTag: String,
    firstToken: String?,
) {
    var comments by mutableStateOf(emptyList<PeekComment>())
        private set
    var nextToken by mutableStateOf(firstToken)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    val scroll = LazyListState()

    /** Only comments in another language have one. */
    val translations = mutableMapOf<String, CommentTranslation>()

    /** The long comments shown in full. */
    val expanded = mutableStateMapOf<String, Boolean>()
    private var job: Job? = null
    private var emptyPages = 0

    fun loadMore() {
        val token = nextToken ?: return
        if (loading) return
        loading = true
        failed = false
        job =
            scope.launch {
                try {
                    val page = PeekComments.page(token, languageTag)
                    // Before they are shown, so that no button appears late and moves the list
                    val foreign = PeekComments.foreignIds(page.comments)
                    page.comments.filter { it.id in foreign && it.id !in translations }.forEach {
                        translations[it.id] = CommentTranslation(scope, it)
                    }
                    val grown = (comments + page.comments).distinctBy { it.id }
                    emptyPages = if (grown.size > comments.size) 0 else emptyPages + 1
                    comments = grown
                    nextToken = page.nextToken.takeIf { it != token && emptyPages < MAX_EMPTY_PAGES }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Logger.w("PeekComments", "Loading a page of comments failed: ${error.message}")
                    failed = true
                } finally {
                    loading = false
                }
            }
    }

    fun cancel() {
        job?.cancel()
    }
}

private sealed interface SectionState {
    data object Loading : SectionState

    data object Disabled : SectionState

    data object Failed : SectionState

    data class Loaded(
        val section: PeekCommentSection,
    ) : SectionState
}

/** The comments last opened. */
private class KeptComments {
    var last: OpenComments? = null
}

/** The comments of one song. They outlive the sheet, so that opening them again goes on where they were left. */
private class OpenComments(
    val song: SongItem,
    private val languageTag: String,
    parent: CoroutineScope,
) {
    private val job = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + job)
    private val openedAt = TimeSource.Monotonic.markNow()
    private var loading: Job? = null
    var state by mutableStateOf<SectionState>(SectionState.Loading)
        private set
    var newest by mutableStateOf(false)
    var topList by mutableStateOf<CommentList?>(null)
        private set
    var newestList by mutableStateOf<CommentList?>(null)
        private set
    val replies = mutableStateMapOf<String, CommentList>()

    /** Not after a failure, when another video plays by now, or when YouTube may no longer know the pages. */
    fun canReopen(
        song: SongItem,
        languageTag: String,
        playback: PlaybackUiState,
    ): Boolean {
        if (song.id != this.song.id || languageTag != this.languageTag || openedAt.elapsedNow() > KEEP_FOR) return false
        val shownVideo = playback.shownVideoOf(song)
        return when (val state = state) {
            SectionState.Loading -> true
            is SectionState.Loaded -> shownVideo == null || shownVideo == state.section.videoId
            SectionState.Disabled, SectionState.Failed -> false
        }
    }

    fun load(playback: PlaybackController) {
        if (loading?.isActive == true) return
        state = SectionState.Loading
        loading =
            scope.launch {
                state =
                    try {
                        val section = PeekComments.section(song, playback.state.value, languageTag)
                        topList = section?.let { CommentList(scope, languageTag, it.topToken) }
                        newestList = section?.newestToken?.let { CommentList(scope, languageTag, it) }
                        section?.let { SectionState.Loaded(it) } ?: SectionState.Disabled
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Logger.w("PeekComments", "Opening the comments failed: ${error.message}")
                        SectionState.Failed
                    }
            }
    }

    fun openReplies(comment: PeekComment) {
        replies[comment.id] = CommentList(scope, languageTag, comment.repliesToken).also { it.loadMore() }
    }

    fun cancel() = job.cancel()
}

@Composable
private fun Comments(
    opened: OpenComments,
    playback: PlaybackController,
    onClose: (() -> Unit)?,
    onShowVideo: () -> Unit,
) {
    val song = opened.song
    val state = opened.state
    val section = (state as? SectionState.Loaded)?.section
    val list = if (opened.newest) opened.newestList else opened.topList
    LaunchedEffect(list) {
        if (list?.comments?.isEmpty() == true) list.loadMore()
    }
    val seek = rememberTimestampSeek(playback, section?.videoId, onShowVideo)

    // The full height at any time, so that the sheet keeps its size while a list loads
    Column(if (state == SectionState.Disabled) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
        Header(song, section, onClose)
        NextSongButton(song, playback)
        if (section?.newestToken != null) {
            SortPicker(
                newest = opened.newest,
                onSelect = {
                    opened.newest = it
                    (if (it) opened.newestList else opened.topList)?.scroll?.requestScrollToItem(0)
                },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            state = list?.scroll ?: rememberLazyListState(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state) {
                SectionState.Loading -> {
                    item { Loading() }
                }

                SectionState.Disabled -> {
                    item { Message(stringResource(Res.string.peek_comments_disabled)) }
                }

                SectionState.Failed -> {
                    item { Failure { opened.load(playback) } }
                }

                is SectionState.Loaded -> {
                    if (list != null) {
                        comments(
                            list = list,
                            replies = opened.replies,
                            onOpenReplies = opened::openReplies,
                            onSeek = seek,
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.comments(
    list: CommentList,
    replies: MutableMap<String, CommentList>,
    onOpenReplies: (PeekComment) -> Unit,
    onSeek: ((Long) -> Unit)?,
) {
    items(list.comments, key = { it.id }) { comment ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CommentRow(comment, list, onSeek)
            if (comment.repliesToken != null) {
                val opened = replies[comment.id]
                TextButton(
                    onClick = {
                        if (opened == null) {
                            onOpenReplies(comment)
                        } else {
                            opened.cancel()
                            replies.remove(comment.id)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.padding(start = 40.dp),
                ) {
                    Icon(
                        if (opened == null) MetrolistIcons.Outlined.KeyboardArrowDown else MetrolistIcons.Outlined.KeyboardArrowUp,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp).size(18.dp),
                    )
                    Text(stringResource(Res.string.peek_comments_replies, comment.replyCount.orEmpty()).trim())
                }
                if (opened != null) Replies(opened, onSeek)
            }
        }
    }
    // Without a key: the list would hold on to the spinner and end up below the comments that replace it
    item {
        when {
            list.failed -> {
                Failure(list::loadMore)
            }

            list.loading -> {
                Loading()
            }

            list.nextToken != null -> {
                LaunchedEffect(list.nextToken) { list.loadMore() }
                Loading()
            }

            list.comments.isEmpty() -> {
                Message(stringResource(Res.string.peek_comments_empty))
            }
        }
    }
}

@Composable
private fun Replies(
    list: CommentList,
    onSeek: ((Long) -> Unit)?,
) {
    Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        list.comments.forEach { key(it.id) { CommentRow(it, list, onSeek, avatarSize = 24) } }
        when {
            list.failed -> {
                Failure(list::loadMore)
            }

            list.loading -> {
                Loading()
            }

            list.nextToken != null -> {
                TextButton(onClick = list::loadMore, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(Res.string.peek_comments_more_replies))
                }
            }
        }
    }
}

@Composable
private fun Header(
    song: SongItem,
    section: PeekCommentSection?,
    onClose: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = if (onClose != null) 16.dp else 0.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.peek_comments),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.alignByBaseline(),
                )
                section?.count?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
            Text(
                listOfNotNull(
                    song.title,
                    if (section?.isFromMusicVideo == true) stringResource(Res.string.peek_comments_from_video) else null,
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClose != null) {
            IconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                Icon(MetrolistIcons.Default.Close, contentDescription = stringResource(Res.string.close))
            }
        }
    }
}

/** The comments stay when the next song starts; this opens those of the song playing now. */
@Composable
private fun NextSongButton(
    song: SongItem,
    playback: PlaybackController,
) {
    // Android reports no song at all until someone observes the state
    var wasPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(playback) {
        wasPlaying = playback.state
            .mapNotNull { it.currentSong }
            .first()
            .id == song.id
    }
    val current by remember(playback) {
        playback.state.map { it.currentSong }.distinctUntilChanged { old, new -> old?.id == new?.id }
    }.collectAsState(null)
    val next = current?.takeIf { wasPlaying && it.id != song.id && PeekComments.isAvailable(it) } ?: return
    FilledTonalButton(
        onClick = { PeekComments.open(next) },
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Icon(MetrolistIcons.Outlined.Refresh, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
        Text(stringResource(Res.string.peek_comments_next_song, next.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SortPicker(
    newest: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        listOf(false, true).forEach { value ->
            ToggleButton(
                checked = value == newest,
                onCheckedChange = { onSelect(value) },
                shapes =
                    if (value) {
                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                    } else {
                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                    },
                interactionSource = rememberPeekPressSource(),
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(stringResource(if (value) Res.string.peek_comments_newest else Res.string.peek_comments_top), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: PeekComment,
    list: CommentList,
    onSeek: ((Long) -> Unit)?,
    avatarSize: Int = 36,
) {
    val translation = list.translations[comment.id]
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(
            model = comment.authorImageUrl,
            contentDescription = null,
            modifier =
                Modifier
                    .size(avatarSize.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (comment.isPinned) {
                Text(
                    stringResource(Res.string.peek_comments_pinned),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    comment.author,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (comment.isCreator) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (comment.isVerified) {
                    Icon(
                        MetrolistIcons.Filled.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    comment.publishedTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            CommentText(
                translation?.text ?: comment.text,
                expanded = list.expanded[comment.id] == true,
                onExpand = { list.expanded[comment.id] = it },
                onSeek = onSeek,
            )
            if (comment.likes != null || comment.isHearted || translation != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    comment.likes?.let {
                        Icon(
                            MetrolistIcons.Outlined.ThumbUp,
                            contentDescription = stringResource(Res.string.peek_comments_likes),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (comment.isHearted) {
                        Icon(
                            MetrolistIcons.Default.Favorite,
                            contentDescription = stringResource(Res.string.peek_comments_hearted),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 4.dp).size(14.dp),
                        )
                    }
                    if (translation != null) TranslateButton(translation)
                }
                translation?.failure?.let {
                    Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun TranslateButton(translation: CommentTranslation) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(enabled = !translation.loading, role = Role.Button, onClick = translation::toggle)
                .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            stringResource(if (translation.text != null) Res.string.peek_comments_show_original else Res.string.peek_comments_translate),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (translation.loading) CircularProgressIndicator(Modifier.padding(start = 8.dp).size(12.dp), strokeWidth = 2.dp)
    }
}

/** The text with links, and with times that seek when the comments belong to what is playing. */
@Composable
private fun CommentText(
    text: String,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onSeek: ((Long) -> Unit)?,
) {
    var overflows by remember(text) { mutableStateOf(false) }
    val linkColor = MaterialTheme.colorScheme.primary
    val styled =
        remember(text, onSeek, linkColor) {
            commentText(text, TextLinkStyles(SpanStyle(color = linkColor)), onSeek)
        }
    Column(Modifier.animateContentSize()) {
        Text(
            styled,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
        )
        if (overflows || expanded) {
            TextButton(
                onClick = { onExpand(!expanded) },
                shapes = ButtonDefaults.shapes(),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(stringResource(if (expanded) Res.string.show_less else Res.string.show_more))
            }
        }
    }
}

private fun commentText(
    text: String,
    linkStyles: TextLinkStyles,
    onSeek: ((Long) -> Unit)?,
): AnnotatedString =
    buildAnnotatedString {
        text.toLinkSegments().ifEmpty { listOf(null) }.forEach { segment ->
            val url = segment?.url
            val part = segment?.text ?: text
            if (url != null) {
                withLink(LinkAnnotation.Clickable("link", linkStyles) { tryOpenUrl(url) {} }) { append(part) }
                return@forEach
            }
            var end = 0
            if (onSeek != null) {
                TIMESTAMP.findAll(part).forEach { match ->
                    val (hours, minutes, seconds) = match.destructured
                    val positionMs = ((hours.toLongOrNull() ?: 0) * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000
                    append(part.substring(end, match.range.first))
                    withLink(LinkAnnotation.Clickable("time", linkStyles) { onSeek(positionMs) }) { append(match.value) }
                    end = match.range.last + 1
                }
            }
            append(part.substring(end))
        }
    }

/** Seeks in what is playing and uncovers the video if one is shown; null while that is not the video of the comments. */
@Composable
private fun rememberTimestampSeek(
    playback: PlaybackController,
    videoId: String?,
    onShowVideo: () -> Unit,
): ((Long) -> Unit)? {
    val showVideo by rememberUpdatedState(onShowVideo)
    val playingVideo by remember(playback) {
        playback.state.map { it.playingVideoId() }.distinctUntilChanged()
    }.collectAsState(null)
    return remember(playback, videoId, playingVideo) {
        if (videoId == null || videoId != playingVideo) {
            null
        } else {
            { positionMs ->
                val current = playback.state.value
                if (current.durationMs <= 0 || positionMs < current.durationMs) {
                    playback.seekTo(positionMs, PlaybackSeekSource("comment"))
                    if (current.isVideoModeActive) showVideo()
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp))
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
    )
}

@Composable
private fun Failure(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.peek_comments_failed),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.retry)) }
    }
}
