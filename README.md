# Harmonious

A Jellyfin music player for Android TV and Google TV, with a liquid glass look. It can sign in to a Jellyfin 10.9+ server, browse and search the music library from a home screen with a featured song and rows of covers, and play in the background, with a full now playing screen and a queue you can edit, where one button adds 20 similar songs. Now playing shows lyrics where the server has them, following the song when they are timed. A visualizer can move with the music, as bars, a ring round the cover or a glow behind the screen. It evens out loudness using the server's gain data, tells the server what you play, and carries on after the network drops. Hold OK on a song, album or playlist to play it next, add it to the queue or mark it as a favorite.

![The home screen with a song playing](docs/screenshots/home.jpg)

| Now playing | Library |
| --- | --- |
| ![The full-screen player](docs/screenshots/now-playing.jpg) | ![The album list](docs/screenshots/library.jpg) |

## Install

You need a TV or box running Android TV or Google TV with Android 9 or later, and a Jellyfin 10.9+ server with a music library.

Download `harmonious-<version>.apk` from [Releases](https://github.com/joesefrr/harmonious/releases/latest), then install it one of these ways.

**With the Downloader app (no computer needed)**

1. On the TV, install **Downloader** (by AFTVnews) from the Play Store.
2. In the TV's settings, allow Downloader to install unknown apps. It is usually under **Apps → Security & restrictions → Unknown sources**.
3. In Downloader, enter the APK's link from the releases page, then choose **Install**.

**With a computer and `adb`**

1. On the TV, open **Settings → System → About** and select **Android TV OS build** seven times to turn on developer options.
2. In **Developer options**, turn on USB (or network) debugging, and note the TV's IP address.
3. On the computer, with [platform-tools](https://developer.android.com/tools/releases/platform-tools):

```
adb connect <TV address>
adb install harmonious-<version>.apk
```

Menu names differ a little between TV makers.

## First run

Enter your server's address, for example `192.168.1.20:8096` or `https://music.example.com`. Then sign in with the Quick Connect code (enter it in Jellyfin on your phone or computer) or with your username and password.

Updates install over the old version and keep you signed in.

## More

- [Goals](docs/goals.md)
- [Roadmap](docs/roadmap.md)
- [Web version: prototype and how to test it](web/README.md)
- [Glass prototype: how to test it](docs/m0-glass-test.md)
- [Releasing](docs/releasing.md)

## Building

Open the folder in Android Studio, which brings its own JDK and offers to install the Android SDK, then run the `app` configuration on a TV or TV emulator.

From a terminal with JDK 17+, the Android SDK and Gradle 9.9.4:

```
gradle testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. For signed release builds, see [Releasing](docs/releasing.md).
