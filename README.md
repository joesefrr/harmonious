# Harmonious

A Jellyfin music player for Android TV and Google TV, with a liquid glass look. It can sign in to a Jellyfin 10.9+ server, browse and search the music library, and play in the background; the full now playing screen is not built yet.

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
