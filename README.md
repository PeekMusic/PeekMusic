<div align="center">

# <img src="assets/logo.png" alt="" width="40" align="absmiddle" /> PeekMusic

**A YouTube Music app for Android, iPhone, Windows and Linux. See the line being sung right in the player, and rate songs while you listen.**

<a href="https://peekmusic.org/#download"><img src="https://img.shields.io/github/v/release/PeekMusic/PeekMusic?style=for-the-badge&label=Download&labelColor=1f1e73&color=5b58d6" alt="Download the latest release" /></a>
<a href="https://music-companion.org"><img src="https://img.shields.io/badge/Rate%20music-Music%20Companion-5b58d6?style=for-the-badge&labelColor=1f1e73" alt="Music Companion" /></a>

<img src="assets/screenshots/overview.webp" alt="Three PeekMusic screens: rating a song from 0 to 10, the Peek under the cover, romanized and translated, and the page with all ratings" width="100%" />

</div>

<br>

<table align="center">
<tr><td width="50%"><b>Peek</b><br>The line being sung, under the cover</td><td width="50%"><b>Ratings</b><br>0 to 10, saved to <a href="https://music-companion.org">Music Companion</a></td></tr>
<tr><td width="50%"><b>Translation</b><br>Romanized and translated lyrics</td><td width="50%"><b>PeekParty</b><br>Listen in sync with friends</td></tr>
<tr><td width="50%"><b>Comments</b><br>YouTube comments while the song plays</td><td width="50%"><b>Offline</b><br>Downloads and an offline library</td></tr>
</table>

> [!WARNING]
> Using a third-party client to access YouTube Music may violate YouTube's Terms of Service. You use PeekMusic at your
> own risk. YouTube Music is region-restricted; outside supported regions you need a VPN or proxy.

PeekMusic is built on [Metrolist](https://github.com/MetrolistGroup/Metrolist), and most of the app is the work of the
[Metrolist team](https://github.com/MetrolistGroup) and its contributors. PeekMusic would not exist without them. If you
like the app, please [support Metrolist](https://github.com/MetrolistGroup/Metrolist#support-the-project) too.

## Download

Get the newest version from [peekmusic.org](https://peekmusic.org/#download). All builds are also on [GitHub Releases](https://github.com/PeekMusic/PeekMusic/releases/latest).

- **Android** (Android 7+): the APK, or [add it to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/PeekMusic/PeekMusic/).
- **iOS** (iOS 15+): the IPA, to sideload with SideStore or AltStore. For updates inside SideStore or AltStore, add
  the source `https://github.com/PeekMusic/PeekMusic/releases/latest/download/peekmusic-altstore.json`.
- **Windows** (x64): the installer, or the portable ZIP.
- **Linux** (x64): the AppImage, or the `.deb` (Debian, Ubuntu) and `.rpm` (Fedora, openSUSE) packages.

The desktop and iOS builds are not signed, so Windows SmartScreen asks once before the first start. The app has a
built-in updater. PeekMusic installs next to Metrolist, and the two don't share data.

Coming from PeekMusic 1.x? Install the new version over it. Your account, library, playlists, likes and history stay,
and a short onboarding shows what changed.

## Only in PeekMusic

Click an entry to read more.

<details>
<summary><b>Peek</b>: the current line in every player, over videos and on your home screen</summary>

The current line sits under the cover, big enough to read from arm's length. Words light up as they are sung, background
vocals show up too, and a ring fills during instrumental breaks. In landscape and on desktop it moves next to the
controls, and the desktop miniplayer has it as well. Over a Canvas or a music video it gets a dark pill behind it, and in
video fullscreen it takes the place of the subtitles. Podcasts can show YouTube's subtitles the same way.

On Android there is also a Peek widget for the home screen. Text size, colors and extra lines are set per widget.

</details>

<details>
<summary><b>Music Companion</b>: ratings, playlists and a listening history</summary>

[Music Companion](https://music-companion.org) is a site for rating your music. Go to Settings › Integrations › Music
Companion. PeekMusic shows a short code, you confirm it on the site, done. From then on every player has a rating button
next to the like button, and it shows your rating once you have one. If Music Companion doesn't know a song yet, it gets
matched or added when you rate it.

Your library gets a page with every song, artist and album you rated. Once at least 10 songs fit, PeekMusic also builds
playlists from your ratings, such as Perfect Tens, Forgotten Gems and Still Unrated.

Sending your listening history is a separate permission that you can leave off, and you can disconnect whenever you
want. On the site your ratings turn into rankings per artist, stats and ranking images to share.

</details>

<details>
<summary><b>PeekLyrics and translations</b>: many lyrics sources at once, no key needed</summary>

PeekLyrics is our own lyrics service. It asks many sources at once and picks the best version, with word timing, duets
and background vocals where available. The lyrics name their original source.

If the lyrics come with a translation, you get that one. Otherwise PeekMusic uses a translation from PeekLyrics, which
is made by AI and labeled that way, or Google Translate. None of them needs an account. Songs that switch languages get
every line translated.

One button opens the same lyrics menu in every player. At the top you pick Lyrics, Peek or Off, below that translation,
romanization, sources and timing.

</details>

<details>
<summary><b>PeekParty</b>: listen together with friends</summary>

Add someone by code or link, see who is online, and invite them to your party. They get a notification and can join or
say no. You can also appear offline. PeekParty runs on our own server at `listen.peekmusic.org`.

</details>

<details>
<summary><b>YouTube comments</b>: read them while you listen</summary>

Sort comments by top or newest, open the replies, and tap a time in a comment to jump there. A comment can be translated
into your language. Comments load only when you open them, and you can turn them off in the player settings.

</details>

<details>
<summary><b>Fewer settings and a first start that shows them</b></summary>

About 40 switches are gone from the settings and set to values that work. The rest sit on fewer pages. The first start
goes through language, look, player, lyrics, Canvas and sound, with a preview for each.

</details>

<details>
<summary><b>Songs cached ahead</b>: for weak connections</summary>

PeekMusic can download the next 1 to 10 songs of the queue in advance, on Wi-Fi only unless you change it. Skipping is
instant and a bad connection doesn't cut the music.

</details>

## Also in the app

Most of this comes from Metrolist:

- YouTube Music playback without ads, with or without signing in, music videos and YouTube live streams
- Downloads, offline library and Android Auto
- Material 3 Expressive design with several player, mini player and background styles, and custom fonts
- Word-by-word lyrics and a lyrics editor
- Canvas and animated covers from Apple Music, Spotify and YouTube Music
- Casting to Google Cast, FCast, DLNA and Sonos
- Playlist imports from Spotify, Apple Music, Deezer, Tidal and Amazon Music, and backups from other clients
- Spotify and Apple Music links that open the same music from search
- MetroEQ equalizer with AutoEQ profiles, and crossfade
- Music recognition through Shazam
- Filters for AI-generated artists, explicit content, videos and podcasts, and blocking artists
- Last.fm, ListenBrainz and Discord Rich Presence (off by default)

A full list of what differs from Metrolist is in [docs/fork-differences.md](docs/fork-differences.md).

<details>
<summary><b>More screenshots</b></summary>
<div align="center">

<img src="assets/screenshots/lyrics.webp" alt="Lyrics with romanization and translation" width="24%" />
<img src="assets/screenshots/canvas.webp" alt="Canvas with the Peek" width="24%" />
<img src="assets/screenshots/my-ratings.webp" alt="My ratings: every rated song with the average and how often each rating was given" width="24%" />
<img src="assets/screenshots/comments.webp" alt="YouTube comments of the song that is playing" width="24%" />

The screens are redrawn from the app with made-up songs, artists and comments.

</div>
</details>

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
