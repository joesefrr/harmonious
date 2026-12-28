# Harmonious

A Jellyfin music player for Android TV and Google TV, with a liquid glass look. It can sign in to a Jellyfin 10.9+ server, browse and search the music library from a home screen with a featured song and rows of covers, and play in the background, with a full now playing screen and a queue you can edit. Now playing shows lyrics where the server has them, following the song when they are timed. It evens out loudness using the server's gain data, tells the server what you play, and carries on after the network drops. Hold OK on a song, album or playlist to play it next, add it to the queue or mark it as a favorite.

- [Goals](docs/goals.md)
- [Roadmap](docs/roadmap.md)
- [Glass prototype: how to test it](docs/m0-glass-test.md)

## Building

Open the folder in Android Studio, which brings its own JDK and offers to install the Android SDK, then run the `app` configuration on a TV or TV emulator.

From a terminal with JDK 17+, the Android SDK and Gradle 9.9.4:

```
gradle testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.
