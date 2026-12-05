package com.metrolist.shared.db

import androidx.room3.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.metrolist.shared.settings.Settings

/**
 * PeekMusic 2.3.1: drops every lyric fetched from a provider once, including picks and the rows protected since 2.0.0,
 * so all songs are fetched again through PeekLyrics. Lyrics the user wrote or drafted and lyric offsets stay.
 * [com.metrolist.shared.peek.PeekDefaults] requests it once per install.
 */
internal object PeekLyricsReset : RoomDatabase.Callback() {
    override suspend fun onOpen(connection: SQLiteConnection) {
        if (!Settings.shared.peekLyricsResetPending) return
        connection.resetFetchedLyrics()
        Settings.shared.peekLyricsResetPending = false
    }
}

internal fun SQLiteConnection.resetFetchedLyrics() {
    execSQL("SAVEPOINT peek_lyrics_reset")
    try {
        execSQL(
            """
            DELETE FROM lyrics WHERE offsetMs = 0 AND userLyrics IS NULL AND userLyricsDraft IS NULL
              AND stashedUserLyrics IS NULL AND stashedUserLyricsDraft IS NULL
            """.trimIndent(),
        )
        execSQL(
            """
            UPDATE lyrics SET lyrics = '', provider = 'Unknown', translatedLyrics = '', translationLanguage = '',
              translationMode = '', translationSourceHash = '', translationConfigKey = '', translationNotNeeded = 0,
              isUserSelected = 0, isLegacyProtected = 0, missLookupKey = NULL, missExpiresAt = NULL
            """.trimIndent(),
        )
        execSQL("RELEASE SAVEPOINT peek_lyrics_reset")
    } catch (error: Throwable) {
        runCatching { execSQL("ROLLBACK TO SAVEPOINT peek_lyrics_reset") }.onFailure(error::addSuppressed)
        runCatching { execSQL("RELEASE SAVEPOINT peek_lyrics_reset") }.onFailure(error::addSuppressed)
        throw error
    }
}
