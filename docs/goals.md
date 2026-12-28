# Harmonious: goals

A music player for Android TV and Google TV that connects to a Jellyfin music library. The aim is a better TV interface for Jellyfin music, with a liquid glass look.

## Audience

Public and open source, distributed as APKs through GitHub for sideloading. It has to work with other people's Jellyfin servers and TV devices, not only ours. A Play Store release is not a goal for now.

## Problems to solve

| Problem with current Jellyfin TV apps | What Harmonious does |
| --- | --- |
| Browsing is clunky with a remote | Library lists with cover art, built for the D-pad |
| Video-first UI where music is an afterthought | Music only, designed around album art |
| Weak now playing screen | Full-screen player with synced lyrics and queue control |
| Playback problems | Gapless, direct play, level volume, keeps playing in the background |

## Version 1

### Connection

- Sign in to a Jellyfin server, including with Quick Connect so passwords don't have to be typed with a remote.

### Browsing

- Home has a banner with a random favorite song, above rows for most played, exploring the library and recently released albums.
- Library has tabs for Albums, Artists, Songs, Playlists and Favorites. Each row has its cover on the left of the name.
- A–Z jump for large libraries.
- Basic search with the on-screen keyboard.

### Now playing

- Full-screen player with album art.
- Synced lyrics, using what Jellyfin provides.
- View and reorder the queue.
- Play Jellyfin playlists and favorite tracks.

### Playback

- Gapless between tracks.
- Direct play of original files (such as FLAC), transcoding only when the device can't play them.
- Volume normalization using ReplayGain or Jellyfin's gain data.
- Keeps playing after leaving the app, with system media controls.

## Design: liquid glass

- Apple-style liquid glass: glossy, refractive edges and layered depth.
- The focused item must be obvious from across the room, and text must stay readable over any album art.
- Devices that can't render the full effect fall back to frosted tints over pre-blurred art.
- Smooth remote navigation takes priority over visual effects.

## Out of scope for version 1

- Video of any kind, including music videos.
- Offline downloads.
- Metadata or artwork editing, and server administration.
- Phone and tablet layouts.

## Later ideas

- Voice search.
- Screensaver / ambient now playing view.

## Technical direction

- Kotlin with Jetpack Compose for TV.
- Media3 (ExoPlayer and MediaSession) for playback.
- Official Jellyfin Kotlin SDK.
- Minimum Android 9. Real-time blur needs Android 12+, and custom refraction shaders need Android 13+.

## Testing

The first test device is a TV with built-in Google TV. These often have modest graphics hardware, so the glass effect should be prototyped on it early.

## Open questions

- What is the test TV's model and Android version?
- What is the oldest Jellyfin server version to support?
- How is the glass quality level chosen: by Android version alone, or by measured performance?
