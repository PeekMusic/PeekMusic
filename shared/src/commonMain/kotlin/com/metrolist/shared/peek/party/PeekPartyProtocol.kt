/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.network.ProtoFields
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

    /** Server feature: room kinds, kicked people and listening in. */
    const val FEATURE = "peek_party_v1"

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
        )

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
            PARTY_STATE -> PeekPartyState(roomKind(f.long(1)))
            LISTENING_STATUS -> PeekListeningStatus(f.bool(1), f.nested(2)?.track(), f.bool(3))
            FRIENDS_LISTENING -> PeekFriendsListening(f.repeated(1).map { it.friendListening() })
            REQUEST_LISTEN, LISTEN_REQUEST -> PeekListenRequest(f.string(1))
            LISTEN_READY -> PeekListenReady(f.string(1), f.optionalString(2))
            PARTY_REQUEST -> PeekPartyRequest(f.string(1), f.string(2))
            ANSWER_PARTY_REQUEST -> PeekAnswerPartyRequest(f.string(1), f.bool(2))
            in payloadless -> null
            else -> throw IllegalArgumentException("Unknown PeekParty message: $type")
        }
    }

    private fun roomKind(wire: Long): PeekRoomKind =
        requireNotNull(PeekRoomKind.entries.firstOrNull { it.wire == wire }) { "Unknown PeekParty room kind" }

    private fun encodeTrack(track: PeekListeningTrack) =
        message {
            string(1, track.id)
            string(2, track.title)
            string(3, track.artist)
            string(4, track.thumbnail)
        }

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
