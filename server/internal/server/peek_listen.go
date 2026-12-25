// PeekMusic: listening in. People who allow it show friends what they play, and friends can listen without asking:
// the server has the friend's app open a listening room (peek_party.go) and tells whoever waits its code.
// Statuses and requests live in memory only.

package server

import (
	"slices"
	"time"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypeListeningStatus  = "listening_status"
	MsgTypeFriendsListening = "friends_listening"
	MsgTypeRequestListen    = "request_listen"
	MsgTypeListenRequest    = "listen_request"
	MsgTypeListenReady      = "listen_ready"
	peekListensPerMinute    = 20
	peekListenWait          = 30 * time.Second // how long a request waits for the friend's app to open a room
	peekListeningBatch      = 50               // friends per message, keeps it far below the apps' size limit
	peekMaxThumbnailLength  = 1024
)

// peekListening is what one connection reported last.
type peekListening struct {
	track   *pb.ListeningTrack
	playing bool
	updated time.Time
}

func (s *Server) peekListeningStatus(c *Client, payload []byte) {
	if _, _, ok := s.peekRequireCode(c); !ok {
		return
	}
	var p pb.ListeningStatusPayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, peekFriendInvalidPayloadCode, "Invalid listening status payload")
		return
	}
	var status *peekListening
	if p.Allowed && p.Track != nil {
		track := TrackInfo{ID: p.Track.Id, Title: p.Track.Title, Artist: p.Track.Artist}
		if !sanitizeTrackInfo(&track) {
			c.sendError(s.logger, peekFriendInvalidPayloadCode, "Invalid listening status payload")
			return
		}
		thumbnail := p.Track.Thumbnail
		if len(thumbnail) > peekMaxThumbnailLength {
			thumbnail = "" // a cut address would not load
		}
		status = &peekListening{
			track: &pb.ListeningTrack{
				Id: track.ID, Title: track.Title, Artist: track.Artist, Thumbnail: sanitizeString(thumbnail, peekMaxThumbnailLength),
			},
			playing: p.IsPlaying,
			updated: time.Now(),
		}
	}
	// Friends hear about it from the presence loop, which also keeps quick skipping from flooding them.
	s.peek.mu.Lock()
	if pc := s.peek.clients[c]; pc != nil {
		pc.listening = status
	}
	s.peek.mu.Unlock()
}

// peekListeningDevice returns the connection and status that count for code: a playing device first, then the one
// that reported last.
func (s *Server) peekListeningDevice(code string) (*Client, *peekListening) {
	s.peek.mu.Lock()
	defer s.peek.mu.Unlock()
	var device *Client
	var best *peekListening
	for c := range s.peek.byCode[code] {
		pc := s.peek.clients[c]
		if pc == nil || pc.listening == nil {
			continue
		}
		l := pc.listening
		if best == nil || (l.playing && !best.playing) || (l.playing == best.playing && l.updated.After(best.updated)) {
			device, best = c, l
		}
	}
	return device, best
}

// peekListenRoom returns the room code friends of code can listen in on, and whether code is busy in a party or
// listening in on someone.
func (s *Server) peekListenRoom(code string) (roomCode string, busy bool) {
	for _, c := range s.peekConnections(code, true) {
		room := c.currentRoom()
		if room == nil {
			continue
		}
		if room.peekKind() == pb.RoomKind_ROOM_KIND_LISTEN && s.peekHostCode(room) == code {
			roomCode = room.Code
		} else {
			busy = true
		}
	}
	return roomCode, busy
}

// peekHostCode is the friend code of room's host, also while they are reconnecting.
func (s *Server) peekHostCode(room *Room) string {
	room.mu.RLock()
	defer room.mu.RUnlock()
	if room.Host != nil {
		return s.peekCode(room.Host)
	}
	if session := room.DisconnectedUsers[room.State.HostID]; session != nil {
		return session.PeekCode
	}
	return ""
}

func (s *Server) peekFriendListening(code string) *pb.FriendListening {
	info := &pb.FriendListening{FriendCode: code}
	if _, status := s.peekListeningDevice(code); status != nil {
		_, busy := s.peekListenRoom(code)
		info.Track, info.IsPlaying, info.CanListen = status.track, status.playing, !busy
	}
	return info
}

// peekSendListening tells c what its friends are playing.
func (s *Server) peekSendListening(store *peekStore, c *Client, code string) {
	if !c.hasFeature(FeaturePeekParty) {
		return
	}
	list := []*pb.FriendListening{}
	for _, friend := range store.friends(code) {
		if info := s.peekFriendListening(friend); info.Track != nil {
			list = append(list, info)
		}
	}
	for batch := range slices.Chunk(list, peekListeningBatch) {
		c.sendMessage(s.logger, MsgTypeFriendsListening, &pb.FriendsListeningPayload{Friends: batch})
	}
}

// peekSendListeningTo tells one friend, right after they became one.
func (s *Server) peekSendListeningTo(friend, code string) {
	if info := s.peekFriendListening(code); info.Track != nil {
		s.peekSendFriendListening(friend, info)
	}
}

func (s *Server) peekSendFriendListening(friend string, info *pb.FriendListening) {
	for _, c := range s.peekOnline(friend) {
		if c.hasFeature(FeaturePeekParty) {
			c.sendMessage(s.logger, MsgTypeFriendsListening, &pb.FriendsListeningPayload{Friends: []*pb.FriendListening{info}})
		}
	}
}

// peekRefreshListening runs in the presence loop and sends friends what changed for codes, everyone online.
func (s *Server) peekRefreshListening(store *peekStore, codes []string) {
	for _, code := range codes {
		info := s.peekFriendListening(code)
		signature := ""
		if info.Track != nil {
			data, err := proto.MarshalOptions{Deterministic: true}.Marshal(info)
			if err != nil {
				continue
			}
			signature = string(data)
		}
		s.peek.mu.Lock()
		changed := s.peek.shown[code] != signature && len(s.peek.byCode[code]) > 0
		if changed {
			if s.peek.shown == nil {
				s.peek.shown = map[string]string{}
			}
			s.peek.shown[code] = signature
		}
		s.peek.mu.Unlock()
		if !changed {
			continue
		}
		for _, friend := range store.friends(code) {
			s.peekSendFriendListening(friend, info)
		}
	}
}

// peekRequestListen lets c listen in on a friend who allows it, without asking them.
func (s *Server) peekRequestListen(c *Client, payload []byte) {
	store, me, ok := s.peekRequireCode(c)
	if !ok {
		return
	}
	friend, valid := decodeFriendCode(payload)
	if !valid {
		c.sendError(s.logger, peekFriendInvalidPayloadCode, "Invalid friend code")
		return
	}
	refuse := func() {
		c.reply(s.logger, MsgTypeListenReady, &pb.ListenReadyPayload{FriendCode: friend})
	}
	now := time.Now()
	s.peek.mu.Lock()
	allowed := false
	if pc := s.peek.clients[c]; pc != nil {
		pc.listens, allowed = allowRate(pc.listens, peekListensPerMinute, now)
	}
	s.peek.mu.Unlock()
	device, status := s.peekListeningDevice(friend)
	roomCode, busy := s.peekListenRoom(friend)
	if !allowed || status == nil || busy || !device.hasFeature(FeaturePeekParty) || !store.areFriends(me, friend) {
		refuse()
		return
	}
	if roomCode != "" {
		c.reply(s.logger, MsgTypeListenReady, &pb.ListenReadyPayload{FriendCode: friend, RoomCode: roomCode})
		return
	}
	s.peek.mu.Lock()
	if s.peek.waiting == nil {
		s.peek.waiting = map[string]map[*Client]time.Time{}
	}
	if s.peek.waiting[friend] == nil {
		s.peek.waiting[friend] = map[*Client]time.Time{}
	}
	s.peek.waiting[friend][c] = now.Add(peekListenWait)
	s.peek.mu.Unlock()
	if roomCode, _ = s.peekListenRoom(friend); roomCode != "" { // opened for someone else in between
		s.peek.mu.Lock()
		_, unanswered := s.peek.waiting[friend][c]
		delete(s.peek.waiting[friend], c)
		s.peek.mu.Unlock()
		if unanswered {
			c.reply(s.logger, MsgTypeListenReady, &pb.ListenReadyPayload{FriendCode: friend, RoomCode: roomCode})
		}
		return
	}
	device.sendMessage(s.logger, MsgTypeListenRequest, &pb.ListenRequestPayload{FriendCode: me})
}

// peekListenRoomOpened tells everyone who waits for host that they can join now.
func (s *Server) peekListenRoomOpened(host *Client, room *Room) {
	code := s.peekCode(host)
	if code == "" {
		return
	}
	s.peek.mu.Lock()
	waiting := s.peek.waiting[code]
	delete(s.peek.waiting, code)
	s.peek.mu.Unlock()
	now := time.Now()
	for c, until := range waiting {
		if now.Before(until) {
			c.sendMessage(s.logger, MsgTypeListenReady, &pb.ListenReadyPayload{FriendCode: code, RoomCode: room.Code})
		}
	}
}

// peekDropWaiting forgets requests nobody answered and those of closed connections.
func (s *Server) peekDropWaiting(now time.Time) {
	s.peek.mu.Lock()
	defer s.peek.mu.Unlock()
	for code, waiting := range s.peek.waiting {
		for c, until := range waiting {
			if now.After(until) || c.isClosed() {
				delete(waiting, c)
			}
		}
		if len(waiting) == 0 {
			delete(s.peek.waiting, code)
		}
	}
}
