# PeekParty server (PeekMusic)

This is upstream [metroserver](https://github.com/MetrolistGroup/metroserver) with PeekMusic's friends system on
top. It runs at `wss://listen.peekmusic.org/ws` (see `website/README.md` for the Caddy block).

## What PeekMusic adds

- `peekproto/peek_friends.proto`: friend payloads, separate from upstream's `metroproto/listentogether.proto`
  (vendored from metroproto at the commit the app's submodule uses). The 1.3.0 field numbers must not change.
- `internal/server/peek_friends*.go`: accounts (a random app token, stored only as its SHA-256), friend codes,
  friend requests, presence, party invites and account deletion.
- `peekproto/peek_party.proto` and `internal/server/peek_party.go`: room kinds and kicked people, see below.
- `internal/server/peek_listen.go`: what friends play and listening in, see below.
- `internal/server/peek_queue.go`: the shared queue of a party, see below.
- Upstream code only calls into these files from places marked `PeekMusic:`.
- `authenticate` with `presence_only`: the party connection signs in so friends see which party you are in, but
  gets no friend messages; the app keeps a separate friends connection for those.
- Feature `peek_friends_v2`: clients that announce it get friend requests, invites and deletion. Apps without it
  (PeekMusic 1.3.0) keep working: adding them befriends at once, as before, because they cannot accept requests.

### Room kinds

Apps with the feature `peek_party_v1` create rooms with `create_party_room` and a kind. The server answers with
`room_created` and sends `party_state` with the kind after `room_created`, `join_approved` and `reconnected`.

| Kind | Joining by code or link | Suggestions | When the host leaves |
|---|---|---|---|
| Classic (`create_room`: Metrolist, PeekMusic up to 2.6.0) | the host approves | the host approves | passes to any app that may host |
| Listen | friends of the host at once, nobody else | refused (`suggestions_disabled`) | the room closes |
| Party | at once, even while the host reconnects (exception: [kicked people](#kicked-people)) | the host approves, or straight into the [shared queue](#shared-queue) | passes only to apps with `peek_party_v1`, and `peek_party_queue_v1` with a shared queue, `peek_party_skip_v1` with [votes to skip](#votes-to-skip) |

Older apps can join every kind and get no `party_state`. Friends do not see listening rooms as a party.

### Kicked people

Party and listening rooms remember the friend code of everyone the host kicks, stored with the room. They are
rejected with `join_rejected` until the host invites them to the party again. Someone who reports no friend code cannot be
recognised, so after the first kick in a party the host approves people without one. A new friends account gets around the ban.

### Listening in

Unless noted, this runs on the friends connection. It needs `peek_party_v1`. What people play is kept in memory only;
a listening room is stored like any other room until it closes.

- `listening_status` (app): what the user plays, sent only while they let friends listen in. `allowed = false` or no
  track clears it.
- `friends_listening` (server): what friends play, after `friends_status` and then at most every two seconds for
  friends that changed. `can_listen` is false while the friend is in a party or listens in on someone.
- `request_listen` (app): listen in on a friend. If the friend has no listening room yet, their app gets
  `listen_request` and opens one with `create_party_room`. The server then sends `listen_ready` with the code to join.
  An empty code means it is not possible right now. No answer within 30 seconds means the friend's app did not react.
- `request_party` (listener, on the party connection): ask the host to make it a party. The host gets `party_request`
  and answers with `answer_party_request`. If they agree, the same room becomes a party for everyone in it and all get
  `party_state`; otherwise the listener gets `party_declined`. The host can also start the party without being asked.

### Shared queue

A party has a shared queue if the app that started it has the feature `peek_party_queue_v1`; `party_state` says so with
`shared_queue`. The server keeps the songs and their order, and stores them with the room. The host's app plays them
before its own queue and publishes the result with `sync_queue` as always, so older apps follow without knowing.

- `add_party_track`, `vote_party_track`, `remove_party_track` (own songs, the host any) from everyone;
  `lock_party_track` from the host shortly before the current song ends, so votes no longer move the next one.
- `party_queue` (server): the whole queue in playing order, after `party_state` and on every change. Most votes first.
  With equal votes people take turns: whoever has waited longest for one of their songs is next.
- Adding a song counts as a vote for it, and adding one that is already there only as a vote. 20 songs per person, 200 in
  all, 60 changes per person and minute.
- `change_track` to a queued song takes it out of the queue and marks the track with `suggested_by`. When the song plays
  under another ID, the host sends `remove_party_track` with `played` instead.
- Suggestions from apps without the feature go straight into the queue and are approved at once. These apps cannot vote.
- The songs of someone who leaves stay, their votes go. Kicking someone removes their songs too.

### Votes to skip

If the app that started a party with a shared queue also has `peek_party_skip_v1`, skipping needs a vote; `party_state`
says so with `skip_votes`. More than half of the people have to agree. Only people who are connected with an app that has
the feature count. The host can always skip: the server takes any `change_track` from the host.

- `vote_skip` (app): for or against skipping the current song. It names the song, so a late vote never hits the next one.
- `skip_votes` (server): who voted and how many votes are needed, on every change, also when someone comes or goes. With
  enough votes the host's app skips and sends `change_track`, which clears the votes. They are not stored.

### Crossfade

With `peek_party_crossfade_v1` everyone in a party, or listening in, changes songs the way the host does. The host sends
`change_track` when the fade starts, so an app without the feature would miss the end of every song. As long as someone
with such an app is connected, nobody crossfades.

- `set_crossfade` (host's app): how long the host's songs overlap, 0 for not at all, at most 30 seconds. It ends with the
  host role and is not stored, so every new host and every reconnected host sends it.
- `crossfade` (server): how long songs overlap right now. Sent on every change, and to newcomers unless it is 0.

### Reactions

With `peek_party_reactions_v1`, in parties only: `react` (app) becomes `reaction` (server) for everyone else, with the user
ID and one of five reactions. After 5 in a row one every 600 ms gets through, the rest is dropped without an error.
Reactions are neither stored nor logged.

### Friends messages

Message types: `authenticate`, `add_friend`, `remove_friend` (also withdraws or declines a request), `decline_invite`,
`accept_friend_request`, `decline_friend_request`, `invite_friend`, `delete_friend_account` from the app;
`auth_success`, `friends_status`, `friend_presence_update`, `friend_added`, `friend_removed`, `friend_request`,
`friend_invite`, `friend_invite_declined`, `friend_account_deleted` from the server.

## Updating from upstream

Copy the new upstream files over, keep the parts marked `PeekMusic:`, run `go test -race ./...`.
The import commit `chore(server): import upstream metroserver` shows the untouched upstream state.

## Deploy

```sh
rsync -a --delete --exclude data --exclude ua_policy.json --exclude docker-compose.yml \
  server/ peekmusic:/opt/metroserver/
ssh peekmusic 'cd /opt/metroserver && docker compose up -d --build'
```

`docker-compose.yml` on the server keeps the port on 127.0.0.1, `data/` holds the bbolt database, and logs go to
journald (14 days, as the privacy policy says).

---

# Upstream: Metroserver

[![codecov](https://codecov.io/gh/MetrolistGroup/metroserver/graph/badge.svg)](https://codecov.io/gh/MetrolistGroup/metroserver)

A high performance Go WebSocket server for Metrolist's "Listen Together" feature.
Utilizes protobuf and gzip compression for fast and efficient communication between clients.

# Quickstart

## Locally
You need to install go, protobuf, and protoc-gen-go

```bash
git clone https://github.com/MetrolistGroup/metroserver
cd metroserver

# Generate protobuf files (required first time)
./scripts/generate_proto.sh

# Download dependencies
go mod download

# Build the server
go build -o metroserver ./cmd/metroserver

# Run on default port 8080
./metroserver

# Run on custom port
PORT=9000 ./metroserver

# Run with a User-Agent policy and the protected User-Agent report
cp ua_policy.example.json ua_policy.json
UA_POLICY_FILE=./ua_policy.json UA_ADMIN_TOKEN='replace-me' ./metroserver

# Read persistent connection counts
curl -H 'Authorization: Bearer replace-me' http://localhost:8080/uas
```

## Configuration

`PORT` sets the HTTP/WebSocket port. It defaults to `8080`.

`UA_POLICY_FILE` points at a JSON User-Agent policy. Every client gets normal
service unless a rule names it: `block` refuses the connection, `advert` replaces
the queue title with an ad, and `rickroll` does that and slips Never Gonna Give
You Up into the queue. Only normal-service clients can host. The `allow` list is
accepted for older policy files and has no effect. Send `SIGHUP` to reload the
policy for new connections. See `ua_policy.example.json`.

`DATABASE_FILE` sets the shared bbolt database path and defaults to
`metroserver.db` (`/app/data/metroserver.db` in the Docker image). Rooms and
reconnect tokens are written to it every two seconds, so a crash loses at most
that much; it also stores connection counts for up to 10,000 distinct, sanitized
User-Agent values. `UA_ADMIN_TOKEN` enables
`/uas`; send it as a bearer token to read the counts. Without the token, `/uas`
is not exposed. The database is created with `0600` permissions.

## Protocol features

Clients list optional features in `client_capabilities.features`; the server
answers with the subset it enabled. Older clients that send none keep the
original behaviour.

| Feature | Effect |
|---|---|
| `request_id` | Envelope `request_id` is echoed on replies and errors; silent commands get an `ack`; throttled `request_sync` returns `sync_rate_limited`. |
| `origin_tag` | `sync_playback.origin_user_id` names the user whose action caused it. |
| `drift_report` | Positions reported in `ping` come back as `pong.drift_ms`. |
| `desync_canary` | A `ping.state_hash` mismatch sets `pong.state_mismatch` and triggers a `sync_state`. |
| `server_restarting` | `server_restarting` arrives before a graceful shutdown (close code 1012). |
| `suggestion_ack` | Guests receive `suggestion_submitted` with their suggestion ID. |
| `replace_queue` | `change_track` with `replace_queue` replaces the queue even when empty. |
| `host_sequence` | Play/pause/seek with an older `host_sequence` are rejected as `stale_action`. |
| `track_revision` | `buffer_ready.track_revision` must match the latest `change_track`. |
| `update_track` | `update_track` corrects current-track metadata without restarting it. |

A host that stays disconnected for 30 seconds is replaced by the connected
listener with the lowest round trip; the original host takes the room back if
they reconnect within the 15-minute grace period.

## Project Structure

- `cmd/metroserver` contains the executable entrypoint.
- `internal/server` contains server behavior and tests.
- `metroproto` contains the protobuf schema submodule.
- `proto` contains generated Go protobuf code.
- `scripts` contains development and generation scripts.

## Docker

```bash
# Clone the repository
git clone https://github.com/MetrolistGroup/metroserver
cd metroserver

# Build locally
docker build -t MetrolistGroup:latest .

# Run on port 8080
docker run -d \
  -p 8080:8080 \
  -e PORT=8080 \
  --name metroserver \
  metroserver:latest

# Run on custom port with a User-Agent policy
docker run -d \
  -p 9000:9000 \
  -e PORT=9000 \
  -e UA_POLICY_FILE=/config/ua_policy.json \
  -e DATABASE_FILE=/app/data/metroserver.db \
  -e UA_ADMIN_TOKEN="$UA_ADMIN_TOKEN" \
  -v "$PWD/ua_policy.example.json:/config/ua_policy.json:ro" \
  -v metroserver-data:/app/data \
  --name metroserver \
  metroserver:latest
```

## Docker Compose

```yaml
---
services:
  metroserver:
    image: ghcr.io/MetrolistGroup/metroserver:latest
    ports:
      - "8080:8080"
    environment:
      - PORT=8080
      - UA_POLICY_FILE=/config/ua_policy.json
      - DATABASE_FILE=/app/data/metroserver.db
      - UA_ADMIN_TOKEN=${UA_ADMIN_TOKEN}
    volumes:
      - ./ua_policy.example.json:/config/ua_policy.json:ro
      - user-agent-data:/app/data
    healthcheck:
      test:
        [
          "CMD",
          "wget",
          "--no-verbose",
          "--tries=1",
          "--spider",
          "http://localhost:8080/health",
        ]
      interval: 30s
      timeout: 3s
      retries: 3
      start_period: 5s
    restart: unless-stopped
    # Graceful shutdown drains clients and saves state within 10 seconds.
    stop_grace_period: 15s

volumes:
  user-agent-data:
```
