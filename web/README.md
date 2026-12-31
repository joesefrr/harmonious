# Harmonious Web

The web version of Harmonious, described in the [plan](../docs/web-plan.md). So far you can sign in with your Jellyfin account (W1), browse, search and play your music (W2 and W3), open the full player with lyrics, the queue and a visualizer (W4), and make playlists and change settings that follow your account (W5). W6 made it a finished image to download, and went over the phone layout. The two test pages of the prototype (W0), one for the glass and one for the sound, are in the account menu.

## Run it

You need [Docker](https://docs.docker.com/get-started/get-docker/) with Compose, and a Jellyfin 10.9+ server. The image is for ordinary (`amd64`) and ARM (`arm64`) machines, such as a Raspberry Pi with a 64-bit system.

1. Make a folder, and download [compose.yaml](compose.yaml) into it:

   ```
   curl -O https://raw.githubusercontent.com/joesefrr/harmonious/main/web/compose.yaml
   ```

2. Beside it, make a file named `.env` with your Jellyfin server's address:

   ```
   JELLYFIN_URL=http://192.168.1.20:8096
   ```

   Use the server's network address, not `localhost`: inside a container that means the container itself. If Jellyfin runs on the same machine, `http://host.docker.internal:8096` works too. If you leave it out, everyone types an address when signing in.

3. Start it:

   ```
   docker compose up -d
   ```

4. Open <http://localhost:8080>, or on another device the machine's network address, such as `http://192.168.1.20:8080`. Sign in with a Quick Connect code or your Jellyfin username and password.

If something is wrong, `docker compose logs` says what. `docker compose down` stops it and keeps everyone signed in; adding `--volumes` forgets them, and everyone's settings.

To update, run `docker compose pull` and then `docker compose up -d`.

### Jellyfin in Docker too

If Jellyfin is in the same compose file, use its service name, such as `JELLYFIN_URL=http://jellyfin:8096`.

If it runs from another one, Harmonious can join its network. `docker network ls` shows the name, often `jellyfin_default`. Put this in a file named `compose.override.yaml` beside `compose.yaml`:

```yaml
services:
  harmonious:
    networks: [default, jellyfin]
networks:
  jellyfin:
    external: true
    name: jellyfin_default
```

### On a phone

Open the same address in the phone's browser. To have it as an app, choose **Add to Home Screen** in Safari, or **Install app** in Chrome's menu. Chrome offers that only over [HTTPS](#https).

### Build it yourself

This needs Git, and takes a few minutes the first time:

```
git clone https://github.com/joesefrr/harmonious.git
cd harmonious/web
docker compose -f compose.yaml -f compose.build.yaml up --build -d
```

### Options

All are optional, and go in `.env`.

| Setting | What it does |
| --- | --- |
| `JELLYFIN_URL` | Fixes the Jellyfin server. Set this if Harmonious can be reached from the internet, as otherwise visitors can use it to look for servers on your network. Changing it signs everyone out |
| `HARMONIOUS_SECRET` | Encrypts the kept sign-ins. Without it, the key is in the data volume beside them, so a copy of the volume is enough to use them. Keep it somewhere else, and at least 16 characters long. Changing it signs everyone out |
| `HARMONIOUS_SECRET_FILE` | A file that holds the secret, for Docker secrets. Add it to `compose.yaml` yourself |
| `HARMONIOUS_TRUSTED_PROXIES` | See [HTTPS](#https) |
| `HARMONIOUS_VERSION` | The version to run, such as `1.0.0`. The newest unless set |
| `HARMONIOUS_PORT` | The port on your machine, 8080 unless set |

To keep the data in a folder of the machine instead of a volume, that folder has to belong to user 65532: `sudo chown 65532:65532 the-folder`.

If a copy of the data and its key gets out, open **Dashboard → Devices** in Jellyfin and delete the devices whose app is Harmonious Web. That ends their sign-ins.

### HTTPS

Put a reverse proxy in front, such as [Caddy](https://caddyserver.com). With its container in the same compose file, this is its whole `Caddyfile`:

```
music.example.com {
    encode
    reverse_proxy harmonious:8080
}
```

Then tell Harmonious to believe what the proxy says about visitors, by setting its address or range. Docker's networks are usually within `172.16.0.0/12`; `docker network inspect` shows yours.

```
HARMONIOUS_TRUSTED_PROXIES=172.16.0.0/12
```

Without this, cookies aren't marked as secure, and wrong passwords from one visitor count against everybody. Trust only proxies you run, and once HTTPS works, take out the `ports` line of `harmonious`, so that nobody can go around the proxy.

## Test it

### Browsing, on a phone and a computer

1. Look at **Home**, then find a song by searching, by browsing albums and artists, and with the letters beside **Library → Songs**. Play it each way.
2. Scroll far down **Songs**, and drag the scrollbar. Rows may be empty for a moment, but scrolling should stay smooth.
3. From the middle of a long list, open an album and go back. The list should be where it was. Do the same from a search.
4. Mark a few things with the heart, or on a phone from the **⋯** menu, and look at **Library → Favorites**. Jellyfin should show them too.
5. On the computer, put the mouse aside: Tab reaches everything, the arrow keys move between items, Enter opens or plays, and Escape closes a menu.
6. Copy the address of an album into another tab. It should open there.
7. On the phone, slide a finger along the letters. Then turn the phone on its side, and open the player there too. Nothing should be under the notch or the bar at the bottom.

### Playing albums, on a computer

Press the song in the player at the bottom to open the full player. **Exact gapless** is under **Settings → Playback**, in the account menu at the top right.

1. Play an album to the end. In Jellyfin, each song's play count should go up by one, and **Dashboard** should show what is playing.
2. Do it again with **Exact gapless** on, using an album whose songs run into each other. Listen for gaps.
3. Play something your browser can't, such as WMA or DSD. It should say "Converted by Jellyfin"; drag the slider and check that it plays from there.
4. Try the media keys, **Shuffle** and **Repeat**.
5. While a song plays, restart Jellyfin. The music should carry on by itself, within half a minute of Jellyfin being back.

### The player, on a phone and a computer

1. Open the player and try **Cover**, **Lyrics** and **Queue**. A computer shows them beside each other, a phone one at a time.
2. Play a song with synced lyrics. The line being sung should be lit, and pressing a line should go there. Try a song with plain lyrics and one with none too.
3. Drag songs in the queue by their handle, with a finger too. On a computer, Tab to a handle and use the up and down arrow keys.
4. Press **Add similar songs** at the top of the queue. Jellyfin picks them.
5. Go through the visualizers with the button at the top right, and leave one on while songs change, with **Exact gapless** on and off. The sound should never stop. If your device is set to reduce motion, the button is hidden.
6. In a list of songs, press a cover to select its song, and Shift-press another to select everything between. On a phone, start with **Select** in the **⋯** menu. Then use the bar at the bottom.

### Settings

They are in the account menu at the top right, and take effect at once.

1. Under **Look**, try the themes, then change the glass, background, accent, corners and text size. Use a picture of your own as the background; text should stay readable over it.
2. Save your look as a theme, export it, delete it, and import the file.
3. Under **Home and library**, reorder and hide rows, add one from a playlist and one from a genre, and look at **Home**.
4. Under **Playback**, set a crossfade and play songs from different albums. Songs of one album shouldn't fade. Then choose 128 kbps: the next song should say "Converted by Jellyfin".
5. Under **Shortcuts**, give an action another key and use it in the player.
6. Sign in with another browser. Everything but the glass and the volume should be the same there. A second Jellyfin user should still have the original look.
7. Press **Account → Reset…**. The original look should be back, with your themes still there.

### Playlists

1. In **Library → Playlists**, make a new one.
2. Add an album to it from the album's **⋯** menu, and a few selected songs with the bar at the bottom. Open it and check the order.
3. Save the queue as a playlist from the player.
4. Look at them in Jellyfin. A second Jellyfin user shouldn't see them.

### The test pages

Sign in first to test with your own covers and songs; the pages also work without, with invented ones. Each page has a button that copies its results.

#### Glass, about 2 minutes per device

1. Open **Test the glass** from the account menu on a computer, then on a phone.
2. Press **Measure every level** and keep the page in front until it finishes.
3. Copy the results. Note which level looks best, and whether the song title at the bottom stays readable over pale covers.

#### Sound, on a computer

1. Open **Test the sound** from the account menu and choose **One long chord**, a single sound cut into three songs.
2. For **Handover**, press **Play**, then **Go to the last 6 seconds**. Listen for a gap or click as the song changes. Do the same for **Exact**.
3. If Handover has a gap, stop, raise **Start the next song early**, and try again. Note the number that works best.
4. Repeat Handover and Exact with a real album whose songs run into each other. "Silence before song" includes any silence in the recordings themselves, so there your ears matter more.
5. While each method plays a real album, note the tab's memory. In Chrome: menu → **More tools → Task manager**, the *Memory footprint* column.

#### Sound, on an iPhone

For each of **Simple**, **Handover** and **Exact**:

1. Press **Play** with **One long chord**, lock the phone, and leave it for a minute and a half. The three songs last a minute.
2. Note whether it kept playing to the end, then unlock and look at the log. Songs that changed while locked are marked.

Then do it once more with a real album and a few minutes locked, using the best method.

## Working on it

Needs Rust and Node 22 or newer.

| Where | What |
| --- | --- |
| `server/` | Rust: serves the interface, keeps sign-ins, and talks to Jellyfin |
| `ui/` | Svelte and TypeScript: the pages |

In `ui/src`, `App.svelte` picks between signing in and `Shell.svelte`, which surrounds the pages in `pages/`. `lib/router.svelte.ts` knows which page is open and what each one had loaded, so that Back returns to the same place. `lib/LongList.svelte` draws only the rows near the screen, and `lib/pagedList.svelte.ts` loads only those.

What someone can choose is listed in `lib/preferences.ts`, which also checks every value that is loaded or imported. `lib/settings.svelte.ts` keeps it on the server, `lib/Apply.svelte` puts it into effect, and `pages/settings/` changes it. The server stores it without knowing what it means, so a new setting needs no change there.

Run `cargo run` in `server/`, and `npm install` and then `npm run dev` in `ui/`. Vite prints the address to open; it passes `/api` on to the Rust server and updates as you edit. The server reads the same settings from its environment, and keeps its data in `web/data`.

`ui/src/lib/types.ts` is made from the Rust types by `cargo test`. Commit it when it changes.

Checks, which also run on GitHub:

```
server/   cargo fmt --check    cargo clippy --all-targets -- -D warnings    cargo test
ui/       npm run check        npm test
```
