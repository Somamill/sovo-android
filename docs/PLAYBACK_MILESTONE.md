# Android playback milestone 1

## Scope and baseline

The first user task in [PRODUCT_FLOW.md](../PRODUCT_FLOW.md) is to import a book, start listening and return to the same place. On main at `328ab26`, a two-file fixture already played and showed chapter and transport controls. The player had no on-screen speed or bookmark controls. This slice adds both while keeping the folder importer and existing playback records compatible. It starts the first [roadmap milestone](https://github.com/Somamill/sovo-android/pull/7).

## Implementation

- Per-book speed uses the existing progress preferences, with 1× as the default for old books. The media session publishes the actual rate. Changing speed while paused saves the preference and applies it when playback resumes.
- Bookmarks store the existing book ID, track index and offset. The list is ordered by position. Adding the same exact position is idempotent. A saved entry can be opened or removed. Bookmark preferences are separate from the position checkpoint, and no audio is copied or changed.
- A bookmark can jump to another track without starting a paused book. Seeking is asynchronous, so the service retains the requested position while a seek is outstanding and starts resumed playback after seek completion. Changes tied to a previous book or released player are ignored.
- Speed and bookmark dialogs use native Android controls. The book title, transport and seek slider stay in their original order. Resource strings cover the project's 12 languages.

## Reproduce

Build with the pinned Android SDK Platform 35, Build Tools 35.0.1 and JDK 17. Use the existing test signing configuration when updating an installed copy.

```sh
./build.sh
adb -s "$ANDROID_SERIAL" install -r build/sovo-android.apk
adb -s "$ANDROID_SERIAL" shell am start -W -n dev.sovo.player/.LibraryActivity
adb -s "$ANDROID_SERIAL" shell dumpsys media_session
git diff --check
```

Import a folder with two DRM-free MP3 files. Open the book and change speed while playing and while paused. Check the playing rate or paused state in the media session. Add a bookmark, move away, return to it, and remove it. Pause, force-stop the app with `adb -s "$ANDROID_SERIAL" shell am force-stop dev.sovo.player`, relaunch and reopen the same book to verify saved speed and position.

## Results

On the Android 16 emulator, updated the same signed installation and reopened the existing two-file synthetic MP3 book. The app reported 1.5× during playback, stayed paused while changing to 1.25×, and restored 1.25× and the saved position after force-stop and relaunch. Bookmark add, jump and removal passed. A separate jump from a paused chapter 2 to a chapter 1 bookmark stayed paused. Inspected the player capture and checked resource keys and format placeholders in all 12 locales. These checks used an existing test library.

Embedded chapters inside an M4B, the sleep timer, and Android Auto remain future milestones. This slice uses existing file-level chapters. The BOOX hardware, denied permissions and headset route interruption require separate evidence.
