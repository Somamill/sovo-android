# sovo. for Android

<img src="res/drawable-nodpi/launcher.png" width="80" height="80" alt="sovo. app icon">

Local audiobook player for Android phones and BOOX e-ink tablets. Import DRM-free folders and resume offline.

[Android APK releases](https://github.com/Somamill/sovo-android/releases) · [Build instructions](README.md#build)

**Documentation:** English · [日本語](OVERVIEW.ja.md) · [Deutsch](OVERVIEW.de.md)

App interface resources cover 12 languages. Android 13 and later can choose an app language in Settings.

A local audiobook player for your own DRM-free books. The tablet layout uses high contrast and updates the playback slider in five-second steps to limit e-ink redraws.

1. Open **Import audiobook folder** and select one book folder. The app reads the original files in place.
2. To import from **Google Drive, OneDrive, Dropbox, Box, MEGA or iCloud Drive**, tap **Import from cloud** and choose the service. Select the audio in Android’s file picker if the provider is listed there. Otherwise, open the service, download the audio, then choose it from Downloads. Select all audio files for one book together. sovo. copies them to app storage for offline playback.
3. Tap the book to open the player. Pull down on its top handle to return to the library while audio continues. Tap the current book shortcut to reopen the player. The most recently played book appears first. Enable **Compact library** for shorter rows. Files within a folder are ordered by name with numeric sorting, and playback advances to the next file at the end of each chapter.
4. Use the in-app controls or the Android media notification to pause, skip or resume. The app remembers the current file and position for every book.

Supports Android 8.0 and newer. Android's built-in audio decoders determine which files can play. M4B files with embedded chapters expose a chapter list. sovo. reads local tags and cover art during import. Cross-device account sync, conversion, online metadata lookup and Goodreads remain future work. sovo. uses Android’s Storage Access Framework with the access you grant and declares no internet permission. The provider’s app or browser handles sign-in and downloading. Provider availability inside the picker varies by device and installed apps. For iCloud Drive on Android, open the iCloud website and sign in to your Apple Account there. Download the audio and then import the files into sovo. This does not connect to the native sovo. iCloud sync container. Imports are local copies, with no ongoing cloud sync. Interface strings follow supported system languages with English fallback. Android 13 and up also offer an app language in Android Settings.

Use **Speed** to choose a narration pace for each book. **Bookmarks** saves a chapter and time you can return to later. See the [playback milestone notes](docs/PLAYBACK_MILESTONE.md) for verification and planned work.

**Chapters** shows embedded M4B chapter titles and jumps to their start. **Sleep timer** offers 15–60 minute presets, an end-of-chapter option, and an optional fade. **Search books** filters by title and author. Long-press a book to remove it from your library. The source audio stays where you imported it from. See the [integrated playback notes](docs/ROADMAP_BUILD.md) for the tested flow and current scope.

## Home screen widget (development candidate)

Add **Continue listening** from a supported launcher’s widget picker. The widget is generic for privacy: it shows no title, author, cover, location or listening position. Tap its action to resume the most recently played local audiobook from the saved position; tap the sovo. heading for the library. Before any playback history exists, the action opens the library instead. It has no periodic refresh or background autoplay. No network or new permission is required. Launcher support, rendering and tap behavior require native device verification, including BOOX.

Apple editions already have WidgetKit Continue, Recent Books and Player widgets; this Android candidate is a separate native implementation with the same resume purpose, not live cross-device sync. Windows/Linux desktop previews use their existing in-app player and library, not operating-system widgets.

### Widget acceptance checks

On a phone and supported BOOX launcher: add two widget instances, launch the empty library, import a book without playing (still Library), play and pause, tap Continue after process death, compare saved chapter/position, tap again during playback (no restart), remove the latest book (fall back to earlier listened book), remove the last listened book (Library), remove/re-add widget, verify offline and launcher restart, RTL, font scaling, TalkBack and e-ink legibility. No title/cover/position should appear in launcher content. Do not claim native parity until these pass.

```sh
mkdir -p build/tests
javac --release 8 -d build/tests src/dev/sovo/player/ResumeSelection.java tests/ResumeSelectionTest.java
java -cp build/tests dev.sovo.player.ResumeSelectionTest
```

## Move listening progress

Long-press an audiobook to export or import a small progress file. On Apple devices the same actions are in the audiobook's details. Import the matching audio separately. The file carries your listening position and bookmarks with notes. Importing preserves your existing bookmarks and asks before replacing your position. Save or share the file with the system picker.

## Build

Use JDK 17, Android SDK Platform 36, Android Build Tools 36.0.0, zip and unzip. Set `ANDROID_HOME` to your SDK if it is outside the default macOS path. Run `./build.sh` to generate `build/sovo-android-unsigned.apk`. For signing, set `SOVO_ANDROID_KEYSTORE` and `SOVO_ANDROID_STORE_PASS_FILE` to protected files for an existing signing key named `sovo`, then rerun the script to produce `build/sovo-android.apk`. Keep the signing key private and back it up. Upgrades must be signed with the same key.

To build a Play App Bundle, point `BUNDLETOOL_JAR` to the [official bundletool release](https://github.com/google/bundletool/releases/tag/1.18.3) and run `bash build.sh aab`. This validates the unsigned bundle and writes `build/sovo-android-unsigned.aab` for signing with the Play upload key.

To check chapter ordering with the JDK, run the following commands from the repository root.

```sh
mkdir -p build/tests
javac --release 8 -d build/tests src/dev/sovo/player/ChapterOrder.java tests/ChapterOrderTest.java
java -cp build/tests dev.sovo.player.ChapterOrderTest
```

To measure Speech clarity on the Android reference DSP, point the check at the AOSP `frameworks/av/media/libeffects/dynamicsproc/dsp` directory and your Eigen 3 include directory. It uses a C++17 compiler and JDK 17 to measure speech, rumble, hiss and peak headroom at 44.1 and 48 kHz.

```sh
bash tests/reference/check-speech.sh "$AOSP_DYNAMICS_DSP" "$EIGEN_INCLUDE"
```

To install a signed build over USB, enable Android USB debugging, authorize your computer, and run `adb install -r build/sovo-android.apk`. The APK is also installable from its GitHub Release via Android's package installer.

sovo. is part of the [dot. suite](https://github.com/Somamill/dot-brand-kit). For feedback, contact [Max Miller](mailto:max@miller-max.com).

[Support on Ko-fi](https://ko-fi.com/somamill)

## Development roadmap

The Android app has a foreground playback service and a scrollable Library. The [feature roadmap](https://github.com/Somamill/sovo-android/pull/7) and [integrated player candidate](https://github.com/Somamill/sovo-android/pull/10) cover chapters, speed, bookmarks and sleep.

- **Resume on a phone and BOOX.** Import a DRM-free audiobook, seek into the second chapter, lock, interrupt audio focus, and restart the process. Check that the same book and position return, that audio plays once, and that Library re-selection preserves playback.
- **Offline import.** Try an unavailable provider, revoked folder access and insufficient space. After access or storage returns, retry once. Expect one playable local copy and a clear recovery action. [Android product flow](PRODUCT_FLOW.md)
- **Playback cost.** Measure idle wakeups while paused and time to resume from the notification. Exercise the candidate’s speed, bookmark and sleep controls on a phone and BOOX device. Keep the proposed ads experiment test-only and the BOOX listening experience ad-free.

Playback starts immediately. sovo. automatically samples quiet tracks for speech clarity and preserves original playback on unsupported audio routes.
