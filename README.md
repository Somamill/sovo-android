# sovo. for Android

<img src="res/drawable-nodpi/launcher.png" width="80" height="80" alt="sovo. app icon">

Local audiobook player for Android phones and BOOX e-ink tablets. Import DRM-free folders and resume offline.

[Android APK releases](https://github.com/Somamill/sovo-android/releases) · [Build instructions](README.md#build)

**Documentation:** English · [日本語](OVERVIEW.ja.md) · [Deutsch](OVERVIEW.de.md)

App interface resources cover 12 languages. Android 13 and later can choose an app language in Settings.

A local audiobook player for your own DRM-free books. The tablet layout uses high contrast and updates the playback slider in five-second steps to limit e-ink redraws.

1. Open **Import audiobook folder** and select one book folder. The app reads the original files in place.
2. Tap the book to play. Files within a folder are ordered by name with numeric sorting, and playback advances to the next file at the end of each chapter.
3. Use the in-app controls or the Android media notification to pause, skip or resume. Drag the position slider, focus it and press an arrow key, or use the accessibility adjustment action to seek. The slider reflects skips made while paused. The app remembers the current file and position for every book.

Supports Android 8.0 and newer. Android's built-in audio decoders determine which files can play. A single M4B plays as one track. The first release does not read embedded chapters, convert files, fetch metadata, sync libraries between devices, or connect to Goodreads. It uses local storage access granted by Android's folder picker, requires no account, and declares no internet permission. Interface strings follow supported system languages with English fallback. Android 13 and up also offer an app language in Android Settings.

## Build

Use JDK 17, Android SDK Platform 35, Android Build Tools 35.0.1, and zip. Set `ANDROID_HOME` to your SDK if it is outside the default macOS path. Run `./build.sh` to generate `build/sovo-android-unsigned.apk`. For signing, set `SOVO_ANDROID_KEYSTORE` and `SOVO_ANDROID_STORE_PASS_FILE` to protected files for an existing signing key named `sovo`, then rerun the script to produce `build/sovo-android.apk`. Keep the signing key private and back it up. Upgrades must be signed with the same key.

To check chapter ordering with the JDK, run the following commands from the repository root.

```sh
mkdir -p build/tests
javac --release 8 -d build/tests src/dev/sovo/player/ChapterOrder.java tests/ChapterOrderTest.java
java -cp build/tests dev.sovo.player.ChapterOrderTest
```

To install a signed build over USB, enable Android USB debugging, authorize your computer, and run `adb install -r build/sovo-android.apk`. The APK is also installable from its GitHub Release via Android's package installer.

sovo. is part of the [dot. suite](https://github.com/Somamill/dot-brand-kit). For feedback, contact [Max Miller](mailto:max@miller-max.com).

[Support on Ko-fi](https://ko-fi.com/somamill)

## Development roadmap

The Android app has a foreground playback service and a scrollable Library. The [feature roadmap](https://github.com/Somamill/sovo-android/pull/7) and [integrated player candidate](https://github.com/Somamill/sovo-android/pull/10) cover chapters, speed, bookmarks and sleep.

- **Resume on a phone and BOOX.** Import a DRM-free audiobook, seek into the second chapter, lock, interrupt audio focus, and restart the process. Check that the same book and position return, that audio plays once, and that Library re-selection preserves playback.
- **Offline import.** Try an unavailable provider, revoked folder access and insufficient space. After access or storage returns, retry once. Expect one playable local copy and a clear recovery action. [Android product flow](PRODUCT_FLOW.md)
- **Playback cost.** Measure idle wakeups while paused and time to resume from the notification. Exercise the candidate’s speed, bookmark and sleep controls before moving on to the [Play bundle](https://github.com/Somamill/sovo-android/pull/2). Keep the proposed ads experiment test-only and the BOOX listening experience ad-free.
