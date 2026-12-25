/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek

import com.metrolist.shared.api.YouTubeResponseParser.asArray
import com.metrolist.shared.api.YouTubeResponseParser.asObject
import com.metrolist.shared.api.YouTubeResponseParser.findAllObjects
import com.metrolist.shared.api.YouTubeResponseParser.findFirstObject
import com.metrolist.shared.api.YouTubeResponseParser.primitiveText
import com.metrolist.shared.api.YouTubeResponseParser.textContent
import com.metrolist.shared.api.lyrics.LyricsTranslationClient
import com.metrolist.shared.api.lyrics.lyricsTranslationTargetLanguage
import com.metrolist.shared.api.musicvideo.MusicVideoResolver
import com.metrolist.shared.api.musicvideo.MusicVideoResult
import com.metrolist.shared.backup.isYouTubeVideoId
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.playback.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.koin.mp.KoinPlatform
import kotlin.time.Duration.Companion.seconds

data class PeekComment(
    val id: String,
    val text: String,
    val author: String,
    val authorImageUrl: String?,
    val isCreator: Boolean,
    val isVerified: Boolean,
    val publishedTime: String,
    val likes: String?,
    val replyCount: String?,
    val repliesToken: String?,
    val isPinned: Boolean,
    val isHearted: Boolean,
)

data class PeekCommentPage(
    val comments: List<PeekComment>,
    val nextToken: String?,
)

/** The comments of one video before any of them is loaded. */
data class PeekCommentSection(
    val videoId: String,
    val count: String?,
    val topToken: String,
    val newestToken: String?,
    val isFromMusicVideo: Boolean = false,
)

/** YouTube comments, only read, without the user's account, and only once someone opens them. */
object PeekComments {
    private val _song = MutableStateFlow<SongItem?>(null)

    /** The song whose comments are open. */
    val song: StateFlow<SongItem?> = _song.asStateFlow()

    fun isAvailable(song: SongItem): Boolean =
        Settings.shared.peekCommentsEnabled && !song.isLocal && !song.isUploaded && isYouTubeVideoId(song.id)

    fun open(song: SongItem) {
        _song.value = song
    }

    fun close() {
        _song.value = null
    }

    /**
     * The comments of the music video of [song], where most people write, or of the song itself. Null when YouTube has
     * them turned off; throws when it could not be asked.
     */
    internal suspend fun section(
        song: SongItem,
        playback: PlaybackUiState,
        languageTag: String,
    ): PeekCommentSection? {
        val shownVideo = playback.shownVideoOf(song)
        // Null when nobody answered in time
        val lookup =
            if (shownVideo == null) {
                withTimeoutOrNull(VIDEO_LOOKUP_TIMEOUT) { KoinPlatform.getKoin().get<MusicVideoResolver>().resolveMusicVideo(song) }
            } else {
                null
            }
        val video = shownVideo ?: (lookup as? MusicVideoResult.Found)?.videoId?.takeIf { it != song.id }
        val section = video?.let { section(it, languageTag) }?.copy(isFromMusicVideo = true) ?: section(song.id, languageTag)
        // The song has none itself, but its music video may: that is not the same as turned off
        check(section != null || shownVideo != null || (lookup != null && lookup != MusicVideoResult.Error)) {
            "The music video could not be looked up"
        }
        return section
    }

    private suspend fun section(
        videoId: String,
        languageTag: String,
    ): PeekCommentSection? =
        parseSection(videoId, GlobalYouTubeRepository.instance.getComments(videoId = videoId, languageTag = languageTag))

    internal suspend fun page(
        token: String,
        languageTag: String,
    ): PeekCommentPage = parsePage(GlobalYouTubeRepository.instance.getComments(continuation = token, languageTag = languageTag))

    /** The ids of the [comments] in another language than the lyrics are translated to. Decided on the device. */
    internal suspend fun foreignIds(comments: List<PeekComment>): Set<String> {
        val target = lyricsTranslationTargetLanguage().ifBlank { return emptySet() }
        val foreign = translator.shouldTranslateLyricsLines(comments.map { it.text }, target).getOrNull() ?: return emptySet()
        return comments.filterIndexed { index, _ -> foreign[index] }.mapTo(mutableSetOf()) { it.id }
    }

    /** Asks Google Translate, and only for a comment the user tapped. */
    internal suspend fun translate(comment: PeekComment): String = translator.translateText(comment.text, lyricsTranslationTargetLanguage())

    private val translator get() = KoinPlatform.getKoin().get<LyricsTranslationClient>()

    internal fun parseSection(
        videoId: String,
        response: JsonObject,
    ): PeekCommentSection? {
        val header =
            response
                .findAllObjects("engagementPanelSectionListRenderer")
                .firstOrNull { it["panelIdentifier"].primitiveText() == "engagement-panel-comments-section" }
                ?.findFirstObject("engagementPanelTitleHeaderRenderer")
        val sortTokens =
            header
                ?.findFirstObject("sortFilterSubMenuRenderer")
                ?.get("subMenuItems")
                .asArray()
                .orEmpty()
                .map { it.asObject()?.token() }
        val topToken =
            sortTokens.firstOrNull()
                ?: response
                    .findAllObjects("itemSectionRenderer")
                    .firstOrNull { it["sectionIdentifier"].primitiveText() == "comment-item-section" }
                    ?.token()
                ?: return null
        return PeekCommentSection(
            videoId = videoId,
            count = header?.get("contextualInfo").textContent()?.takeIf(String::isNotBlank),
            topToken = topToken,
            newestToken = sortTokens.getOrNull(1),
        )
    }

    /** Reads a page of comments or of the replies to one. The content comes apart from the list that gives the order. */
    internal fun parsePage(response: JsonObject): PeekCommentPage {
        val contents = response.findAllObjects("commentEntityPayload").associateBy { it["key"].primitiveText() }
        val toolbars = response.findAllObjects("engagementToolbarStateEntityPayload").associateBy { it["key"].primitiveText() }
        val items =
            response["onResponseReceivedEndpoints"]
                .asArray()
                .orEmpty()
                .flatMap { endpoint ->
                    val command =
                        endpoint.asObject()?.let { it["reloadContinuationItemsCommand"] ?: it["appendContinuationItemsAction"] }
                    command
                        .asObject()
                        ?.get("continuationItems")
                        .asArray()
                        .orEmpty()
                }.mapNotNull { it.asObject() }
        val comments =
            items.mapNotNull { item ->
                val thread = item["commentThreadRenderer"].asObject()
                val view =
                    thread
                        ?.get("commentViewModel")
                        .asObject()
                        ?.get("commentViewModel")
                        .asObject()
                        ?: item["commentViewModel"].asObject()
                        ?: return@mapNotNull null
                val content = contents[view["commentKey"].primitiveText()] ?: return@mapNotNull null
                val properties = content["properties"].asObject() ?: return@mapNotNull null
                val author = content["author"].asObject()
                val toolbar = content["toolbar"].asObject()
                PeekComment(
                    id = properties["commentId"].primitiveText() ?: return@mapNotNull null,
                    text = properties["content"].textContent().orEmpty(),
                    author = author?.get("displayName").primitiveText().orEmpty(),
                    authorImageUrl = author?.get("avatarThumbnailUrl").primitiveText(),
                    isCreator = author?.get("isCreator").isTrue(),
                    isVerified = author?.get("isVerified").isTrue() || author?.get("isArtist").isTrue(),
                    publishedTime = properties["publishedTime"].primitiveText().orEmpty(),
                    likes = toolbar?.get("likeCountNotliked").countText(),
                    replyCount = toolbar?.get("replyCount").countText(),
                    repliesToken = thread?.get("replies").asObject()?.token(),
                    isPinned = "pinnedText" in view,
                    isHearted =
                        toolbars[view["toolbarStateKey"].primitiveText()]?.get("heartState").primitiveText() ==
                            "TOOLBAR_HEART_STATE_HEARTED",
                )
            }
        return PeekCommentPage(
            comments,
            items
                .lastOrNull()
                ?.get("continuationItemRenderer")
                .asObject()
                ?.token(),
        )
    }

    private fun JsonObject.token(): String? = findFirstObject("continuationCommand")?.get("token").primitiveText()

    private fun JsonElement?.isTrue() = primitiveText() == "true"

    private fun JsonElement?.countText() = primitiveText()?.trim()?.takeIf { it.isNotEmpty() && it != "0" }

    /** After this the song's own comments are shown. */
    private val VIDEO_LOOKUP_TIMEOUT = 8.seconds
}

/** The music video of [song] while it is shown. */
internal fun PlaybackUiState.shownVideoOf(song: SongItem): String? = playingVideoId().takeIf { currentSong?.id == song.id && it != song.id }

/** The video whose timeline is playing: the music video while it is shown, otherwise the song. */
internal fun PlaybackUiState.playingVideoId(): String? {
    val resource = (videoPlaybackResource ?: currentPlaybackResource).takeIf { isVideoModeActive }
    return resource?.let { it.musicVideoId ?: it.videoId } ?: currentSong?.id
}
