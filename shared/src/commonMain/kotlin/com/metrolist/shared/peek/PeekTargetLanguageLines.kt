/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.generated.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Glyphmind misreads short lyric lines ("Yeah, yeah" as Malay, "Beep, beep" as Dutch), and one such line is enough to
 * request a translation for a song that is already in the target language. This overrules it only for lines in which
 * every word is a sung sound or listed in `files/peek-words/<language>.txt`. One unknown word keeps the line foreign, so
 * a single line in another language is still translated.
 *
 * The lists hold words from at least three songs in that language, without those far more common in another language.
 */
internal object PeekTargetLanguageLines {
    private val loadLock = Mutex()
    private val wordLists = mutableMapOf<String, Set<String>>()

    /** Words of [targetLanguage], or an empty set when no list is bundled for it; sung sounds are recognized either way. */
    suspend fun words(targetLanguage: String): Set<String> {
        val language = targetLanguage.replace('_', '-').substringBefore('-').lowercase()
        if (language.isBlank() || !language.all { it in 'a'..'z' }) return emptySet()
        return loadLock.withLock {
            wordLists.getOrPut(language) {
                try {
                    Res
                        .readBytes("files/peek-words/$language.txt")
                        .decodeToString()
                        .lineSequence()
                        .filterTo(HashSet(), String::isNotBlank)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    emptySet()
                }
            }
        }
    }

    fun isTargetLanguage(
        line: String,
        words: Set<String>,
    ): Boolean {
        val tokens = tokens(line)
        if (tokens.isEmpty()) return false
        // "Tu" or "y" alone can be a word; sung syllables come in groups, spelled words as at least three letters.
        val sung = tokens.count { it !in words && SYLLABLE.matches(it) } > 1
        val spelled = tokens.count { it.length == 1 } > 2
        return tokens.all { token ->
            isWord(token, words) ||
                INTERJECTION.matches(token) ||
                SYLLABLE_CHAIN.matches(token) ||
                (sung && SYLLABLE.matches(token)) ||
                (spelled && token.length == 1 && token[0] in 'a'..'z')
        }
    }

    private fun isWord(
        token: String,
        words: Set<String>,
    ): Boolean =
        token in words ||
            token.removeSuffix("'s") in words ||
            (token.endsWith("in") && token + "g" in words)

    private fun tokens(line: String): List<String> {
        val normalized = line.lowercase().replace('\u2019', '\'')
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        for (char in "$normalized ") {
            if (char.isLetter() || char == '\'' || char.category in MARKS) {
                current.append(char)
            } else {
                current
                    .toString()
                    .trim('\'')
                    .takeIf(String::isNotEmpty)
                    ?.let(tokens::add)
                current.clear()
            }
        }
        return tokens
    }

    private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)
    private val INTERJECTION =
        Regex(
            "a+h+|o+h+|o{2,}|u+h+|e+h+|h+[aeu]+h*|h*m{2,}|h+m+|uhhuh|mhm|" +
                "wo+a+h*|wo{2,}|who+a+|ye+a+h+|ye+a+|ye+h+|e+y+|a+y+|he+y+|o+w+|a+w+",
        )
    private const val SYLLABLES = "(?:[bdlnprtwy]a+h?|[bdlrt]u+|do+|ho+|ya+h?|yo+|[bpv]om|[bd]um|d[ou]n|b[ae]m)"
    private val SYLLABLE = Regex("$SYLLABLES|([dlnr]a+)\\1")

    // Two or three different syllables also form words such as "batata", so a short chain has to repeat one.
    private val SYLLABLE_CHAIN = Regex("$SYLLABLES{4,}|([bdlnprtwy]a+)\\1{2,}")
}
