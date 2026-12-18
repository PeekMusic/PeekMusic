/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.lyrics.words.isSameLyricsText

/** Player typography/language preferences mirrored by the Android Peek homescreen widget. */
data class PeekWidgetTextOptions(
    val romanizationEnabled: Boolean,
    val romanizeAsMain: Boolean,
    val showOriginalLyrics: Boolean,
    val showTranslations: Boolean,
) {
    companion object {
        fun fromSettings(): PeekWidgetTextOptions =
            PeekWidgetTextOptions(
                romanizationEnabled = Settings.shared.isLyricsRomanizationActive,
                romanizeAsMain = Settings.shared.lyricsRomanizeAsMain,
                showOriginalLyrics = Settings.shared.lyricsShowOriginalLyrics,
                showTranslations = Settings.shared.lyricsShowTranslations,
            )
    }
}

/** Resolved display lines for a single point in playback. */
data class PeekWidgetLineState(
    val mainLine: String,
    val secondaryLine: String?,
    val translationLine: String?,
)

/** Active Peek widget line (null during intros/blank spacers/missing timing) and next timestamp to wake at. */
data class PeekWidgetResolved(
    val line: PeekWidgetLineState?,
    val nextChangeLyricsPosMs: Long?,
)

private const val MIN_DELAY_MS = 80L
private const val FALLBACK_PAST_BOUNDARY_DELAY_MS = 200L
private const val MAX_DELAY_MS = 10_000L

/** Merges background-vocal lines just like [PeekLyricsLine] and discards unsynced lyrics. */
fun preparePeekWidgetLyrics(lyrics: List<LyricsEntry>): List<LyricsEntry> {
    if (lyrics.isEmpty()) return emptyList()
    val merged = mergeBackgroundLines(lyrics)
    return if (LyricsUtils.hasPlaybackTiming(merged)) merged else emptyList()
}

/** Resolves the active lyric line, optional romanization/translation and the next wake-up position. */
fun resolvePeekWidgetSnapshot(
    lyrics: List<LyricsEntry>,
    positionMs: Long,
    timingOffsetMs: Int,
    globalOffsetMs: Int,
    options: PeekWidgetTextOptions = PeekWidgetTextOptions.fromSettings(),
): PeekWidgetResolved {
    if (lyrics.isEmpty()) return PeekWidgetResolved(null, null)

    val offsetMs = LyricsUtils.combinedLyricsOffsetMs(timingOffsetMs, globalOffsetMs)
    val lyricsPosMs = LyricsUtils.lyricsPositionForOffset(positionMs, offsetMs)

    val firstVocal =
        lyrics.firstOrNull {
            splitAdlib(it)
                .first.text
                .normalized()
                .isNotEmpty()
        }
            ?: return PeekWidgetResolved(null, null)

    // Keep song title & artist visible through the intro until the first vocal line starts.
    if (lyricsPosMs < firstVocal.time) {
        return PeekWidgetResolved(line = null, nextChangeLyricsPosMs = firstVocal.time)
    }

    // Unlike the player's Peek, which moves on once a line has been sung, the widget holds a line until the next one starts.
    val index = lyrics.indexOfLast { it.time <= lyricsPosMs }.coerceAtLeast(0)
    val entry = lyrics[index]
    val nextChangeLyricsPosMs = lyrics.getOrNull(index + 1)?.time

    val mainEntry = splitAdlib(entry).first
    val rawMain = mainEntry.text.normalized()
    if (rawMain.isEmpty()) {
        return PeekWidgetResolved(line = null, nextChangeLyricsPosMs = nextChangeLyricsPosMs)
    }

    // Same comparison as the lyrics screen, so a romanization or translation that only repeats the line stays hidden.
    val originalTexts = listOfNotNull(rawMain, entryWordsText(mainEntry))
    val roman =
        if (options.romanizationEnabled) {
            entryRomanizedText(mainEntry)?.takeIf { candidate -> originalTexts.none { isSameLyricsText(candidate, it) } }
        } else {
            null
        }
    val romanizeAsMain = options.romanizationEnabled && options.romanizeAsMain && roman != null
    val mainLine = if (romanizeAsMain) roman else rawMain
    val secondaryLine =
        when {
            romanizeAsMain && options.showOriginalLyrics -> rawMain
            !romanizeAsMain && roman != null -> roman
            else -> null
        }
    val translationLine =
        mainEntry.translatedText
            ?.normalized()
            ?.takeIf {
                options.showTranslations &&
                    it.isNotEmpty() &&
                    originalTexts.none { original -> isSameLyricsText(it, original) } &&
                    !isSameLyricsText(it, roman)
            }

    return PeekWidgetResolved(
        line =
            PeekWidgetLineState(
                mainLine = mainLine,
                secondaryLine = secondaryLine,
                translationLine = translationLine,
            ),
        nextChangeLyricsPosMs = nextChangeLyricsPosMs,
    )
}

/** Real-time delay in milliseconds until [nextChangeLyricsPosMs] is reached at [playbackSpeed]. */
fun peekWidgetDelayToNextChangeMs(
    positionMs: Long,
    timingOffsetMs: Int,
    globalOffsetMs: Int,
    nextChangeLyricsPosMs: Long?,
    playbackSpeed: Float,
): Long? {
    if (nextChangeLyricsPosMs == null) return null
    val offsetMs = LyricsUtils.combinedLyricsOffsetMs(timingOffsetMs, globalOffsetMs)
    val lyricsPosMs = LyricsUtils.lyricsPositionForOffset(positionMs, offsetMs)
    val deltaLyricsMs = nextChangeLyricsPosMs - lyricsPosMs
    if (deltaLyricsMs <= 0L) return FALLBACK_PAST_BOUNDARY_DELAY_MS
    val speed = playbackSpeed.coerceIn(0.25f, 4f)
    return (deltaLyricsMs / speed).toLong().coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
}

private fun entryWordsText(entry: LyricsEntry): String? =
    entry.words
        ?.filter { !it.isBackground }
        ?.takeIf { it.isNotEmpty() }
        ?.joinToString("") { word -> word.text + if (word.hasTrailingSpace) " " else "" }
        ?.normalized()
        ?.takeIf { it.isNotEmpty() }

private fun entryRomanizedText(entry: LyricsEntry): String? {
    val wordsText =
        entry.romanizedWords
            ?.filter { !it.isBackground }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("") { word -> word.text + if (word.hasTrailingSpace) " " else "" }
            ?.normalized()
    return wordsText?.takeIf { it.isNotEmpty() }
        ?: entry.romanizedText?.normalized()?.takeIf { it.isNotEmpty() }
}

private fun String.normalized(): String = replace('\u00A0', ' ').trim()
