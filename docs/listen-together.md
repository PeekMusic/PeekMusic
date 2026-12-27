# Listen Together

## Protocol

Coordinate schema changes upstream. Do not modify `metroproto` here. Keep these representations synchronized:

1. `.proto` definitions in `metroproto/`.
2. JVM generation in `listenTogetherProto`.
3. Shared models and validation in `shared/src/commonMain/kotlin/com/metrolist/shared/listentogether/network/Protocol.kt`.
4. JVM `MessageCodec.kt` and common `PortableMessageCodec.kt`.

Import shared network models rather than generated JVM types. Native targets use the hand-written portable codec. It rejects more than 16,384 fields per protobuf object. Room-entry state must have matching room identifiers.

Both codecs reject negative playback positions, revisions outside the shared signed range and non-finite or out-of-range volume values before applying server state. Clock samples reject server processing times longer than the observed round trip, and position projection saturates before clamping to the track duration.

`ProtocolFeatures.supported` advertises capabilities; the server returns the enabled subset. Older servers enable none. Preserve that path.

| Capability | Contract |
| --- | --- |
| `request_id` | Correlate responses. Log automatic-traffic errors without clearing rooms or showing user errors. Retry `sync_rate_limited` after a second; report `queue_too_large`. |
| `origin_tag` | Ignore echoed host edits that would revert newer state. |
| `host_sequence` | Prevent old observations from overriding a seek. |
| `drift_report` | Supply timeline correction. |
| `desync_canary` | Request full state for track/queue hash disagreement. |
| `server_restarting` | Retain playback and reconnect after the announced delay plus jitter without spending a failure attempt. |
| `replace_queue` | Replace complete queue state, including empty queues. |
| `track_revision` | Acknowledge track changes. |
| `suggestion_ack` | Track guest suggestion IDs and confirmation. |

Encode on `Dispatchers.Default` in send order, capturing negotiated compression. Decode sequentially off the caller dispatcher. Discard results after a connection-generation change before updating room or playback state.

Empty legacy pongs confirm transport liveness without calibrating the clock. Host queue imports wait for the track prepared by the platform after filtering and audio counterpart selection; failed preparation keeps the import available for retry. Guests still require the host's exact track. Cancel stops the job belonging to the displayed pending import. Dismissing a newer import leaves an earlier import running.

## Host transfer

The host can tap or long-press a connected guest and choose **Transfer host**. Both clients keep their roles until the server sends `host_changed`. If the guest leaves first, the host stays in the room even on servers without `request_id`.

The new host loads the room track and syncs playback even when paused. A transfer keeps the current position. If loading fails, Retry and reconnect both try the room track again. If the new host chooses another song during the transfer, that choice survives a reconnect as host of the same room. Idle rooms stay idle until the new host starts playback.

## Queue and recovery

Retain the committed queue and station metadata until room audio preparation succeeds. Prepare remote queues paused. Guests resume after synchronization; host imports explicitly start playback. Failed or canceled loads preserve committed state. Recovery stays paused even if the host sends play. Empty sync snapshots cancel pending loads and pause without discarding the loaded track. A confirmed idle room with an empty queue clears upcoming entries and, when no track is loaded, the saved Android queue.

Read the player's queue snapshot and current occurrence for publication. Hosts publish at most 1,000 upcoming tracks within metroserver's 200 KiB queue estimate, so every snapshot fits the 256 KiB envelope; later tracks stay in the host's local queue. Serialize server updates with host publication and preserve unpublished host edits. Preserve duplicate occurrences, canonical upcoming order and empty replacements. Consume legacy host queue acknowledgements once.

Publish host track changes when the player's current song changes. Keep periodic timeline updates. Coalesce newer observations while a publication waits for delivery, and record its result before publishing again. Guests reuse matching tracks from the player queue with the host's metadata before requesting metadata for an unfamiliar track, and still wait for buffer synchronization before playing.

Removing the final host track pauses guests and clears the upcoming queue. The server retains last-track metadata because `change_track` requires a track; clearing it needs an upstream action.

Pending joins can be canceled and resubmitted after reconnect. Keep approval rows until acknowledgement, and failed decisions until retry. With `suggestion_ack`, retry unacknowledged guest sends after authentication; coalesce repeated taps. Guests can resend a submitted suggestion, and the server answers with the pending suggestion's ID, so a lost decision never blocks the track. `duplicate_suggestion` confirms an existing pending send on older servers. Leaving clears unsent suggestions.

Notify hosts of automatic approvals only after confirmation. Rejection, manual decisions, leaving or host-role loss discard pending automatic feedback. Guest volume and mute are local; Sync host volume controls whether host volume overrides them.

Leaving unlocks local playback. Retry after connection exhaustion resumes transport; Leave Room exits it. Reconcile disconnected queue/volume edits before republishing. Changing servers cancels pending requests and clears the old room/session rather than transferring it.

If the server does not answer a tracked ping for 45 seconds, reconnect through the normal retry path and retain the room session. A matching pong confirms transport liveness even when its timing sample is unsuitable for clock calibration.

## PeekParty (PeekMusic)

Rooms and playback sync are the ones described above. `PeekPartyManager` in `shared/.../peek/party/` decides when to open, join and leave them; the server side is in [server/README.md](../server/README.md#room-kinds). Only platforms that pass `peekPartyRooms` and `partyRooms` announce `peek_party_v1` and the features below, currently Android and desktop. A server without it keeps classic rooms: starting a party then creates one, listening in is not offered.

`ListenTogetherManager.peekRoomKind` is `CLASSIC`, `LISTEN` or `PARTY` and changes with every `party_state`. The payloads are encoded in `PeekPartyProtocol.kt`, which `PeekFriendsCodec` adds to both codecs.

**Friends can listen in** is off until the user turns it on. While it is on, the friends connection reports the current song, except while the user appears offline or the music plays on another device through Device Connect. Songs from local files are reported as nothing. The first friend who wants to listen in makes the app open a listening room without asking (`peekSilentRoom`): its notices and errors go to the log only. It closes 30 seconds after the last listener left, when the switch goes off, or when its connection fails for good.

Listening in asks the friend's app and gives up after 30 seconds without a room code. Starting or joining a party leaves a listening room first; leaving a party stays the user's decision. While listening in, the friend's queue is off limits, so suggestions are not sent. The host closing the room arrives as `kicked` and is shown as the end of listening in.

Whoever listens in can ask for a party. When the host agrees, or starts a party on their own, the same room changes its kind and the music keeps playing.

A party started by an app with `peek_party_queue_v1` has a shared queue: `peekPartyQueue` holds the songs people added in the server's order, with their votes. Whatever someone picks in the app goes there through `addToParty`, the host's songs too, so nothing replaces the running song. In the host's app `PeekPartyQueueKeeper` keeps these songs in front of its own upcoming ones before every publication and starts the first one when nothing plays. It settles the next song 15 seconds before the current one ends, or before its crossfade starts (`lock_party_track`), so a late vote never makes the player drop what it prepared. When starting a party, the host picks what plays while nobody has a song waiting: the own queue, a playlist or nothing (`setPartyFiller`). The last two replace the host's upcoming songs, and with nothing the queue does not fill up by itself either. Songs that played while the connection was gone are reported afterwards instead of playing twice. Apps without the feature hear the same order, and what they suggest goes into the shared queue at once.

A party started by an app with `peek_party_skip_v1` lets people vote on skipping the current song (`peekSkipVotes`). The server counts, more than half of the people whose app can vote have to agree, the host included, and the host's app then skips (`skipWhenAgreed`). The host decides alone: "next" skips at once, everywhere in the app. Where nothing comes next, the song ends (`endLastSong`), so the next picked one starts by itself.

When the host pauses, everyone stops. A guest in a party or listening in pauses only their own device: `PeekOwnPause` wraps the player and keeps it still, apart from loading the next songs, until **Back to live** (`playHere`) asks the server for the current state. Classic rooms still offer mute instead. Only the host can seek. When the host leaves, the party goes on and the new host gets a note (`peekHostNote`); a pause of their own ends then, because it would stop everyone.

In a party, and while listening in, guests on Android and desktop prepare the next song like the host does. When `change_track` names that song, `startPreloadedSong` starts it at once at the host's position; any other song loads as described above. A player needs a moment until it is heard, so `PeekStartSync` lets it aim ahead of the host and learns from every start by how much. For 15 seconds after a start, small differences are corrected faster than in the middle of a song. Starting again after a pause aims ahead the same way.

With `peek_party_crossfade_v1` everyone uses the host's crossfade (`peekCrossfadeMs`). The host's player fades as usual and publishes the next song when the fade starts, and a guest whose current song has about that much left starts its own fade then (`startFromRemote` in `AndroidQueueTransitions` and `DesktopQueueTransitions`). The server turns the crossfade off for everyone while someone with an app that cannot do this is connected, because that person would miss the end of every song. In classic rooms nobody crossfades.

A party plays songs, not music videos: switching to one replaces the track for everyone and ends a running vote. `hidesMusicVideo` in `AndroidListenTogetherManager` and in the desktop's `ListenTogetherState` hides the switch, a video that plays when a party starts turns back into its song, and later songs start without video. The user's own choice is kept for the time after the party. Listening in and classic rooms are unchanged.

With `peek_party_reactions_v1` people in a party send one of four reactions (`react`). They show over the player for a moment, next to the sender's name, and are gone after that. `PeekPartyBar` opens the row of buttons.

While someone is in a party, `PeekPartyBar` at the top of the player shows who is there and whose song plays, or the votes to skip, a pause or the note for a new host, and opens the people, the reactions and the search for a song. `PeekPartyControls` replaces the player's own buttons in every player style: back, for the host only, pause, and skip or vote to skip.

`LocalPeekParty` switches the screens over. Where it is set and the server knows `peek_party_v1`, `PeekPartyStartPage` replaces the create and join form; listening in stays on that page, a party opens the room screen. The official server counts as supported until it answers, any other only after it did. Invitations join at once and only once; in a party the user is asked before leaving it. `PeekPlayerListening` shows above every player layout who listens in, and `PeekPartyGlobalEvents` asks for a party anywhere in the app. In the background that question is a notification.

## Integration setting

Custom server addresses require `wss://` for public hosts. LAN IP addresses and loopback hosts also accept `ws://` after a warning and explicit confirmation when adding or selecting the server. Plain WebSockets expose room credentials and playback controls to anyone who can inspect or change the network traffic, so use them only on trusted networks. Canceling the warning preserves the entered address. Desktop legacy import preserves custom server entries but does not automatically select an unencrypted server. Invalid addresses keep the add-server dialog open and show an error.

Custom servers have an Edit server details action for a local name and maintainer. Editing these labels leaves the URL, connection and remote server metadata unchanged. Removing the server also removes its saved labels.

The master switch defaults on. Disabling it disconnects, cancels requests/retries and clears the saved room session. It blocks creation, joining, restore and invitation entry. Re-enabling does not rejoin. The Integrations setting remains available.

Server connections open when creating or joining a room, or recovering a saved room session. Opening Listen Together or its settings does not connect. Rejected joins, terminal room errors and kicks close the idle connection and stop pings and retries. Changing servers disconnects and waits for a new Create or Join action. Active rooms retain automatic reconnection.

Settings and server management require the switch but not a username. Creating or joining requires a username. Every platform sets one from the account, or a stand-in, before the first room. If the user clears it, PeekParty asks for one (`PeekPartyManager.nameRequest`) and then goes on with what they wanted to do. Guest preferences do not change the active host's moderation rules. On Android, guest-lock reads must not construct the manager; [playback binding](android-startup.md#service-binding) happens on demand.

## Invitation links

Room invitations use `https://metrolist.cc/listen?code=<code>` or `https://metrolist.cc/party?r=<code>`. Media share and copy actions use `https://music.youtube.com` through `ShareUrls`. With **Song links** set to song.link in Content settings, song shares use `https://song.link/y/<videoId>`; timestamped links, podcast episodes and Show in YouTube Music keep YouTube Music URLs. Loopback and Workers preview hosts do not open media or room invitations.

Android video start positions are read from the normalized media target, including timestamps inside Metrolist `/open?url=` wrappers. A wrapper-level timestamp does not override the target. Direct Metrolist `/watch` links retain `#t=` fragments.

Android and iOS validate eight-character room codes in HTTPS invitations and `metrolist://listen-together/<code>`. Android also accepts shared text. Active-room changes require confirmation; dismissing keeps the current room. Invitations prefill the join form.

Packaged Windows launches register `metrolist://` per user and forward URLs to an existing instance. Both `metrolist://listen?code=ABCDEFGH` and `metrolist://listen-together/ABCDEFGH` reach the invitation handler. Development runs do not register. Relaunch after moving a portable directory to update its path. Installer registration and uninstall cleanup need companion MetrolistManager support.

HTTPS handoff requires a website link to the custom scheme. iOS entitlements request `applinks:metrolist.cc`; delivery also requires the domain's Apple App Site Association document and a matching signing-team application identifier/provisioning profile. Independently re-signed IPAs are not automatically covered. Test cold and running-app delivery on native platforms.
