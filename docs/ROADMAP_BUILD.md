# Android playback and import integration

Integrates the compact player, cloud file import and iCloud Drive shortcut, speed and bookmarks with current main. The first-session path remains Android's file picker, then local playback with no account. Existing book IDs and file-relative resume offsets remain readable.

- The chapter reader uses a seekable descriptor in a background worker. It reads Nero chapter lists or QuickTime chapter text tracks without loading audio data. Unsupported or malformed chapter tables fall back to file-level playback. Chapter navigation does not change the stored position format.
- Sleep operates in the active media service. The wall-clock option uses Android's monotonic elapsed time. Chapter end uses the next embedded marker or the end of the current file. Fade is optional. Pausing checkpoints the listening position.
- New imports read title, author and embedded artwork on the import worker. Untagged files retain filename or folder titles. A nested folder is treated as one audiobook, with folders and tracks traversed in numeric filename order. Search matches title and author. Cloud file copies preflight space when a provider reports sizes. Long-press removes the library entry and app-managed copies while preserving source files.
- Provider shortcuts still use Android's file picker or the provider's browser. Optional cross-platform sign-in and sync require a deployed shared service and registered clients. See the Apple repository's cloud accounts design.

## Verification

Build using the pinned Android SDK and `./build.sh`. The signed APK was installed on an isolated Android 16 emulator. The parser test in `tests/Mp4ChaptersTest.java` uses FFmpeg-generated 30-second samples with chapter starts at 0, 10 and 20 seconds and titles Opening, Second chapter and Closing. Generate the normal file, remux it with `-movflags disable_chpl` for the QuickTime-only fixture, and truncate a copy for the malformed case. Compile the test together with `Mp4Chapters.java` using `javac -d <classes>` and pass the fixture paths to `java -cp <classes> dev.sovo.player.Mp4ChaptersTest`.

The emulator imported a tagged M4B through the normal folder picker, showed its title and author, navigated to the second embedded chapter, and paused at the 60-second boundary with the screen off and networking disabled. After force-stop and relaunch it resumed at the same position. BOOX hardware, live cloud-provider sessions, and Apple-to-Android account sync require separate testing.

The final emulator build also passed a title search against two books, a paused bookmark jump back into the second chapter, and removal that survived relaunch while leaving the original source file in Documents. A tagged M4B with embedded JPEG art displayed its artwork in the library. All 12 locale resource sets passed key and format-placeholder checks.

## Offline progress handoff

A long press on the library row opens export, import and removal actions. Export reads track durations on the import worker and maps the current position and bookmarks onto the book's full timeline. Import asks for confirmation when the title matches and the two durations are within three seconds. It leaves the source files and unrelated audiobooks alone. Existing two-field bookmarks still load, and imported notes appear in the bookmark list.

The interoperable file is UTF-8 JSON, with `format` set to `sovo.progress`, `version` set to 1, `title`, `durationMs`, `positionMs` and a `bookmarks` array with `positionMs` and `note` per entry. Files are capped at 256 KiB and 1,000 bookmarks. [Apple #50](https://github.com/Somamill/sovo/pull/50) and [Android #10](https://github.com/Somamill/sovo-android/pull/10) are independently usable and share this format. This is file transfer. Account-based automatic sync remains separate.

`tests/PortableProgressTest.java` checks the paired Apple fixture, Unicode, mismatched editions, track boundaries, corrupt or oversized input, and codec round trips. Run it on Android via `javac` with the SDK platform JAR, then `d8` and `adb shell app_process` with the resulting DEX on a test device. The emulator picker test also imported the same note twice, restarted the app and re-exported exactly one imported note alongside both original bookmarks at the expected 12.5-second position.
