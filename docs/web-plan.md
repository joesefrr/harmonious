# Harmonious Web: plan

A web version of Harmonious, with a Rust server and a Svelte interface, run as one Docker container. It connects to a Jellyfin server like the TV app does, keeps the liquid glass look, and lets each user change how it looks, what is on it and how it plays.

Status: W1 to W5 are done, and W0 and W6 are written, in [`web/`](../web/README.md). W0's tests still have to be run on real devices. W6 needs its first release, and a look in Firefox, Safari and Edge. Until W0's results are in, W2 assumes handover by default, exact gapless as an option, and one plain player on iPhones.

## What we are building

- **It is a rewrite, not a port of the code.** The TV app is Kotlin, and its screens, player and glass shader use Android features. What carries over is the liquid glass idea, the behaviour and the pure logic, which has unit tests to port with it.
- **The TV app stays.** The web version lives beside it in `web/`, sharing the docs and mockups.
- **Sound plays in the browser**, not on the machine running Docker.
- **It is designed for the browser.** It shares the TV app's liquid glass, not its layout. The look to build is the [mockup](mockups/web-home.html).
- **Several people can use one container**, each signed in with their own Jellyfin account and with their own settings.

Out of scope for the first version: video, offline downloads, editing metadata, playing without Jellyfin, and controlling one browser from another.

## Architecture

```
Browser (Svelte and TypeScript)
  screens, glass, queue, audio, visualizer
        |  one address: pages, /api, audio, covers
Container (Rust server)
  sign-in, settings, streaming proxy  ->  /data (SQLite)
        |  Jellyfin's API, with the user's token
Jellyfin server
```

| Part | Choice | Why |
| --- | --- | --- |
| Server | Axum on Tokio, `reqwest` for Jellyfin | Handles streaming and many connections well |
| Interface | Svelte 5 and TypeScript, built with Vite into static files | Small and light in the browser, with animation built in. Everything is behind a sign-in, so server rendering would add work for little gain |
| Shared types | Generated from the Rust ones | The two sides can't drift apart |
| Styles | Plain CSS with custom properties | User themes become changes to variables, with no rebuild |
| Storage | SQLite in `/data` | No second container to run |
| Jellyfin client | Our own, for about 20 endpoints | We use a small part of the API, already mapped out in `JellyfinClient.kt` |

Roughly 70% of the code will be TypeScript, Svelte and CSS. The person maintaining this is learning both languages, so the server stays simple, outside packages are few, and a short guide in the repository explains how the parts fit together.

### Why audio goes through our server

The browser never talks to Jellyfin directly:

- An `<audio>` element can't send the authorization header the TV app uses. The alternative puts the token in the URL, where it ends up in logs, and Jellyfin is phasing that out.
- The visualizer and volume levelling can only read sound from another address if that address allows it. Otherwise they get silence.
- Jellyfin can stay on the private network, and an HTTPS page can still use a plain HTTP Jellyfin.

The cost is that all audio passes through the container. It is streamed through without being held in memory, and supports range requests so that seeking works.

### Layout

```
web/
  server/      Rust: Jellyfin client, sessions, proxy
  ui/          Svelte: screens, glass, player
  docs/        how it fits together
  Dockerfile
  compose.yaml
```

## What carries over

| TV app | Web version |
| --- | --- |
| `ServerAddress`, `QueueOrder`, `PlayQueue`, `AlphaIndex`, `Loudness`, `Lyrics`, `Spectrum` | `ServerAddress` in `server`, the rest in `ui`, ported with their tests |
| `GlassTint`, and the blurring in `ScreenArt` | `ui`: worked out from a small copy of the cover, which needs no picture decoder in the server |
| `JellyfinClient` | `server`: same queries, sort orders and limits |
| `SessionStore` (Android Keystore) | `server`: token encrypted in SQLite; the browser gets only an `HttpOnly` cookie |
| `Streaming`: which files play as they are | The browser reports the formats it can play, and the server decides per song |
| `PlaybackService`, `QueueShuffle`, `Normalization`, `NetworkRecovery`, `PlaybackReporter` | `ui`: a player module that outlives page changes |
| System media controls | The browser's Media Session: media keys and lock screen |
| `AudioTap` | A Web Audio analyser feeding the ported `Spectrum`, so bars move the same way |
| D-pad focus | Mouse, touch and keyboard, still with the white focus style |

### Glass

Clear panes over colourful artwork, with three levels picked by what the browser can do and a setting to override:

| Level | How | Where |
| --- | --- | --- |
| Liquid | An SVG displacement filter that bends and slightly splits the light at the edges, from the idea in `LiquidShader.kt` | Chrome and Edge. Not Firefox; Safari needs checking |
| Soft | `backdrop-filter: blur()` with the same lit rim | All current browsers |
| Solid | A plain dark panel | Slow devices, reduced transparency, or by choice |

- Glass is for what floats: navigation, player, menus and panels. Things in the page, such as song rows, only imitate it, so that scrolling stays quick.
- Every pane dims what is behind it, so white text stays readable. Panels full of words are denser.
- The page takes its colours from the current cover. They are drawn on a tiny canvas and stretched, and stand still when nothing plays.

## Flexibility for users

Settings are saved per Jellyfin server and user, so they follow a person between browsers, and people on different servers never share them. Glass level is saved per browser, as it depends on the device.

**Look**
- Glass level, frosting and corner roundness.
- Background: tinted from the cover (default), a fixed colour or gradient, or the user's own picture.
- Accent colour: white (default), from the cover, or chosen.
- Text size, spacing (roomy or compact) and reduced motion.
- Ready-made themes, plus save, export and import as a file.

**Layout**
- Home: choose, order and hide rows. Beyond the TV app's three: recently added, recently played, favorites, a playlist or a genre. The banner can be changed or hidden.
- Navigation floats at the top on wide screens and at the bottom on phones.
- Library as a list (default) or a grid of covers in a chosen size, with sorting and filters by genre, year and favorites.
- Player: cover, lyrics and queue shown together on wide screens, each of which can be hidden.
- Layouts for phones, tablets and desktops.

**Playback**
- Volume levelling: automatic (default), by song, by album or off.
- Exact gapless, off by default because it uses more memory.
- Crossfade, streaming quality limit, and how many similar songs to add.
- Visualizer style, colour, sensitivity and number of bars, plus a full-screen mode.
- Keyboard shortcuts that can be changed.

**Also easier than on a TV:** drag to reorder the queue, select several songs at once, right-click menus, a link for every page, and saving the queue as a Jellyfin playlist.

**Guard rail:** text stays readable whatever is chosen. The app darkens the background as needed, using the TV app's 4.5:1 contrast rule.

## Docker

```yaml
services:
  harmonious: # shortened; see web/compose.yaml
    image: ghcr.io/joesefrr/harmonious-web:latest
    ports: ["8080:8080"]
    volumes: ["harmonious:/data"]
    environment:
      JELLYFIN_URL: http://192.168.1.20:8096   # your Jellyfin server's address
    restart: unless-stopped
volumes:
  harmonious:
```

- **Image:** built in stages, ending in a small image with one program that contains the web files. Runs as a non-root user, and is built for `amd64` and `arm64`.
- **Health check:** a command of the program itself, as the small image has no `curl` or shell. It checks only that Harmonious answers, so Jellyfin being down doesn't mark it unhealthy.
- **Data folder:** the image creates `/data` owned by its user, which a named volume takes over. A folder from the host keeps its own owner, so the README gives the user ID to use, and the program stops with a clear message if it can't write there.
- **Server address:** `JELLYFIN_URL` fixes the server, and the sign-in screen skips asking. Without it, users type an address as on the TV.
- **Jellyfin in Docker too:** a name such as `http://jellyfin:8096` works only when both containers share a Docker network. The README shows both ways: Jellyfin in the same compose file, and joining the network of one that already runs.
- **`localhost` means the container itself**, a common mix-up. The error for that address should suggest the machine's network address or `host.docker.internal`.
- **Encryption key:** taken from `HARMONIOUS_SECRET` or, for a Docker secret, the file named in `HARMONIOUS_SECRET_FILE`. With neither, one is created in `/data` on first start. Changing the key signs everyone out but keeps their settings.
- **HTTPS** is left to a reverse proxy such as Caddy. Plain HTTP works on a home network, but installing it as an app needs HTTPS.
- **Behind a proxy**, every request arrives over plain HTTP from the proxy's address. `HARMONIOUS_TRUSTED_PROXIES` lists the proxies whose `X-Forwarded-For` and `X-Forwarded-Proto` headers are believed. It is empty by default, as otherwise anyone could fake them.

### Security

- Cookies are `HttpOnly` and `SameSite=Lax`, and `Secure` over HTTPS, including when a trusted proxy says the visitor used it. Requests that change something also have their origin checked.
- The proxy accepts only item IDs, never addresses, so it can't be used to fetch other things.
- Letting visitors type a server address lets them probe the private network. The README should recommend `JELLYFIN_URL` for anything reachable from the internet, and sign-in attempts are limited by the visitor's address, which behind a proxy comes from the trusted one.
- A key created in `/data` sits beside the tokens it encrypts, so a copy of the volume or a backup gives access to them. The README should recommend `HARMONIOUS_SECRET`, kept somewhere else, and say how to sign out devices in Jellyfin if a copy leaks.
- Every browser gets its own Jellyfin device ID. Jellyfin is reported to allow one token per device, so sharing an ID could sign other people out.

## Risks

1. **Gapless.** Browsers have no gapless playback for `<audio>`. By default two streaming players hand over to each other, which may leave a very short gap. Exact gapless, for neighbouring songs on an album, is an optional setting: a 4-minute song takes about 90 MB decoded, so at most two are held and very long tracks use the ordinary way.
2. **iPhone and iPad.** Safari has a history of stopping processed audio, or not starting the next song, when the screen is locked. We may need a simpler player there, without the visualizer, levelling or true gapless.
3. **Seeking in converted songs.** The TV app uses HLS, which not every browser plays. Converting to a plain stream works everywhere, but seeking means asking Jellyfin for a new stream from that point.
4. **Glass speed.** Many blurred panels are slow on weak graphics. Blur is kept to panels, never list rows, and falls back to Solid when frames are slow.
5. **Two languages.** Player and queue logic is in TypeScript and server logic in Rust. Generated types and tests on both sides keep them in step.

## Staying light

Target to measure from W0 on: under 150 MB for the browser tab in normal playback. This is a goal, not yet a measurement.

- Stream songs; decode whole ones only when exact gapless is on.
- Send covers sized to fit, and load only those near the screen.
- Draw only the visible rows of long lists.
- Blur a few panels, never list rows. Solid doubles as a light mode.
- Stop the visualizer when it is off or the tab is hidden.
- The server passes audio through without holding whole songs.

## Milestones

As with the TV app, the biggest risks come first and each milestone ends with something that runs.

### W0: Setup and prototype
- Install Rust, Node and Docker on the development machine; none is there now.
- Agree the look with a [clickable mockup](mockups/web-home.html) of sign-in, home, library, album, artist and playlist pages, search, the player and settings.
- A Rust server showing one Svelte page, a Dockerfile, and a CI build with tests and checks for both languages.
- Run the web build only when `web/` changes, and the TV app's build only when something outside `web/` and `docs/` does.
- Add `web/`'s build output, `node_modules` and local data to `.gitignore`, and a `.dockerignore`.
- One page with the three glass levels over real covers.
- One page testing audio: gapless, levelling, the analyser and a locked iPhone.

**Done when:** the container serves both pages, memory use has been measured, and we have chosen the gapless method and what iPhones get.

### W1: Core and sign-in
- Port the pure logic and its tests.
- Jellyfin client, Quick Connect and password sign-in, sessions and sign out.

**Done when:** two people can be signed in at once, and stay signed in after the container restarts, both directly and behind an HTTPS proxy.

### W2: Playback (done)
- Audio and cover proxy, format detection, and conversion with seeking.
- Queue, shuffle, repeat, media keys, levelling, gapless, reconnecting and reporting plays to Jellyfin.

**Done when:** an album plays through on desktop, without gaps when exact gapless is on, and its play counts are right in Jellyfin.

### W3: Browsing (done)
- Home, Library, detail pages, search, A–Z jump and the mini player, in the mockup's look.
- Long lists that stay smooth with thousands of songs; phone, tablet and desktop layouts; full keyboard use.

**Done when:** any song can be found and played on a phone and a desktop, and Back returns to the same place.

### W4: Player (done)
- Now playing, queue with dragging, synced lyrics, visualizer and similar songs. Favorites came with W3.
- Selecting several songs at once, as in the mockup.

**Done when:** it does everything the TV app's player does.

### W5: Flexibility (done)
- Settings storage, theme editor with live preview, home and layout options, library views, playback options and shortcuts.
- Making Jellyfin playlists: empty, from the queue, or from any music. Songs can also be added to existing ones. New playlists are private. Renaming them, deleting them and taking songs out still happens in Jellyfin.
- Glass and volume are kept per browser, as they depend on the device.

**Done when:** two users of one container can have clearly different setups that follow them to another browser, and resetting brings back the default look.

### W6: Release (in progress)
- Accessibility, speed and security passes; Chrome, Firefox, Safari and Edge.
- README with a compose file, and images published by tags such as `web-v1.0.0`. The TV app's release runs on `v*` tags, so the two don't clash.
- The phone layout: clear of notches and home bars, a layout of its own for phones on their side, and everything within reach at the largest text size.

**Done when:** someone else can run the compose file and play music from their own server.

W5's settings are designed into W3 and W4 from the start: every colour, size and layout choice is read from a variable or setting, not written into a screen.

## Decisions

**Decided:** a Rust server with a Svelte and TypeScript interface, starting from a mockup of sign-in and home.

Still open:

| Question | Assumed here |
| --- | --- |
| Does "more flexibility" mean the look, layout and playback options above? What matters most? | All of them, after the TV app's features are matched |
| Same repository or a new one? | Same, in `web/` |
| How important is an iPhone with its screen locked? | Best effort, decided in W0 |
| Will it be reachable from the internet? | Home network first, but safe behind HTTPS |
