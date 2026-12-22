/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.BuildConfig
import com.metrolist.shared.api.lyrics.LyprioEndpoint
import com.metrolist.shared.api.lyrics.lyprioEndpointOrNull
import com.metrolist.shared.api.lyrics.lyprioRequestSignature
import com.metrolist.shared.network.createHttpClient
import com.metrolist.shared.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/**
 * Counts active devices without identifying them. Once the user agreed, the app reports its platform and version to
 * PeekLyrics at most once per UTC day. The day is remembered on the device, so the server needs no ID to avoid counting
 * a device twice and only adds one to a daily total.
 */
internal object PeekActiveCount {
    private const val PATH = "/v2/active"
    private const val TIMEOUT_MS = 10_000L
    private const val MILLIS_PER_DAY = 86_400_000L

    private val httpClient by lazy { createHttpClient() }

    /** Debug builds stay out of the count, and so do builds without PeekLyrics. */
    val isAvailable: Boolean get() = PeekFork.LYPRIO_AVAILABLE && !BuildConfig.DEBUG

    fun answer(allowed: Boolean) {
        Settings.shared.peekActiveCountEnabled = allowed
        Settings.shared.peekActiveCountAsked = true
    }

    suspend fun report(platform: String) {
        val endpoint = lyprioEndpointOrNull(BuildConfig.LYPRIO_BASE_URL, BuildConfig.LYPRIO_HMAC_KEY, allowInsecureHttp = false) ?: return
        report(platform, endpoint, httpClient, Settings.shared)
    }

    internal suspend fun report(
        platform: String,
        endpoint: LyprioEndpoint,
        httpClient: HttpClient,
        settings: Settings,
        nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    ) {
        val today = nowMillis / MILLIS_PER_DAY
        if (!settings.peekActiveCountEnabled || settings.peekActiveCountDay == today) return
        val body = Json.encodeToString(ActiveReport(platform, BuildConfig.APP_VERSION))
        val timestamp = (nowMillis / 1_000).toString()
        val counted =
            try {
                withTimeoutOrNull(TIMEOUT_MS) {
                    httpClient
                        .post(endpoint.baseUrl + PATH) {
                            header("X-Lyprio-Timestamp", timestamp)
                            header("X-Lyprio-Signature", lyprioRequestSignature(endpoint.signingKey, timestamp, body))
                            setBody(TextContent(body, ContentType.Application.Json))
                        }.status
                        .isSuccess()
                } == true
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Offline or the server is down: the next check today tries again.
                false
            }
        if (counted) settings.peekActiveCountDay = today
    }

    @Serializable
    private data class ActiveReport(
        val platform: String,
        val version: String,
    )
}
