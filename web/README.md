# Harmonious Web

The web version of Harmonious, described in the [plan](../docs/web-plan.md). For now it is the W0 prototype: one page to test the glass and one to test the sound, served by the real container.

**Keep it on your home network.** The prototype has no sign-in, so anyone who can open it can browse and play the music.

## Run it

You need [Docker](https://docs.docker.com/get-started/get-docker/) with Compose, and Git.

1. Get the code:

   ```
   git clone -b dockerbuild-xol48m https://github.com/joesefrr/harmonious.git
   cd harmonious/web
   ```

2. In Jellyfin, open **Dashboard → API Keys**, add one named `harmonious-test`, and copy it.

3. Copy `.env.example` to `.env`, and fill in the two settings:

   ```
   JELLYFIN_URL=http://192.168.1.20:8096
   JELLYFIN_API_KEY=your key
   ```

   Use the server's network address, not `localhost`: inside a container that means the container itself. If Jellyfin runs on the same machine, `http://host.docker.internal:8096` works too. Without a Jellyfin server, skip this step; the tests then use invented covers and built-in sounds.

4. Start it. The first build takes a few minutes.

   ```
   docker compose up --build -d
   ```

5. Open <http://localhost:8080>. It should say "Connected to Jellyfin." On a phone, use the machine's network address, such as `http://192.168.1.20:8080`.

If something is wrong, `docker compose logs` says what. `docker compose down` stops it. Delete the API key in Jellyfin when you are done.

## Test it

Each page has a button that copies its results.

### Glass, about 2 minutes per device

1. Open **Test the glass** on a computer, then on a phone.
2. Press **Measure every level** and keep the page in front until it finishes.
3. Copy the results. Note which level looks best, and whether the song title at the bottom stays readable over pale covers.

### Sound, on a computer

1. Open **Test the sound** and choose **One long chord**, a single sound cut into three songs.
2. For **Handover**, press **Play**, then **Go to the last 6 seconds**. Listen for a gap or click as the song changes. Do the same for **Exact**.
3. If Handover has a gap, stop, raise **Start the next song early**, and try again. Note the number that works best.
4. Repeat Handover and Exact with a real album whose songs run into each other. "Silence before song" includes any silence in the recordings themselves, so there your ears matter more.
5. While each method plays a real album, note the tab's memory. In Chrome: menu → **More tools → Task manager**, the *Memory footprint* column.

### Sound, on an iPhone

For each of **Simple**, **Handover** and **Exact**:

1. Press **Play** with **One long chord**, lock the phone, and leave it for a minute and a half. The three songs last a minute.
2. Note whether it kept playing to the end, then unlock and look at the log. Songs that changed while locked are marked.

Then do it once more with a real album and a few minutes locked, using the best method.

## Working on it

Needs Rust and Node 22 or newer.

| Where | What |
| --- | --- |
| `server/` | Rust: serves the interface, and fetches from Jellyfin |
| `ui/` | Svelte and TypeScript: the pages |

Run `cargo run` in `server/`, and `npm install` and then `npm run dev` in `ui/`. Vite prints the address to open; it passes `/api` on to the Rust server and updates as you edit.

Checks, which also run on GitHub:

```
server/   cargo fmt --check    cargo clippy --all-targets -- -D warnings    cargo test
ui/       npm run check        npm test
```
