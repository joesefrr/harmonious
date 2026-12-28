# Harmonious: version 1 roadmap

Milestones toward the [version 1 goals](goals.md). Each one ends with something that runs on a TV. The order puts the biggest risks, glass performance and playback, first.

## M0: Project setup and glass prototype

- Create the Kotlin and Compose for TV project, with minimum Android 9.
- Add a CI build that produces a debug APK.
- Prototype a liquid glass panel over album art, with a moving D-pad focus.
- Build the frosted fallback for devices without the full effect.
- Measure frame times on the test TV.

**Done when:** the prototype runs on the test TV and we have decided how the glass quality level is chosen.

## M1: Connect to Jellyfin

- Enter a server address, with clear errors for unreachable or unsupported servers.
- Sign in with Quick Connect or username and password.
- Store the session securely, stay signed in, and allow sign out.

**Done when:** a fresh install reaches a signed-in state using only the remote.

## M2: Playback core

- Media3 player inside a `MediaSessionService`, so background playback is part of the design from the start.
- Direct play, with transcoding when the device can't play a file.
- System media controls and remote play/pause/skip keys.
- A temporary album list and a minimal player to drive it.

**Done when:** an album plays through, and keeps playing after pressing Home.

## M3: Library browsing

- Shared glass components and theme, based on the M0 prototype.
- Album list as home (replaced by the home screen in M4.5), covers on the left, with Albums, Artists, Songs, Playlists and Favorites tabs.
- Album and artist detail pages.
- A–Z jump, paging for large libraries, and image caching.
- Search with the on-screen keyboard.
- A persistent mini player.

**Done when:** any track in a large library can be found and played with the remote, and focus returns to where it was after going back.

## M4: Now playing and queue

- Full-screen player with album art, a background tinted from the art, progress and seeking.
- Shuffle and repeat.
- Icons instead of text for the player controls (previous, play/pause, next, shuffle, repeat).
- View, reorder and remove queue items; "play next" and "add to queue".

**Done when:** the queue can be managed entirely from the remote.

## M4.5: Home screen

- Home opens on a banner with a random favorite song (any song if there are no favorites), above three rows: most played songs, random albums to explore, and recently released albums.
- Home, Library, Search and Settings along the top; the album, artist, song, playlist and favorite lists move under Library.
- Most played follows Jellyfin's play counts. Songs played in Harmonious don't count until playback reporting arrives in M6.

**Done when:** every row can be browsed and played from with the remote, and focus returns to where it was after going back.

## M5: Lyrics, playlists and favorites

- Synced lyrics that follow the song, with plain and "no lyrics" states.
- Play Jellyfin playlists.
- Favorite and unfavorite tracks and albums.

**Done when:** lyrics stay in step through seeking and track changes.

## M6: Playback quality

- Gapless transitions, for both direct play and transcoded streams where possible.
- Volume normalization using ReplayGain or Jellyfin's gain data.
- Report playback to Jellyfin, so play counts and recently played stay correct.
- Recover from network drops.

**Done when:** a continuous album plays without audible gaps, and tracks from different albums sit at a similar loudness.

## M7: Release

- Readability and focus pass on the glass design, using bright and dark album art.
- Performance pass on the test TV and on an Android 9 emulator.
- App icon and TV banner.
- README with screenshots and install steps, and a signed APK on GitHub Releases.

**Done when:** someone else can install it and play music from their own server.

## Proposed, not yet confirmed

- **Oldest Jellyfin server:** 10.9, which is where the lyrics and track gain data we rely on are expected to be available. Check this during M1.
- **Playback reporting and seeking controls, shuffle and repeat:** not in the goals, but expected of a music player.

## Needed from you

- The test TV's model and Android version, before M0 is finished.
- A Jellyfin server to develop against, ideally with some albums that have synced lyrics and a gapless album.
