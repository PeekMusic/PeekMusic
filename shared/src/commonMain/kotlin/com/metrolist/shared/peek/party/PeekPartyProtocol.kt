/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.network.ProtoFields
import com.metrolist.shared.listentogether.network.TrackInfo
import com.metrolist.shared.listentogether.network.message

/**
 * PeekParty rooms and listening in on PeekMusic's server. Field numbers follow `server/peekproto/peek_party.proto`,
 * `server/README.md` describes the order of the messages. Like the friends messages they use upstream's envelope.
 */
object PeekPartyMessages {
    const val CREATE_PARTY_ROOM = "create_party_room"
    const val PARTY_STATE = "party_state"
    const val LISTENING_STATUS = "listening_status"
    const val FRIENDS_LISTENING = "friends_listening"
    const val REQUEST_LISTEN = "request_listen"
    const val LISTEN_REQUEST = "listen_request"
    const val LISTEN_READY = "listen_ready"
    const val REQUEST_PARTY = "request_party"
    const val PARTY_REQUEST = "party_request"
    const val ANSWER_PARTY_REQUEST = "answer_party_request"
    const val PARTY_DECLINED = "party_declined"
    const val PARTY_QUEUE = "party_queue"
    const val ADD_PARTY_TRACK = "add_party_track"
    const val VOTE_PARTY_TRACK = "vote_party_track"
    const val REMOVE_PARTY_TRACK = "remove_party_track"
    const val LOCK_PARTY_TRACK = "lock_party_track"
    const val VOTE_SKIP = "vote_skip"
    const val SKIP_VOTES = "skip_votes"
    const val SET_CROSSFADE = "set_crossfade"
    const val CROSSFADE = "crossfade"
    const val REACT = "react"
    const val REACTION = "reaction"

    /** Server feature: room kinds, kicked people and listening in. */
    const val FEATURE = "peek_party_v1"

    /** Server feature: the queue everyone in a party shares. */
    const val QUEUE_FEATURE = "peek_party_queue_v1"

    /** Server feature: a party votes on skipping the current song. */
    const val SKIP_FEATURE = "peek_party_skip_v1"

    /** Server feature: everyone changes songs with the host's crossfade. */
    const val CROSSFADE_FEATURE = "peek_party_crossfade_v1"

    /** Server feature: reactions in a party. */
    const val REACTIONS_FEATURE = "peek_party_reactions_v1"

    val features = listOf(FEATURE, QUEUE_FEATURE, SKIP_FEATURE, CROSSFADE_FEATURE, REACTIONS_FEATURE)

    /** Commands whose errors never end the room. */
    val partyCommands =
        setOf(ADD_PARTY_TRACK, VOTE_PARTY_TRACK, REMOVE_PARTY_TRACK, LOCK_PARTY_TRACK, VOTE_SKIP, SET_CROSSFADE, REACT)

    val all =
        setOf(
            CREATE_PARTY_ROOM,
            PARTY_STATE,
            LISTENING_STATUS,
            FRIENDS_LISTENING,
            REQUEST_LISTEN,
            LISTEN_REQUEST,
            LISTEN_READY,
            REQUEST_PARTY,
            PARTY_REQUEST,
            ANSWER_PARTY_REQUEST,
            PARTY_DECLINED,
            PARTY_QUEUE,
            SKIP_VOTES,
            CROSSFADE,
            REACTION,
        ) + partyCommands

    private val payloadless = setOf(REQUEST_PARTY, PARTY_DECLINED)

    internal fun encodePayload(
        type: String,
        payload: Any?,
    ): ByteArray =
        when {
            type == CREATE_PARTY_ROOM && payload is PeekCreatePartyRoom -> {
                message {
                    string(1, payload.username)
                    long(2, payload.kind.wire)
                }
            }

            type == LISTENING_STATUS && payload is PeekListeningStatus -> {
                message {
                    bool(1, payload.allowed)
                    payload.track?.let { nested(2, encodeTrack(it)) }
                    bool(3, payload.isPlaying)
                }
            }

            type == REQUEST_LISTEN && payload is PeekListenRequest -> {
                message { string(1, payload.friendCode) }
            }

            type == ANSWER_PARTY_REQUEST && payload is PeekAnswerPartyRequest -> {
                message {
                    string(1, payload.userId)
                    bool(2, payload.accept)
                }
            }

            type == ADD_PARTY_TRACK && payload is PeekAddPartyTracks -> {
                message { payload.tracks.forEach { nested(1, encodeTrack(it)) } }
            }

            type == VOTE_PARTY_TRACK && payload is PeekVotePartyTrack -> {
                message {
                    string(1, payload.entryId)
                    bool(2, payload.vote)
                }
            }

            type == REMOVE_PARTY_TRACK && payload is PeekRemovePartyTrack -> {
                message {
                    string(1, payload.entryId)
                    bool(2, payload.played)
                }
            }

            type == LOCK_PARTY_TRACK && payload is PeekLockPartyTrack -> {
                message { string(1, payload.entryId) }
            }

            type == VOTE_SKIP && payload is PeekVoteSkip -> {
                message {
                    string(1, payload.trackId)
                    bool(2, payload.vote)
                }
            }

            type == SET_CROSSFADE && payload is PeekCrossfade -> {
                message { long(1, payload.durationMs) }
            }

            type == REACT && payload is PeekReact -> {
                message { long(1, payload.reaction.wire) }
            }

            type in payloadless && payload == null -> {
                byteArrayOf()
            }

            else -> {
                throw IllegalArgumentException("Invalid PeekParty payload: $type")
            }
        }

    internal fun decodePayload(
        type: String,
        bytes: ByteArray,
    ): Any? {
        val f = ProtoFields(bytes)
        return when (type) {
            CREATE_PARTY_ROOM -> PeekCreatePartyRoom(f.string(1), roomKind(f.long(2)))
            PARTY_STATE -> PeekPartyState(roomKind(f.long(1)), sharedQueue = f.bool(2), skipVotes = f.bool(3))
            LISTENING_STATUS -> PeekListeningStatus(f.bool(1), f.nested(2)?.track(), f.bool(3))
            FRIENDS_LISTENING -> PeekFriendsListening(f.repeated(1).map { it.friendListening() })
            REQUEST_LISTEN, LISTEN_REQUEST -> PeekListenRequest(f.string(1))
            LISTEN_READY -> PeekListenReady(f.string(1), f.optionalString(2))
            PARTY_REQUEST -> PeekPartyRequest(f.string(1), f.string(2))
            ANSWER_PARTY_REQUEST -> PeekAnswerPartyRequest(f.string(1), f.bool(2))
            PARTY_QUEUE -> PeekPartyQueue(f.repeated(1).map { it.queueEntry() }, f.optionalString(2))
            ADD_PARTY_TRACK -> PeekAddPartyTracks(f.repeated(1).map { it.partyTrack() })
            VOTE_PARTY_TRACK -> PeekVotePartyTrack(f.string(1), f.bool(2))
            REMOVE_PARTY_TRACK -> PeekRemovePartyTrack(f.string(1), f.bool(2))
            LOCK_PARTY_TRACK -> PeekLockPartyTrack(f.string(1))
            VOTE_SKIP -> PeekVoteSkip(f.string(1), f.bool(2))
            SKIP_VOTES -> PeekSkipVotes(f.string(1), f.strings(2), f.long(3).toInt())
            SET_CROSSFADE, CROSSFADE -> PeekCrossfade(f.long(1))
            REACT -> PeekReact(requireNotNull(reaction(f.long(1))) { "Unknown PeekParty reaction" })
            REACTION -> PeekReactionReceived(f.string(1), reaction(f.long(2)))
            in payloadless -> null
            else -> throw IllegalArgumentException("Unknown PeekParty message: $type")
        }
    }

    private fun roomKind(wire: Long): PeekRoomKind =
        requireNotNull(PeekRoomKind.entries.firstOrNull { it.wire == wire }) { "Unknown PeekParty room kind" }

    private fun reaction(wire: Long): PeekReaction? = PeekReaction.entries.firstOrNull { it.wire == wire }

    private fun encodeTrack(track: PeekListeningTrack) =
        message {
            string(1, track.id)
            string(2, track.title)
            string(3, track.artist)
            string(4, track.thumbnail)
        }

    private fun encodeTrack(track: TrackInfo) =
        message {
            string(1, track.id)
            string(2, track.title)
            string(3, track.artist)
            string(4, track.album)
            long(5, track.duration)
            string(6, track.thumbnail)
        }

    private fun ProtoFields.partyTrack() =
        TrackInfo(
            id = string(1),
            title = string(2),
            artist = string(3),
            album = optionalString(4),
            duration = long(5),
            thumbnail = optionalString(6),
        )

    private fun ProtoFields.queueEntry() =
        PeekPartyQueueEntry(
            id = string(1),
            track = requireNotNull(nested(2)) { "PeekParty queue entry without a track" }.partyTrack(),
            userId = string(3),
            username = string(4),
            votes = long(5).toInt(),
            voted = bool(6),
        )

    private fun ProtoFields.track() = PeekListeningTrack(string(1), string(2), string(3), optionalString(4))

    private fun ProtoFields.friendListening() =
        PeekFriendListening(
            friendCode = string(1),
            track = nested(2)?.track(),
            isPlaying = bool(3),
            canListen = bool(4),
        )
}

enum class PeekRoomKind(
    internal val wire: Long,
) {
    /** A room from Metrolist or PeekMusic up to 2.6.0; the host approves everyone. */
    CLASSIC(0),

    /** Friends listen in on one person. It ends when that person leaves. */
    LISTEN(1),

    /** A shared party; the code or link lets people in at once. */
    PARTY(2),
}

data class PeekCreatePartyRoom(
    val username: String,
    val kind: PeekRoomKind,
)

data class PeekPartyState(
    val kind: PeekRoomKind,
    /** Everyone can add songs and vote; [PeekPartyQueue] follows. */
    val sharedQueue: Boolean = false,
    /** The current song is skipped by vote only; [PeekSkipVotes] follow. */
    val skipVotes: Boolean = false,
)

/** The songs people added to a party, in playing order. The host's own queue comes after them. */
data class PeekPartyQueue(
    val entries: List<PeekPartyQueueEntry> = emptyList(),
    /** The entry that is settled as the next one: votes no longer move it. */
    val nextId: String? = null,
)

data class PeekPartyQueueEntry(
    val id: String,
    val track: TrackInfo,
    /** Whoever added it, may have left. */
    val userId: String,
    val username: String,
    val votes: Int,
    /** Whether this user voted for it. */
    val voted: Boolean,
)

data class PeekAddPartyTracks(
    val tracks: List<TrackInfo>,
)

data class PeekVotePartyTrack(
    val entryId: String,
    val vote: Boolean,
)

data class PeekRemovePartyTrack(
    val entryId: String,
    /** From the host: it plays now, but under another ID, so the server cannot tell. */
    val played: Boolean = false,
)

data class PeekLockPartyTrack(
    val entryId: String,
)

data class PeekVoteSkip(
    val trackId: String,
    val vote: Boolean,
)

/** Who wants to skip [trackId], in the order they voted. */
data class PeekSkipVotes(
    val trackId: String = "",
    val userIds: List<String> = emptyList(),
    /** How many people have to agree. */
    val needed: Int = 0,
) {
    val missing: Int get() = (needed - userIds.size).coerceAtLeast(0)
}

/** To the server: the host's setting. From the server: how long songs overlap in this room, 0 for not at all. */
data class PeekCrossfade(
    val durationMs: Long,
)

enum class PeekReaction(
    internal val wire: Long,
    val emoji: String,
) {
    FIRE(1, "\uD83D\uDD25"),
    HEART(2, "\u2764\uFE0F"),
    LAUGH(3, "\uD83D\uDE02"),
    CELEBRATE(4, "\uD83C\uDF89"),
    CRY(5, "\uD83D\uDE2D"),
}

data class PeekReact(
    val reaction: PeekReaction,
)

data class PeekReactionReceived(
    val userId: String,
    /** Null for one that only newer apps know. */
    val reaction: PeekReaction?,
)

data class PeekListeningTrack(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnail: String?,
)

data class PeekListeningStatus(
    val allowed: Boolean,
    val track: PeekListeningTrack? = null,
    val isPlaying: Boolean = false,
)

data class PeekFriendListening(
    val friendCode: String,
    /** Null when the friend shows nothing (any more). */
    val track: PeekListeningTrack?,
    val isPlaying: Boolean,
    /** False while the friend is in a party or listens in on someone. */
    val canListen: Boolean,
)

data class PeekFriendsListening(
    val friends: List<PeekFriendListening>,
)

/** To the server: the friend to listen in on. From the server: the friend who wants to listen in. */
data class PeekListenRequest(
    val friendCode: String,
)

data class PeekListenReady(
    val friendCode: String,
    /** Null when listening in is not possible right now. */
    val roomCode: String?,
)

data class PeekPartyRequest(
    val userId: String,
    val username: String,
)

data class PeekAnswerPartyRequest(
    /** Empty when the host starts the party without having been asked. */
    val userId: String,
    val accept: Boolean,
)
