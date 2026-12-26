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
 * publishes the next song as always, which starts a new vote.
 */
internal class PeekSkipVoting(
    private val send: (PeekVoteSkip) -> Unit,
    private val report: (missing: Int) -> Unit,
) {
    private val _votes = MutableStateFlow<PeekSkipVotes?>(null)

    /** Null while the room does not vote on skipping. */
    val votes: StateFlow<PeekSkipVotes?> = _votes.asStateFlow()
    private var reportOwnVote = false
    private var skipping = false

    fun onPartyState(voting: Boolean) {
        reset()
        _votes.value = if (voting) PeekSkipVotes() else null
    }

    fun onTrackChanged() {
        reset()
        if (_votes.value != null) _votes.value = PeekSkipVotes()
    }

    private fun reset() {
        reportOwnVote = false
        skipping = false
    }

    fun receive(
        update: PeekSkipVotes,
        userId: String?,
    ) {
        if (_votes.value == null) return
        _votes.value = update
        if (update.missing > 0) skipping = false
        if (reportOwnVote && userId in update.userIds) {
            reportOwnVote = false
            if (update.missing > 0) report(update.missing)
        }
    }

    /** For "next" outside the player, where the votes are not in sight: says how many are still missing. */
    fun voteAloud(
        trackId: String,
        userId: String?,
    ) {
        val current = _votes.value?.takeIf { it.trackId == trackId && userId in it.userIds }
        if (current == null) {
            reportOwnVote = true
            send(PeekVoteSkip(trackId, vote = true))
        } else if (current.missing > 0) {
            report(current.missing)
        }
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
