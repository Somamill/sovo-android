# sovo. for Android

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

## Move listening progress

Long-press an audiobook to export or import a small progress file. On Apple devices the same actions are in the audiobook's details. Import the matching audio separately. The file carries your listening position and bookmarks with notes. Importing preserves your existing bookmarks and asks before replacing your position. Save or share the file with the system picker.

## Build

Use JDK 17, Android SDK Platform 35, Android Build Tools 35.0.1, and zip. Set `ANDROID_HOME` to your SDK if it is outside the default macOS path. Run `./build.sh` to generate `build/sovo-android-unsigned.apk`. For signing, set `SOVO_ANDROID_KEYSTORE` and `SOVO_ANDROID_STORE_PASS_FILE` to protected files for an existing signing key named `sovo`, then rerun the script to produce `build/sovo-android.apk`. Keep the signing key private and back it up. Upgrades must be signed with the same key.

To install a signed build over USB, enable Android USB debugging, authorize your computer, and run `adb install -r build/sovo-android.apk`. The APK is also installable from its GitHub Release via Android's package installer.

sovo. is part of the [dot. suite](https://github.com/Somamill/dot-brand-kit). For feedback, contact [Max Miller](mailto:max@miller-max.com).

[Support on Ko-fi](https://ko-fi.com/somamill)
