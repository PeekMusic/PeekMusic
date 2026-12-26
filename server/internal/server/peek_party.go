// PeekMusic: PeekParty rooms. A room from create_party_room has a kind: "listen" (friends hear what one person
// plays) or "party" (shared, the code lets people in at once). Rooms from upstream's create_room stay classic.
//
// Kept in its own file like peek_friends.go; upstream code only calls into it from places marked "PeekMusic:".

package server

import (
	"time"

	ltpb "github.com/MetrolistGroup/metroserver/proto"
	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"go.uber.org/zap"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeCreatePartyRoom    = "create_party_room"
	MsgTypePartyState         = "party_state"
	MsgTypeRequestParty       = "request_party"
	MsgTypePartyRequest       = "party_request"
	MsgTypeAnswerPartyRequest = "answer_party_request"
	MsgTypePartyDeclined      = "party_declined"
	peekPartyAskInterval      = 30 * time.Second // between two requests of the same listener
	FeaturePeekParty          = "peek_party_v1"  // room kinds, ban list, listening in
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
	already := c.currentRoom()
	s.createRoom(c, create, p.Kind)
	if room := c.currentRoom(); room != nil && room != already && p.Kind == pb.RoomKind_ROOM_KIND_LISTEN {
		s.peekListenRoomOpened(c, room)
	}
}

// peekSendPartyState tells c what kind of room it is in. Classic rooms and older apps get nothing.
func (s *Server) peekSendPartyState(c *Client, room *Room) {
	defer s.peekSendCrossfade(room, c) // an older app changes it for everyone
	room.mu.RLock()
	kind, shared := room.PeekKind, room.PeekQueue != nil && c.hasFeature(FeaturePeekQueue)
	skipVotes := shared && room.PeekQueue.SkipVotes && c.hasFeature(FeaturePeekSkip)
	room.mu.RUnlock()
	if kind == pb.RoomKind_ROOM_KIND_CLASSIC || !c.hasFeature(FeaturePeekParty) {
		return
	}
	c.sendMessage(s.logger, MsgTypePartyState, &pb.PartyStatePayload{Kind: kind, SharedQueue: shared, SkipVotes: skipVotes})
	if shared {
		s.peekSendQueue(room, c)
		s.peekSendSkipVotes(room, c)
	}
}

// peekKind is for callers that do not hold room.mu.
func (room *Room) peekKind() pb.RoomKind {
	room.mu.RLock()
	defer room.mu.RUnlock()
	return room.PeekKind
}

// peekRequestParty passes a listener's wish for a party on to the host.
func (s *Server) peekRequestParty(c *Client) {
	room := c.currentRoom()
	if room == nil {
		c.sendError(s.logger, "not_in_room", "You are not in a room")
		return
	}
	id, now := c.clientID(), time.Now()
	fail := func(code, message string) {
		room.mu.Unlock()
		c.sendError(s.logger, code, message)
	}
	room.mu.Lock()
	switch {
	case room.Clients[id] != c:
		fail("not_in_room", "You are not in a room")
		return
	case room.PeekKind != pb.RoomKind_ROOM_KIND_LISTEN || room.State.HostID == id:
		fail("not_listening", "Only listeners can ask for a party")
		return
	case room.Host == nil || room.HostDisconnectedAt != nil:
		fail("host_unavailable", "The host is reconnecting")
		return
	case now.Sub(room.PeekPartyAsks[id]) < peekPartyAskInterval:
		fail("rate_limited", "You just asked")
		return
	}
	if room.PeekPartyAsks == nil {
		room.PeekPartyAsks = make(map[string]time.Time)
	}
	room.PeekPartyAsks[id] = now
	host := room.Host
	room.mu.Unlock()
	host.sendMessage(s.logger, MsgTypePartyRequest, &pb.PartyRequestPayload{UserId: id, Username: c.userName()})
}

// peekAnswerPartyRequest turns the host's listening room into a party, or tells the listener who asked that it stays.
func (s *Server) peekAnswerPartyRequest(c *Client, payload []byte) {
	var p pb.AnswerPartyRequestPayload
	if proto.Unmarshal(payload, &p) != nil || (p.UserId == "" && !p.Accept) {
		c.sendError(s.logger, "invalid_payload", "Invalid answer party request payload")
		return
	}
	room := c.currentRoom()
	if room == nil {
		c.sendError(s.logger, "not_in_room", "You are not in a room")
		return
	}
	room.syncMu.Lock() // keeps the new kind in order with people joining
	defer room.syncMu.Unlock()
	room.mu.Lock()
	if room.Host != c || room.PeekKind != pb.RoomKind_ROOM_KIND_LISTEN {
		room.mu.Unlock()
		c.sendError(s.logger, "not_host", "Only the host of a listening room can start the party")
		return
	}
	asker := room.Clients[p.UserId]
	if _, asked := room.PeekPartyAsks[p.UserId]; p.UserId != "" && (!asked || asker == nil) {
		room.mu.Unlock()
		c.sendError(s.logger, "party_request_not_found", "They are not listening any more")
		return
	}
	if !p.Accept {
		room.mu.Unlock()
		asker.sendMessage(s.logger, MsgTypePartyDeclined, &pb.PartyDeclinedPayload{})
		return
	}
	room.PeekKind = pb.RoomKind_ROOM_KIND_PARTY
	room.PeekQueue = peekNewQueue(room.PeekKind, c)
	room.PeekPartyAsks = nil
	members := roomClientsLocked(room)
	room.mu.Unlock()
	for _, member := range members {
		s.peekSendPartyState(member, room)
	}
	s.logger.Info("Listening room became a party", zap.String("room_code", room.Code))
}

// peekAnswerJoin decides about joiner, who is already pending, without asking the host: people the host kicked stay
// out, everyone else gets into a party at once, even while the host is reconnecting. After a kick, someone without a
// friend code could be the kicked person, so the host is asked. Only the host's friends can listen in. It reports
// whether it handled the request.
func (s *Server) peekAnswerJoin(room *Room, joiner *Client) bool {
	code := s.peekCode(joiner)
	room.mu.RLock()
	_, banned := room.PeekBanned[code]
	kicked, kind := room.PeekKicked, room.PeekKind
	room.mu.RUnlock()
	reject := func(reason string) bool {
		// Queued before releasing the affiliation, like every rejection.
		joiner.sendMessage(s.logger, MsgTypeJoinRejected, JoinRejectedPayload{Reason: reason})
		s.removePendingJoin(joiner)
		return true
	}
	if banned {
		return reject("The host removed you from this party")
	}
	switch kind {
	case pb.RoomKind_ROOM_KIND_CLASSIC:
		return false
	case pb.RoomKind_ROOM_KIND_LISTEN:
		store, ok := s.peekReady()
		if !ok || code == "" || !store.areFriends(s.peekHostCode(room), code) {
			return reject("Only friends can listen in")
		}
	default:
		if kicked && code == "" {
			return false
		}
	}
	s.admitJoin(joiner, room, joiner.clientID(), false)
	s.removePendingJoin(joiner) // only still pending when the room filled up in between
	return true
}

// peekBanLocked remembers whom the host kicks: target if connected, otherwise session. In classic rooms the host
// approves everyone anyway. Caller holds room.mu; s.peek.mu is always taken last.
func (s *Server) peekBanLocked(room *Room, target *Client, session *Session) {
	if room.PeekKind == pb.RoomKind_ROOM_KIND_CLASSIC {
		return
	}
	room.PeekKicked = true
	code := ""
	if target != nil {
		code = s.peekCode(target)
	} else if session != nil {
		code = session.PeekCode
	}
	if code == "" || code == s.peekCode(room.Host) { // the host may drop their own second device
		return
	}
	if room.PeekBanned == nil {
		room.PeekBanned = make(map[string]struct{})
	}
	room.PeekBanned[code] = struct{}{}
}

// peekMemberCode is the friend code to remember for c as a member of room; classic rooms do not need it.
func (s *Server) peekMemberCode(room *Room, c *Client) string {
	if room.PeekKind == pb.RoomKind_ROOM_KIND_CLASSIC {
		return ""
	}
	return s.peekCode(c)
}

// peekUnban lets friend back into the room when its host, inviter, invites them again.
func (s *Server) peekUnban(roomCode, inviter, friend string) {
	s.mu.RLock()
	room := s.rooms[roomCode]
	s.mu.RUnlock()
	if room == nil {
		return
	}
	room.mu.Lock()
	defer room.mu.Unlock()
	if room.Host != nil && s.peekCode(room.Host) == inviter {
		delete(room.PeekBanned, friend)
	}
}

// peekMayHost reports whether the host role of room may pass to c. Listening in is about one person, so there it
// never does; a party needs an app that knows parties, and its shared queue and the votes to skip if it has them.
func peekMayHost(room *Room, c *Client) bool {
	switch room.PeekKind {
	case pb.RoomKind_ROOM_KIND_LISTEN:
		return false
	case pb.RoomKind_ROOM_KIND_PARTY:
		q := room.PeekQueue
		return canHostClient(c) && c.hasFeature(FeaturePeekParty) &&
			(q == nil || (c.hasFeature(FeaturePeekQueue) && (!q.SkipVotes || c.hasFeature(FeaturePeekSkip))))
	default:
		return canHostClient(c)
	}
}
