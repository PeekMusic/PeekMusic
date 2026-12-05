/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.os.BundleCompat
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.metrolist.android.R
import com.metrolist.android.playback.MusicService
import com.metrolist.android.ui.theme.extractThemeColor
import com.metrolist.shared.db.daos.DatabaseDao
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.peek.PeekWidgetLineState
import com.metrolist.shared.peek.PeekWidgetTextOptions
import com.metrolist.shared.peek.peekWidgetDelayToNextChangeMs
import com.metrolist.shared.peek.resolvePeekWidgetSnapshot
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.roundToInt

private const val TALL_WIDGET_MIN_HEIGHT_DP = 110
private const val ARTWORK_SEED_SAMPLE_SIZE_PX = 128
private const val IDLE_PLACEHOLDER_SIZE_PX = 120
private const val IDLE_PLACEHOLDER_CORNER_PX = 32f
private const val PEEK_WIDGET_OPEN_APP_REQUEST_CODE = 700
private const val FOOTER_SEPARATOR = " · "

private data class ActivePeekLyrics(
    val songId: String? = null,
    val lyrics: List<LyricsEntry> = emptyList(),
    val offsetMs: Int = 0,
)

private data class PeekWidgetThemeKey(
    val lightSurface: Int,
    val lightPrimary: Int,
    val darkSurface: Int,
    val darkPrimary: Int,
)

private data class PeekWidgetRenderKey(
    val sizes: List<Pair<Int, Int>>,
    val themeKey: PeekWidgetThemeKey,
    val isIdle: Boolean,
    val mainLine: String,
    val secondaryLine: String?,
    val translationLine: String?,
    val nextLine: String?,
    val footer: String?,
)

/** Manages the standalone Peek live-lyrics homescreen widget without touching upstream widget state. */
class PeekWidgetManager(
    private val context: Context,
    lyricsRepository: LyricsRepository,
    private val imageLoader: ImageLoader,
    private val databaseDao: DatabaseDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val lyricsLoader = PeekWidgetLyrics(lyricsRepository)

    private val hasWidgetsState = MutableStateFlow(false)
    internal val hasPeekWidgets: StateFlow<Boolean> = hasWidgetsState.asStateFlow()

    private val lyricsRevisionState = MutableStateFlow(0L)
    internal val lyricsRevision: StateFlow<Long> = lyricsRevisionState.asStateFlow()

    @Volatile
    private var activeLyrics = ActivePeekLyrics()

    private var currentSong: SongItem? = null
    private var currentTitle: String = context.getString(R.string.not_playing)
    private var currentArtist: String = context.getString(R.string.tap_to_play)
    private var currentArtworkUri: String? = null
    private var lastPositionMs: Long = 0L

    private var lyricsFetchJob: Job? = null
    private var cachedArtworkUri: String? = null
    private var cachedArtworkSeed: Color? = null
    private var cachedIdlePlaceholder: Pair<Pair<Int, Int>, Bitmap>? = null
    private val lastRenderedKeys = mutableMapOf<Int, PeekWidgetRenderKey>()

    internal fun refreshWidgetPresence(): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val ids =
            manager?.getAppWidgetIds(ComponentName(context, PeekWidgetReceiver::class.java))
                ?: IntArray(0)
        val present = ids.isNotEmpty()
        hasWidgetsState.value = present
        if (!present) {
            lyricsFetchJob?.cancel()
            lyricsFetchJob = null
            activeLyrics = ActivePeekLyrics()
            lastRenderedKeys.clear()
        }
        return present
    }

    internal suspend fun onAllWidgetsRemoved() =
        mutex.withLock {
            hasWidgetsState.value = false
            lyricsFetchJob?.cancel()
            lyricsFetchJob = null
            activeLyrics = ActivePeekLyrics()
            currentSong = null
            lastRenderedKeys.clear()
        }

    internal suspend fun updatePlayback(
        song: SongItem?,
        title: String,
        artist: String,
        artworkUri: String?,
        positionMs: Long,
    ) {
        if (!refreshWidgetPresence()) return
        mutex.withLock {
            currentSong = song
            currentTitle = title
            currentArtist = artist
            if (artworkUri != currentArtworkUri) {
                currentArtworkUri = artworkUri
                cachedArtworkSeed = null
            }
            lastPositionMs = positionMs

            if (song == null) {
                lyricsFetchJob?.cancel()
                lyricsFetchJob = null
                activeLyrics = ActivePeekLyrics()
                renderLocked()
                return
            }

            if (song.id != activeLyrics.songId) {
                startLyricsLoadLocked(song, artist)
            }
            renderLocked()
        }
    }

    internal suspend fun updatePosition(positionMs: Long) {
        if (!hasWidgetsState.value) return
        mutex.withLock {
            lastPositionMs = positionMs
            if (currentSong != null) renderLocked()
        }
    }

    internal fun nextLineDelayMs(
        positionMs: Long,
        playbackSpeed: Float,
    ): Long? {
        val snapshot = activeLyrics
        if (snapshot.songId == null || snapshot.lyrics.isEmpty()) return null
        val globalOffsetMs = Settings.shared.globalLyricsOffsetMs
        val resolved =
            resolvePeekWidgetSnapshot(
                lyrics = snapshot.lyrics,
                positionMs = positionMs,
                timingOffsetMs = snapshot.offsetMs,
                globalOffsetMs = globalOffsetMs,
            )
        return peekWidgetDelayToNextChangeMs(
            positionMs = positionMs,
            timingOffsetMs = snapshot.offsetMs,
            globalOffsetMs = globalOffsetMs,
            nextChangeLyricsPosMs = resolved.nextChangeLyricsPosMs,
            playbackSpeed = playbackSpeed,
        )
    }

    internal suspend fun onLyricsSettingsChanged(positionMs: Long) {
        if (!refreshWidgetPresence()) return
        mutex.withLock {
            lastPositionMs = positionMs
            val song = currentSong ?: return
            startLyricsLoadLocked(song, currentArtist)
            renderLocked(force = true)
        }
    }

    internal suspend fun refreshWidgetsTheme() {
        if (!refreshWidgetPresence()) return
        mutex.withLock {
            lastRenderedKeys.clear()
            cachedArtworkSeed = null
            cachedIdlePlaceholder = null
            if (!MusicService.isRunning) {
                lyricsFetchJob?.cancel()
                lyricsFetchJob = null
                activeLyrics = ActivePeekLyrics()
                currentSong = null
                currentTitle = context.getString(R.string.not_playing)
                currentArtist = context.getString(R.string.tap_to_play)
                currentArtworkUri = null
            }
            renderLocked(force = true)
        }
    }

    internal suspend fun updateIdleWidgets(appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty() || MusicService.isRunning) return
        mutex.withLock {
            lyricsFetchJob?.cancel()
            lyricsFetchJob = null
            activeLyrics = ActivePeekLyrics()
            currentSong = null
            currentTitle = context.getString(R.string.not_playing)
            currentArtist = context.getString(R.string.tap_to_play)
            currentArtworkUri = null
            renderLocked(force = true, targetIds = appWidgetIds)
        }
    }

    internal fun notifyServiceStopped() {
        if (!refreshWidgetPresence()) return
        scope.launch {
            mutex.withLock {
                lyricsFetchJob?.cancel()
                lyricsFetchJob = null
                activeLyrics = ActivePeekLyrics()
                currentSong = null
                currentTitle = context.getString(R.string.not_playing)
                currentArtist = context.getString(R.string.tap_to_play)
                currentArtworkUri = null
                renderLocked(force = true)
            }
        }
    }

    private fun startLyricsLoadLocked(
        song: SongItem,
        artistName: String,
    ) {
        lyricsFetchJob?.cancel()
        activeLyrics = ActivePeekLyrics(songId = song.id)
        lyricsFetchJob =
            scope.launch {
                val publish: suspend (List<LyricsEntry>, Int) -> Unit = { entries, offsetMs ->
                    mutex.withLock {
                        if (currentSong?.id == song.id) {
                            activeLyrics = ActivePeekLyrics(songId = song.id, lyrics = entries, offsetMs = offsetMs)
                            lyricsRevisionState.value++
                            renderLocked(force = true)
                        }
                    }
                }
                lyricsLoader.load(song, artistName, publish)
                // Lyrics reloaded or picked in the app land in the cache; follow them instead of keeping the first copy.
                databaseDao
                    .lyrics(song.id)
                    .map { it?.lyrics }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { lyricsLoader.load(song, artistName, publish) }
            }
    }

    private suspend fun renderLocked(
        force: Boolean = false,
        targetIds: IntArray? = null,
    ) = withContext(Dispatchers.IO) {
        val manager = AppWidgetManager.getInstance(context) ?: return@withContext
        val allIds = manager.getAppWidgetIds(ComponentName(context, PeekWidgetReceiver::class.java))
        lastRenderedKeys.keys.retainAll(allIds.toSet())
        val idsToUpdate = targetIds ?: allIds
        if (idsToUpdate.isEmpty()) {
            hasWidgetsState.value = allIds.isNotEmpty()
            return@withContext
        }
        hasWidgetsState.value = true

        val song = currentSong
        val active = activeLyrics
        val textOptions = PeekWidgetTextOptions.fromSettings()
        val resolvedLine =
            if (song != null && active.songId == song.id && active.lyrics.isNotEmpty()) {
                resolvePeekWidgetSnapshot(
                    lyrics = active.lyrics,
                    positionMs = lastPositionMs,
                    timingOffsetMs = active.offsetMs,
                    globalOffsetMs = Settings.shared.globalLyricsOffsetMs,
                    options = textOptions,
                ).line
            } else {
                null
            }

        val schemes = resolveSchemesLocked(currentArtworkUri)
        val themeKey =
            PeekWidgetThemeKey(
                lightSurface = widgetSurfaceRole(schemes.light).toArgb(),
                lightPrimary = schemes.light.primary.toArgb(),
                darkSurface = widgetSurfaceRole(schemes.dark).toArgb(),
                darkPrimary = schemes.dark.primary.toArgb(),
            )
        val footerText =
            if (song != null && resolvedLine != null) {
                buildFooterText(currentTitle, currentArtist)
            } else {
                null
            }

        idsToUpdate.forEach { widgetId ->
            val options = manager.getAppWidgetOptions(widgetId)
            val sizes = widgetSizes(options)
            val key =
                PeekWidgetRenderKey(
                    sizes = sizes,
                    themeKey = themeKey,
                    isIdle = song == null,
                    mainLine = resolvedLine?.mainLine ?: currentTitle,
                    secondaryLine = resolvedLine?.secondaryLine,
                    translationLine = resolvedLine?.translationLine,
                    nextLine = if (song == null) currentArtist else resolvedLine?.nextLine ?: currentArtist,
                    footer = footerText,
                )
            if (!force && lastRenderedKeys[widgetId] == key) return@forEach

            val remoteViews =
                buildRemoteViewsForWidget(
                    options = options,
                    sizes = sizes,
                    isIdle = song == null,
                    line = resolvedLine,
                    title = currentTitle,
                    artist = currentArtist,
                    footer = footerText,
                    schemes = schemes,
                )
            try {
                manager.updateAppWidget(widgetId, remoteViews)
                lastRenderedKeys[widgetId] = key
            } catch (error: Exception) {
                Timber.w(error, "Failed to update Peek widget %d", widgetId)
            }
        }
    }

    private fun buildRemoteViewsForWidget(
        options: Bundle,
        sizes: List<Pair<Int, Int>>,
        isIdle: Boolean,
        line: PeekWidgetLineState?,
        title: String,
        artist: String,
        footer: String?,
        schemes: WidgetColorSchemes,
    ): RemoteViews {
        val layouts =
            sizes.map { (_, heightDp) ->
                val isTall = heightDp >= TALL_WIDGET_MIN_HEIGHT_DP
                val views = RemoteViews(context.packageName, R.layout.widget_peek)
                views.setWidgetTint(context, R.id.widget_peek_background, schemes, ::widgetSurfaceRole)
                views.setOnClickPendingIntent(
                    R.id.widget_peek_root,
                    openAppPendingIntent(context, PEEK_WIDGET_OPEN_APP_REQUEST_CODE),
                )
                applyResponsivePadding(views, isTall, heightDp)
                if (isIdle) {
                    bindIdleViews(views, schemes)
                } else {
                    bindActiveViews(views, isTall, line, title, artist, footer, schemes)
                }
                views
            }
        val useSizeMap =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java).isNullOrEmpty()
        return when {
            useSizeMap -> {
                RemoteViews(sizes.zip(layouts).associate { (size, views) -> SizeF(size.first.toFloat(), size.second.toFloat()) to views })
            }

            layouts.size >= 2 -> {
                RemoteViews(layouts[0], layouts[1])
            }

            else -> {
                layouts[0]
            }
        }
    }

    private fun bindIdleViews(
        views: RemoteViews,
        schemes: WidgetColorSchemes,
    ) {
        views.setViewVisibility(R.id.widget_peek_idle_container, View.VISIBLE)
        views.setViewVisibility(R.id.widget_peek_lyrics_container, View.GONE)
        views.setImageViewBitmap(R.id.widget_peek_idle_icon, getIdlePlaceholder(schemes))
        views.setTextViewText(R.id.widget_peek_idle_title, context.getString(R.string.not_playing))
        views.setTextViewText(R.id.widget_peek_idle_subtitle, context.getString(R.string.tap_to_play))
        views.setWidgetTextColor(context, R.id.widget_peek_idle_title, schemes) { it.onSurface }
        views.setWidgetTextColor(context, R.id.widget_peek_idle_subtitle, schemes) { it.onSurfaceVariant }
    }

    private fun bindActiveViews(
        views: RemoteViews,
        isTall: Boolean,
        line: PeekWidgetLineState?,
        title: String,
        artist: String,
        footer: String?,
        schemes: WidgetColorSchemes,
    ) {
        views.setViewVisibility(R.id.widget_peek_idle_container, View.GONE)
        views.setViewVisibility(R.id.widget_peek_lyrics_container, View.VISIBLE)

        views.setWidgetTextColor(context, R.id.widget_peek_main_line, schemes) { it.onSurface }
        views.setWidgetTextColor(context, R.id.widget_peek_secondary_line, schemes) { it.onSurfaceVariant }
        views.setWidgetTextColor(context, R.id.widget_peek_translation_line, schemes) { it.primary }
        views.setWidgetTextColor(context, R.id.widget_peek_next_line, schemes) { it.onSurfaceVariant.copy(alpha = 0.65f) }
        views.setWidgetTextColor(context, R.id.widget_peek_footer, schemes) { it.onSurfaceVariant.copy(alpha = 0.75f) }

        if (line == null) {
            views.setTextViewText(R.id.widget_peek_main_line, title)
            views.setTextViewTextSize(R.id.widget_peek_main_line, TypedValue.COMPLEX_UNIT_SP, if (isTall) 18f else 15f)
            views.setInt(R.id.widget_peek_main_line, "setMaxLines", if (isTall) 2 else 1)
            views.setViewVisibility(R.id.widget_peek_secondary_line, View.GONE)
            views.setViewVisibility(R.id.widget_peek_translation_line, View.GONE)
            setOptionalLine(
                views = views,
                viewId = R.id.widget_peek_next_line,
                text = artist.takeIf { it.isNotBlank() },
                sizeSp = if (isTall) 13f else 12f,
            )
            views.setViewVisibility(R.id.widget_peek_footer, View.GONE)
            return
        }

        // One clear order instead of everything at once: main line, then romanization, then translation; the next
        // line and the footer only fill space that is left. Compact widgets show at most one extra line.
        val subLines =
            listOfNotNull(line.secondaryLine, line.translationLine).take(if (isTall) 2 else 1)
        val secondaryText = line.secondaryLine?.takeIf { it in subLines }
        val translationText = line.translationLine?.takeIf { it in subLines && it != secondaryText }

        views.setTextViewText(R.id.widget_peek_main_line, line.mainLine)
        views.setTextViewTextSize(R.id.widget_peek_main_line, TypedValue.COMPLEX_UNIT_SP, if (isTall) 18f else 15f)
        views.setInt(R.id.widget_peek_main_line, "setMaxLines", if (subLines.isEmpty() || (isTall && subLines.size == 1)) 2 else 1)

        val subLineSizeSp = if (isTall) 13f else 12f
        setOptionalLine(views, R.id.widget_peek_secondary_line, secondaryText, subLineSizeSp)
        setOptionalLine(views, R.id.widget_peek_translation_line, translationText, subLineSizeSp)

        val nextText = if (subLines.isEmpty() || (isTall && subLines.size == 1)) line.nextLine else null
        setOptionalLine(views, R.id.widget_peek_next_line, nextText, if (isTall) 13f else 11.5f)
        setOptionalLine(views, R.id.widget_peek_footer, if (isTall && subLines.isEmpty()) footer else null, 11f)
    }

    private fun setOptionalLine(
        views: RemoteViews,
        viewId: Int,
        text: String?,
        sizeSp: Float,
    ) {
        if (text.isNullOrBlank()) {
            views.setViewVisibility(viewId, View.GONE)
        } else {
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, text)
            views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sizeSp)
        }
    }

    private fun applyResponsivePadding(
        views: RemoteViews,
        isTall: Boolean,
        heightDp: Int,
    ) {
        val density = context.resources.displayMetrics.density
        val fontScale = context.resources.configuration.fontScale
        val targetHeightDp =
            if (isTall) {
                maxOf(204f, 110f + 45f * fontScale)
            } else {
                maxOf(76f, 24f + 44f * fontScale)
            }
        val verticalDp = ((heightDp - targetHeightDp) / 2f).coerceAtLeast(0f)
        val verticalPx = (verticalDp * density).roundToInt()
        views.setViewPadding(android.R.id.background, 0, verticalPx, 0, verticalPx)
    }

    private fun buildFooterText(
        title: String,
        artist: String,
    ): String = if (artist.isBlank()) title else "$title$FOOTER_SEPARATOR$artist"

    private suspend fun resolveSchemesLocked(artworkUri: String?): WidgetColorSchemes {
        val config = WidgetThemeConfig.fromSettings()
        val seed =
            if (config.materialYouEnabled && config.dynamicTheme && artworkUri != null) {
                if (artworkUri != cachedArtworkUri) {
                    cachedArtworkUri = artworkUri
                    cachedArtworkSeed = loadArtworkSeed(artworkUri)
                }
                cachedArtworkSeed
            } else {
                null
            }
        return resolveWidgetColorSchemes(context, seed, config)
    }

    private suspend fun loadArtworkSeed(artworkUri: String): Color? =
        runCatching {
            val request =
                ImageRequest
                    .Builder(context)
                    .data(artworkUri)
                    .size(ARTWORK_SEED_SAMPLE_SIZE_PX, ARTWORK_SEED_SAMPLE_SIZE_PX)
                    .allowHardware(false)
                    .crossfade(false)
                    .build()
            imageLoader
                .execute(request)
                .image
                ?.toBitmap()
                ?.extractThemeColor()
        }.getOrNull()

    private fun getIdlePlaceholder(schemes: WidgetColorSchemes): Bitmap {
        val scheme = schemes.current(context)
        val key = scheme.primaryContainer.toArgb() to scheme.onPrimaryContainer.toArgb()
        cachedIdlePlaceholder?.takeIf { it.first == key }?.let { return it.second }
        return createThemedPlaceholderBitmap(
            context = context,
            width = IDLE_PLACEHOLDER_SIZE_PX,
            height = IDLE_PLACEHOLDER_SIZE_PX,
            cornerRadius = IDLE_PLACEHOLDER_CORNER_PX,
            backgroundColor = key.first,
            iconColor = key.second,
        ).also { cachedIdlePlaceholder = key to it }
    }

    private fun widgetSizes(options: Bundle): List<Pair<Int, Int>> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            if (!sizes.isNullOrEmpty()) return sizes.map { it.width.toInt() to it.height.toInt() }.distinct()
        }
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
        return listOf(maxWidth to minHeight, minWidth to maxHeight)
    }
}
