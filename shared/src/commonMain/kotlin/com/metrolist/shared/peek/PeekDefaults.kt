/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.constants.AppleMusicArtistVideosKey
import com.metrolist.shared.constants.CanvasContentOrderKey
import com.metrolist.shared.constants.FloatingNavBarKey
import com.metrolist.shared.constants.FloatingTopBarKey
import com.metrolist.shared.constants.LyricsProgressiveBlurKey
import com.metrolist.shared.constants.YouTubeCanvasQualityKey
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.settings.MusicVideoQuality
import com.metrolist.shared.settings.PlayerBackgroundStyle
import com.metrolist.shared.settings.ResumeOnOpenMode
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.settings.SliderStyle
import com.metrolist.shared.settings.ThemePaletteStyle

/**
 * PeekMusic's preferred defaults, applied once per version on app start. A default is only written when the key has
 * never been stored, so values the user chose or that were migrated from the legacy app always win. Upstream's
 * defaults in Settings stay untouched, which keeps upstream merges and tests unaffected.
 */
object PeekDefaults {
    internal const val VERSION = 6

    fun apply(settings: Settings = Settings.shared) {
        switchToPeekLyricsOnce(settings)
        val previousVersion = settings.peekDefaultsVersion
        if (previousVersion >= VERSION) return
        with(settings) {
            setIfUnset("showLyricsOnPlayer") { showLyricsOnPlayer = true }
            setIfUnset("isQueueLocked") { isQueueLocked = false }
            setIfUnset("lyricsSyllableRomanizationEnabled") { lyricsSyllableRomanizationEnabled = false }
            setIfUnset("preferWordSyncedLyrics") { preferWordSyncedLyrics = true }
            setIfUnset("preventDuplicateTracksInQueue") { preventDuplicateTracksInQueue = true }
            setIfUnset("lyricsAiProvider") { lyricsAiProvider = GOOGLE_TRANSLATE }
            setIfUnset("peekParallelLyricsLookup") { peekParallelLyricsLookup = true }
            // Version 2: the settings review of 2026-11-15.
            setIfUnset(FloatingNavBarKey) { floatingNavBar = true }
            setIfUnset(FloatingTopBarKey) { floatingTopBar = true }
            setIfUnset("playerBackgroundStyle") { playerBackgroundStyle = PlayerBackgroundStyle.GRADIENT }
            setIfUnset("sliderStyle") { sliderStyle = SliderStyle.SQUIGGLY }
            setIfUnset(AppleMusicArtistVideosKey) { enableAppleMusicArtistVideos = false }
            setIfUnset(LyricsProgressiveBlurKey) { lyricsProgressiveBlur = true }
            // Version 3: translate into English unless the user picked a language.
            setIfUnset("lyricsAiTargetLanguage") { lyricsAiTargetLanguage = "en" }
            // Version 4: upstream switched its default to Dynamic; PeekMusic keeps Tonal spot.
            setIfUnset("themePaletteStyle") { themePaletteStyle = ThemePaletteStyle.TONAL_SPOT }
            // Version 6: Spotify's Canvas first, and YouTube's music video sharp enough to fill the screen.
            setIfUnset(CanvasContentOrderKey) { canvasContentOrder = "SPOTIFY_CANVAS,YOUTUBE_MUSIC_VIDEO,APPLE_MUSIC" }
            setIfUnset(YouTubeCanvasQualityKey) { youtubeCanvasQuality = MusicVideoQuality.P1080 }
            // Version 5: follow upstream's legacy shuffle default (true) and migrate installs that got false from version 2.
            if (previousVersion in 2..4) {
                useLegacyShuffle = true
            }
        }
        settings.peekDefaultsVersion = VERSION
    }

    /**
     * PeekMusic 2.3.1 moves every install to PeekLyrics once. Builds without PeekLyrics (2.2.0 and older) hid it in the
     * provider settings, so toggling any provider stored a list without LYPRIO, and
     * [LyricsProvider.parseEnabledFromStoredCsv] keeps such a list as it is. Adds LYPRIO to a stored list that lacks it
     * (a blank list means all providers, "NONE" stays off; disabling it later sticks) and asks the database to drop all
     * fetched lyrics on its next open, see [com.metrolist.shared.db.PeekLyricsReset].
     */
    private fun switchToPeekLyricsOnce(settings: Settings) {
        if (settings.peekLyricsProviderMigrated) return
        val stored = settings.lyricsEnabledProviders.trim()
        if (stored.isNotBlank() && !stored.equals("NONE", ignoreCase = true)) {
            val tokens = stored.split(",").map(String::trim).filter(String::isNotEmpty)
            if (tokens.none { LyricsProvider.parseTokenFromSettings(it) == LyricsProvider.LYPRIO }) {
                settings.lyricsEnabledProviders = (listOf(LyricsProvider.LYPRIO.name) + tokens).joinToString(",")
            }
        }
        settings.peekLyricsResetPending = true
        settings.peekLyricsProviderMigrated = true
    }

    /**
     * Fixed values for the settings PeekMusic hides ([PeekSettingsLayout.hiddenItemIds]). Applied on every start, because
     * a hidden setting can no longer be changed in the app, so a value from an old version or the legacy app must not stick.
     */
    fun pinHidden(settings: Settings = Settings.shared) {
        with(settings) {
            pin(slimNavBar, false) { slimNavBar = it }
            pin(forceBottomNavBar, true) { forceBottomNavBar = it }
            pin(swipeThumbnail, true) { swipeThumbnail = it }
            pin(swipeToSong, true) { swipeToSong = it }
            pin(swipeToRemoveSong, true) { swipeToRemoveSong = it }
            pin(useRoundedRectPlayButton, false) { useRoundedRectPlayButton = it }
            pin(expressiveMiniPlayerShapeMotion, true) { expressiveMiniPlayerShapeMotion = it }
            pin(skipSilence, false) { skipSilence = it }
            pin(skipSilenceInstant, false) { skipSilenceInstant = it }
            pin(keepPausedOnSongChange, false) { keepPausedOnSongChange = it }
            pin(varispeed, false) { varispeed = it }
            pin(audioTrackPlaybackParams, false) { audioTrackPlaybackParams = it }
            pin(seekExtraSeconds, false) { seekExtraSeconds = it }
            pin(persistentQueue, true) { persistentQueue = it }
            pin(resumeOnOpenMode, ResumeOnOpenMode.NOTHING) { resumeOnOpenMode = it }
            pin(rememberShuffleAndRepeat, true) { rememberShuffleAndRepeat = it }
            pin(lyricsAutoScroll, true) { lyricsAutoScroll = it }
            pin(preferWordSyncedLyrics, true) { preferWordSyncedLyrics = it }
            pin(lyricsAiProvider, GOOGLE_TRANSLATE) { lyricsAiProvider = it }
            pin(lyricsAiActivationMode, "Automatic") { lyricsAiActivationMode = it }
            pin(lyricsAiTranslationMode, "Literal") { lyricsAiTranslationMode = it }
            pin(lyricsRomanizeCyrillicByLine, true) { lyricsRomanizeCyrillicByLine = it }
            pin(explicitOnly, false) { explicitOnly = it }
            pin(blockScreenshots, false) { blockScreenshots = it }
            pin(queueYouTubeHistoryWhenOffline, true) { queueYouTubeHistoryWhenOffline = it }
        }
    }

    private const val GOOGLE_TRANSLATE = "Google Translate"

    private inline fun <T> pin(
        current: T,
        value: T,
        set: (T) -> Unit,
    ) {
        if (current != value) set(value)
    }

    private inline fun Settings.setIfUnset(
        key: String,
        set: Settings.() -> Unit,
    ) {
        if (!hasStoredValue(key)) set()
    }
}
