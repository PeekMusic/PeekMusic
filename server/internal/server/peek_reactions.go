// PeekMusic: reactions in a PeekParty. They are passed on to everyone else and never stored.

package server

import (
	"time"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeReact         = "react"
	MsgTypeReaction      = "reaction"
	FeaturePeekReactions = "peek_party_reactions_v1"
	peekReactionInterval = 600 * time.Millisecond
	peekReactionBurst    = 5 // in a row, before one per interval gets through
)

func (s *Server) peekReact(c *Client, payload []byte) {
	var p pb.ReactPayload
	if proto.Unmarshal(payload, &p) != nil || p.Reaction == 0 || pb.Reaction_name[int32(p.Reaction)] == "" {
		c.sendError(s.logger, "invalid_payload", "Invalid react payload")
		return
	}
	room := c.currentRoom()
	if room == nil {
		c.sendError(s.logger, "not_in_room", "You are not in a room")
		return
	}
	id, now := c.clientID(), time.Now()
	room.mu.Lock()
	if room.Clients[id] != c || room.PeekKind != pb.RoomKind_ROOM_KIND_PARTY {
		room.mu.Unlock()
		c.sendError(s.logger, "not_in_party", "You are not in a party")
		return
	}
	// The time until which this person's reactions are used up.
	used := room.PeekReactions[id]
	if used.Before(now) {
		used = now
	}
	if used.Sub(now) > (peekReactionBurst-1)*peekReactionInterval {
		room.mu.Unlock()
		return
	}
	if room.PeekReactions == nil {
		room.PeekReactions = make(map[string]time.Time)
	}
	room.PeekReactions[id] = used.Add(peekReactionInterval)
	others := make([]*Client, 0, len(room.Clients))
	for _, client := range withFeature(roomClientsLocked(room), FeaturePeekReactions) {
		if client != c {
			others = append(others, client)
		}
	}
	room.mu.Unlock()
	sendMessageToClients(s.logger, others, MsgTypeReaction, &pb.ReactionPayload{UserId: id, Reaction: p.Reaction})
}
