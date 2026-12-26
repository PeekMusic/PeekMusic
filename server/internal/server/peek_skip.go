// PeekMusic: skipping the current song of a PeekParty by vote. The server only counts; the host's app skips when enough
// people agree and publishes the next song as always.

package server

import (
	"fmt"
	"slices"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeVoteSkip  = "vote_skip"
	MsgTypeSkipVotes = "skip_votes"
	FeaturePeekSkip  = "peek_party_skip_v1"
)

func (s *Server) peekVoteSkip(c *Client, payload []byte) {
	var p pb.VoteSkipPayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid vote skip payload")
		return
	}
	s.peekQueueCommand(c, func(room *Room, q *peekQueue) (bool, string, string) {
		if !q.SkipVotes || !c.hasFeature(FeaturePeekSkip) {
			return false, "no_skip_votes", "This party does not vote on skipping"
		}
		if room.State.CurrentTrack == nil || room.State.CurrentTrack.ID != p.TrackId {
			return false, "stale_track", "Another track is playing"
		}
		id := c.clientID()
		if i := slices.Index(q.skip, id); (i >= 0) == p.Vote {
			return false, "", ""
		} else if p.Vote {
			q.skip = append(q.skip, id)
		} else {
			q.skip = slices.Delete(q.skip, i, i+1)
		}
		return false, "", ""
	})
}

// peekSendSkipVotes tells everyone who wants to skip, if that or the number of votes needed changed, and newcomer in any
// case. Only people who are connected with an app that can vote count, so it also runs whenever someone comes or goes.
// Call without room.mu, while holding room.syncMu.
func (s *Server) peekSendSkipVotes(room *Room, newcomer ...*Client) {
	room.mu.Lock()
	q := room.PeekQueue
	if q == nil || !q.SkipVotes || room.State.CurrentTrack == nil {
		room.mu.Unlock()
		return
	}
	voters := withFeature(roomClientsLocked(room), FeaturePeekSkip)
	payload := &pb.SkipVotesPayload{TrackId: room.State.CurrentTrack.ID, Needed: int32(len(voters)/2 + 1)}
	for _, id := range q.skip {
		if slices.ContainsFunc(voters, func(c *Client) bool { return c.clientID() == id }) {
			payload.UserIds = append(payload.UserIds, id)
		}
	}
	state := ""
	if len(payload.UserIds) > 0 {
		state = fmt.Sprint(payload.TrackId, payload.UserIds, payload.Needed)
	}
	changed := state != q.skipSent
	q.skipSent = state
	room.mu.Unlock()
	switch {
	case changed:
		sendMessageToClients(s.logger, voters, MsgTypeSkipVotes, payload)
	case state != "":
		sendMessageToClients(s.logger, withFeature(newcomer, FeaturePeekSkip), MsgTypeSkipVotes, payload)
	}
}
