/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.network.PortableMessageCodec
import com.metrolist.shared.listentogether.network.TrackInfo
import com.metrolist.shared.peek.friends.PeekFriendsCodec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The hex payloads come from `protoc --encode` with `server/peekproto/peek_party.proto`. */
class PeekPartyProtocolTest {
    private val codec = PeekFriendsCodec(PortableMessageCodec())
    private val kiesel = TrackInfo("abc", "Kiesel", "Tiefblau", "Ufer", 215_000L, "https://i/1")
    private val zelle = TrackInfo("def", "Zelle", "Umlauf", duration = 0L)

    private fun assertSent(
        expected: String,
        type: String,
        payload: Any?,
    ) {
        val envelope = codec.decodeEnvelope(codec.encode(type, payload, requestId = 7))
        assertEquals(type, envelope.type)
        assertEquals(7L, envelope.requestId)
        assertContentEquals(expected.hexToByteArray(), envelope.payload)
        assertEquals(payload, codec.decodePayload(envelope.type, envelope.payload))
    }

    private fun received(
        type: String,
        payload: String,
    ): Any? = codec.decodePayload(type, payload.hexToByteArray())

    @Test
    fun appMessagesMatchTheServerWireFormat() {
        assertSent("0a044e696e611001", PeekPartyMessages.CREATE_PARTY_ROOM, PeekCreatePartyRoom("Nina", PeekRoomKind.LISTEN))
        assertSent(
            "080112240a0361626312064b696573656c1a0854696566626c6175220b68747470733a2f2f692f311801",
            PeekPartyMessages.LISTENING_STATUS,
            PeekListeningStatus(true, PeekListeningTrack("abc", "Kiesel", "Tiefblau", "https://i/1"), isPlaying = true),
        )
        assertSent("", PeekPartyMessages.LISTENING_STATUS, PeekListeningStatus(allowed = false))
        assertSent("0a0b4141412d4242422d434343", PeekPartyMessages.REQUEST_LISTEN, PeekListenRequest("AAA-BBB-CCC"))
        assertSent("", PeekPartyMessages.REQUEST_PARTY, null)
        assertSent("0a0275311001", PeekPartyMessages.ANSWER_PARTY_REQUEST, PeekAnswerPartyRequest("u1", accept = true))
        assertSent("1001", PeekPartyMessages.ANSWER_PARTY_REQUEST, PeekAnswerPartyRequest("", accept = true))
        assertSent(
            "0a2e0a0361626312064b696573656c1a0854696566626c617522045566657228d88f0d320b68747470733a2f2f692f31" +
                "0a140a0364656612055a656c6c651a06556d6c617566",
            PeekPartyMessages.ADD_PARTY_TRACK,
            PeekAddPartyTracks(listOf(kiesel, zelle)),
        )
        assertSent("0a0470715f321001", PeekPartyMessages.VOTE_PARTY_TRACK, PeekVotePartyTrack("pq_2", vote = true))
        assertSent("0a0470715f321001", PeekPartyMessages.REMOVE_PARTY_TRACK, PeekRemovePartyTrack("pq_2", played = true))
        assertSent("0a0470715f32", PeekPartyMessages.LOCK_PARTY_TRACK, PeekLockPartyTrack("pq_2"))
        assertSent("0a036162631001", PeekPartyMessages.VOTE_SKIP, PeekVoteSkip("abc", vote = true))
        assertSent("0a03616263", PeekPartyMessages.VOTE_SKIP, PeekVoteSkip("abc", vote = false))
        assertSent("08f02e", PeekPartyMessages.SET_CROSSFADE, PeekCrossfade(6_000))
        assertSent("", PeekPartyMessages.SET_CROSSFADE, PeekCrossfade(0))
        assertSent("0804", PeekPartyMessages.REACT, PeekReact(PeekReaction.CELEBRATE))
    }

    @Test
    fun decodesServerMessages() {
        assertEquals(PeekPartyState(PeekRoomKind.PARTY), received(PeekPartyMessages.PARTY_STATE, "0802"))
        assertEquals(PeekPartyState(PeekRoomKind.PARTY, sharedQueue = true), received(PeekPartyMessages.PARTY_STATE, "08021001"))
        assertEquals(
            PeekPartyState(PeekRoomKind.PARTY, sharedQueue = true, skipVotes = true),
            received(PeekPartyMessages.PARTY_STATE, "080210011801"),
        )
        assertEquals(
            PeekSkipVotes("abc", listOf("u2", "u1"), needed = 3),
            received(PeekPartyMessages.SKIP_VOTES, "0a036162631202753212027531" + "1803"),
        )
        assertEquals(PeekCrossfade(6_000), received(PeekPartyMessages.CROSSFADE, "08f02e"))
        assertEquals(PeekCrossfade(0), received(PeekPartyMessages.CROSSFADE, ""))
        assertEquals(PeekReactionReceived("u2", PeekReaction.CRY), received(PeekPartyMessages.REACTION, "0a0275321005"))
        assertEquals(PeekReactionReceived("u2", null), received(PeekPartyMessages.REACTION, "0a0275321063"))
        assertEquals(PeekSkipVotes("abc", needed = 2), received(PeekPartyMessages.SKIP_VOTES, "0a036162631802"))
        assertEquals(
            PeekPartyQueue(
                listOf(
                    PeekPartyQueueEntry("pq_2", kiesel, "u1", "Nina", votes = 2, voted = true),
                    PeekPartyQueueEntry("pq_1", zelle, "u2", "Tom", votes = 1, voted = false),
                ),
                nextId = "pq_2",
            ),
            received(
                PeekPartyMessages.PARTY_QUEUE,
                "0a440a0470715f32122e0a0361626312064b696573656c1a0854696566626c617522045566657228d88f0d320b68747470733a2f2f692f31" +
                    "1a02753122044e696e6128023001" +
                    "0a270a0470715f3112140a0364656612055a656c6c651a06556d6c6175661a0275322203546f6d2801120470715f32",
            ),
        )
        assertEquals(PeekPartyQueue(), received(PeekPartyMessages.PARTY_QUEUE, ""))
        assertEquals(
            PeekFriendsListening(
                listOf(
                    PeekFriendListening(
                        "AAA-BBB-CCC",
                        PeekListeningTrack("abc", "Kiesel", "Tiefblau", thumbnail = null),
                        isPlaying = true,
                        canListen = true,
                    ),
                    PeekFriendListening("DDD-EEE-FFF", track = null, isPlaying = false, canListen = false),
                ),
            ),
            received(
                PeekPartyMessages.FRIENDS_LISTENING,
                "0a2a0a0b4141412d4242422d43434312170a0361626312064b696573656c1a0854696566626c6175180120010a0d0a0b4444442d4545452d464646",
            ),
        )
        assertEquals(PeekListenRequest("AAA-BBB-CCC"), received(PeekPartyMessages.LISTEN_REQUEST, "0a0b4141412d4242422d434343"))
        assertEquals(
            PeekListenReady("AAA-BBB-CCC", "ROOM1234"),
            received(PeekPartyMessages.LISTEN_READY, "0a0b4141412d4242422d4343431208524f4f4d31323334"),
        )
        assertEquals(PeekListenReady("AAA-BBB-CCC", null), received(PeekPartyMessages.LISTEN_READY, "0a0b4141412d4242422d434343"))
        assertEquals(PeekPartyRequest("u1", "Nina"), received(PeekPartyMessages.PARTY_REQUEST, "0a02753112044e696e61"))
        assertNull(received(PeekPartyMessages.PARTY_DECLINED, ""))
    }

    @Test
    fun rejectsRoomKindsItDoesNotKnow() {
        assertFailsWith<IllegalArgumentException> { received(PeekPartyMessages.PARTY_STATE, "0803") }
    }
}
