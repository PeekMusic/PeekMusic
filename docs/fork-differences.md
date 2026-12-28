# Differences from Metrolist

PeekMusic is a fork of [Metrolist](https://github.com/MetrolistGroup/Metrolist). This page lists what we do differently, why, and what to do about it when merging upstream. It covers the state after the merge up to `425302ae2` (28 December 2026).

The code is the reference. Search for `PeekMusic:` to find the exact places.

## How we keep differences small

- Our own code goes into new files, mostly in `peek` packages or with a `Peek` prefix. Upstream never touches those, so they merge without conflicts.
- Upstream files are changed in as few lines as possible, marked with a `PeekMusic:` comment that says why.
- Fixed values such as addresses and switched-off features live in `PeekFork.kt`.
- Package names stay `com.metrolist…`. Renaming them would turn every merge into a conflict.
- A PR that adds, changes or removes a difference updates this page.

**On merge** below means:

- **Keep**: our version stays, upstream's change is fitted around it.
- **Adapt**: take upstream's change, then put our small change back in.
- **Upstream**: no change of our own, take upstream's version.

## Identity

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Own app ID, name, icons, links (`peekmusic://`) and data folders | PeekMusic runs next to Metrolist without mixing data | `PeekFork.kt`, `PeekLinks.kt`, `androidApp/build.gradle.kts`, `desktopApp/build.gradle.kts`, `Config.xcconfig`, `AndroidManifest.xml` | Keep. Search new code for `"metrolist/` and `"Metrolist`, otherwise data lands in the wrong folder |
| Own version line `peekVersion` and `versionCode` | Releases are independent of Metrolist's | `gradle.properties`, `androidApp/build.gradle.kts`, `shared/build.gradle.kts`, `ios_version.sh` | Keep. A merge dropped `peekVersion` once, so check it is still there |
| "Metrolist" becomes "PeekMusic" and "Listen Together" becomes "PeekParty" at build time | Upstream's text files stay untouched and merge cleanly | `prepareComposeResourceAliases` in `shared/build.gradle.kts`, `GenerateAndroidStringsTask` in `androidApp/build.gradle.kts` | Keep both in sync. Check new texts that name either |
| Own texts in `peek_strings.xml`, translated on our Crowdin project | `strings.xml` belongs to upstream and its translators | `crowdin.yml`, `peek-crowdin.yml`, `peek_normalize_crowdin.py` | Take `strings.xml` from upstream in every language, keep `peek_strings.xml` |
| Our logo in the Home title, our launcher icon and iOS icon | Same as above | `HomeTitle.kt`, `PeekLogo.kt`, `ic_launcher.xml`, `AppIcon.png` | Keep. Upstream changes its icons now and then |
| One Linux app ID for every build | The window has to match one `.desktop` file | `desktopApp/build.gradle.kts`, `packaging/linux/` | Keep |
| About page shows PeekMusic first, Metrolist's team below | Credits stay with the people who built Metrolist | `PeekAbout.kt`, `AboutContent.kt`, `AboutScreen.kt` | Adapt, keep upstream's credits current |

## Switched off or hidden

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Crash reports | Upstream's Sentry project is not ours. Upstream now reads its address from `SENTRY_DSN`, which we do not set | `PeekFork.CRASH_REPORTING_AVAILABLE`, `CrashReporting.kt` | Keep as a second lock |
| Nightly builds | We publish none | `PeekFork.NIGHTLY_BUILDS_AVAILABLE`, `UpdatesScreen.kt`, `UpdatesSettingsScreen.kt` | Keep |
| Donation dialog | It asks for donations to Metrolist | `PeekFork.SUPPORT_PROMPT_AVAILABLE`, `SupportPrompt.kt` | Keep |
| Refusal to start on Omarchy | It also hits our own Linux desktop | `PeekFork.DESKTOP_BLOCKS_OMARCHY`, desktop `Main.kt` | Keep |
| 37 settings, including the app icon choice and AI translation providers | Fewer switches | `PeekSettingsLayout.hiddenItemIds`. `PeekDefaults.pinHidden` gives most of them a fixed value | Keep. Decide for each new upstream setting: show, hide or move |
| AI disclosure rule and workflow for PRs | Not used here since 7 December 2026 | `AGENTS.md`, `pull_request_template.md`, `pr-ai-disclosure.yml` | Leave upstream's version out |

## Settings and first start

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Pages are grouped like in the old app, two video switches became one choice | Easier to find | `PeekSettingsLayout.kt`, `MetrolistSettingsRegistry.kt` | Keep. New upstream pages need a place |
| Own defaults, written once and never over a value the user chose | Upstream's defaults and tests stay untouched | `PeekDefaults.kt` | Keep. If upstream changes a default, decide whether ours should follow |
| Own feature pages in the introduction on all platforms | Shows what is different here | `PeekOnboarding*.kt`, `OnboardingContent.kt`, `EditorialOnboarding.kt`, `DesktopOnboarding.kt`, `IosOnboarding.kt` | Adapt |
| Settings and data of PeekMusic 1.x are taken over | Updates from the old app keep working | `LegacySettingsMigration.kt` | Keep |
| One-time notes about new features, and a daily device count after consent | Explained in [development.md](development.md#one-time-introductions) | `PeekNews.kt`, `PeekNewsPrompt.kt`, `PeekActiveCount.kt` | Keep |

## Lyrics

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| **Peek**: the current line between cover and title, also over videos and in the desktop miniplayer | PeekMusic's main feature | `PeekLyricsLine.kt`, `DesktopPeekLyricsLine.kt`, hooks in `PlayerScreen.kt`, `PlayerLayout.kt`, `FullscreenPlayer.kt`, `PlayerContentComponents.kt` | Keep. The hooks conflict whenever upstream changes the player layout |
| **PeekLyrics**, our own lyrics service, uses upstream's Lyprio provider slot | Same protocol, so little code. Builds without its key leave it out | `PeekFork.LYPRIO_AVAILABLE`, `LyprioLyricsProvider.kt`, `LyricsProviderSearch.kt`, `PeekLyricsReset.kt` | Keep the name and the search order, take protocol changes from upstream |
| Providers are asked in staggered parallel, priority still decides | A slow provider no longer blocks the next | `PeekLyricsFetch.kt`, `LyricsRepository.kt` | Adapt |
| Translation uses Google only. Translations that come with the lyrics or from PeekLyrics win | No API key needed, better results first | `PeekBuiltInTranslations.kt`, `PeekTranslationBackfill.kt`, `LyricsTranslationClient.kt`, `LyricsRepository.kt` | Adapt |
| Lines already in the target language are not translated | Avoids pointless requests and wrong guesses | `PeekTargetLanguageLines.kt`, `PeekTranslationNotNeeded.kt`, see [romanization.md](romanization.md) | Keep |
| One lyrics menu: lyrics, Peek or off | Replaces upstream's separate entries | `LyricsMenu.kt`, `PeekLyricsViewChoice.kt`, `LyricsProviderDialog.kt`, `LyricsSideSheet.kt` | Adapt |
| Podcast captions with a language choice | Separate from the lyrics of songs | `YouTubeSubtitleLyricsProvider.kt`, `PeekPodcastCaptionsMenu.kt` | Adapt |
| Lyrics services see our name and contact address | lrc.red's terms ask for it | `PeekFork.LYRICS_CLIENT_USER_AGENT`, `LrcredLyricsProvider.kt`, `PaxsenixLyricsProvider.kt` | Keep |

## Player, menus and queue

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Canvas, rating and like buttons replace the share button in every layout except on TV; landscape and its fullscreen Canvas also show the Peek and the comments button | Sharing is still in the menu | `PeekPlayerToggleButtons.kt`, `PeekPlayerToggles.kt`, `PlayerLayout.kt` | Keep |
| Shorter menus in one order for songs, albums, artists and playlists; editing song details is not in the player's menu | Less clutter | `PeekSongMenu.kt`, `PeekPlayerMenu.kt`, `MediaMenuModel.kt`, `MobileItemMenu.kt`, `ItemContextMenu.kt` | Adapt. Place each new upstream entry on purpose |
| Download button in the album and playlist header | One tap instead of a menu | `PeekHeaderDownload.kt`, `CollectionHeader.kt` | Keep |
| Canvas has its own switch, apart from animated covers, and can use the YouTube music video on every platform. Spotify comes first and YouTube defaults to 1080p (720p at most on desktop and iOS), upstream starts with YouTube at 480p | They are different things | `AnimatedArtworkService.kt`, `DesktopAnimatedArtwork.kt`, `DesktopCanvasBackground.kt`, `AppearanceSettingsRegistration.kt` | Adapt |
| No message when refreshing saved playlists in the background fails | Upstream shows its sync error for a short network drop although the library is fine | `YouTubeSyncSnackbar.kt` | Keep until upstream only reports failures the user can act on |
| Desktop: the controls keep their normal size beside the cover | Upstream's were too large and titles ran through ([#91](https://github.com/PeekMusic/PeekMusic/pull/91)) | `PlayerContentComponents.kt`, `FullscreenContentLayout.kt` | Keep. Can be switched in the settings |
| Android: videos play in a floating card while the player is closed | Upstream has this on desktop only | `PeekVideoMiniCard.kt`, `MiniPlayer.kt` | Keep, unless upstream adds its own |
| Fewer buttons over fullscreen music videos | Less clutter | `VideoFullscreenOverlay.kt`, `FullscreenPlayer.kt` | Adapt |
| Upcoming songs can be cached ahead | Playback goes on without a connection | `PeekUpcomingPreCache.kt`, `DesktopUpcomingPreCache.kt`, `PeekIosUpcomingPreCache.kt`, `AudioCacheManager.kt` | Adapt |
| Shuffle keeps only songs that were really played in front | Starting in the middle of a playlist shuffled only the rest | `MusicQueue.kt` | Adapt |
| Crossfade also works on a desktop that plays for a connected session | Upstream added it on Android only, see [device-connect.md](device-connect.md) | `PlayerState.kt`, repeat check in `AndroidQueueCoordinator.kt` | Android: upstream plus the repeat check. Desktop: adapt |
| Home: one shelf for new releases, no podcasts in Speed Dial | Keeps music on top | `HomeShelfBuilder.kt`, `SpeedDialPolicy.kt` | Adapt |

## Features only PeekMusic has

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| **PeekParty friends**: friend codes, requests, invitations, own server. Offline mode closes the connection | Listening together without passing room codes | `peek/friends/`, `PeekFriendsSection.kt`, `ListenTogetherManager.kt`, `PortableMessageCodec.kt`, `server/` | Keep. Protocol changes from upstream go into app and server, see `server/README.md` |
| **Listening in and parties**: friends hear what one person plays, or have a party with a shared queue, votes for songs and for skipping, without approval by the host; guests can pause just their own device, see [listen-together.md](listen-together.md#peekparty-peekmusic) | Listening along and choosing music together are two different things | `peek/party/`, `PeekParty*.kt`, `AndroidPeekParty.kt`, `DesktopPeekParty.kt`, hooks marked PeekMusic in `ListenTogetherManager.kt`, `ListenTogetherScreen.kt`, `PlayerScreen.kt`, `PlayerLayout.kt`, `PlayerBottomControls.kt`, `QueueScreen.kt`, `MediaMenuModel.kt`, `MiniPlayer.kt`, `PlayerConnection.kt`, `MediaSessionPlayer.kt`, `AndroidListenTogetherManager.kt`, `MusicService.kt` and `AndroidQueueCoordinator.kt`, `server/` | Keep |
| The host's crossfade counts for everyone in PeekParty; classic rooms and rooms with older apps have none. Upstream's Mix is off in every room | Guests would hear the old song while the host plays the next | `AndroidQueueTransitions.kt`, `ExoPlaybackPlayer.kt`, `DesktopQueueTransitions.kt`, `PlayerState.kt` | Keep. New code must use `crossfadeMs` of the room, not `Settings.shared.crossfadeEnabled` |
| Guests in PeekParty prepare the next song and start it with the host | Songs started late and took up to 20 seconds to line up | `PeekStartSync.kt`, `ListenTogetherManager.kt`, `AndroidQueueTransitions.kt`, `DesktopQueueTransitions.kt` | Keep |
| **Music Companion**: rate and ignore songs, send listening history, playlists, a page and ranking images from ratings, what friends and the community think | Connects the app to our rating site | `PeekCompanion*.kt`, `PeekRat*.kt`, `PeekRanking*.kt` (looks like `src/components/export/` on the site), `HistoryDao.kt` | Keep |
| **YouTube comments** | Deliberate exception from the rejected features in `AGENTS.md`. Never propose it upstream | `PeekComments.kt`, `PeekCommentsSheet.kt`, `YouTubeRepository.kt` | Keep |
| **Peek widget** for the Android home screen | Lyrics without opening the app | `PeekWidget*.kt`, `MusicService.kt` | Keep |

## Android, desktop and iOS

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Android widgets are upstream's, with themed placeholders and a tap area that opens the app | Own designs were dropped on 30 November 2026 | `MetrolistWidgetManager.kt`, `PlaylistWidgetManager.kt`, `WidgetPrimitives.kt` | Upstream, then put these two back |
| Android: right colors for Samsung's preset palettes | Samsung reports a wrong base color | `SystemDynamicColorScheme.kt`, `Theme.kt` | Keep |
| Windows records no dynamic start archive | The first start took 28 instead of 2.5 seconds ([#82](https://github.com/PeekMusic/PeekMusic/pull/82)) | `desktopApp/build.gradle.kts`, `packaging-integrity.gradle.kts` | Keep |
| Desktop has more memory for compiled code | Upstream's 12 MB made the app stutter ([#78](https://github.com/PeekMusic/PeekMusic/pull/78)) | `desktopApp/build.gradle.kts` | Keep, unless upstream raises it |
| iOS: music videos play with their own sound | Picture and sound stay in step, as on Android | `IosPlaybackController.kt`, `IosMusicVideoSurfacePlayer.kt` | Adapt |
| iOS: Spotify Canvas, so its code moved to `commonMain` | It was JVM only | `meow/nyx/spotlib/`, `DirectCanvasProvider.kt` | Upstream still edits these files under `jvmSharedMain`. Carry each change over by hand and replace JVM-only classes, for example with `kotlinx.io.IOException` and `kotlin.time.Clock` |

## Building and publishing

| Difference | Why | Where | On merge |
| --- | --- | --- | --- |
| Upstream's CI, Nightly, Release and Reporter labels workflows are switched off on GitHub | Builds cost money, checks run locally | GitHub settings, not the files | Upstream for the files. Watch for new schedules and paid runners |
| Own manual workflows for desktop and iOS packages | One start per release | `build-desktop.yml`, `build-ios.yml`, `reusable-*.yml` | Adapt |
| AI model list is updated by hand only | Upstream's schedule uses paid runners and commits to `main` | `update-ai-models.yml` | Keep |
| Android release is the `standard` flavor, built and signed locally | The `foss` flavor has no updater and no PeekLyrics | `androidApp/build.gradle.kts`, `AppUpdateManager.kt` | Keep the file name in `PeekFork.releaseApkName`, older versions look for it |
| Own copy of the Windows installer | It installs PeekMusic, not Metrolist | `windows-installer/` (git subtree), `reusable-windows-manager.yml` | Update with `git subtree pull --squash`, then merge with a merge commit |
| The Windows installer extracts the new version before it removes the old one | A full disk or a broken extraction left no app at all | `Installer.cs`, `AppProcesses.cs`, `Uninstaller.cs` | Keep |
| `.deb`, `.rpm`, AUR recipe, AppImage update file, SideStore source | More ways to install | `packaging/`, `build_linux_packages.sh`, `generate_peek_sidestore_source.py` | Keep |
| The IPA is packed without directory entries | Our extra text files pushed it over upstream's 32 KiB limit for the file index | `build_ios.sh` | Keep |
| Website and party server live in this repository | One place for everything public | `website/`, `server/` | Not part of upstream |

## Checking for gaps

`scripts/check_fork_markers.py` lists upstream files that we changed by more than a few lines without a `PeekMusic:` comment. Run it before opening a PR and after a merge:

```bash
git fetch upstream
python3 scripts/check_fork_markers.py
```

It ignores translations, our own folders and files that cannot hold a comment. Small changes such as the app name, folder names or IDs are not reported. `--all` lists them too.

After a merge, everything it reports needs a marker in the file or a line on this page.
