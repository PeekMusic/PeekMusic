/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.ui.listentogether

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_party_add
import com.metrolist.shared.generated.resources.peek_party_add_song
import com.metrolist.shared.generated.resources.peek_party_add_song_desc
import com.metrolist.shared.generated.resources.peek_party_added
import com.metrolist.shared.generated.resources.peek_party_host_queue
import com.metrolist.shared.generated.resources.peek_party_playing_now
import com.metrolist.shared.generated.resources.peek_party_plays_next
import com.metrolist.shared.generated.resources.peek_party_queue_empty
import com.metrolist.shared.generated.resources.peek_party_queue_party
import com.metrolist.shared.generated.resources.peek_party_queue_party_desc
import com.metrolist.shared.generated.resources.peek_party_queue_sooner
import com.metrolist.shared.generated.resources.peek_party_queue_then
import com.metrolist.shared.generated.resources.peek_party_queue_then_empty
import com.metrolist.shared.generated.resources.peek_party_queue_waiting
import com.metrolist.shared.generated.resources.peek_party_queue_waiting_none
import com.metrolist.shared.generated.resources.peek_party_remove_song
import com.metrolist.shared.generated.resources.peek_party_search_failed
import com.metrolist.shared.generated.resources.peek_party_unvote
import com.metrolist.shared.generated.resources.peek_party_vote
import com.metrolist.shared.generated.resources.peek_party_you
import com.metrolist.shared.generated.resources.queue
import com.metrolist.shared.generated.resources.recently_played
import com.metrolist.shared.generated.resources.search_songs
import com.metrolist.shared.generated.resources.song_count
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import com.metrolist.shared.listentogether.network.TrackInfo
import com.metrolist.shared.listentogether.toSongItem
import com.metrolist.shared.model.SearchFilter
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.party.PeekPartyManager
import com.metrolist.shared.peek.party.PeekPartyQueueEntry
import com.metrolist.shared.peek.party.peekHostName
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.components.ContainedLoadingIndicator
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.utils.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

private val SEARCH_DELAY = 400.milliseconds
private const val SETTLED_ALPHA = 0.65f

/** The room of a party whose queue everyone shares; null anywhere else. */
@Composable
fun peekSharedQueueRoom(): ListenTogetherManager? {
    val party = LocalPeekParty.current ?: return null
    val room by party.rooms.collectAsState()
    val manager = room ?: return null
    val queue by manager.peekPartyQueue.collectAsState()
    return manager.takeIf { queue != null }
}

/** What plays in the party: the songs people added with their votes, then the host's own queue. */
@Composable
fun PeekPartyQueueContent(
    manager: ListenTogetherManager,
    modifier: Modifier = Modifier,
    nestedScrollConnection: NestedScrollConnection? = null,
) {
    val queue by manager.peekPartyQueue.collectAsState()
    val room by manager.roomState.collectAsState()
    val userId by manager.userId.collectAsState()
    val role by manager.role.collectAsState()
    val isHost = role == ListenTogetherRoomRole.HOST
    val entries = queue?.entries.orEmpty()
    val filler =
        remember(room?.queue, entries) {
            val partyIds = entries.mapTo(mutableSetOf()) { it.track.id }
            room?.queue.orEmpty().filterNot { it.id in partyIds }
        }
    var adding by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.then(if (nestedScrollConnection != null) Modifier.nestedScroll(nestedScrollConnection) else Modifier),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp),
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        stringResource(Res.string.queue),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        room
                            ?.users
                            .orEmpty()
                            .filter { it.isConnected }
                            .joinToString(", ") { it.username },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(onClick = { adding = true }, shapes = ButtonDefaults.shapes()) {
                    Icon(MetrolistIcons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(stringResource(Res.string.peek_party_add_song), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        room?.currentTrack?.let { track ->
            item(key = "now") {
                PeekSongRow(
                    track = track,
                    detail =
                        listOfNotNull(stringResource(Res.string.peek_party_playing_now), peekPickedBy(manager, track.id), track.artist)
                            .joinToString(" · "),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        item(key = "party") {
            PeekQueueHeading(stringResource(Res.string.peek_party_queue_party), stringResource(Res.string.peek_party_queue_party_desc))
        }
        if (entries.isEmpty()) item(key = "empty") { PeekQueueHint(stringResource(Res.string.peek_party_queue_empty)) }
        itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
            PeekPartyEntryRow(
                entry = entry,
                isOwn = entry.userId == userId,
                canRemove = isHost || entry.userId == userId,
                isSettled = entry.id == queue?.nextId,
                shape = peekGroupShape(index, entries.size),
                onVote = { vote ->
                    // Nobody wants the song any more once its only vote is taken back.
                    if (!vote && entry.votes <= 1 && entry.userId == userId) {
                        manager.removeFromParty(entry.id)
                    } else {
                        manager.voteInParty(entry.id, vote)
                    }
                },
                onRemove = { manager.removeFromParty(entry.id) },
                modifier = Modifier.animateItem(),
            )
        }
        item(key = "then") {
            val title =
                room?.queueTitle?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.peek_party_host_queue, manager.peekHostName())
            PeekQueueHeading(
                stringResource(Res.string.peek_party_queue_then),
                if (filler.isEmpty()) null else "$title · ${pluralStringResource(Res.plurals.song_count, filler.size, filler.size)}",
            )
        }
        if (filler.isEmpty()) item(key = "then_empty") { PeekQueueHint(stringResource(Res.string.peek_party_queue_then_empty)) }
        fillerItems(filler) { manager.addToParty(listOf(it.toSongItem())) }
    }

    if (adding) LocalPeekParty.current?.let { PeekAddSongSheet(it, manager) { adding = false } }
}

private fun LazyListScope.fillerItems(
    filler: List<TrackInfo>,
    onSooner: (TrackInfo) -> Unit,
) {
    itemsIndexed(filler) { index, track ->
        PeekSongRow(track = track, detail = track.artist, shape = peekGroupShape(index, filler.size)) {
            FilledTonalButton(onClick = { onSooner(track) }, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(Res.string.peek_party_queue_sooner))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PeekPartyEntryRow(
    entry: PeekPartyQueueEntry,
    isOwn: Boolean,
    canRemove: Boolean,
    isSettled: Boolean,
    shape: Shape,
    onVote: (Boolean) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = if (isOwn) stringResource(Res.string.peek_party_you) else entry.username
    val detail = "$name · ${entry.track.artist}"
    val alpha by animateFloatAsState(if (isSettled) SETTLED_ALPHA else 1f)
    PeekSongRow(
        track = entry.track,
        detail = if (isSettled) "${stringResource(Res.string.peek_party_plays_next)} · $detail" else detail,
        shape = shape,
        modifier = modifier.alpha(alpha),
    ) {
        // The song starts in a few seconds: nothing changes that any more.
        if (isSettled) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 14.dp)) {
                Icon(MetrolistIcons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            return@PeekSongRow
        }
        val voteLabel =
            stringResource(if (entry.voted) Res.string.peek_party_unvote else Res.string.peek_party_vote, entry.track.title)
        ToggleButton(
            checked = entry.voted,
            onCheckedChange = onVote,
            colors =
                ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.semantics { contentDescription = voteLabel },
        ) {
            Icon(MetrolistIcons.Outlined.ThumbUp, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(entry.votes.toString(), modifier = Modifier.padding(start = 6.dp), maxLines = 1)
        }
        if (canRemove) {
            IconButton(onClick = onRemove, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    MetrolistIcons.Default.Close,
                    contentDescription = stringResource(Res.string.peek_party_remove_song, entry.track.title),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun PeekSongRow(
    track: TrackInfo,
    detail: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    actions: @Composable () -> Unit = {},
) {
    Surface(color = color, contentColor = contentColor, shape = shape, modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 64.dp).padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        ) {
            AsyncImage(url = track.thumbnail, modifier = Modifier.size(44.dp), shape = RoundedCornerShape(10.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            actions()
        }
    }
}

@Composable
private fun PeekQueueHeading(
    title: String,
    hint: String?,
) {
    Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 6.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun PeekQueueHint(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
        )
    }
}

internal fun peekGroupShape(
    index: Int,
    count: Int,
): Shape {
    val top = if (index == 0) 20.dp else 6.dp
    val bottom = if (index == count - 1) 20.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeekAddSongSheet(
    party: PeekPartyManager,
    manager: ListenTogetherManager,
    onDismiss: () -> Unit,
) {
    val recent by produceState(emptyList<SongItem>(), party) { value = party.recentSongs() }
    ModalBottomSheet(onDismissRequest = onDismiss) { PeekAddSongContent(manager, recent) }
}

/** Search, and before that what the user heard last. */
@Composable
internal fun PeekAddSongContent(
    manager: ListenTogetherManager,
    recent: List<SongItem>,
) {
    val queue by manager.peekPartyQueue.collectAsState()
    val added =
        remember(queue) {
            queue
                ?.entries
                .orEmpty()
                .filter { it.voted }
                .mapTo(mutableSetOf()) { it.track.id }
        }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SongItem>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        results = null
        failed = false
        if (query.isBlank()) return@LaunchedEffect
        delay(SEARCH_DELAY)
        try {
            val page = GlobalYouTubeRepository.instance.searchFiltered(query.trim(), SearchFilter.SONG)
            failed = page.onlineSearchFailed
            results = page.items.filterIsInstance<SongItem>()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Logger.w("PeekParty", "Song search failed", error)
            failed = true
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                Text(
                    stringResource(Res.string.peek_party_add_song),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(Res.string.peek_party_add_song_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(Res.string.search_songs)) },
                leadingIcon = { Icon(MetrolistIcons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
        val songs = if (query.isBlank()) recent else results.orEmpty()
        when {
            query.isBlank() && songs.isNotEmpty() -> {
                item(key = "recent") { PeekQueueHeading(stringResource(Res.string.recently_played), hint = null) }
            }

            failed && songs.isEmpty() -> {
                item(key = "failed") { PeekQueueHint(stringResource(Res.string.peek_party_search_failed)) }
            }

            query.isNotBlank() && results == null -> {
                item(key = "loading") {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                        ContainedLoadingIndicator()
                    }
                }
            }
        }
        itemsIndexed(songs) { index, song ->
            PeekSongRow(
                track =
                    TrackInfo(
                        song.id,
                        song.title,
                        song.artists.joinToString(", ") { it.name },
                        duration = 0L,
                        thumbnail = song.thumbnail,
                    ),
                detail = song.artists.joinToString(", ") { it.name },
                shape = peekGroupShape(index, songs.size),
            ) {
                if (song.id in added) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            MetrolistIcons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            stringResource(Res.string.peek_party_added),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                } else {
                    FilledTonalButton(onClick = { manager.addToParty(listOf(song)) }, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(Res.string.peek_party_add))
                    }
                }
            }
        }
    }
}

/** On the party's page: how much is waiting, with the way to the queue. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PeekPartyQueueCard(manager: ListenTogetherManager) {
    val queue by manager.peekPartyQueue.collectAsState()
    val waiting = queue?.entries?.size ?: return
    var open by remember { mutableStateOf(false) }
    SettingsSubScreenGroup(
        horizontalPadding = 0.dp,
        items =
            listOf(
                SettingsSubScreenItem(
                    title = stringResource(Res.string.queue),
                    description =
                        if (waiting == 0) {
                            stringResource(Res.string.peek_party_queue_waiting_none)
                        } else {
                            pluralStringResource(Res.plurals.peek_party_queue_waiting, waiting, waiting)
                        },
                    leadingContent = {
                        Icon(
                            MetrolistIcons.AutoMirrored.Outlined.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    trailingContent = {
                        Icon(
                            MetrolistIcons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { open = true },
                ),
            ),
    )
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) { PeekPartyQueueContent(manager) }
}
