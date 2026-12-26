/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

/**
 * Lets a guest start a song together with the host. A player needs a moment until it is heard, so it has to aim ahead of
 * the host; how far is learned from every start, because each device takes a different time.
 */
internal class PeekStartSync(
    private val clockMs: () -> Long,
) {
    private var loadedLeadMs = 150L
    private var preloadedLeadMs = 100L
    private var preloaded = false
    private var startedAt: Long? = null
    private val sinceStartMs: Long get() = startedAt?.let { clockMs() - it } ?: Long.MAX_VALUE

    /** The player may still be buffering, so another start would only hold it up. */
    val justStarted: Boolean get() = sinceStartMs < JUST_STARTED_MS

    /** Early in a song the rest of the difference may go away faster than in the middle of it. */
    val settling: Boolean get() = sinceStartMs < SETTLING_MS

    /** How far ahead of the host to start, with a song that was [preloaded] or one that just loaded. */
    fun leadMs(preloaded: Boolean): Long = if (preloaded) preloadedLeadMs else loadedLeadMs

    fun onStart(preloaded: Boolean) {
        this.preloaded = preloaded
        startedAt = clockMs()
    }

    /** The host was [behindMs] ahead after the last start. */
    fun learn(behindMs: Long) {
        if (behindMs !in -MAX_LEAD_MS..MAX_LEAD_MS) return
        val lead = (leadMs(preloaded) + behindMs / 2).coerceIn(0L, MAX_LEAD_MS)
        if (preloaded) preloadedLeadMs = lead else loadedLeadMs = lead
    }

    companion object {
        const val MEASURE_AFTER_MS = 1_500L
        private const val JUST_STARTED_MS = 5_000L
        private const val SETTLING_MS = 15_000L
        private const val MAX_LEAD_MS = 750L
    }
}
