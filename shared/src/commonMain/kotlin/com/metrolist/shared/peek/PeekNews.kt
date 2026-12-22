/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.settings.Settings

/**
 * One-time introductions of new features. The device stores only the number of the last one it has seen, so a new
 * introduction raises [LATEST] and replaces the old one, and people who finish onboarding never see older ones.
 */
internal object PeekNews {
    /** 1: Music Companion, first shown in the release after 2.5.0. */
    private const val LATEST = 1

    val isUnseen: Boolean get() = Settings.shared.peekNewsSeen < LATEST

    fun markSeen() {
        Settings.shared.peekNewsSeen = LATEST
    }
}
