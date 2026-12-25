// PeekMusic: tests for PeekParty rooms.

package server

import (
	"testing"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
)

func peekNewRoom(t *testing.T, server *Server, host *Client, kind pb.RoomKind) *Room {
	t.Helper()
	peekSend(t, server, host, MsgTypeCreatePartyRoom, &pb.CreatePartyRoomPayload{Username: "Mira", Kind: kind})
	peekNext(t, host, MsgTypeRoomCreated, nil)
	var state pb.PartyStatePayload
	peekNext(t, host, MsgTypePartyState, &state)
	if state.Kind != kind {
		t.Fatalf("host sees kind %v, want %v", state.Kind, kind)
	}
	return host.currentRoom()
}

func peekJoin(t *testing.T, server *Server, client *Client, code string) {
	t.Helper()
	server.handleJoinRoom(client, encodeTestPayload(t, MsgTypeJoinRoom, &JoinRoomPayload{RoomCode: code, Username: client.clientID()}))
}

func TestPeekPartyLetsPeopleInByCode(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), FeaturePeekParty)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)

	guest := withFeatures(newClient("guest", nil), FeaturePeekParty)
	peekJoin(t, server, guest, room.Code)
	peekNext(t, guest, MsgTypeJoinApproved, nil)
	var state pb.PartyStatePayload
	peekNext(t, guest, MsgTypePartyState, &state)
	if state.Kind != pb.RoomKind_ROOM_KIND_PARTY {
		t.Fatalf("guest sees kind %v, want a party", state.Kind)
	}

	// PeekMusic 2.6.0 gets in the same way, without a message it does not know, even while the host is away.
	server.handleClientDisconnect(host)
	old := newClient("old", nil)
	peekJoin(t, server, old, room.Code)
	if types := drainTypes(t, old); !hasType(types, MsgTypeJoinApproved) || hasType(types, MsgTypePartyState) {
		t.Fatalf("old app received %v", types)
	}
	if types := drainTypes(t, host); hasType(types, MsgTypeJoinRequest) {
		t.Fatalf("host was asked: %v", types)
	}
	if old.currentRoom() != room || old.currentPendingRoom() != nil || len(room.PendingJoins) != 0 {
		t.Fatal("old app is not a full member")
	}
}

func TestPeekClassicAndListenRoomsStillAskTheHost(t *testing.T) {
	server := peekTestServer(t)
	classicHost := withFeatures(newClient("classic", nil), FeaturePeekParty)
	server.handleCreateRoom(classicHost, encodeTestPayload(t, MsgTypeCreateRoom, &CreateRoomPayload{Username: "Classic"}))
	if types := drainTypes(t, classicHost); hasType(types, MsgTypePartyState) {
		t.Fatalf("classic room announced a kind: %v", types)
	}
	listenHost := withFeatures(newClient("listen", nil), FeaturePeekParty)
	peekNewRoom(t, server, listenHost, pb.RoomKind_ROOM_KIND_LISTEN)

	for _, host := range []*Client{classicHost, listenHost} {
		guest := withFeatures(newClient("guest-"+host.clientID(), nil), FeaturePeekParty)
		peekJoin(t, server, guest, host.currentRoom().Code)
		if guest.currentRoom() != nil || !hasType(drainTypes(t, host), MsgTypeJoinRequest) {
			t.Fatalf("%s: joined without the host", host.clientID())
		}
	}
}

func TestPeekPartyRoomNeedsFeatureAndKind(t *testing.T) {
	server := peekTestServer(t)
	old := newClient("old", nil)
	peekSend(t, server, old, MsgTypeCreatePartyRoom, &pb.CreatePartyRoomPayload{Username: "Old", Kind: pb.RoomKind_ROOM_KIND_PARTY})
	receiveRoomError(t, old, "unsupported_client")
	host := withFeatures(newClient("host", nil), FeaturePeekParty)
	peekSend(t, server, host, MsgTypeCreatePartyRoom, &pb.CreatePartyRoomPayload{Username: "Mira"})
	receiveRoomError(t, host, "invalid_payload")
}

func TestPeekPartyHostRoleSkipsOlderApps(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), FeaturePeekParty)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)
	old := newClient("a-old", nil) // sorts first, so it would win the tie without the rule
	guest := withFeatures(newClient("guest", nil), FeaturePeekParty)
	peekJoin(t, server, old, room.Code)
	peekJoin(t, server, guest, room.Code)

	server.handleTransferHost(host, encodeTestPayload(t, MsgTypeTransferHost, &TransferHostPayload{NewHostID: "a-old"}))
	if room.State.HostID != "host" {
		t.Fatal("an older app was made host")
	}
	server.leaveRoom(host)
	if room.State.HostID != "guest" {
		t.Fatalf("host = %q, want the guest with the new app", room.State.HostID)
	}
}

func TestPeekListenRoomBelongsToItsHost(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), FeaturePeekFriends, FeaturePeekParty)
	friend := withFeatures(newClient("friend", nil), FeaturePeekFriends)
	hostCode := peekAuth(t, server, host, "host-token-0123456789", "Mira")
	peekAuth(t, server, friend, "friend-token-0123456789", "Nina")
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_LISTEN)

	store, _ := server.peekStore()
	if info := server.peekInfo(store, hostCode); info.ActiveRoomCode != "" {
		t.Fatalf("friends see the listening room %q as a party", info.ActiveRoomCode)
	}

	listener := withFeatures(newClient("listener", nil), FeaturePeekParty)
	peekJoin(t, server, listener, room.Code)
	server.handleApproveJoin(host, encodeTestPayload(t, MsgTypeApproveJoin, &ApproveJoinPayload{UserID: "listener"}))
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

func TestPeekRoomKindSurvivesRestart(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), FeaturePeekParty)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)
	if err := server.FlushState(); err != nil {
		t.Fatal(err)
	}

	restored := testServer()
	defer restored.Close()
	restored.database = server.database
	if err := restored.LoadState(); err != nil {
		t.Fatal(err)
	}
	back := withFeatures(newClient("new-connection", nil), FeaturePeekParty)
	restored.handleReconnect(back, encodeTestPayload(t, MsgTypeReconnect, &ReconnectPayload{SessionToken: host.session()}))
	var state pb.PartyStatePayload
	peekNext(t, back, MsgTypePartyState, &state)
	if state.Kind != pb.RoomKind_ROOM_KIND_PARTY {
		t.Fatalf("kind after restart = %v, want a party", state.Kind)
	}
	guest := newClient("guest", nil)
	peekJoin(t, restored, guest, room.Code)
	peekNext(t, guest, MsgTypeJoinApproved, nil)
}
