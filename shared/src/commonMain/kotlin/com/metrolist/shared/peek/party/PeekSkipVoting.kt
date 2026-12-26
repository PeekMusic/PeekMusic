/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Votes to skip the current song of a party. The server counts them; once enough people agree, the host's app skips and
 * publishes the next song as always, which starts a new vote. The host can skip without waiting for that.
 */
internal class PeekSkipVoting(
    private val send: (PeekVoteSkip) -> Unit,
) {
    private val _votes = MutableStateFlow<PeekSkipVotes?>(null)

    /** Null while the room does not vote on skipping. */
    val votes: StateFlow<PeekSkipVotes?> = _votes.asStateFlow()
    private var skipping = false

    fun onPartyState(voting: Boolean) {
        skipping = false
        _votes.value = if (voting) PeekSkipVotes() else null
    }

    fun onTrackChanged() {
        skipping = false
        if (_votes.value != null) _votes.value = PeekSkipVotes()
    }

    fun receive(update: PeekSkipVotes) {
        if (_votes.value == null) return
        _votes.value = update
        if (update.missing > 0) skipping = false
    }

    fun toggle(
        trackId: String,
        userId: String?,
    ) = send(PeekVoteSkip(trackId, vote = _votes.value?.takeIf { it.trackId == trackId && userId in it.userIds } == null))

    /** Host: whether to skip [trackId] now. True only once per song, however many more votes arrive. */
    fun claimSkip(trackId: String): Boolean {
        val current = _votes.value ?: return false
        if (skipping || current.trackId != trackId || current.userIds.isEmpty() || current.missing > 0) return false
        skipping = true
        return true
    }
}
