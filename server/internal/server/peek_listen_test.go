// PeekMusic: tests for listening in.

package server

import (
	"testing"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
)

const (
	peekMiraToken = "mira-token-0123456789"
	peekNinaToken = "nina-token-0123456789"
)

// peekListenFixture has two friends, each with the friends connection the app keeps open.
func peekListenFixture(t *testing.T) (server *Server, mira, nina *Client, miraCode, ninaCode string) {
	t.Helper()
	server = peekTestServer(t)
	mira = withFeatures(newClient("mira-friends", nil), FeaturePeekFriends, FeaturePeekParty)
	nina = withFeatures(newClient("nina-friends", nil), FeaturePeekFriends, FeaturePeekParty)
	miraCode = peekAuth(t, server, mira, peekMiraToken, "Mira")
	ninaCode = peekAuth(t, server, nina, peekNinaToken, "Nina")
	befriend(t, server, miraCode, ninaCode)
	return server, mira, nina, miraCode, ninaCode
}

func peekPlays(t *testing.T, server *Server, client *Client, title string) {
	t.Helper()
	peekSend(t, server, client, MsgTypeListeningStatus, &pb.ListeningStatusPayload{
		Allowed: true, IsPlaying: true, Track: &pb.ListeningTrack{Id: "id-" + title, Title: title, Artist: "Artist"},
	})
}

func TestPeekFriendsSeeTheSongOnlyWhenAllowed(t *testing.T) {
	server, mira, nina, miraCode, _ := peekListenFixture(t)
	old := withFeatures(newClient("tom", nil), FeaturePeekFriends) // PeekMusic 2.6.0
	befriend(t, server, miraCode, peekAuth(t, server, old, "tom-token-01234567890", "Tom"))
	stranger := withFeatures(newClient("stranger", nil), FeaturePeekFriends, FeaturePeekParty)
	peekAuth(t, server, stranger, "stranger-token-012345", "Stranger")
	store, _ := server.peekStore()
	server.peekRefreshPresence(store)
	peekDrain(old)
	peekDrain(stranger)

	var got pb.FriendsListeningPayload
	peekPlays(t, server, mira, "One")
	server.peekRefreshPresence(store)
	peekNext(t, nina, MsgTypeFriendsListening, &got)
	if f := got.Friends[0]; f.FriendCode != miraCode || f.Track.GetTitle() != "One" || !f.IsPlaying || !f.CanListen {
		t.Fatalf("Nina sees %v", f)
	}
	peekDrain(nina)
	server.peekRefreshPresence(store)
	if len(nina.Send)+len(old.Send)+len(stranger.Send) != 0 {
		t.Fatal("sent without a change, to an older app or to a stranger")
	}

	// Signing in later shows it too.
	tablet := withFeatures(newClient("nina-tablet", nil), FeaturePeekFriends, FeaturePeekParty)
	peekSend(t, server, tablet, MsgTypeAuthenticate, &pb.AuthenticatePayload{AuthToken: peekNinaToken, CurrentUsername: "Nina"})
	peekNext(t, tablet, MsgTypeFriendsListening, &got)
	if got.Friends[0].Track.GetTitle() != "One" {
		t.Fatalf("a new connection sees %v", got.Friends)
	}

	// In a party the song stays visible, but the way in is the party.
	party := peekPartyGuest(t, server, "mira-party", peekMiraToken)
	peekNewRoom(t, server, party, pb.RoomKind_ROOM_KIND_PARTY)
	server.peekRefreshPresence(store)
	peekNext(t, nina, MsgTypeFriendsListening, &got)
	if f := got.Friends[0]; f.Track == nil || f.CanListen {
		t.Fatalf("Nina sees %v while Mira is in a party", f)
	}

	peekSend(t, server, mira, MsgTypeListeningStatus, &pb.ListeningStatusPayload{Track: &pb.ListeningTrack{Id: "x", Title: "Private"}})
	server.peekRefreshPresence(store)
	peekNext(t, nina, MsgTypeFriendsListening, &got)
	if f := got.Friends[0]; f.Track != nil || f.CanListen {
		t.Fatalf("Nina still sees %v after Mira switched it off", f)
	}

	// Apps drop the song of a friend who goes offline, so the same song has to arrive again after a short break.
	server.peekClientGone(party)
	peekPlays(t, server, mira, "One")
	server.peekRefreshPresence(store)
	server.peekClientGone(mira)
	peekDrain(nina)
	again := withFeatures(newClient("mira-again", nil), FeaturePeekFriends, FeaturePeekParty)
	peekAuth(t, server, again, peekMiraToken, "Mira")
	peekPlays(t, server, again, "One")
	server.peekRefreshPresence(store)
	peekNext(t, nina, MsgTypeFriendsListening, &got)
	if f := got.Friends[0]; f.Track.GetTitle() != "One" || !f.CanListen {
		t.Fatalf("Nina sees %v after Mira came back", f)
	}
}

func TestPeekListenIn(t *testing.T) {
	server, mira, nina, miraCode, ninaCode := peekListenFixture(t)
	ask := func() string {
		t.Helper()
		peekSend(t, server, nina, MsgTypeRequestListen, &pb.ListenRequestPayload{FriendCode: miraCode})
		var ready pb.ListenReadyPayload
		peekNext(t, nina, MsgTypeListenReady, &ready)
		if ready.FriendCode != miraCode {
			t.Fatalf("answer = %v", &ready)
		}
		return ready.RoomCode
	}
	if code := ask(); code != "" || hasType(drainTypes(t, mira), MsgTypeListenRequest) {
		t.Fatalf("listening in worked without Mira allowing it: %q", code)
	}

	// Mira's app opens the room, Nina hears its code and is in at once.
	peekPlays(t, server, mira, "One")
	peekSend(t, server, nina, MsgTypeRequestListen, &pb.ListenRequestPayload{FriendCode: miraCode})
	var request pb.ListenRequestPayload
	peekNext(t, mira, MsgTypeListenRequest, &request)
	if request.FriendCode != ninaCode {
		t.Fatalf("request from %q, want Nina", request.FriendCode)
	}
	host := peekPartyGuest(t, server, "mira-party", peekMiraToken)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_LISTEN)
	var ready pb.ListenReadyPayload
	peekNext(t, nina, MsgTypeListenReady, &ready)
	if ready.RoomCode != room.Code {
		t.Fatalf("Nina was told %q, want %q", ready.RoomCode, room.Code)
	}
	listener := peekPartyGuest(t, server, "nina-party", peekNinaToken)
	peekJoin(t, server, listener, ready.RoomCode)
	types := drainTypes(t, host)
	if listener.currentRoom() != room || hasType(types, MsgTypeJoinRequest) || !hasType(types, MsgTypeUserJoined) {
		t.Fatalf("Nina is not in, or Mira was asked: %v", types)
	}

	// The next friend gets the open room straight away; nobody else gets in, code or not.
	if code := ask(); code != room.Code {
		t.Fatalf("second request answered %q, want the open room", code)
	}
	for id, token := range map[string]string{"stranger": "stranger-token-012345", "unknown": ""} {
		client := peekPartyGuest(t, server, id, token)
		peekJoin(t, server, client, room.Code)
		if !hasType(drainTypes(t, client), MsgTypeJoinRejected) || client.currentRoom() != nil {
			t.Fatalf("%s listens in", id)
		}
	}

	// It is no party for others, the queue stays Mira's, and it ends with her.
	store, _ := server.peekStore()
	if info := server.peekInfo(store, miraCode); info.ActiveRoomCode != "" {
		t.Fatalf("friends see the listening room %q as a party", info.ActiveRoomCode)
	}
	drainTypes(t, listener)
	server.handleSuggestTrack(listener, encodeTestPayload(t, MsgTypeSuggestTrack, &SuggestTrackPayload{TrackInfo: &TrackInfo{ID: "song", Title: "Song"}}))
	receiveRoomError(t, listener, "suggestions_disabled")
	server.leaveRoom(host)
	if types := drainTypes(t, listener); !hasType(types, MsgTypeKicked) || hasType(types, MsgTypeHostChanged) {
		t.Fatalf("listener received %v, want the room to close", types)
	}
	if listener.currentRoom() != nil || server.rooms[room.Code] != nil {
		t.Fatal("listening room outlived its host")
	}
}

func TestPeekListeningBecomesPartyWhenHostAgrees(t *testing.T) {
	server, _, _, miraCode, _ := peekListenFixture(t)
	host := peekPartyGuest(t, server, "mira-party", peekMiraToken)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_LISTEN)
	nina := peekPartyGuest(t, server, "nina-party", peekNinaToken)
	peekJoin(t, server, nina, room.Code)
	drainTypes(t, nina)
	room.State.IsPlaying, room.State.CurrentTrack = true, &TrackInfo{ID: "song", Title: "Song"}
	ask := func() {
		t.Helper()
		peekSend(t, server, nina, MsgTypeRequestParty, &pb.PartyDeclinedPayload{})
	}
	answer := func(from *Client, accept bool) {
		t.Helper()
		peekSend(t, server, from, MsgTypeAnswerPartyRequest, &pb.AnswerPartyRequestPayload{UserId: "nina-party", Accept: accept})
	}

	answer(nina, true)
	receiveRoomError(t, nina, "not_host")
	drainTypes(t, host)
	answer(host, true)
	receiveRoomError(t, host, "party_request_not_found")

	ask()
	var request pb.PartyRequestPayload
	peekNext(t, host, MsgTypePartyRequest, &request)
	if request.UserId != "nina-party" || request.Username != "nina-party" {
		t.Fatalf("request = %v", &request)
	}
	answer(host, false)
	if types := drainTypes(t, nina); !hasType(types, MsgTypePartyDeclined) || room.peekKind() != pb.RoomKind_ROOM_KIND_LISTEN {
		t.Fatalf("after declining: %v, kind %v", types, room.peekKind())
	}
	ask()
	receiveRoomError(t, nina, "rate_limited")

	answer(host, true)
	for _, member := range []*Client{host, nina} {
		var state pb.PartyStatePayload
		peekNext(t, member, MsgTypePartyState, &state)
		if state.Kind != pb.RoomKind_ROOM_KIND_PARTY {
			t.Fatalf("%s sees kind %v", member.clientID(), state.Kind)
		}
	}
	if !room.State.IsPlaying || room.State.CurrentTrack.ID != "song" || nina.currentRoom() != room {
		t.Fatal("the switch interrupted the music")
	}

	// It now is a party in every way: visible, open by code, and it goes on without its first host.
	store, _ := server.peekStore()
	if info := server.peekInfo(store, miraCode); info.ActiveRoomCode != room.Code {
		t.Fatalf("friends see party %q, want %q", info.ActiveRoomCode, room.Code)
	}
	stranger := peekPartyGuest(t, server, "stranger", "stranger-token-012345")
	peekJoin(t, server, stranger, room.Code)
	server.leaveRoom(host)
	if stranger.currentRoom() != room || room.State.HostID == "" {
		t.Fatal("the room still behaves like listening in")
	}
}
