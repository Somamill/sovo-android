# Widget / playback navigation integration candidate

Internal evidence revision: `0.2.0-dev.widget-navigation.1`. App version and package stay at 0.2.0 / 2, `dev.sovo.player`. This is a review stack, not a release.

Pinned inputs:
- Main: `98dabb898f24d53e4963cf030a9ad46cb9e18650`.
- [Widget #23](https://github.com/Somamill/sovo-android/pull/23): `03d65cb96d32a79b8eae9a219eeb08079914b3f4`.
- [Navigation #28](https://github.com/Somamill/sovo-android/pull/28): `c0d2d6ca9dc1a5905820d08270c044264bd26fb9`.

A three-way merge of the actual service files produced one source conflict in `onStartCommand`; therefore these two drafts must not be blindly combined. This stack is based on #23 and carries #28's executable navigation behavior together with a deliberate conflict resolution. Retain the widget action and its private latest-book lookup; do not restart a playing/wanted session on a repeated widget tap; a paused but preparing same-book session must reuse its existing player; promote both foreground-service entry paths before an expired sleep deadline can immediately pause them. Cross-file skips use the same intent/timer semantics as bookmarks. No new permissions, library data migrations, purchases, ad code, or resources are introduced beyond the existing widget candidate.

## Local verification

With actual Android API 36 revision 2, build-tools 36.0.0 and full OpenJDK 21.0.13.1, on Linux:
- Exact method-body controlled boundary harness: widget-only baseline 7/13; this integration 13/13, including new paused-preparing widget regression, active widget no-op, empty history refresh/stop, expired timer foreground ordering. Initial + 20 duplicate OPEN commands produce 1 load instead of 21. These are simulated Android boundaries, not device playback.
- Existing `ResumeSelectionTest`: 9/9.
- Unchanged `bash build.sh apk` completed local unsigned SDK resource compile/link, `javac --release 8`, D8 and zipalign. AAPT package identity unchanged, zipalign verification passed. No signing, distribution, or device installation. The local unsigned package is only build evidence, not a deliverable.

Reproduce:
```sh
python3 tests/check-playback-navigation.py
javac -d /tmp/sovo-resume-check src/dev/sovo/player/ResumeSelection.java tests/ResumeSelectionTest.java
java -cp /tmp/sovo-resume-check dev.sovo.player.ResumeSelectionTest
# With pinned SDK36 and full JDK, unset production signing variables:
env -u SOVO_ANDROID_KEYSTORE -u SOVO_ANDROID_STORE_PASS_FILE bash build.sh apk
```

Before any release, review the two source PRs and this alternative integration stack as a single set. If #23 lands first, this branch carries the reconciled #28 executable behavior; avoid subsequently merging #28 independently without comparison. If #28 lands first, replay #23 against main and resolve the same conflict using this verified result. Documentation from #28 may be reconciled separately. A physical supported Android/BOOX device must still verify cold/warm widget launch, paused preparing resume, duplicate taps, audio focus, expired sleep timer, per-book checkpoint recovery, launcher privacy and RTL. Do not treat local compilation as launcher/runtime validation.

## Chapter search

The existing Chapters dialog filters embedded chapter titles without changing
track order or chapter timestamps. Search is case- and accent-insensitive.
Selecting a filtered row seeks to the original chapter, and Cancel leaves the
current book playing.

Local Android 16 emulator verification used an original silent M4B with three
chapters. Searching “cafe” found “Café 旅行” and selected its exact 60,000 ms
offset. A query with no match displayed the empty state, and Cancel returned
to the player. SDK 36 build and 13 controlled playback checks passed. BOOX
layout and accessibility still require device QA.
