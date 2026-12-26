// PeekMusic: tests for votes to skip in a PeekParty.

package server

import (
	"slices"
	"testing"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
)

func TestPeekSkipVotes(t *testing.T) {
	server := peekTestServer(t)
	host := withFeatures(newClient("host", nil), FeaturePeekParty, FeaturePeekQueue, FeaturePeekSkip)
	room := peekNewRoom(t, server, host, pb.RoomKind_ROOM_KIND_PARTY)
	join := func(id string, features ...string) *Client {
		guest := withFeatures(newClient(id, nil), features...)
		peekJoin(t, server, guest, room.Code)
		return guest
	}
	nina := join("nina", FeaturePeekParty, FeaturePeekQueue, FeaturePeekSkip)
	tom := join("tom", FeaturePeekParty, FeaturePeekQueue, FeaturePeekSkip)
	old := join("old")
	noVote := join("no-vote", FeaturePeekParty, FeaturePeekQueue)
	vote := func(c *Client, track string, for_ bool) {
		peekSend(t, server, c, MsgTypeVoteSkip, &pb.VoteSkipPayload{TrackId: track, Vote: for_})
	}
	want := func(step, track string, needed int32, users ...string) {
		t.Helper()
		var got pb.SkipVotesPayload
		peekNext(t, host, MsgTypeSkipVotes, &got)
		if got.TrackId != track || got.Needed != needed || !slices.Equal(got.UserIds, users) {
			t.Fatalf("%s: %v, want %s %v of %d", step, &got, track, users, needed)
		}
	}
	id := func(c *Client) string { return c.clientID() }

	peekStart(t, server, host, "a")
	vote(nina, "a", true)
	want("first vote", "a", 2, id(nina)) // only the three whose app can vote count
	vote(nina, "a", true)
	vote(nina, "a", false)
	want("a second vote changes nothing, taking it back does", "a", 2)
	vote(nina, "b", true) // a late vote for another song
	vote(noVote, "a", true)
	vote(tom, "a", true)
	want("only valid votes", "a", 2, id(tom))

	eve := join("eve", FeaturePeekParty, FeaturePeekQueue, FeaturePeekSkip)
	want("one more person", "a", 3, id(tom))
	var told pb.SkipVotesPayload
	peekNext(t, eve, MsgTypeSkipVotes, &told)
	if !slices.Equal(told.UserIds, []string{id(tom)}) {
		t.Fatalf("newcomer was told %v", &told)
	}
	server.handleClientDisconnect(eve)
	want("connection lost", "a", 2, id(tom))
	server.leaveRoom(old)
	vote(host, "a", true)
	want("more than half", "a", 2, id(tom), id(host))
	peekStart(t, server, host, "b")
	want("the next song starts without votes", "b", 2)
	vote(tom, "b", true)
	want("vote for the next song", "b", 2, id(tom))
	server.leaveRoom(tom)
	want("a vote leaves with its person", "b", 2)

	if peekMayHost(room, noVote) || !peekMayHost(room, nina) {
		t.Fatal("the host role has to stay with apps that can vote")
	}
}
