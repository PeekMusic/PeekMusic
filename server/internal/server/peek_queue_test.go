// PeekMusic: tests for the shared queue of a PeekParty.

package server

import (
	"fmt"
	"slices"
	"testing"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
)

func peekQueueRoom(t *testing.T, server *Server) (*Room, *Client) {
	t.Helper()
	host := withFeatures(newClient("host", nil), FeaturePeekParty, FeaturePeekQueue)
	return peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY), host
}

func peekQueueGuest(t *testing.T, server *Server, room *Room, id string) *Client {
	t.Helper()
	guest := withFeatures(newClient(id, nil), FeaturePeekParty, FeaturePeekQueue)
	peekJoin(t, server, guest, room.Code)
	if guest.currentRoom() != room {
		t.Fatalf("%s did not get in", id)
	}
	return guest
}

func peekAdd(t *testing.T, server *Server, client *Client, ids ...string) {
	t.Helper()
	p := &pb.AddPartyTrackPayload{}
	for _, id := range ids {
		p.Tracks = append(p.Tracks, &pb.PartyTrack{Id: id, Title: "Song " + id})
	}
	peekSend(t, server, client, MsgTypeAddPartyTrack, p)
}

func peekVote(t *testing.T, server *Server, room *Room, client *Client, id string, vote bool) {
	t.Helper()
	peekSend(t, server, client, MsgTypeVotePartyTrack, &pb.VotePartyTrackPayload{EntryId: peekEntry(room, id), Vote: vote})
}

func peekEntry(room *Room, trackID string) string {
	if i := room.PeekQueue.indexTrack(trackID); i >= 0 {
		return room.PeekQueue.Entries[i].ID
	}
	return ""
}

func peekStart(t *testing.T, server *Server, host *Client, id string) {
	t.Helper()
	server.handlePlaybackAction(host, encodeTestPayload(t, MsgTypePlaybackAction, &PlaybackActionPayload{
		Action: ActionChangeTrack, TrackInfo: &TrackInfo{ID: id, Title: "Song " + id},
	}))
}

func wantOrder(t *testing.T, room *Room, want ...string) {
	t.Helper()
	got := []string{}
	for _, e := range room.PeekQueue.ordered() {
		got = append(got, e.Track.ID)
	}
	if !slices.Equal(got, want) {
		t.Fatalf("order = %v, want %v", got, want)
	}
}

func TestPeekQueueOrder(t *testing.T) {
	server := peekTestServer(t)
	room, host := peekQueueRoom(t, server)
	nina := peekQueueGuest(t, server, room, "nina")
	tom := peekQueueGuest(t, server, room, "tom")

	peekAdd(t, server, nina, "n1", "n2", "n3")
	peekAdd(t, server, tom, "t1", "t2")
	wantOrder(t, room, "n1", "t1", "n2", "t2", "n3")

	// Tom is next after Nina's song played, although all of hers were added earlier.
	peekStart(t, server, host, "n1")
	wantOrder(t, room, "t1", "n2", "t2", "n3")
	peekAdd(t, server, host, "h1")
	wantOrder(t, room, "t1", "h1", "n2", "t2", "n3")

	// Votes beat turns, and adding a queued song again is a vote.
	peekVote(t, server, room, tom, "n3", true)
	wantOrder(t, room, "n3", "t1", "h1", "n2", "t2")
	peekAdd(t, server, host, "n3", "t2")
	wantOrder(t, room, "n3", "t2", "h1", "n2", "t1")
	peekVote(t, server, room, host, "t2", false)
	peekVote(t, server, room, host, "n3", false)
	peekVote(t, server, room, tom, "n3", false)
	wantOrder(t, room, "t1", "h1", "n2", "t2", "n3")

	// What the host settled on stays next.
	peekSend(t, server, host, MsgTypeLockPartyTrack, &pb.LockPartyTrackPayload{EntryId: peekEntry(room, "t1")})
	peekVote(t, server, room, tom, "n3", true)
	wantOrder(t, room, "t1", "n3", "h1", "t2", "n2")
	peekStart(t, server, host, "t1")
	if room.PeekQueue.Next != "" {
		t.Fatal("the lock outlived its song")
	}

	// A song that plays under another ID counts as a turn just the same.
	peekVote(t, server, room, tom, "n3", false)
	peekAdd(t, server, host, "h2")
	wantOrder(t, room, "h1", "n2", "t2", "h2", "n3")
	peekSend(t, server, host, MsgTypeRemovePartyTrack, &pb.RemovePartyTrackPayload{EntryId: peekEntry(room, "h1"), Played: true})
	wantOrder(t, room, "n2", "t2", "h2", "n3")
}

func TestPeekQueueWithOlderApps(t *testing.T) {
	server := peekTestServer(t)
	room, host := peekQueueRoom(t, server)
	nina := peekQueueGuest(t, server, room, "nina")
	old := newClient("a-old", nil)
	peekJoin(t, server, old, room.Code)
	stageOne := withFeatures(newClient("a-stage-one", nil), FeaturePeekParty)
	peekJoin(t, server, stageOne, room.Code)
	drainTypes(t, host)
	drainTypes(t, nina)
	drainTypes(t, old)
	drainTypes(t, stageOne)

	suggest := encodeTestPayload(t, MsgTypeSuggestTrack, &SuggestTrackPayload{TrackInfo: &TrackInfo{ID: "o1", Title: "Song"}})
	server.handleSuggestTrack(old, suggest)
	if types := drainTypes(t, old); !hasType(types, MsgTypeSuggestionApproved) || hasType(types, MsgTypePartyQueue) {
		t.Fatalf("old app received %v", types)
	}
	if types := drainTypes(t, host); hasType(types, MsgTypeSuggestionReceived) || !hasType(types, MsgTypePartyQueue) {
		t.Fatalf("host received %v", types)
	}
	server.handleSuggestTrack(old, suggest)
	receiveRoomError(t, old, "duplicate_suggestion")
	peekAdd(t, server, stageOne, "s1")
	receiveRoomError(t, stageOne, "no_party_queue")

	drainTypes(t, nina)
	peekVote(t, server, room, nina, "o1", true)
	var queue pb.PartyQueuePayload
	peekNext(t, nina, MsgTypePartyQueue, &queue)
	if len(queue.Entries) != 1 || queue.Entries[0].Votes != 2 || !queue.Entries[0].Voted || queue.Entries[0].Username != "a-old" {
		t.Fatalf("nina sees %v", &queue)
	}
	peekNext(t, host, MsgTypePartyQueue, &queue)
	if queue.Entries[0].Voted {
		t.Fatal("the host sees someone else's vote as their own")
	}

	peekStart(t, server, host, "o1")
	if len(room.PeekQueue.Entries) != 0 || room.State.CurrentTrack.SuggestedBy != "a-old" {
		t.Fatalf("after playing: %d entries, wish of %q", len(room.PeekQueue.Entries), room.State.CurrentTrack.SuggestedBy)
	}
	server.leaveRoom(host)
	if room.State.HostID != "nina" {
		t.Fatalf("host = %q, want the app with the shared queue", room.State.HostID)
	}
}

func TestPeekQueuePermissionsAndLimits(t *testing.T) {
	server := peekTestServer(t)
	room, host := peekQueueRoom(t, server)
	nina := peekQueueGuest(t, server, room, "nina")
	tom := peekQueueGuest(t, server, room, "tom")
	peekAdd(t, server, nina, "n1", "n2")
	peekAdd(t, server, tom, "t1")
	peekVote(t, server, room, tom, "n1", true)
	drainTypes(t, tom)

	peekSend(t, server, tom, MsgTypeRemovePartyTrack, &pb.RemovePartyTrackPayload{EntryId: peekEntry(room, "n2")})
	receiveRoomError(t, tom, "not_allowed")
	peekSend(t, server, tom, MsgTypeLockPartyTrack, &pb.LockPartyTrackPayload{EntryId: peekEntry(room, "n2")})
	receiveRoomError(t, tom, "not_host")
	peekSend(t, server, host, MsgTypeRemovePartyTrack, &pb.RemovePartyTrackPayload{EntryId: peekEntry(room, "n2")})
	peekSend(t, server, tom, MsgTypeRemovePartyTrack, &pb.RemovePartyTrackPayload{EntryId: peekEntry(room, "t1")})
	wantOrder(t, room, "n1")

	many := make([]string, peekQueueMaxPerUser+5)
	for i := range many {
		many[i] = fmt.Sprintf("m%d", i)
	}
	drainTypes(t, tom)
	peekAdd(t, server, tom, many...)
	receiveRoomErrorAfterQueue(t, tom, "too_many_tracks")
	if got := len(room.PeekQueue.Entries); got != 1+peekQueueMaxPerUser {
		t.Fatalf("%d entries, want %d", got, 1+peekQueueMaxPerUser)
	}

	// Songs of someone who leaves stay without their votes, those of a kicked person go.
	server.leaveRoom(nina)
	if e := room.PeekQueue.Entries[0]; e.Track.ID != "n1" || len(e.Votes) != 1 {
		t.Fatalf("after nina left: %+v", e)
	}
	server.handleKickUser(host, encodeTestPayload(t, MsgTypeKickUser, &KickUserPayload{UserID: "tom"}))
	wantOrder(t, room, "n1")
	if len(room.PeekQueue.Entries[0].Votes) != 0 {
		t.Fatal("a kicked person still votes")
	}
}

func receiveRoomErrorAfterQueue(t *testing.T, client *Client, want string) {
	t.Helper()
	peekNext(t, client, MsgTypePartyQueue, nil)
	receiveRoomError(t, client, want)
}

func TestPeekQueueSurvivesRestart(t *testing.T) {
	server := peekTestServer(t)
	room, host := peekQueueRoom(t, server)
	nina := peekQueueGuest(t, server, room, "nina")
	peekAdd(t, server, nina, "n1", "n2", "n3")
	peekStart(t, server, host, "n1")
	peekAdd(t, server, host, "h1", "h2")
	peekVote(t, server, room, host, "n3", true)
	peekSend(t, server, host, MsgTypeLockPartyTrack, &pb.LockPartyTrackPayload{EntryId: peekEntry(room, "h2")})
	wantOrder(t, room, "h2", "n3", "h1", "n2")
	if err := server.FlushState(); err != nil {
		t.Fatal(err)
	}

	restored := testServer()
	defer restored.Close()
	restored.database = server.database
	if err := restored.LoadState(); err != nil {
		t.Fatal(err)
	}
	back := withFeatures(newClient("new-connection", nil), FeaturePeekParty, FeaturePeekQueue)
	restored.handleReconnect(back, encodeTestPayload(t, MsgTypeReconnect, &ReconnectPayload{SessionToken: host.session()}))
	var state pb.PartyStatePayload
	peekNext(t, back, MsgTypePartyState, &state)
	var queue pb.PartyQueuePayload
	peekNext(t, back, MsgTypePartyQueue, &queue)
	if !state.SharedQueue || len(queue.Entries) != 4 || queue.NextId != queue.Entries[0].Id || !queue.Entries[1].Voted {
		t.Fatalf("after restart: %v %v", &state, &queue)
	}
	wantOrder(t, back.currentRoom(), "h2", "n3", "h1", "n2")
	peekAdd(t, restored, back, "h3") // must not reuse an entry ID
	ids := map[string]bool{}
	for _, e := range back.currentRoom().PeekQueue.Entries {
		ids[e.ID] = true
	}
	if len(ids) != 5 {
		t.Fatalf("entry IDs repeat: %v", ids)
	}
}
