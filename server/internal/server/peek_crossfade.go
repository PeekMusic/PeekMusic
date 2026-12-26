// PeekMusic: the host's crossfade for everyone in a PeekParty room. The host publishes the next song when the fade
// starts, so an app that cannot fade would cut off the end of every song.

package server

import (
	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeSetCrossfade  = "set_crossfade"
	MsgTypeCrossfade     = "crossfade"
	FeaturePeekCrossfade = "peek_party_crossfade_v1"
	peekMaxCrossfadeMs   = 30_000
)

type peekCrossfade struct {
	hostID string // whose setting it is; it ends with their role
	ms     int32
	sent   int32
}

func (s *Server) peekSetCrossfade(c *Client, payload []byte) {
	var p pb.SetCrossfadePayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid set crossfade payload")
		return
	}
	room := c.currentRoom()
	if room == nil {
		c.sendError(s.logger, "not_in_room", "You are not in a room")
		return
	}
	room.syncMu.Lock()
	defer room.syncMu.Unlock()
	room.mu.Lock()
	if room.Host != c || room.PeekKind == pb.RoomKind_ROOM_KIND_CLASSIC {
		room.mu.Unlock()
		c.sendError(s.logger, "not_host", "Only the host of a party can set the crossfade")
		return
	}
	room.PeekCrossfade.hostID = c.clientID()
	room.PeekCrossfade.ms = min(max(p.DurationMs, 0), peekMaxCrossfadeMs)
	room.mu.Unlock()
	s.peekSendCrossfade(room)
}

// peekSendCrossfade tells everyone how long songs overlap if that changed, and newcomer whenever they do. It also runs
// whenever someone comes or goes. Call without room.mu, while holding room.syncMu.
func (s *Server) peekSendCrossfade(room *Room, newcomer ...*Client) {
	room.mu.Lock()
	clients := roomClientsLocked(room)
	able := withFeature(clients, FeaturePeekCrossfade)
	fade := &room.PeekCrossfade
	ms := fade.ms
	if len(able) < len(clients) || room.Host == nil || room.Host.clientID() != fade.hostID {
		ms = 0
	}
	changed := ms != fade.sent
	fade.sent = ms
	room.mu.Unlock()
	switch payload := (&pb.CrossfadePayload{DurationMs: ms}); {
	case changed:
		sendMessageToClients(s.logger, able, MsgTypeCrossfade, payload)
	case ms > 0:
		sendMessageToClients(s.logger, withFeature(newcomer, FeaturePeekCrossfade), MsgTypeCrossfade, payload)
	}
}

// peekMembersChanged runs after someone left or lost the connection. Call it like peekSendCrossfade.
func (s *Server) peekMembersChanged(room *Room) {
	s.peekSendSkipVotes(room)
	s.peekSendCrossfade(room)
}
