# peekmusic.org

Static site served by Caddy on the PeekParty server (`peekserver`, 2.31.21.150) from `/var/www/peekmusic`.

- `index.html`: landing page with direct links to the files of the newest GitHub release
- `privacy/index.html`: privacy policy (German and English). The app links to it through `PeekFork.PRIVACY_URL`.
- `style.css`: shared Material 3 Expressive styles, colors derived from the app's indigo (#1F1E73), light and dark. Colors, background, top bar, buttons, cards and motion match music-companion.org (`src/index.css`, `LandingPage.tsx` and `PublicShell.tsx` there), so change them on both sites.
- `site.js`: theme button (system, light, dark), language menu, entrance animations and the large screenshots. The choices stay in the visitor's localStorage.
- `screens/`: app screens for the landing page (540×1260 WebP), redrawn from the app with made-up songs and artists.
- `icons/`, `favicon.ico`, `site.webmanifest`: the app icon on the indigo background.
- `friend/index.html`: PeekParty friend link `https://listen.peekmusic.org/friend?c=CODE` (opens `peekmusic://friend/CODE`, the app asks to send a friend request).
- `party/index.html`: PeekParty invite page for `https://listen.peekmusic.org/party?r=CODE` (and `/listen?code=CODE`). Shows the room code, opens `peekmusic://listen-together/CODE`, falls back to the download.
- `.well-known/assetlinks.json`: Android App Links verification for `listen.peekmusic.org` (release and local debug signing certificate). Update it if the signing key changes.
- `fonts/roboto-flex-latin.woff2`: Roboto Flex (SIL Open Font License), self-hosted so visitors never load anything from Google.

## Languages

The English text is in the page. An element with `data-t="key"` gets its German text from the `de-texts` block at the end of the same page, texts every page shares are in `site.js`. The privacy policy has both languages as separate sections, `/privacy/#en` and `/privacy/#de` open one directly. A visitor starts with the browser's language and can change it in the top bar.

## Rules

The site loads nothing from other hosts until someone clicks a download. Keep it that way; the privacy policy depends on it.

Update the privacy policy whenever the app starts or stops talking to a service, or the server changes what it stores or logs.

## Downloads

The files stay on GitHub. A click on a download asks the GitHub API for the newest release and starts the file whose name ends with the link's `data-file`, so nothing needs updating after a release. If GitHub does not answer or a file is missing, the release page opens instead.

## Deploy

```sh
cd website && scp -r index.html style.css site.js favicon.ico site.webmanifest fonts icons screens privacy party friend .well-known peekmusic:/var/www/peekmusic/
```

The server sends no cache rules, so browsers may keep an old `style.css` or `site.js` for a while. After changing one of them, raise the `?v=` number in all four pages.

Caddy block in `/etc/caddy/Caddyfile`:

```
peekmusic.org, www.peekmusic.org {
	root * /var/www/peekmusic
	file_server
}
```

`listen.peekmusic.org` serves the same directory for everything except metroserver's own paths:

```
listen.peekmusic.org {
	@app path /ws /ws/* /health /uas
	handle @app {
		reverse_proxy localhost:8080
	}
	handle {
		@invite path /party /listen /listen/
		rewrite @invite /party/
		root * /var/www/peekmusic
		file_server
	}
}
```
