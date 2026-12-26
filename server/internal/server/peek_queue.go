// PeekMusic: the shared queue of a PeekParty. The server keeps the songs people add with their votes and decides the
// order; the host's app puts them in front of its own queue and publishes the result as always, so older apps follow
// without knowing about it.

package server

import (
	"fmt"
	"maps"
	"slices"
	"time"

	pb "github.com/MetrolistGroup/metroserver/proto/peek"
	"go.uber.org/zap"
	"google.golang.org/protobuf/proto"
)

const (
	MsgTypePartyQueue       = "party_queue"
	MsgTypeAddPartyTrack    = "add_party_track"
	MsgTypeVotePartyTrack   = "vote_party_track"
	MsgTypeRemovePartyTrack = "remove_party_track"
	MsgTypeLockPartyTrack   = "lock_party_track"
	FeaturePeekQueue        = "peek_party_queue_v1"
	peekQueueMax            = 200
	peekQueueMaxPerUser     = 20
	peekQueueMaxBytes       = 100 * 1024 // leaves room for the host's own queue in MaxQueueBytes
	peekQueueChangesPerMin  = 60         // per person, every change goes out to everyone
)

type peekQueueEntry struct {
	ID       string    `json:"id"`
	Track    TrackInfo `json:"track"`
	UserID   string    `json:"user_id"`
	Username string    `json:"username"`
	Votes    []string  `json:"votes,omitempty"`
}

// peekQueue is guarded by Room.mu. Entries stay in the order they were added; ordered decides what plays when.
type peekQueue struct {
	Entries []*peekQueueEntry `json:"entries,omitempty"`
	Next    string            `json:"next,omitempty"`  // entry settled as the next one
	Seq     int64             `json:"seq,omitempty"`   // last entry ID
	Turn    int64             `json:"turn,omitempty"`  // songs played so far
	Turns   map[string]int64  `json:"turns,omitempty"` // Turn when a song of this person last played
	// SkipVotes: skipping needs a vote (peek_skip.go). It lasts for one song, so the votes are not stored.
	SkipVotes bool `json:"skip_votes,omitempty"`
	skip      []string
	skipSent  string // what everyone was told last, "" = no votes
	changes   map[string][]time.Time
}

// peekNewQueue returns the queue for a new party of host, or nil when their app cannot play one.
func peekNewQueue(kind pb.RoomKind, host *Client) *peekQueue {
	if kind != pb.RoomKind_ROOM_KIND_PARTY || !host.hasFeature(FeaturePeekQueue) {
		return nil
	}
	return &peekQueue{SkipVotes: host.hasFeature(FeaturePeekSkip)}
}

// clone is a copy the state flusher can encode without the room lock.
func (q *peekQueue) clone() *peekQueue {
	if q == nil {
		return nil
	}
	c := &peekQueue{Next: q.Next, Seq: q.Seq, Turn: q.Turn, Turns: maps.Clone(q.Turns), SkipVotes: q.SkipVotes}
	for _, e := range q.Entries {
		entry := *e
		entry.Votes = slices.Clone(e.Votes)
		c.Entries = append(c.Entries, &entry)
	}
	return c
}

// ordered returns the entries as they will play: the one settled as next, then most votes first. With equal votes
// people take turns, starting with whoever has waited longest for a song of theirs, so nobody fills the queue alone.
func (q *peekQueue) ordered() []*peekQueueEntry {
	left := slices.Clone(q.Entries)
	order := make([]*peekQueueEntry, 0, len(left))
	turn, turns := q.Turn, maps.Clone(q.Turns)
	if turns == nil {
		turns = map[string]int64{}
	}
	take := func(i int) {
		e := left[i]
		left = slices.Delete(left, i, i+1)
		turn++
		turns[e.UserID] = turn
		order = append(order, e)
	}
	if i := q.index(q.Next); i >= 0 {
		take(i)
	}
	for len(left) > 0 {
		best := 0
		for i, e := range left {
			b := left[best]
			if len(e.Votes) > len(b.Votes) || (len(e.Votes) == len(b.Votes) && turns[e.UserID] < turns[b.UserID]) {
				best = i
			}
		}
		take(best)
	}
	return order
}

func (q *peekQueue) index(entryID string) int {
	return slices.IndexFunc(q.Entries, func(e *peekQueueEntry) bool { return e.ID == entryID })
}

func (q *peekQueue) indexTrack(trackID string) int {
	return slices.IndexFunc(q.Entries, func(e *peekQueueEntry) bool { return e.Track.ID == trackID })
}

func (q *peekQueue) remove(i int) {
	if q.Entries[i].ID == q.Next {
		q.Next = ""
	}
	q.Entries = slices.Delete(q.Entries, i, i+1)
}

// played removes an entry and puts its person at the end of the line.
func (q *peekQueue) played(i int) {
	if q.Turns == nil {
		q.Turns = map[string]int64{}
	}
	q.Turn++
	q.Turns[q.Entries[i].UserID] = q.Turn // also after they left, their other songs still wait their turn
	q.remove(i)
}

// vote reports whether it changed anything.
func (e *peekQueueEntry) vote(userID string, vote bool) bool {
	i := slices.Index(e.Votes, userID)
	if (i >= 0) == vote {
		return false
	}
	if vote {
		e.Votes = append(e.Votes, userID)
	} else {
		e.Votes = slices.Delete(e.Votes, i, i+1)
	}
	return true
}

// addLocked adds track with its first vote. It returns an error code and message, or "".
func (q *peekQueue) addLocked(room *Room, userID, username string, track TrackInfo) (code, message string) {
	if room.State.CurrentTrack != nil && room.State.CurrentTrack.ID == track.ID {
		return "duplicate_track", "This track is playing right now"
	}
	mine, tracks := 0, make([]TrackInfo, 0, len(q.Entries)+1)
	for _, e := range q.Entries {
		if e.UserID == userID {
			mine++
		}
		tracks = append(tracks, e.Track)
	}
	if mine >= peekQueueMaxPerUser {
		return "too_many_tracks", "You have too many tracks in the party queue"
	}
	track.SuggestedBy = username
	if len(q.Entries) >= peekQueueMax || queueWireSize(append(tracks, track)) > peekQueueMaxBytes {
		return "party_queue_full", "The party queue is full"
	}
	q.Seq++
	q.Entries = append(q.Entries, &peekQueueEntry{
		ID: fmt.Sprintf("pq_%d", q.Seq), Track: track, UserID: userID, Username: username, Votes: []string{userID},
	})
	return "", ""
}

// peekQueueCommand runs change for c in its party and sends everyone the new queue if it reports one. change runs with
// room.mu held and may return an error for c, also together with a change.
func (s *Server) peekQueueCommand(c *Client, change func(room *Room, q *peekQueue) (changed bool, code, message string)) {
	room := c.currentRoom()
	if room == nil {
		c.sendError(s.logger, "not_in_room", "You are not in a room")
		return
	}
	room.syncMu.Lock() // keeps queues in order with each other and with playback
	defer room.syncMu.Unlock()
	room.mu.Lock()
	id, q := c.clientID(), room.PeekQueue
	changed, code, message := false, "", ""
	switch {
	case room.Clients[id] != c:
		code, message = "not_in_room", "You are not in a room"
	case q == nil || !c.hasFeature(FeaturePeekQueue):
		code, message = "no_party_queue", "This room has no shared queue"
	case !q.allow(id):
		code, message = "rate_limited", "Too many changes, try again in a minute"
	default:
		changed, code, message = change(room, q)
	}
	room.mu.Unlock()
	if changed {
		s.peekSendQueue(room)
	}
	s.peekSendSkipVotes(room)
	if code != "" {
		c.sendError(s.logger, code, message)
	}
}

func (q *peekQueue) allow(userID string) bool {
	if q.changes == nil {
		q.changes = map[string][]time.Time{}
	}
	kept, ok := allowRate(q.changes[userID], peekQueueChangesPerMin, time.Now())
	q.changes[userID] = kept
	return ok
}

func (s *Server) peekAddPartyTrack(c *Client, payload []byte) {
	var p pb.AddPartyTrackPayload
	if proto.Unmarshal(payload, &p) != nil || len(p.Tracks) == 0 {
		c.sendError(s.logger, "invalid_payload", "Invalid add party track payload")
		return
	}
	s.peekQueueCommand(c, func(room *Room, q *peekQueue) (changed bool, code, message string) {
		id, name := c.clientID(), c.userName()
		for _, t := range p.Tracks[:min(len(p.Tracks), peekQueueMax)] {
			track := TrackInfo{
				ID: t.GetId(), Title: t.GetTitle(), Artist: t.GetArtist(), Album: t.GetAlbum(),
				Duration: t.GetDuration(), Thumbnail: t.GetThumbnail(),
			}
			if !sanitizeTrackInfo(&track) {
				code, message = "invalid_track_info", "Track must have ID and title"
				continue
			}
			if i := q.indexTrack(track.ID); i >= 0 {
				changed = q.Entries[i].vote(id, true) || changed
				continue
			}
			if failed, why := q.addLocked(room, id, name, track); failed != "" {
				code, message = failed, why
				continue
			}
			changed = true
		}
		return changed, code, message
	})
}

func (s *Server) peekVotePartyTrack(c *Client, payload []byte) {
	var p pb.VotePartyTrackPayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid vote party track payload")
		return
	}
	s.peekQueueCommand(c, func(_ *Room, q *peekQueue) (bool, string, string) {
		i := q.index(p.EntryId)
		if i < 0 {
			return false, "entry_not_found", "This track is no longer in the queue"
		}
		return q.Entries[i].vote(c.clientID(), p.Vote), "", ""
	})
}

func (s *Server) peekRemovePartyTrack(c *Client, payload []byte) {
	var p pb.RemovePartyTrackPayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid remove party track payload")
		return
	}
	s.peekQueueCommand(c, func(room *Room, q *peekQueue) (bool, string, string) {
		i := q.index(p.EntryId)
		if i < 0 {
			return false, "entry_not_found", "This track is no longer in the queue"
		}
		if (p.Played || q.Entries[i].UserID != c.clientID()) && room.Host != c {
			return false, "not_allowed", "Only the host can remove tracks of others"
		}
		if p.Played {
			q.played(i)
		} else {
			q.remove(i)
		}
		return true, "", ""
	})
}

func (s *Server) peekLockPartyTrack(c *Client, payload []byte) {
	var p pb.LockPartyTrackPayload
	if proto.Unmarshal(payload, &p) != nil {
		c.sendError(s.logger, "invalid_payload", "Invalid lock party track payload")
		return
	}
	s.peekQueueCommand(c, func(room *Room, q *peekQueue) (bool, string, string) {
		if room.Host != c {
			return false, "not_host", "Only the host can do this"
		}
		if q.index(p.EntryId) < 0 {
			return false, "entry_not_found", "This track is no longer in the queue"
		}
		changed := q.Next != p.EntryId
		q.Next = p.EntryId
		return changed, "", ""
	})
}

// peekSuggest takes a suggestion from an app without the shared queue. It needs no approval, so the app hears at once
// that it was accepted. The room has a shared queue, which it never loses.
func (s *Server) peekSuggest(c *Client, room *Room, track *TrackInfo) {
	room.syncMu.Lock()
	defer room.syncMu.Unlock()
	room.mu.Lock()
	id, q := c.clientID(), room.PeekQueue
	code, message := "", ""
	switch {
	case room.Clients[id] != c:
		code, message = "not_in_room", "You are not in a room"
	case !q.allow(id):
		code, message = "rate_limited", "Too many suggestions, try again in a minute"
	case q.indexTrack(track.ID) >= 0: // no vote: these apps cannot take it back
		code, message = "duplicate_suggestion", "This track is already in the party queue"
	default:
		code, message = q.addLocked(room, id, c.userName(), *track)
	}
	entryID := fmt.Sprintf("pq_%d", q.Seq)
	room.mu.Unlock()
	if code != "" {
		c.sendError(s.logger, code, message)
		return
	}
	if c.hasFeature(FeatureSuggestionAck) {
		c.reply(s.logger, MsgTypeSuggestionSubmitted, SuggestionSubmittedPayload{SuggestionID: entryID, TrackInfo: cloneTrackInfo(track)})
	}
	c.sendMessage(s.logger, MsgTypeSuggestionApproved, SuggestionApprovedPayload{SuggestionID: entryID, TrackInfo: cloneTrackInfo(track)})
	s.peekSendQueue(room)
	s.logger.Info("Suggestion added to the party queue",
		zap.String("room_code", room.Code), zap.String("from_user", c.userName()), zap.String("track_id", track.ID))
}

// peekTrackStartedLocked takes a song out of the shared queue when the host starts it, and notes whose it was. It
// reports whether the queue changed. Votes to skip were for the song before. Caller holds room.mu.
func peekTrackStartedLocked(room *Room, track *TrackInfo) bool {
	q := room.PeekQueue
	if q == nil {
		return false
	}
	q.skip = nil
	i := q.indexTrack(track.ID)
	if i < 0 {
		return false
	}
	track.SuggestedBy = q.Entries[i].Username
	q.played(i)
	return true
}

// peekQueueMemberGoneLocked forgets the votes of someone who left. Their songs stay, unless the host kicked them. It
// reports whether the queue changed. Caller holds room.mu.
func peekQueueMemberGoneLocked(room *Room, userID string, kicked bool) bool {
	q := room.PeekQueue
	if q == nil {
		return false
	}
	delete(q.changes, userID)
	changed := false
	for i := len(q.Entries) - 1; i >= 0; i-- {
		if kicked && q.Entries[i].UserID == userID {
			q.remove(i)
			changed = true
			continue
		}
		changed = q.Entries[i].vote(userID, false) || changed
	}
	return changed
}

// peekSendQueue sends the shared queue to the given clients, or to everyone in room. Call without room.mu, while
// holding room.syncMu if others may change the queue.
func (s *Server) peekSendQueue(room *Room, clients ...*Client) {
	room.mu.RLock()
	if room.PeekQueue == nil {
		room.mu.RUnlock()
		return
	}
	if len(clients) == 0 {
		clients = roomClientsLocked(room)
	}
	q := room.PeekQueue.clone()
	room.mu.RUnlock()

	order := q.ordered()
	payload := &pb.PartyQueuePayload{NextId: q.Next, Entries: make([]*pb.PartyQueueEntry, len(order))}
	for i, e := range order {
		payload.Entries[i] = &pb.PartyQueueEntry{
			Id: e.ID,
			Track: &pb.PartyTrack{
				Id: e.Track.ID, Title: e.Track.Title, Artist: e.Track.Artist, Album: e.Track.Album,
				Duration: e.Track.Duration, Thumbnail: e.Track.Thumbnail,
			},
			UserId: e.UserID, Username: e.Username, Votes: int32(len(e.Votes)),
		}
	}
	for _, c := range withFeature(clients, FeaturePeekQueue) {
		for i, e := range order {
			payload.Entries[i].Voted = slices.Contains(e.Votes, c.clientID())
		}
		c.sendMessage(s.logger, MsgTypePartyQueue, payload)
	}
}
