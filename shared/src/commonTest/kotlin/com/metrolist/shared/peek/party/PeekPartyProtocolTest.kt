/*
 * PeekMusic, a fork of Metrolist (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.shared.peek.party

import com.metrolist.shared.listentogether.network.PortableMessageCodec
import com.metrolist.shared.peek.friends.PeekFriendsCodec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** The hex payloads come from `protoc --encode` with `server/peekproto/peek_party.proto`. */
class PeekPartyProtocolTest {
    private val codec = PeekFriendsCodec(PortableMessageCodec())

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
    }

    @Test
    fun decodesServerMessages() {
        assertEquals(PeekPartyState(PeekRoomKind.PARTY), received(PeekPartyMessages.PARTY_STATE, "0802"))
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
