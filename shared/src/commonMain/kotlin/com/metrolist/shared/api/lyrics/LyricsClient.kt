/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.api.lyrics

import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsWithProvider
import com.metrolist.shared.network.QuietHttpFailures
import io.ktor.client.HttpClient
import kotlinx.coroutines.withContext

interface LyricsFetcher {
    val hasLyprioProvider: Boolean get() = false

    suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        provider: LyricsProvider,
        isVideoContext: Boolean = false,
        singleAttempt: Boolean = false,
    ): LyricsWithProvider?

    suspend fun getLyricsResults(
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        videoId: String? = null,
        provider: LyricsProvider,
        isVideoContext: Boolean = false,
    ): List<LyricsWithProvider> = listOfNotNull(getLyrics(title, artist, duration, album, videoId, provider, isVideoContext))

    suspend fun lookupPeekTranslation(
        textHash: String,
        targetLang: String,
        knownRevision: Int? = null,
        title: String? = null,
        artist: String? = null,
        duration: Long? = null,
    ): PeekTranslationLookup? = null
}

class LyricsClient(
    httpClient: HttpClient,
    youtubeLyricsApi: YouTubeLyricsApi,
    private val lyprioLyricsProvider: LyprioLyricsProvider?,
) : LyricsFetcher {
    override val hasLyprioProvider: Boolean get() = lyprioLyricsProvider != null
    private val betterLyricsProvider = BetterLyricsProvider(httpClient)
    private val unisonLyricsProvider = UnisonProvider(httpClient)
    private val limusicLyricsProvider = LimusicLyricsProvider(httpClient)
    private val lrcLibProvider = LrcLibLyricsProvider(httpClient)
    private val lrcredLyricsProvider = LrcredLyricsProvider(httpClient)
    private val simpMusicProvider = SimpMusicLyricsProvider(httpClient)
    private val kuGouLyricsProvider = KuGouLyricsProvider(httpClient)
    private val paxsenixLyricsProvider = PaxsenixLyricsProvider(httpClient)
    private val youtubeLyricsProvider = YouTubeLyricsProvider(youtubeLyricsApi)
    private val youtubeSubtitleLyricsProvider = YouTubeSubtitleLyricsProvider(youtubeLyricsApi)

    // Lyrics sources fail for many outside reasons; their errors and timeouts are not worth logging.
    override suspend fun getLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        videoId: String?,
        provider: LyricsProvider,
        isVideoContext: Boolean,
        singleAttempt: Boolean,
    ): LyricsWithProvider? =
        withContext(QuietHttpFailures) { fetchLyrics(title, artist, duration, album, videoId, provider, isVideoContext, singleAttempt) }

    private suspend fun fetchLyrics(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        videoId: String?,
        provider: LyricsProvider,
        isVideoContext: Boolean,
        singleAttempt: Boolean = false,
    ): LyricsWithProvider? {
        val durationMs = duration ?: 0L
        val durationSec = durationMs / 1000
        return when (provider) {
            LyricsProvider.AUTO, LyricsProvider.USER -> {
                null
            }

            LyricsProvider.LYPRIO -> {
                // PeekMusic: builds without upstream's Lyprio key report "no lyrics" instead of a provider failure,
                // so lookups skip it instantly and misses can still be cached.
                lyprioLyricsProvider?.getLyrics(title, artist, duration, album, videoId)
            }

            LyricsProvider.BETTERLYRICS -> {
                result("BetterLyrics") { betterLyricsProvider.getLyrics(title, artist, duration, album) }
            }

            LyricsProvider.LRCRED -> {
                result("lrc.red") { lrcredLyricsProvider.getLyrics(title, artist, duration, album, videoId, singleAttempt = singleAttempt) }
            }

            LyricsProvider.UNISON -> {
                result("Unison") { unisonLyricsProvider.getLyrics(title, artist, duration, album, videoId, isVideoContext) }
            }

            LyricsProvider.LIMUSIC -> {
                result("Limusic") { videoId?.let { limusicLyricsProvider.getLyrics(it, title, artist, isVideoContext) } }
            }

            LyricsProvider.SIMPMUSIC -> {
                result("SimpMusic") { videoId?.let { simpMusicProvider.getLyrics(it, duration) } }
            }

            LyricsProvider.LRCLIB -> {
                result("LrcLib") { lrcLibProvider.getLyrics(title, artist, duration, album, singleAttempt) }
            }

            LyricsProvider.KUGOU -> {
                result("KuGou") { kuGouLyricsProvider.getLyrics(title, artist, durationSec.toInt(), album) }
            }

            LyricsProvider.PAXSENIX -> {
                result("Paxsenix") { paxsenixLyricsProvider.getLyrics(title, artist, duration, album) }
            }

            LyricsProvider.YOUTUBESUBTITLE -> {
                result("YouTube Subtitle") { videoId?.let { youtubeSubtitleLyricsProvider.getLyricsOrNull(it) } }
            }

            LyricsProvider.YOUTUBE -> {
                result("YouTube Music") { videoId?.let { youtubeLyricsProvider.getLyrics(it) } }
            }
        }
    }

    override suspend fun getLyricsResults(
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        videoId: String?,
        provider: LyricsProvider,
        isVideoContext: Boolean,
    ): List<LyricsWithProvider> =
        withContext(QuietHttpFailures) {
            if (provider == LyricsProvider.LYPRIO) {
                lyprioLyricsProvider
                    ?.getLyricsResults(title, artist, duration, album, videoId)
                    .orEmpty()
            } else {
                listOfNotNull(fetchLyrics(title, artist, duration, album, videoId, provider, isVideoContext))
            }
        }

    override suspend fun lookupPeekTranslation(
        textHash: String,
        targetLang: String,
        knownRevision: Int?,
        title: String?,
        artist: String?,
        duration: Long?,
    ): PeekTranslationLookup? =
        withContext(QuietHttpFailures) {
            lyprioLyricsProvider?.lookupTranslation(textHash, targetLang, knownRevision, title, artist, duration)
        }

    private suspend fun result(
        provider: String,
        fetch: suspend () -> String?,
    ): LyricsWithProvider? = fetch()?.let { LyricsWithProvider(it, provider) }
}
