package com.metrolist.shared.peek

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

/** Music Companion's device API (`/api/v1/peek/...`); docs/api.md "PeekMusic (Phase 3)" in the Music Companion repository. */
class PeekCompanionApi internal constructor(
    private val httpClient: HttpClient,
    private val baseUrl: String = PeekFork.MUSIC_COMPANION_API_URL,
) {
    @Serializable
    data class PairingStart(
        val deviceCode: String,
        val userCode: String,
        val verificationUrl: String,
        val verificationUrlComplete: String,
        val expiresIn: Int,
        val interval: Int,
    )

    @Serializable
    data class PairingPoll(
        val status: String,
        val token: String? = null,
        val scopes: List<String> = emptyList(),
    )

    @Serializable
    data class Me(
        val username: String,
        val scopes: List<String>,
    )

    @Serializable
    data class Track(
        val videoId: String,
        val title: String,
        val artists: List<String>,
        val album: String? = null,
        val durationMs: Long? = null,
        /** The rated song this track was found for, when reporting found videos */
        val songId: String? = null,
    )

    @Serializable
    data class Song(
        val songId: String,
        val title: String,
        val artists: List<String>,
        val album: String? = null,
        val imageUrl: String? = null,
        val durationMs: Long? = null,
        val rating: Double? = null,
        val hidden: Boolean = false,
    )

    /** A track Music Companion found at its provider but has not imported yet. */
    @Serializable
    data class ExternalSong(
        val provider: String,
        val trackId: String,
        val title: String,
        val artists: List<String>,
        val album: String? = null,
        val imageUrl: String? = null,
        val durationMs: Long? = null,
    )

    @Serializable
    data class Match(
        val videoId: String,
        val status: String,
        val song: Song? = null,
        val candidates: List<Song> = emptyList(),
        val external: List<ExternalSong> = emptyList(),
    )

    /** A song the user rated; [videoId] is a YouTube video known to be it. */
    @Serializable
    data class RatedSong(
        val songId: String,
        val title: String,
        val artists: List<String>,
        /** Catalogue IDs in the order of [artists] */
        val artistIds: List<String> = emptyList(),
        /** Pictures in the order of [artists] */
        val artistImageUrls: List<String?> = emptyList(),
        val album: String? = null,
        val albumId: String? = null,
        /** album, ep or single */
        val albumType: String? = null,
        val discNumber: Int? = null,
        val trackNumber: Int? = null,
        val imageUrl: String? = null,
        val durationMs: Long? = null,
        val rating: Double,
        /** Last change of the rating */
        val ratedAt: Instant? = null,
        /** Missing on a Music Companion that does not keep the rating history yet */
        val firstRatedAt: Instant? = null,
        val lastListenedAt: Instant? = null,
        val videoId: String? = null,
    )

    /** A release with the rated songs on it, which may also be on others. */
    @Serializable
    data class RatedAlbum(
        val id: String,
        val title: String,
        /** album, ep or single */
        val type: String? = null,
        val imageUrl: String? = null,
        val songs: List<AlbumTrack>,
    )

    @Serializable
    data class AlbumTrack(
        val songId: String,
        val discNumber: Int? = null,
        val trackNumber: Int? = null,
    )

    @Serializable
    data class FriendRating(
        val username: String,
        val rating: Double,
    )

    @Serializable
    data class CommunityScore(
        val score: Double,
    )

    /** What friends who share their ratings gave a song, best first, and the average of the community. */
    @Serializable
    data class OtherRatings(
        val friends: List<FriendRating> = emptyList(),
        val community: CommunityScore? = null,
    )

    @Serializable
    data class FriendLink(
        val url: String,
    )

    /** A rated song without a video; [candidates] are the closest search hits for the admin to pick from. */
    @Serializable
    data class MissingVideo(
        val songId: String,
        val candidates: List<Track>,
    )

    @Serializable
    data class RatingState(
        val songId: String,
        val rating: Double? = null,
    )

    @Serializable
    data class HiddenState(
        val songId: String,
        val hidden: Boolean,
    )

    @Serializable
    data class Listen(
        val videoId: String,
        val title: String,
        val artists: List<String>,
        val album: String? = null,
        val durationMs: Long? = null,
        val listenedAt: String,
        val playedMs: Long,
    )

    @Serializable
    data class ListensResult(
        val recorded: Int,
        val duplicates: Int,
        val tooShort: Int,
        val unmatched: List<Int>,
    )

    @Serializable private data class StartBody(
        val deviceName: String,
        val platform: String,
    )

    @Serializable private data class TokenBody(
        val deviceCode: String,
    )

    @Serializable private data class MatchBody(
        val tracks: List<Track>,
    )

    @Serializable private data class MissingBody(
        val songs: List<MissingVideo>,
    )

    @Serializable private data class ChoiceBody(
        val songId: String,
    )

    @Serializable private data class ExternalChoiceBody(
        val provider: String,
        val trackId: String,
    )

    @Serializable private data class RatingBody(
        val rating: Double?,
    )

    @Serializable private data class HiddenBody(
        val hidden: Boolean,
    )

    @Serializable private data class ListensBody(
        val listens: List<Listen>,
    )

    /** A non-success answer; [status] 401 means the pairing is gone (removed on the website or expired). */
    class ApiException(
        val status: Int,
        message: String,
    ) : Exception(message)

    suspend fun startPairing(
        deviceName: String,
        platform: String,
    ): PairingStart = call(PairingStart.serializer()) { post(url("/peek/pair/start"), StartBody(deviceName, platform)) }

    suspend fun pollPairing(deviceCode: String): PairingPoll =
        call(PairingPoll.serializer()) { post(url("/peek/pair/token"), TokenBody(deviceCode)) }

    suspend fun me(token: String): Me = call(Me.serializer()) { httpClient.get(url("/peek/me")) { auth(token) } }

    suspend fun unpair(token: String) {
        call<Unit>(null) { httpClient.delete(url("/peek/me")) { auth(token) } }
    }

    suspend fun match(
        token: String,
        tracks: List<Track>,
    ): List<Match> = call(ListSerializer(Match.serializer())) { post(url("/peek/match"), MatchBody(tracks), token) }

    suspend fun choose(
        token: String,
        videoId: String,
        songId: String,
    ): Match =
        call(Match.serializer()) {
            httpClient.put(url("/peek/match/${videoId.encodeURLPathPart()}")) {
                auth(token)
                json(ChoiceBody(songId))
            }
        }

    /** Picks a provider track for [videoId]; Music Companion imports its release first. */
    suspend fun chooseExternal(
        token: String,
        videoId: String,
        candidate: ExternalSong,
    ): Match =
        call(Match.serializer()) {
            httpClient.put(url("/peek/match/${videoId.encodeURLPathPart()}")) {
                auth(token)
                json(ExternalChoiceBody(candidate.provider, candidate.trackId))
            }
        }

    suspend fun rate(
        token: String,
        songId: String,
        rating: Double?,
    ): RatingState =
        call(RatingState.serializer()) {
            httpClient.put(url("/peek/ratings/${songId.encodeURLPathPart()}")) {
                auth(token)
                json(RatingBody(rating))
            }
        }

    /** Ignores the song on all its releases or shows it again; its rating is kept. */
    suspend fun setHidden(
        token: String,
        songId: String,
        hidden: Boolean,
    ): HiddenState =
        call(HiddenState.serializer()) {
            httpClient.put(url("/peek/songs/${songId.encodeURLPathPart()}/hidden")) {
                auth(token)
                json(HiddenBody(hidden))
            }
        }

    /** The songs rated at least [min], best and most recently rated first. */
    suspend fun ratedSongs(
        token: String,
        min: Double,
    ): List<RatedSong> = call(ListSerializer(RatedSong.serializer())) { httpClient.get(url("/peek/ratings?min=$min")) { auth(token) } }

    /** The releases the rated songs are on, each with all of them. */
    suspend fun ratedAlbums(token: String): List<RatedAlbum> =
        call(ListSerializer(RatedAlbum.serializer())) { httpClient.get(url("/peek/ratings/albums")) { auth(token) } }

    suspend fun otherRatings(
        token: String,
        songId: String,
    ): OtherRatings =
        call(OtherRatings.serializer()) { httpClient.get(url("/peek/songs/${songId.encodeURLPathPart()}/others")) { auth(token) } }

    /** Songs friends rated 8 or higher and the user has not rated; the rating is the best one a friend gave. */
    suspend fun lovedByFriends(token: String): List<RatedSong> =
        call(ListSerializer(RatedSong.serializer())) { httpClient.get(url("/peek/friends/loved")) { auth(token) } }

    suspend fun friendLink(token: String): FriendLink =
        call(FriendLink.serializer()) { httpClient.get(url("/peek/friends/link")) { auth(token) } }

    /** Tells Music Companion which videos were found for rated songs, so other devices need not search for them. */
    suspend fun reportVideos(
        token: String,
        tracks: List<Track>,
    ) {
        call<Unit>(null) { post(url("/peek/videos"), MatchBody(tracks), token) }
    }

    /** Hands rated songs that were not found to the Music Companion admin, who picks the video for everyone. */
    suspend fun reportMissingVideos(
        token: String,
        songs: List<MissingVideo>,
    ) {
        call<Unit>(null) { post(url("/peek/videos/missing"), MissingBody(songs), token) }
    }

    suspend fun sendListens(
        token: String,
        listens: List<Listen>,
    ): ListensResult = call(ListensResult.serializer()) { post(url("/peek/listens"), ListensBody(listens), token) }

    private fun url(path: String) = "$baseUrl/api/v1$path"

    private fun HttpRequestBuilder.auth(token: String) = header(HttpHeaders.Authorization, "Bearer $token")

    private inline fun <reified T> HttpRequestBuilder.json(body: T) {
        contentType(ContentType.Application.Json)
        setBody(json.encodeToString(body))
    }

    private suspend inline fun <reified T> post(
        url: String,
        body: T,
        token: String? = null,
    ): HttpResponse =
        httpClient.post(url) {
            token?.let { auth(it) }
            json(body)
        }

    private suspend fun <T> call(
        serializer: KSerializer<T>?,
        request: suspend () -> HttpResponse,
    ): T {
        val response = request()
        val text = response.bodyAsText()
        val body = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (response.status.value !in 200..299 || body?.get("success")?.jsonPrimitive?.content != "true") {
            val message = body?.get("error")?.jsonPrimitive?.content ?: "HTTP ${response.status.value}"
            throw ApiException(response.status.value, message)
        }
        @Suppress("UNCHECKED_CAST")
        return if (serializer == null) Unit as T else json.decodeFromJsonElement(serializer, body["data"] as JsonElement)
    }

    companion object {
        const val SCOPE_RATINGS = "ratings"
        const val SCOPE_HISTORY = "history"
        const val SCOPE_FRIENDS = "friends"
        const val MAX_BATCH = 50
        private val json = Json { ignoreUnknownKeys = true }
    }
}
