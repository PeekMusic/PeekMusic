/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.settings.Settings

/**
 * PeekMusic: gives PeekParty a name before the first room, like Android: the account name, channel handle or e-mail
 * name, else [fallback]. Joining a room with a blank name fails, so iOS calls this before it builds its manager.
 */
fun ensurePeekListenTogetherUsername(fallback: String) {
    if (Settings.shared.listenTogetherUsername.isNotBlank()) return
    Settings.shared.listenTogetherUsername = peekAccountUsername().ifBlank { fallback }
}

/** The account name, channel handle or e-mail name; blank without an account. */
fun peekAccountUsername(): String =
    Settings.shared.run {
        accountName
            .ifBlank { accountChannelHandle }
            .ifBlank { accountEmail.substringBefore('@') }
    }
