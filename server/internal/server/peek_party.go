// PeekMusic: PeekParty rooms. A room from create_party_room has a kind: "listen" (friends hear what one person
// plays) or "party" (shared, the code lets people in at once). Rooms from upstream's create_room stay classic.
//
// Kept in its own file like peek_friends.go; upstream code only calls into it from places marked "PeekMusic:".

package server

import (
	ltpb "github.com/MetrolistGroup/metroserver/proto"
	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeCreatePartyRoom = "create_party_room"
	MsgTypePartyState      = "party_state"
	FeaturePeekParty       = "peek_party_v1" // room kinds
)

func (s *Server) peekCreatePartyRoom(c *Client, payload []byte) {
	if !c.hasFeature(FeaturePeekParty) {
		c.sendError(s.logger, "unsupported_client", "Announce "+FeaturePeekParty+" first")
		return
	}
	var p pb.CreatePartyRoomPayload
	if proto.Unmarshal(payload, &p) != nil || (p.Kind != pb.RoomKind_ROOM_KIND_LISTEN && p.Kind != pb.RoomKind_ROOM_KIND_PARTY) {
		c.sendError(s.logger, "invalid_payload", "Invalid create party room payload")
		return
	}
	create, err := proto.Marshal(&ltpb.CreateRoomPayload{Username: p.Username})
	if err != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid create party room payload")
		return
	}
	s.createRoom(c, create, p.Kind)
}

// peekSendPartyState tells c what kind of room it is in. Classic rooms and older apps get nothing.
func (s *Server) peekSendPartyState(c *Client, room *Room) {
	if room.PeekKind == pb.RoomKind_ROOM_KIND_CLASSIC || !c.hasFeature(FeaturePeekParty) {
		return
	}
	c.sendMessage(s.logger, MsgTypePartyState, &pb.PartyStatePayload{Kind: room.PeekKind})
}

// peekAdmitToParty lets joiner, who is already pending, into a party without asking the host, even while the host
// is reconnecting. It reports whether it handled the request.
func (s *Server) peekAdmitToParty(room *Room, joiner *Client) bool {
	if room.PeekKind != pb.RoomKind_ROOM_KIND_PARTY {
		return false
	}
	s.admitJoin(joiner, room, joiner.clientID(), false)
	s.removePendingJoin(joiner) // only still pending when the room filled up in between
	return true
}

// peekMayHost reports whether the host role of room may pass to c. Listening in is about one person, so there it
// never does; a party needs an app that knows parties.
func peekMayHost(room *Room, c *Client) bool {
	switch room.PeekKind {
	case pb.RoomKind_ROOM_KIND_LISTEN:
		return false
	case pb.RoomKind_ROOM_KIND_PARTY:
		return canHostClient(c) && c.hasFeature(FeaturePeekParty)
	default:
		return canHostClient(c)
	}
}
