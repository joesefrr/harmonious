# UI/UX review

What to fix in the interface, in the order to fix it. Reviewed on 28 December 2026 at commit `b451f3c`, on the Android TV emulator (API 36), signed in to a real library of 95 albums, 58 artists and 1,108 songs.

## How to use this

- Work through the batches in order. Each one can be its own commit.
- Every item says what is wrong, what to change, where, and when it is done. Tick it off in the table.
- Items 12 and 13 are coded but not ticked. 12 needs a watched cold start, and 13 a look on a slow connection.
- Items 4, 5, 7, 8, 9, 11 and 20 were done for the 1.0.0 release and checked on the same emulator. For 8, the mini player is now one line everywhere and Home's banner and covers shrink while it shows.
- **Seen** means it happened on the emulator. **Code** means it was read in the source and still needs a look on screen.
- Paths are relative to `app/src/main/java/app/harmonious/tv/ui/`. Line numbers are from the commit above.

| Done | # | Problem | Priority | Size | Evidence |
| --- | --- | --- | --- | --- | --- |
| | **Batch 1** | **Focus and accidental actions** | | | |
| [x] | 1 | Focused buttons on the album page turn black | High | S | Seen |
| [x] | 2 | Going to the mini player lands on the seek bar | High | S | Seen |
| [x] | 3 | "You are here" and "focused" look alike | High | S | Seen |
| [x] | 4 | Back doesn't return to the button you came from | Medium | M | Seen |
| [x] | 5 | Sign out has no confirmation | Medium | S | Code |
| | **Batch 2** | **Browsing space** | | | |
| [x] | 6 | Library shows only 3 rows at a time | High | M | Seen |
| [x] | 7 | No clear way back to the tabs from a long list | Medium | S | Seen |
| [x] | 8 | Home rows are cut off by the mini player | Medium | M | Seen |
| | **Batch 3** | **Readability** | | | |
| [x] | 9 | White text on pale art is hard to read | High | S | Seen |
| [x] | 10 | Upcoming lyrics are too faint | High | S | Seen |
| [x] | 11 | Small text is too small for a TV | Medium | S | Seen |
| | **Batch 4** | **Loading and errors** | | | |
| [ ] | 12 | Startup is blank, then shows prototype art | High | M | Seen |
| [ ] | 13 | Nothing has focus while a page loads | Medium | S | Seen |
| [ ] | 14 | Playing without a connection just says "loading…" | Medium | S | Seen |
| [ ] | 15 | Messages push the layout around | Low | S | Code |
| | **Batch 5** | **Content and polish** | | | |
| [ ] | 16 | Track lists repeat the album instead of helping | Medium | M | Seen |
| [ ] | 17 | Artist page and hold-OK menu are missing actions | Medium | M | Seen |
| [ ] | 18 | The playing song isn't marked clearly | Medium | S | Seen |
| [ ] | 19 | Search starts slowly and looks empty | Medium | M | Seen |
| [x] | 20 | "Glass test" is shown to everyone | Low | S | Seen |
| [ ] | 21 | Long names are cut off with no way to read them | Low | S | Seen |
| [ ] | 22 | The screen may sleep during lyrics | Low | S | Code |

Sizes: S is a small change in one or two files, M touches layout or several files.

## What already works, so keep it

- White focus on rows, covers and player buttons is obvious from a distance.
- Lists return to the same row after Back.
- Letter jump is quick and puts focus on the right row.
- The now playing screen is clear and well ordered.
- Every screen checked at 130% system text size held together.

---

## Batch 1: Focus and accidental actions

### 1. Focused buttons on the album page turn black

![The focused Play button is black on a dark panel](ui-review/album-focus.jpg)

**Problem.** Play is focused in this picture, yet it is the least visible button. Its fill measures 1.05:1 against the panel, while the unfocused buttons beside it are bright. Everywhere else, white means focus.

**Cause.** These use the TV library's plain `Button`, whose default focus colour is dark. `NavButton` already works around this.

**Fix.**
- Replace plain `Button` with `NavButton` in `library/DetailScreen.kt:53-55`, `library/PagedColumn.kt:35` and `auth/AuthScreens.kt:111-112, 158-162`.
- Move `NavButton` from `library/TopBar.kt:24` into `components/`, as the sign-in screens will now use it.

**Done when.** No screen uses the default `Button` colours, and the focused button is always the white one.

### 2. Going to the mini player lands on the seek bar

![The mini player's seek bar has focus](ui-review/mini-player-seek.jpg)

**Problem.** Pressing Down from the last Home row focuses the seek bar. The buttons are to its right, so pressing Right is natural, but it skips the song forward 10 seconds each time. This happened during the review.

**Fix.** In `library/MiniPlayer.kt`:
- Make Down into the mini player land on Play/Pause (`focus`).
- Take the seek bar out of focus here and leave seeking to the full player. This also removes the Down-Down loop between the bar and the buttons (lines 33 and 60).
- Let OK on the cover and title open the full player. It is a bigger target than the arrow icon.

**Done when.** From any screen, Down into the mini player lands on Play/Pause, and Left and Right only move between buttons.

### 3. "You are here" and "focused" look alike

![Library, Albums and Artists are all white at once](ui-review/library.jpg)

**Problem.** Library, Albums and Artists are all white here, but only Artists has focus. A thin ring is the only difference.

**Fix.** In `NavButton` (`library/TopBar.kt:24`), keep solid white for focus alone. Show the current page with a faint fill (about 30% white), white bold text and a small underline or dot. `ModeAction` in `components/IconAction.kt` already follows this rule with its dot.

**Done when.** There is never more than one solid white item on screen.

### 4. Back doesn't return to the button you came from

| From | Focus goes to | Should go to |
| --- | --- | --- |
| Queue | Play | Queue button |
| Now playing, opened from the mini player | Last Home card | Mini player's open button |
| Settings | Banner button or last Home card | Settings button |

**Fix.** Remember which button opened a screen, the way `homeSpot` does for Home. Start with `back()` in `library/LibraryViewModel.kt:304`, and `playFocus` in `player/NowPlayingScreen.kt:53-58`.

**Done when.** For each row in the table, opening the screen and pressing Back leaves focus on the button that was pressed.

### 5. Sign out has no confirmation

**Problem.** Sign out acts on one press and also stops the music. It sits directly below the other settings, and signing back in with a remote is slow.

**Fix.** Ask "Sign out of [server]?" in a dialog with Cancel focused first. Reuse the dialog style from `library/QueueMenu.kt`. The button is at `library/SettingsScreen.kt:44`.

**Done when.** A single OK can't sign anyone out.

---

## Batch 2: Browsing space

### 6. Library shows only 3 rows at a time

**Problem.** The picture under item 3 shows 3 of 95 albums. The navigation, tabs, letters and mini player take more than half of the screen. Finding something among 1,108 songs means a lot of scrolling.

**Fix.**
- Hide the top navigation and tabs once focus is in the list, and bring them back when focus moves up. Start in `Browse`, `library/LibraryScreen.kt:106`.
- Make the mini player one line on Library screens: smaller cover, no separate bar row, about 60 dp instead of 88 dp.
- Reduce the row height from about 70 dp to 60 dp in `library/ItemRow.kt`.

**Done when.** At least 5 full rows are visible while something is playing.

**Decision needed.** Albums and artists would suit a grid of covers, like Home, with about 12 visible at once. The [goals](goals.md) ask for rows with the cover on the left, so this review keeps rows.

### 7. No clear way back to the tabs from a long list

**Problem.** From the middle of Albums, 20 presses of Up still hadn't reached the letters. Left does jump to the letter bar, but nothing says so, and it always lands on "#". Back leaves Library altogether.

**Fix.**
- When focus is deep in a list, make the first Back return to the current tab and scroll to the top. A second Back leaves. Change the `BackHandler` in `library/LibraryScreen.kt`.
- Make Left land on the letter of the focused row.

**Done when.** The tabs are one press away from any row.

### 8. Home rows are cut off by the mini player

![The first Home row is half hidden](ui-review/home.jpg)

**Problem.** While music plays, the first row's covers are cut in half and its names are hidden. Lower down, the heading above the focused row can also be sliced by the top edge.

**Fix.** In `library/HomeScreen.kt`:
- Reduce the banner from 216 dp (line 107) to about 160 dp while the mini player is showing.
- When a row gets focus, scroll so that its heading sits just below the top margin (line 81).
- Apply the same start margin after a row has scrolled, so the first visible cover isn't cut by the screen edge.

**Done when.** With music playing, the first row's covers and names are fully visible, and no heading is ever sliced.

---

## Batch 3: Readability

Aim for a contrast of at least 4.5:1 for normal text and 3:1 for large text and icons.

### 9. White text on pale art is hard to read

![White Queue heading on a pale grey background](ui-review/queue.jpg)

| Text | Measured | Aim |
| --- | --- | --- |
| Queue heading on pale art | 2.32:1 | 4.5:1 |
| Settings heading on pale art | 3.32:1 | 4.5:1 |
| "Most played" over the startup circles | 3.38:1 | 4.5:1 |

**Cause.** Home darkens its background when the art is pale, but the other screens don't (`library/LibraryScreen.kt`, the `if (screen == Screen.Home)` shade).

**Fix.** Use the shade on every screen, and base it on the art being shown (`art` in the player, `bannerArt` elsewhere). Its current limit of 40% black may need to be higher for the palest covers. The background also shows vertical streaks, because it is stretched from 8 × 8 pixels (`components/ScreenArt.kt:59`); try 16 × 16 with a stronger blur.

**Done when.** The headings reach 4.5:1 with a nearly white cover.

### 10. Upcoming lyrics are too faint

![Lyrics that are hard to read](ui-review/lyrics.jpg)

**Problem.** Lines other than the current one measure 2.59:1. People read ahead to sing along, so these lines matter.

**Fix.** Raise their opacity from 0.45 to about 0.7 in `player/LyricsPanel.kt:116`. Make the current line larger, so that brightness isn't the only difference. Fade the lines at the top and bottom edges.

**Done when.** Upcoming lines reach 4.5:1, and the current line is still obvious from across the room.

### 11. Small text is too small for a TV

**Problem.** Home card subtitles are 11 sp and their titles 13 sp. The banner label is 12 sp, and player times and album counts are 13 sp.

**Fix.** Define a few shared text sizes and use them everywhere, with nothing under 14 sp. Suggested: 28 for titles, 20 for headings, 16 for body and 14 for captions. Main places: `library/HomeScreen.kt:114, 225, 232`, `library/MiniPlayer.kt:50`, `player/NowPlayingScreen.kt:184`, `components/IconAction.kt:103`, `library/LibraryScreen.kt:162`.

**Done when.** No text on a normal screen is under 14 sp.

---

## Batch 4: Loading and errors

### 12. Startup is blank, then shows prototype art

![Loading text over purple circles](ui-review/loading.jpg)

**Problem.** A cold start showed a black screen, then a grey one, then this. The circles are sample art from the glass prototype, and they don't look like part of the app. The first frame took 12.3 seconds.

That time is from a debug build on an emulator, so expect a release build on a TV to be much faster. Measure it there before working on speed.

**Fix.**
- Add a splash screen with the app icon on a dark background.
- Replace `sampleAlbums()[3]` in `App.kt:22` with a plain dark gradient.
- Show grey placeholder shapes for the banner and covers instead of "Loading…", at the final sizes, so nothing jumps.

**Done when.** No blank or prototype screen appears between launch and Home, and the layout doesn't move when content arrives.

### 13. Nothing has focus while a page loads

**Problem.** While Home or an album loads, no item is highlighted, so the remote seems dead.

**Fix.** Give focus to something that is already there: Home in the top bar, or Play on an album (disabled until its tracks arrive). Move it to the content only if the user hasn't pressed anything.

**Done when.** Something is always highlighted, including on a slow connection.

### 14. Playing without a connection just says "loading…"

**Problem.** With the app's network cut, pressing Play showed "loading…" in the mini player, with no other sign of trouble for at least 5 seconds. The album page also stayed on "Loading…". The code does have error messages, but they come late.

**Fix.** After about 3 seconds without progress, say "Can't reach the server. Still trying…" and offer Try again. Use the same wording in the player, lists and search.

**Done when.** Cutting the network and pressing Play gives an explanation within 5 seconds.

### 15. Messages push the layout around

**Problem.** Notices such as "Added to the queue" are placed between the content and the mini player (`library/LibraryScreen.kt:92-93`). The list should shrink when one appears and grow back 3 seconds later.

**Fix.** Draw them on top of the content, in a small panel above the mini player.

**Done when.** Adding a song to the queue moves nothing on screen.

---

## Batch 5: Content and polish

### 16. Track lists repeat the album instead of helping

**Problem.** On an album page, each track shows the same small cover and the album's name again. Track numbers and lengths are missing.

**Fix.** Show the track number in place of the cover, and the length on the right. Show the artist only where it differs from the album's. Playlists should keep covers. `ItemRow` needs an album version, and `Track` needs a number and a length from the server (`../data/Library.kt`, `../data/JellyfinClient.kt`).

Also start focus on Play instead of the first track, as playing the whole album is the usual reason to open it.

**Done when.** An album page shows number, title and length for each track, and OK straight after opening it plays the album.

### 17. Artist page and hold-OK menu are missing actions

| Place | Add |
| --- | --- |
| Artist page | Play all, Shuffle, Favorite |
| Album and playlist pages | Shuffle |
| Hold-OK menu | Play, Go to album, Go to artist |

Nothing on screen says that holding OK does anything. Show a short hint the first few times a list is opened. The "Artist" and "Playlist" labels under every name in those tabs add nothing; show the number of albums or songs instead.

**Files.** `library/DetailScreen.kt`, `library/QueueMenu.kt`, `library/LibraryViewModel.kt:260`.

**Done when.** An artist can be played with one press, and a song's album can be reached from its menu.

### 18. The playing song isn't marked clearly

**Problem.** In the queue, only the small words "Now playing" mark the current song. Album and song lists don't mark it at all. The focused row also grows until it touches the Move up button.

**Fix.** Add a small equaliser or play icon and bold text to the current song in the queue, albums, playlists and Songs. In `player/QueueScreen.kt`, remove the row's focus scaling or widen the gap to the buttons, and disable Move up on the first song and Move down on the last.

**Done when.** The current song can be found at a glance when focus is elsewhere.

### 19. Search starts slowly and looks empty

**Problem.** Opening Search focuses the box but doesn't open the keyboard, so it takes another press. Below it is an empty panel with small text in the corner. Songs come after up to 20 albums, so a song can be far down.

**Fix.** In `library/SearchScreen.kt`:
- Open the keyboard straight away.
- Fill the empty panel with recent searches.
- Show about 5 artists and 5 albums before the songs, with "Show all" for the rest.
- Centre the empty and no-result messages, and repeat the search in them: "Nothing matches 'xyz'".

**Done when.** Typing can start with one press from Home's Search button, and songs are within about 10 rows.

### 20. "Glass test" is shown to everyone

**Fix.** Show it only in debug builds with `BuildConfig.DEBUG`, in `library/SettingsScreen.kt:43` and `auth/AuthScreens.kt:112`. Use the space in Settings for the app version, which helps with bug reports.

**Done when.** A release build has no Glass test button.

### 21. Long names are cut off with no way to read them

**Problem.** Names such as "Doo-Wops & Hooliga…" are cut on Home, and so are titles in the lyrics view and on album pages.

**Fix.** Scroll the text sideways while its item has focus, using Compose's `basicMarquee`. Allow two lines for the title on album pages.

**Done when.** Focusing a cut-off name shows all of it.

### 22. The screen may sleep during lyrics

**Problem.** The app never asks to keep the screen on, so the TV's screensaver can cover the lyrics in the middle of a song.

**Fix.** Keep the screen on only while lyrics are showing and music is playing. Leave the screensaver alone elsewhere, to protect OLED screens.

**Done when.** Lyrics stay visible for longer than the TV's screensaver delay.

---

## Not covered

- **Sign-in screens.** They were read in the code, not opened, to keep the emulator signed in. Items 1 and 20 apply to them.
- **Offline start.** Cutting the network while the app was running was tested, but not launching without one.
- **A real TV.** Smoothness, startup time and viewing distance can't be judged on an emulator.
- **The blur and frosted glass versions** used before Android 13.
- **TalkBack** and other accessibility services.

Before M7, repeat items 1, 3, 9 and 10 on the test TV with one very bright and one very dark cover.
