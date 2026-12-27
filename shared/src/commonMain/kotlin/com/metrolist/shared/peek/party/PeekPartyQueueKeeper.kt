/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.ListenTogetherPlayback
import com.metrolist.shared.listentogether.PlaybackReadiness
import com.metrolist.shared.listentogether.mergeInto
import com.metrolist.shared.listentogether.network.TrackInfo
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.asManuallyAddedQueueItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What happened to songs the user added to the party. */
sealed interface PeekPartySongResult {
    data class Added(
        val title: String,
        val count: Int,
    ) : PeekPartySongResult

    /** The user already voted for it. */
    data class AlreadyThere(
        val title: String,
    ) : PeekPartySongResult

    data object PlaysNow : PeekPartySongResult

    /** The user has as many songs waiting as one person may have. */
    data object TooMany : PeekPartySongResult

    data object QueueFull : PeekPartySongResult

    /** Others cannot play files from this device. */
    data object OnlyHere : PeekPartySongResult

    data object Failed : PeekPartySongResult
}

/**
 * The shared queue of a party. The server orders the songs; the host's app keeps them in front of its own upcoming
 * songs, which [com.metrolist.shared.listentogether.ListenTogetherManager] publishes to everyone as always.
 */
internal class PeekPartyQueueKeeper(
    private val scope: CoroutineScope,
    private val playback: ListenTogetherPlayback,
    private val crossfadeMs: () -> Long,
    private val send: (type: String, payload: Any) -> Unit,
    private val report: (PeekPartySongResult) -> Unit,
) {
    private val _queue = MutableStateFlow<PeekPartyQueue?>(null)

    /** Null while the room has no shared queue. */
    val queue: StateFlow<PeekPartyQueue?> = _queue.asStateFlow()

    /** Whose song it was, by track ID: the entry is gone once the song plays. */
    private val pickedBy = mutableMapOf<String, PeekPartyQueueEntry>()

    /** Songs on their way to the server, title by track ID. */
    private val adding = linkedMapOf<String, String>()

    /** Entries that already played here. The server learns that late when the connection was gone. */
    private val played = mutableSetOf<String>()

    /** Tracks that left the queue without playing: they are not part of the host's own songs either. */
    private val dropped = mutableSetOf<String>()
    private var resyncing = false
    private var lockedId: String? = null
    private var startJob: Job? = null
    private var startOwnSong = false
    private var onlyPicked = false
    private var lastStart: Pair<String, TimeSource.Monotonic.ValueTimeMark>? = null
    private var arranged: Pair<List<String>, List<String>>? = null

    fun onPartyState(shared: Boolean) {
        adding.clear()
        resyncing = true
        lockedId = null
        if (!shared) {
            clear()
        } else if (_queue.value == null) {
            _queue.value = PeekPartyQueue()
        }
    }

    fun clear() {
        _queue.value = null
        pickedBy.clear()
        adding.clear()
        played.clear()
        dropped.clear()
        resyncing = false
        lockedId = null
        startJob?.cancel()
        startJob = null
        startOwnSong = false
        onlyPicked = false
        lastStart = null
        arranged = null
    }

    fun receive(
        update: PeekPartyQueue,
        hosting: Boolean,
    ) {
        val fresh = update.copy(entries = update.entries.filterNot { it.id in played })
        if (resyncing && hosting) {
            update.entries.filter { it.id in played }.forEach {
                send(PeekPartyMessages.REMOVE_PARTY_TRACK, PeekRemovePartyTrack(it.id, played = true))
            }
        }
        resyncing = false
        if (hosting) {
            _queue.value?.entries?.mapTo(dropped) { it.track.id }
            dropped -= fresh.entries.mapTo(mutableSetOf()) { it.track.id }
        } else {
            dropped.clear()
        }
        fresh.entries.forEach { pickedBy[it.track.id] = it }
        _queue.value = fresh

        val added = fresh.entries.filter { it.voted && it.track.id in adding }
        if (added.isEmpty()) return
        val title = adding.getValue(added.first().track.id)
        added.forEach { adding.remove(it.track.id) }
        report(PeekPartySongResult.Added(title, added.size))
    }

    /** Returns false when the room has no shared queue, so the caller goes on as usual. */
    fun add(
        songs: List<SongItem>,
        connected: Boolean,
        toTrack: (SongItem) -> TrackInfo,
    ): Boolean {
        val entries = _queue.value?.entries ?: return false
        if (songs.isEmpty()) return true
        val playable = songs.filter { it.playsForOthers }.distinctBy { it.id }
        val voted = entries.filter { it.voted }.mapTo(mutableSetOf()) { it.track.id }
        val wanted = playable.filterNot { it.id in voted }.take(MAX_SONGS_AT_ONCE)
        when {
            playable.isEmpty() -> {
                report(PeekPartySongResult.OnlyHere)
            }

            wanted.isEmpty() -> {
                report(PeekPartySongResult.AlreadyThere(playable.first().title))
            }

            !connected -> {
                report(PeekPartySongResult.Failed)
            }

            else -> {
                wanted.forEach { adding[it.id] = it.title }
                startOwnSong = true
                send(PeekPartyMessages.ADD_PARTY_TRACK, PeekAddPartyTracks(wanted.map(toTrack)))
            }
        }
        return true
    }

    fun pickedBy(trackId: String): PeekPartyQueueEntry? = pickedBy[trackId]

    fun vote(
        entryId: String,
        vote: Boolean,
    ) = send(PeekPartyMessages.VOTE_PARTY_TRACK, PeekVotePartyTrack(entryId, vote))

    fun remove(entryId: String) = send(PeekPartyMessages.REMOVE_PARTY_TRACK, PeekRemovePartyTrack(entryId))

    /** The server refused a command. Votes and removals for a song that is gone by now need no words. */
    fun onError(
        type: String,
        code: String,
    ) {
        if (type != PeekPartyMessages.ADD_PARTY_TRACK) return
        adding.clear()
        startOwnSong = false
        report(
            when (code) {
                "duplicate_track" -> PeekPartySongResult.PlaysNow
                "too_many_tracks" -> PeekPartySongResult.TooMany
                "party_queue_full" -> PeekPartySongResult.QueueFull
                else -> PeekPartySongResult.Failed
            },
        )
    }

    /** Host: [song] plays now, so it leaves the queue. The server hears it from `change_track` as long as the ID is the same. */
    fun onSongStarted(song: SongItem?) {
        val current = _queue.value ?: return
        val ids = setOfNotNull(song?.id, song?.originalQueueItemId)
        val entry = current.entries.firstOrNull { it.track.id in ids } ?: return
        played += entry.id
        _queue.value = current.copy(entries = current.entries - entry, nextId = current.nextId.takeIf { it != entry.id })
        if (entry.track.id != song?.id) send(PeekPartyMessages.REMOVE_PARTY_TRACK, PeekRemovePartyTrack(entry.id, played = true))
    }

    /** Host: [songs] take the place of the own queue behind the party's songs. With [onlyPicked] nothing follows them. */
    suspend fun setFiller(
        songs: List<SongItem>,
        title: String?,
        onlyPicked: Boolean,
    ) {
        this.onlyPicked = onlyPicked
        val playable = songs.filter { it.playsForOthers }
        val filler = if (playback.currentQueueSnapshot().isShuffled) playable.shuffled() else playable
        val target =
            arrangePartyQueue(
                filler,
                _queue.value
                    ?.entries
                    .orEmpty()
                    .map { it.track },
                emptySet(),
            )
        arranged = null
        if (playback.currentSong.value != null) {
            playback.replaceUpcomingQueueFromRemote(target)
            playback.startPartyQueue(title, extend = !onlyPicked)
        } else if (target.isNotEmpty()) {
            playFromStart(target, title)
        } else if (onlyPicked) {
            // A dismissed player keeps its queue.
            playback.replaceUpcomingQueueFromRemote(emptyList())
        }
    }

    /** Host: puts the party's songs in front of the own ones, whatever changed the queue, and starts them when nothing plays. */
    suspend fun arrange() {
        val song = playback.currentSong.value
        if (song == null && playback.waitsToResume) {
            startOwnSong = false
            return
        }
        onSongStarted(song)
        val entries = _queue.value?.entries ?: return
        val upcoming = upcoming(song)
        val target = arrangePartyQueue(upcoming, entries.map { it.track }, dropped)
        dropped.clear()
        val ids = target.map { it.id }
        val upcomingIds = upcoming.map { it.id }
        // The player leaves out songs it does not play, such as blocked ones; asking again would not change that.
        if (ids != upcomingIds && arranged != ids to upcomingIds) {
            playback.replaceUpcomingQueueFromRemote(target)
            arranged = ids to upcoming(song).map { it.id }
        }
        val next = entries.firstOrNull() ?: return
        // Someone else's song never starts music that the host stopped, the host's own does.
        val ownSong = startOwnSong
        startOwnSong = false
        if (nothingPlays(song, ownSong)) start(target, song, ownSong) else lockNext(next)
    }

    private fun nothingPlays(
        song: SongItem?,
        ownSong: Boolean,
    ): Boolean = song == null || playback.ended || (ownSong && playback.readiness.value == PlaybackReadiness.IDLE)

    private fun start(
        target: List<SongItem>,
        song: SongItem?,
        ownSong: Boolean,
    ) {
        if (startJob?.isActive == true) return
        startJob =
            scope.launch {
                if (song == null) {
                    // The player reports a song it just loaded a little later, and loading it again would start over.
                    lastStart?.let { (id, at) -> if (id == target.first().id) delay(START_AGAIN_AFTER - at.elapsedNow()) }
                    if (playback.currentSong.value == null) playFromStart(target, playback.currentQueueTitle())
                } else {
                    // Between two songs the player looks the same for a moment.
                    delay(START_AFTER)
                    if (playback.currentSong.value?.id != song.id || !nothingPlays(song, ownSong)) return@launch
                    playback.skipToNextFromRemote()
                    playback.setPlayingFromRemote(true)
                }
            }
    }

    private suspend fun playFromStart(
        songs: List<SongItem>,
        title: String?,
    ) {
        lastStart = songs.first().id to TimeSource.Monotonic.markNow()
        if (playback.playQueueFromRemote(songs, title = title) == null) return
        if (onlyPicked) playback.startPartyQueue(title, extend = false)
        playback.setPlayingFromRemote(true)
    }

    /** Settles the next song shortly before it starts, so a late vote never makes the player drop what it prepared. */
    private fun lockNext(next: PeekPartyQueueEntry) {
        val duration = playback.durationMs.value
        if (!playback.playing.value || duration <= 0L ||
            duration - playback.currentPositionMs() > LOCK_BEFORE_END_MS + crossfadeMs()
        ) {
            return
        }
        if (next.id == _queue.value?.nextId || next.id == lockedId) return
        lockedId = next.id
        send(PeekPartyMessages.LOCK_PARTY_TRACK, PeekLockPartyTrack(next.id))
    }

    private fun upcoming(song: SongItem?): List<SongItem> {
        val snapshot = playback.currentQueueSnapshot()
        val items = snapshot.displayedItems
        // A dismissed player keeps its queue, with the songs that already played.
        if (song == null) return if (onlyPicked) emptyList() else items.drop(snapshot.currentIndex.coerceAtLeast(0))
        val index =
            snapshot.currentIndex.takeIf { items.getOrNull(it)?.id == song.id } ?: items.indexOfFirst { it.id == song.id }
        return items.drop(index + 1)
    }

    private companion object {
        /** More than one person may have waiting: the server takes what fits and reports the rest. */
        const val MAX_SONGS_AT_ONCE = 50
        val START_AFTER = 1.seconds
        val START_AGAIN_AFTER = 10.seconds
        const val LOCK_BEFORE_END_MS = 15_000L
    }
}

private val SongItem.playsForOthers: Boolean get() = !isLocal && !id.startsWith("local_") && !isUnavailable

/** [party] first, then what is left of [upcoming]: each song plays once, and [dropped] ones left the party's queue. */
internal fun arrangePartyQueue(
    upcoming: List<SongItem>,
    party: List<TrackInfo>,
    dropped: Set<String>,
): List<SongItem> {
    val known = upcoming.associateBy { it.id }
    val partyIds = party.mapTo(mutableSetOf()) { it.id }
    return party.map { it.mergeInto(known[it.id]).asManuallyAddedQueueItem() } +
        upcoming.filterNot { it.id in partyIds || it.id in dropped }
}
