// PeekMusic: tests for the shared crossfade and reactions in a PeekParty.

package server

import (
	"testing"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
)

var peekTogether = []string{FeaturePeekParty, FeaturePeekQueue, FeaturePeekSkip, FeaturePeekCrossfade, FeaturePeekReactions}

// peekQueued counts the messages of a type that wait for client.
func peekQueued(t *testing.T, client *Client, msgType string) (n int) {
	t.Helper()
	for {
		select {
		case buf := <-client.Send:
			got, _, err := client.codec.Decode(buf)
			if err != nil {
				t.Fatal(err)
			}
			if got == msgType {
				n++
			}
		default:
			return n
		}
	}
}

func TestPeekCrossfade(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), peekTogether...)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)
	set := func(c *Client, ms int32) {
		peekSend(t, server, c, MsgTypeSetCrossfade, &pb.SetCrossfadePayload{DurationMs: ms})
	}
	want := func(step string, c *Client, ms int32) {
		t.Helper()
		var got pb.CrossfadePayload
		peekNext(t, c, MsgTypeCrossfade, &got)
		if got.DurationMs != ms {
			t.Fatalf("%s: %d ms, want %d", step, got.DurationMs, ms)
		}
	}
	set(host, 6000)
	want("alone", host, 6000)
	nina := withFeatures(newClient("nina", nil), peekTogether...)
	peekJoin(t, server, nina, room.Code)
	want("newcomer", nina, 6000)
	set(nina, 1000)
	if n := peekQueued(t, host, MsgTypeCrossfade); n != 0 {
		t.Fatalf("a guest changed the crossfade, or a newcomer repeated it: %d messages", n)
	}

	old := newClient("old", nil)
	peekJoin(t, server, old, room.Code)
	want("an older app cannot fade", host, 0)
	want("an older app cannot fade", nina, 0)
	set(host, 8000)
	server.leaveRoom(old)
	want("only new apps again", nina, 8000)
	if n := peekQueued(t, old, MsgTypeCrossfade); n != 0 {
		t.Fatal("an older app got a message it does not know")
	}

	server.leaveRoom(host)
	want("it goes with its host", nina, 0)
	set(nina, 99_000)
	want("the new host decides, within limits", nina, peekMaxCrossfadeMs)
}

func TestPeekReactions(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), peekTogether...)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)
	nina := withFeatures(newClient("nina", nil), peekTogether...)
	peekJoin(t, server, nina, room.Code)
	old := withFeatures(newClient("old", nil), FeaturePeekParty)
	peekJoin(t, server, old, room.Code)
	react := func(reaction pb.Reaction) {
		peekSend(t, server, nina, MsgTypeReact, &pb.ReactPayload{Reaction: reaction})
	}

	react(pb.Reaction_REACTION_FIRE)
	var got pb.ReactionPayload
	peekNext(t, host, MsgTypeReaction, &got)
	if got.UserId != nina.clientID() || got.Reaction != pb.Reaction_REACTION_FIRE {
		t.Fatalf("host got %v", &got)
	}
	react(99)
	react(pb.Reaction_REACTION_UNSPECIFIED)
	for range 20 {
		react(pb.Reaction_REACTION_HEART)
	}
	if n := peekQueued(t, host, MsgTypeReaction); n != peekReactionBurst-1 {
		t.Fatalf("%d of 20 reactions in a row got through", n)
	}
	if peekQueued(t, nina, MsgTypeReaction)+peekQueued(t, old, MsgTypeReaction) != 0 {
		t.Fatal("a reaction went back to its sender or to an older app")
	}

	listen := withFeatures(newClient("listen", nil), peekTogether...)
	peekNewRoom(t, server, listen, pb.RoomKind_ROOM_KIND_LISTEN)
	peekSend(t, server, listen, MsgTypeReact, &pb.ReactPayload{Reaction: pb.Reaction_REACTION_FIRE})
	if peekQueued(t, listen, MsgTypeError) != 1 {
		t.Fatal("reactions are for parties only")
	}
}
