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

# Version 1.1

Built in this order, after the version 1 milestones.

## M8: Glass edges on Android 12

- Add a bright rim and soft inner glow to the blurred glass used on Android 12.
- Check text readability and smoothness on the test TV.

**Done when:** the highlighted edges show on the test TV without new stutter.

**Status:** closed. The edges were checked on an Android 12 TV emulator; the look and smoothness on the test TV are still unchecked.

## M9: Shuffle and Play

- Play and shuffle icons at the end of the highlighted row on the Songs, Favorites, Albums and Playlists tabs, reached by pressing right.
- Play starts from that row and carries on down the list. Shuffle starts with a song from that row, then mixes songs from the whole tab.
- Shuffle on album and playlist pages, which already have Play, with the buttons under the title.
- Queue up to 500 songs, the current limit. Shuffle draws them from the whole list, not just the first 500.
- Artists are not included.

**Done when:** each of those views can be played or shuffled with the remote.

## M10: Quick actions

- Play/pause and open player buttons at the top right of every browsing screen, near Settings. Search, Settings and detail pages have no top bar today.
- Play pauses or resumes the current song. With nothing playing, it starts random songs from the whole library.

**Done when:** music can be started, paused and opened from any browsing screen.

**Changed after trying it:** the buttons are only on the home and library screens. On album, playlist, artist, search and settings screens they repeated the player bar at the bottom.

## M11: Add similar songs

- A button on the player screen, always shown, that adds 20 similar songs to the end of the queue.
- Use Jellyfin's Instant Mix suggestions, skipping songs already queued.

**Done when:** each press extends the queue without repeats, or says that there is nothing more to add.

**Status:** closed. Checked on an Android 12 TV emulator against a real library; not yet checked on the test TV.

# Version 1.2

## M12: Visualizer

- Three styles that move with the music on the player screen and rest when paused:
  - **Bars:** spectrum bars along the bottom.
  - **Ring:** bars circling the cover, which turns round while this style is on.
  - **Glow:** coloured light behind the screen that pulses with the bass.
- A Visualizer button beside Add similar, in both the player and lyrics views, steps through Off, Bars, Ring and Glow. It starts Off, and the choice is remembered.
- Shown in the player and lyrics views, with no full-screen mode. See the [mockup](mockups/visualizer.html).
- With lyrics shown, Bars and Ring are drawn faintly inside the lyrics box, behind the words, and the words stay readable. The ring is large and centred, with no cover inside it. Glow stays behind the whole screen.
- Read the sound from the app's own player, so no microphone permission is needed.
- Keep remote navigation smooth on the test TV.

**Done when:** each style stays in time with the song on the test TV without making the remote feel slower.

**Status:** closed. Checked and working.
