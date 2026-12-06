/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.model.isVideoSong
import com.metrolist.shared.peek.preparePeekWidgetLyrics
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Fetches and enriches lyrics for [PeekWidgetManager] only while at least one Peek widget is placed. */
internal class PeekWidgetLyrics(
    private val lyricsRepository: LyricsRepository,
) {
    /** Loads cached or remote lyrics for [song], publishing timed entries immediately and enriched lines after. */
    suspend fun load(
        song: SongItem,
        artistName: String,
        onUpdate: suspend (entries: List<LyricsEntry>, offsetMs: Int) -> Unit,
    ) {
        if (song.isPodcast && !Settings.shared.peekPodcastCaptionsEnabled) {
            onUpdate(emptyList(), 0)
            return
        }

        val offsetMs = lyricsRepository.getLyricsOffset(song.id)
        var latestRawParsed: List<LyricsEntry> = emptyList()
        var latestPrepared: List<LyricsEntry> = emptyList()

        suspend fun publishRaw(rawLyrics: String?) {
            val parsed = parseRawLyrics(rawLyrics)
            if (parsed == latestRawParsed && latestPrepared.isNotEmpty()) return
            latestRawParsed = parsed
            val prepared = preparePeekWidgetLyrics(parsed)
            if (prepared != latestPrepared) {
                latestPrepared = prepared
                onUpdate(prepared, offsetMs)
            }
        }

        val isVideo = song.isVideoSong
        val cached =
            withContext(Dispatchers.IO) {
                lyricsRepository.getCachedLyrics(song.id, isVideoContext = isVideo)
            }
        if (cached != null) {
            publishRaw(cached.lyrics)
        } else {
            val fetched =
                runCatching {
                    withContext(Dispatchers.IO) {
                        lyricsRepository.getLyrics(
                            videoId = song.id,
                            title = song.title,
                            artist = artistName,
                            duration = song.duration,
                            album = song.album?.name,
                            isVideoContext = isVideo,
                            onLyricsAvailable = { candidate -> publishRaw(candidate.lyrics) },
                        )
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    Timber.w(error, "Failed to load lyrics for Peek widget (%s)", song.id)
                }.getOrNull()
            publishRaw(fetched?.lyrics)
        }

        if (latestPrepared.isEmpty() || latestRawParsed.isEmpty()) return

        val needsEnrichment = Settings.shared.isLyricsRomanizationActive || Settings.shared.lyricsShowTranslations
        if (!needsEnrichment) return

        val enriched =
            runCatching {
                lyricsRepository.enrichLyricsEntries(
                    videoId = song.id,
                    entries = latestRawParsed,
                    forceAiTranslation = false,
                    allowRemoteTranslation = Settings.shared.lyricsShowTranslations && Settings.shared.lyricsAiTranslationEnabled,
                    title = song.title,
                    artist = artistName,
                    durationSeconds = song.duration?.takeIf { it > 0L },
                )
            }.onFailure { error ->
                if (error is CancellationException) throw error
                Timber.w(error, "Failed to enrich lyrics for Peek widget (%s)", song.id)
            }.getOrNull() ?: return

        val enrichedPrepared = preparePeekWidgetLyrics(enriched)
        if (enrichedPrepared != latestPrepared) {
            onUpdate(enrichedPrepared, offsetMs)
        }
    }

    private suspend fun parseRawLyrics(rawLyrics: String?): List<LyricsEntry> {
        if (rawLyrics.isNullOrBlank()) return emptyList()
        return withContext(Dispatchers.Default) {
            LyricsUtils.parseMlxDocument(rawLyrics)?.lines ?: LyricsUtils.parseLyrics(rawLyrics)
        }
    }
}
