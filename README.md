<div align="center">

<img src="assets/logo.png" alt="PeekMusic logo" width="160" />

# PeekMusic

### A YouTube Music client that keeps your lyrics in sight

<a href="https://github.com/PeekMusic/PeekMusic/releases/latest"><img src="https://img.shields.io/github/v/release/PeekMusic/PeekMusic?style=for-the-badge&labelColor=0d1117" alt="Latest release" /></a>
<a href="LICENSE"><img src="https://img.shields.io/github/license/PeekMusic/PeekMusic?style=for-the-badge&labelColor=0d1117" alt="License" /></a>
<a href="https://crowdin.com/project/peekmusic"><img src="https://img.shields.io/badge/Translate-Crowdin-2E3340?style=for-the-badge&logo=crowdin&logoColor=white" alt="Translate on Crowdin" /></a>

</div>

PeekMusic is a fork of [Metrolist](https://github.com/MetrolistGroup/Metrolist). The idea stays the same as in 1.x:
**less noise, more convenience.** Things you touch every day, like the player and the lyrics, get extra care. Settings
nobody needs stay out of the way.

> [!WARNING]
> Using a third-party client to access YouTube Music may violate YouTube's Terms of Service. You use PeekMusic at your
> own risk. YouTube Music is region-restricted; outside supported regions you need a VPN or proxy.

## Lyrics Peek and Music Companion

Two things set PeekMusic apart. The **Peek** keeps the line being sung right under the cover, translated and romanized
if you like, so you can read along without opening the lyrics. And **[Music Companion](https://music-companion.org)**
turns what you listen to into a music diary: rate songs from 0 to 10 right in the player, and see what you played on
music-companion.org, where your ratings become rankings, statistics and shareable ranking images.

## PeekMusic 2: built on Metrolist 14

PeekMusic 2 is built on **Metrolist 14**, the Kotlin Multiplatform rewrite of Metrolist. One shared codebase runs on
Android, iOS and desktop. That brings a new player, new settings, casting, statistics and many fixes, plus faster
updates from upstream.

**Now on iPhone too.** Since 2.2, PeekMusic runs on Android, iOS, Windows and Linux, with the Peek, PeekParty friends
and Canvas on every platform. On iPhone, music videos and YouTube Canvas play, with the sound from the video itself.

**A big thank you to the [Metrolist team](https://github.com/MetrolistGroup) and every contributor.** The rewrite is
their work, and PeekMusic would not exist without it. If you like the app, consider
[supporting Metrolist](https://github.com/MetrolistGroup/Metrolist#support-the-project).

Upgrading from PeekMusic 1.x? Install 2.0 over your current app. Your account, library, playlists, likes and history
come along, and a short onboarding shows what's new.

## Screenshots

<div align="center">

<img src="assets/screenshots/rating.jpg" alt="Player with the Music Companion rating beside the like button" width="24%" />
<img src="assets/screenshots/rating-dialog.jpg" alt="Rating a song from 0 to 10 for Music Companion" width="24%" />
<img src="assets/screenshots/music-companion.jpg" alt="Music Companion connection settings" width="24%" />
<img src="assets/screenshots/player.jpg" alt="Player with the lyrics Peek, romanized and translated" width="24%" />
<img src="assets/screenshots/lyrics.jpg" alt="Lyrics with romanization and translation" width="24%" />
<img src="assets/screenshots/canvas.jpg" alt="Canvas with the lyrics Peek" width="24%" />
<img src="assets/screenshots/home.jpg" alt="Home screen" width="24%" />

</div>

## Features

- YouTube Music playback with or without signing in, no ads
- Android, iOS, Windows and Linux from one codebase
- Downloads, offline library and Android Auto
- Material 3 Expressive design with several player, mini player and background styles
- Lyrics from many sources with word-by-word sync, translation, romanization and a lyrics editor
- Music videos and YouTube live streams
- Canvas and animated covers from Apple Music, Spotify and YouTube Music
- Music Companion: rate songs from the player and keep a listening history on music-companion.org
- PeekParty: listen together with friends in real time
- Casting to Google Cast, FCast, DLNA and Sonos
- Playlist imports from Spotify, Apple Music, Deezer, Tidal and Amazon Music, and backups from other clients
- MetroEQ equalizer with AutoEQ profiles
- Music recognition through Shazam
- Filters for AI-generated artists, explicit content, videos and podcasts, and blocking artists
- Last.fm, ListenBrainz and Discord Rich Presence (off by default)
- Custom fonts

Most of this comes from Metrolist 14. What PeekMusic adds on top is below.

## What PeekMusic does differently

**Lyrics Peek.** The current lyric line sits between the cover and the song title, big enough to read along without
opening the lyrics. It shows word-by-word karaoke, background vocals and a ring during instrumental breaks. In landscape
it sits next to the controls, and on desktop it sits in the full player. Over a Canvas or a music video it sits in a dark
pill so it stays readable, and in music video fullscreen it replaces the plain subtitles.

**Music Companion.** Connect PeekMusic to your [Music Companion](https://music-companion.org) account under Settings ›
Integrations › Music Companion: PeekMusic shows a short code, and you confirm it on music-companion.org. A rating button sits next to like in every
player and shows your rating once you set one; tap it to rate from 0 to 10. Songs Music Companion does not know yet are
matched or added to its catalogue when you rate them. If you allow it, PeekMusic also sends what you listen to, and
music-companion.org shows it as a history where you can rate, fix or remove plays. Both permissions are asked for when
you connect, and you can disconnect at any time.

**Lyrics that load fast.** Metrolist asks the lyrics providers one after another. PeekMusic starts the next provider
when the previous one is slow, so lyrics appear sooner without changing which source wins.

**Translation without an API key.** Translations come from Google Translate, with no account or key needed. When the
lyrics already ship with an official translation (for example from Apple Music), PeekMusic shows that one and names
the source. Songs that mix languages get every line translated, not just the main language.

**One lyrics button.** The lyrics button opens the lyrics menu on every player and platform: pick **Lyrics**, **Peek**
or **Off** at the top, with translation, romanization, sources and timing below. The share button became a **Canvas**
switch for the moving artwork, and sharing moved to the ⋮ menu.

**Podcast subtitles.** Podcasts can show YouTube's subtitles as a Peek under the cover or as a pill in video
fullscreen. Turn them on and pick the language from the lyrics button; they are off by default.

**PeekParty.** Listen Together with friends. Add friends by code or link, see who is online, and invite them to your
party with a notification they can accept or decline. PeekParty runs on its own server at `listen.peekmusic.org`.

**Cleaner settings.** About 40 switches are hidden and set to sensible values, and the rest are regrouped into fewer
pages. Defaults are chosen for comfort: floating bars, gradient player background, Peek on.

**Onboarding with real settings.** The first start walks through language, look, player, lyrics, canvas and sound with
live previews, so the app fits before the first song plays.

**Songs cached ahead.** PeekMusic can download the next 1 to 10 songs in the queue in advance (Wi-Fi only by default),
so skipping is instant and spotty connections don't stop the music.

**Small fixes.** Material You colors are correct on Samsung devices with preset palettes, and animated covers work on
the very first start.

Everything else is Metrolist. Discord, Last.fm and ListenBrainz are still there and stay off until you turn them on.

## Download

All builds are on [GitHub Releases](https://github.com/PeekMusic/PeekMusic/releases/latest).

- **Android** (Android 7+): the APK, or [add it to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/PeekMusic/PeekMusic/).
- **Windows** (x64): the installer, or the portable ZIP.
- **Linux** (x64): the AppImage, or the `.deb` (Debian, Ubuntu) and `.rpm` (Fedora, openSUSE) packages.
- **iOS** (iOS 15+): the IPA, to sideload with SideStore or AltStore. For updates inside SideStore or AltStore, add
  the source `https://github.com/PeekMusic/PeekMusic/releases/latest/download/peekmusic-altstore.json`.

The desktop and iOS builds are not signed, so Windows SmartScreen asks once before the first start. The app has a
built-in updater. PeekMusic installs next to Metrolist; the two don't share data.

## Translations

PeekMusic's own texts are translated on **[Crowdin](https://crowdin.com/project/peekmusic)**. If your language is
missing, request it there.

Everything else in the app comes from Metrolist and is translated on
[Metrolist's Weblate](https://hosted.weblate.org/projects/Metrolist/). Those translations reach PeekMusic with every
upstream update.

## Build

You need JDK 25.0.5.1 or a newer Java 25 update. A debug build installs next to the release app:

```bash
./gradlew :androidApp:assembleDebug
```

The desktop app runs straight from Gradle:

```bash
./gradlew :desktopApp:run
```

Before a change, run `./gradlew ktlintCheck` and the tests. The developer docs from Metrolist are in
[docs/](docs/README.md).

## Thanks

- [Metrolist](https://github.com/MetrolistGroup/Metrolist) by [MetrolistGroup](https://github.com/MetrolistGroup):
  the app PeekMusic is built on.
- [InnerTubeX](https://github.com/MetrolistGroup/innertubex): YouTube streaming engine, with help from
  [ZemerTeam](https://github.com/ZemerTeam/).
- [metroserver](https://github.com/MetrolistGroup/metroserver): the Listen Together backend behind PeekParty.
- [MusicRecognizer](https://github.com/aleksey-saenko/MusicRecognizer): music recognition through Shazam.
- BetterLyrics, LrcLib, KuGou, Paxsenix and the other lyrics providers.
- Everyone who translates PeekMusic on Crowdin and Metrolist on Weblate.

## License

[GPL-3.0](LICENSE), same as Metrolist.

PeekMusic is not affiliated with, funded, authorized or endorsed by YouTube, Google LLC or their affiliates. All
trademarks belong to their respective owners.
