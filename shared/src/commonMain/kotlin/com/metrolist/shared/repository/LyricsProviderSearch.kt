package com.metrolist.shared.repository

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LyricsProviderGroup(
    val provider: LyricsProvider,
    val expanded: Boolean = false,
    val loading: Boolean = false,
    val results: List<LyricsProviderResult>? = null,
    val failed: Boolean = false,
    val subprovider: String? = null,
) {
    val hasResults: Boolean get() = !loading && !results.isNullOrEmpty()
    val key: String get() = subprovider?.let { "${provider.name}:$it" } ?: provider.name
}

class LyricsProviderSearch(
    private val scope: CoroutineScope,
    providerOrder: List<LyricsProvider>,
    // PeekMusic: when PeekLyrics is configured, query it plus device-only sources first and fall back only on error.
    private val preferLyprio: Boolean = false,
    private val fetch: suspend (LyricsProvider) -> List<LyricsProviderResult>,
) {
    private val lock = SynchronizedObject()
    private var cancelled = false
    private val jobs = mutableMapOf<LyricsProvider, Job>()
    private val directFallbackProviders: List<LyricsProvider> =
        providerOrder.filter { it != LyricsProvider.LYPRIO && it !in youtubeProviders }
    private val initialProviders: List<LyricsProvider> =
        if (preferLyprio) {
            listOf(LyricsProvider.USER, LyricsProvider.LYPRIO) + providerOrder.filter { it in youtubeProviders }
        } else {
            listOf(LyricsProvider.USER) + providerOrder
        }
    private val _groups =
        MutableStateFlow(
            initialProviders.map { LyricsProviderGroup(it, loading = true) },
        )
    val groups = _groups.asStateFlow()

    init {
        initialProviders.forEach(::launchProvider)
    }

    private fun launchProvider(provider: LyricsProvider) {
        val job =
            scope.launch {
                try {
                    val results = fetch(provider)
                    currentCoroutineContext().ensureActive()
                    if (provider == LyricsProvider.LYPRIO && preferLyprio) {
                        if (results.isEmpty()) {
                            update(provider) { it.copy(loading = false, results = emptyList()) }
                        } else {
                            val splitGroups =
                                results
                                    .groupBy {
                                        it.subprovider
                                            ?.trim()
                                            ?.takeIf(String::isNotBlank)
                                            ?.lowercase()
                                    }.values
                                    .map { groupResults ->
                                        LyricsProviderGroup(
                                            provider = LyricsProvider.LYPRIO,
                                            loading = false,
                                            results = groupResults,
                                            subprovider =
                                                groupResults
                                                    .first()
                                                    .subprovider
                                                    ?.trim()
                                                    ?.takeIf(String::isNotBlank),
                                        )
                                    }
                            _groups.update { groups ->
                                groups.flatMap {
                                    if (it.provider == LyricsProvider.LYPRIO && it.subprovider == null) splitGroups else listOf(it)
                                }
                            }
                        }
                    } else {
                        update(provider) { it.copy(loading = false, results = results) }
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    if (provider == LyricsProvider.LYPRIO && preferLyprio && directFallbackProviders.isNotEmpty()) {
                        startDirectFallbacks()
                    } else {
                        update(provider) { it.copy(loading = false, failed = true) }
                    }
                }
            }
        val shouldCancel =
            synchronized(lock) {
                if (cancelled) {
                    true
                } else {
                    jobs[provider] = job
                    false
                }
            }
        if (shouldCancel) job.cancel()
    }

    private fun startDirectFallbacks() {
        val shouldLaunch = synchronized(lock) { !cancelled }
        if (!shouldLaunch) return
        _groups.update { groups ->
            groups.flatMap {
                if (it.provider == LyricsProvider.LYPRIO && it.subprovider == null) {
                    directFallbackProviders.map { fallback -> LyricsProviderGroup(fallback, loading = true) }
                } else {
                    listOf(it)
                }
            }
        }
        directFallbackProviders.forEach(::launchProvider)
    }

    fun toggle(groupKey: String) {
        if (synchronized(lock) { cancelled }) return
        _groups.update { groups ->
            groups.map { if (it.key == groupKey && it.hasResults) it.copy(expanded = !it.expanded) else it }
        }
    }

    fun toggle(provider: LyricsProvider) = toggle(provider.name)

    fun select(
        result: LyricsProviderResult,
        onSelect: (LyricsProviderResult) -> Unit,
    ) {
        if (synchronized(lock) { cancelled } || _groups.value.none { result in it.results.orEmpty() }) return
        cancel()
        onSelect(result)
    }

    fun cancel() {
        val activeJobs =
            synchronized(lock) {
                cancelled = true
                jobs.values.toList()
            }
        activeJobs.forEach(Job::cancel)
    }

    private fun update(
        provider: LyricsProvider,
        transform: (LyricsProviderGroup) -> LyricsProviderGroup,
    ) {
        _groups.update { groups -> groups.map { if (it.provider == provider) transform(it) else it } }
    }
}

internal fun lyricsResultPreview(lines: List<LyricsEntry>): String {
    val synced = LyricsUtils.hasPlaybackTiming(lines)
    return lines.joinToString("\n") { line ->
        if (!synced) {
            line.text
        } else {
            val time = line.time.coerceAtLeast(0)
            val minutes = (time / 60_000).toString().padStart(2, '0')
            val seconds = (time / 1_000 % 60).toString().padStart(2, '0')
            val hundredths = (time % 1_000 / 10).toString().padStart(2, '0')
            "[$minutes:$seconds.$hundredths] ${line.text}"
        }
    }
}

// PeekMusic: PeekLyrics cannot ask these for the user, so they are searched beside it.
private val youtubeProviders = setOf(LyricsProvider.YOUTUBESUBTITLE, LyricsProvider.YOUTUBE)
