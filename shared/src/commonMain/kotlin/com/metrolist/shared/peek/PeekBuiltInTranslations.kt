/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.api.lyrics.lyricsTranslationLanguageMatches
import com.metrolist.shared.api.lyrics.lyricsTranslationTargetLanguage
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_translation_source_ai
import com.metrolist.shared.generated.resources.peek_translation_source_automatic
import com.metrolist.shared.generated.resources.peek_translation_source_original
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.MlxDocument
import org.jetbrains.compose.resources.StringResource

/**
 * Lyrics translations that ship with the lyrics. Upstream reads them from BetterLyrics' TTML (Apple's) since
 * eba449f9a and keeps only the one in the translation target language and mode. PeekMusic adds three things on top: a
 * shipped translation that matches keeps priority over the machine translation (upstream lets machine output win since
 * 50819e359), lyrics cached before a change of the target language don't show a translation in the old language, and
 * the lyrics menu names the translation's source.
 */
object PeekBuiltInTranslations {
    /** Read by LyricsRepository.enrichLyricsEntries: machine translation only fills lines without a shipped one. */
    const val PREFER_SHIPPED = true

    /** The lines of [document], without its built-in translation when that is not in the translation target language. */
    internal fun linesForTarget(document: MlxDocument): List<LyricsEntry> {
        val language = document.song.translationLanguage ?: return document.lines
        if (document.lines.none { it.translatedText != null }) return document.lines
        val target = runCatching { lyricsTranslationTargetLanguage() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return document.lines
        if (lyricsTranslationLanguageMatches(language, target)) return document.lines
        return document.lines.map { it.copy(translatedText = null) }
    }

    /** Where the shown translation comes from, when it shipped with the lyrics; null means it was machine translated. */
    fun builtInSource(rawLyrics: String?): String? {
        val document = rawLyrics?.let(LyricsUtils::parseMlxDocument) ?: return null
        if (document.song.translationLanguage == null || document.lines.none { !it.translatedText.isNullOrBlank() }) return null
        return document.meta.lyricSource ?: document.meta.provider
    }

    /** Subtitle under the lyrics translation toggle: original, PeekLyrics AI cache, or automatic fallback. */
    fun translationSourceLabel(
        builtInSource: String?,
        peekTranslationSource: String?,
    ): StringResource =
        when {
            builtInSource != null || peekTranslationSource == "official" -> Res.string.peek_translation_source_original
            peekTranslationSource == "ai" -> Res.string.peek_translation_source_ai
            else -> Res.string.peek_translation_source_automatic
        }
}
