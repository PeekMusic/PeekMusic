<div align="center">

<img src="assets/logo.png" alt="PeekMusic logo" width="160" />

# PeekMusic

### A YouTube Music client that keeps your lyrics in sight

<a href="https://github.com/PeekMusic/PeekMusic/releases/latest"><img src="https://img.shields.io/github/v/release/PeekMusic/PeekMusic?style=for-the-badge&labelColor=0d1117" alt="Latest release" /></a>
<a href="LICENSE"><img src="https://img.shields.io/github/license/PeekMusic/PeekMusic?style=for-the-badge&labelColor=0d1117" alt="License" /></a>
<a href="https://crowdin.com/project/peekmusic"><img src="https://img.shields.io/badge/Translate-Crowdin-2E3340?style=for-the-badge&logo=crowdin&logoColor=white" alt="Translate on Crowdin" /></a>

</div>

PeekMusic is a YouTube Music app built on [Metrolist](https://github.com/MetrolistGroup/Metrolist). It started with
one small wish: see the lyrics without opening the lyrics. That turned into the Peek, a single lyric line right under
the cover. Since then the goal has stayed the same: keep what you use every day close, and hide what you never touch.

> [!WARNING]
> Using a third-party client to access YouTube Music may violate YouTube's Terms of Service. You use PeekMusic at your
> own risk. YouTube Music is region-restricted; outside supported regions you need a VPN or proxy.

## The two things you won't find elsewhere

The Peek shows the line that is being sung between the cover and the song title. If the song is in Korean or Japanese, for example,
you get the romanized line and a translation under it. Most of the time you never need to open the full lyrics.

[Music Companion](https://music-companion.org) is a site for rating your music. Connect it once and a small button
shows up next to the like button. Tap it and give the song a number from 0 to 10. If you want, PeekMusic also sends
what you listen to, so you can go through your history later and rate whatever you skipped. On the site your ratings
turn into rankings per artist, stats and ranking images to share.

## PeekMusic 2

Version 2 sits on Metrolist 14, the Kotlin Multiplatform rewrite. The same code now runs on Android, iPhone, Windows
and Linux, and the Peek, PeekParty and Canvas work everywhere. On iPhone, music videos and YouTube Canvas play with the
sound of the video itself.

All of that rewrite is the work of the [Metrolist team](https://github.com/MetrolistGroup) and its contributors.
PeekMusic would not exist without them. If you like the app, please
[support Metrolist](https://github.com/MetrolistGroup/Metrolist#support-the-project) too.

Coming from PeekMusic 1.x? Just install 2.0 over it. Your account, library, playlists, likes and history stay, and a
short onboarding shows what changed.

## Screenshots

<div align="center">

<img src="assets/screenshots/rating.jpg" alt="Player with the Music Companion rating beside the like button" width="24%" />
<img src="assets/screenshots/rating-dialog.jpg" alt="Rating a song from 0 to 10 for Music Companion" width="24%" />
<img src="assets/screenshots/music-companion.jpg" alt="Music Companion connection settings" width="24%" />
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
- Spotify and Apple Music links that open the same music from search
- Music recognition through Shazam
- Filters for AI-generated artists, explicit content, videos and podcasts, and blocking artists
- Last.fm, ListenBrainz and Discord Rich Presence (off by default)
- Custom fonts

Most of that list comes from Metrolist. Here is what PeekMusic changes on top.

## What's different from Metrolist

**The Peek.** The current line sits under the cover, big enough to read from arm's length. Words light up as they are
sung, background vocals show up too, and a ring fills during instrumental breaks. In landscape and on desktop it moves
next to the controls. Over a Canvas or a music video it gets a dark pill behind it, and in video fullscreen it takes the
place of the subtitles.

**Music Companion.** Go to Settings › Integrations › Music Companion. PeekMusic shows a short code, you confirm it on
music-companion.org, done. From then on every player has the rating button, and it shows your rating once you have one.
If Music Companion doesn't know a song yet, it gets matched or added when you rate it. Sending your listening history
is a separate permission that you can leave off, and you can disconnect whenever you want.

**Faster lyrics.** Metrolist asks one lyrics provider after the other. PeekMusic already asks the next one while the
slow one is still loading. The source that wins stays the same, the lyrics just show up sooner.

**Translations without a key.** Translations come from Google Translate and need no account. If the lyrics come with an
official translation, for example from Apple Music, you get that one instead, with the source named. Songs that switch
languages get every line translated.

**One lyrics button.** It opens the same menu in every player. At the top you pick Lyrics, Peek or Off, below that
translation, romanization, sources and timing. The old share button now turns the Canvas on and off. Sharing is in the
⋮ menu.

**Podcast subtitles.** Podcasts can show YouTube's subtitles as a Peek, or as a pill in video fullscreen. They are off
until you turn them on in the lyrics menu.

**PeekParty.** Listening together, with friends. Add someone by code or link, see who is online, and invite them to
your party. They get a notification and can join or say no. It runs on our own server at `listen.peekmusic.org`.

**Fewer settings.** About 40 switches are gone from the settings and set to values that work. The rest sit on fewer
pages. Out of the box you get floating bars, a gradient behind the player and the Peek turned on.

**A real onboarding.** The first start goes through language, look, player, lyrics, Canvas and sound, with a preview
for each, so the app already fits before the first song.

**Songs cached ahead.** PeekMusic can download the next 1 to 10 songs of the queue in advance, on Wi-Fi only unless you
change it. Skipping is instant and a bad connection doesn't cut the music.

**Small fixes.** Material You colors are right on Samsung phones with preset palettes, and animated covers work on the
very first start.

Discord, Last.fm and ListenBrainz are still there. They stay off until you turn them on.

## Download

Get the newest version from [peekmusic.org](https://peekmusic.org/#download). All builds are also on [GitHub Releases](https://github.com/PeekMusic/PeekMusic/releases/latest).

- **Android** (Android 7+): the APK, or [add it to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/PeekMusic/PeekMusic/).
- **Windows** (x64): the installer, or the portable ZIP.
- **Linux** (x64): the AppImage, or the `.deb` (Debian, Ubuntu) and `.rpm` (Fedora, openSUSE) packages.
- **iOS** (iOS 15+): the IPA, to sideload with SideStore or AltStore. For updates inside SideStore or AltStore, add
  the source `https://github.com/PeekMusic/PeekMusic/releases/latest/download/peekmusic-altstore.json`.

The desktop and iOS builds are not signed, so Windows SmartScreen asks once before the first start. The app has a
built-in updater. PeekMusic installs next to Metrolist, and the two don't share data.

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
