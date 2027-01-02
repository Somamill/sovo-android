# Product engine roadmap — sovo-android

**Audit baseline:** January 2, 2027, default branch `356f5db0b7fb0eb865ba5eb898c638e316795f70`. This is a prioritized proposal with existing candidate references; it does not certify feature availability or approve publication. Current release status must be verified independently.

## Core purpose and source state

Android phone and BOOX audiobook player for local authorized DRM-free files. Main README describes SAF folders/files, iCloud/other cloud via provider picker/download, M4B chapters, speed, bookmark, sleep, foreground media notification, compact/e-ink view, portable progress file. Hardware-specific behavior is not guaranteed by source. Native Apple sibling is [sovo](https://github.com/Somamill/sovo); separate desktop catalogue is listen-desktop. Cross-device sync and metadata provider work remain proposal. Existing [#7](https://github.com/Somamill/sovo-android/pull/7) and [#10](https://github.com/Somamill/sovo-android/pull/10) roadmap/integration are not duplicate new tasks.

| Priority / engine | Implementation | Acceptance |
| --- | --- | --- |
| P0 Playback state / widget | `src/dev/sovo/player/PlaybackService.java`, `SkipTarget.java`, `LibraryActivity.java`. [#30](https://github.com/Somamill/sovo-android/pull/30) alternative integration stack #23+#28, host tests and unsigned SDK36/JDK21 build; no actual hardware claim. Review once; do not apply constituent overlapping diffs twice. [#24](https://github.com/Somamill/sovo-android/pull/24) alternate M4B refs and [#22](https://github.com/Somamill/sovo-android/pull/22) multilingual order. | Android 8/9/current and real BOOX; 20 repeated taps in slow preparation, exact single player, pause/manual cross-track bookmark, lock/headset/focus interruption, natural completion and sleep wall-clock/chapter/fade, no e-ink extra polling. Widget correct route and no private title leak. |
| P1 Storage and discovery | `Books.java` uses UUID, title, author and explicit URI list; `OfflineImport.java` SAF import. Add idempotent folder rescanning with user-confirmed move/rename candidate relinking; portable file references must not assume same Android URI across devices. Distinguish same title different editions and missing media. | 3 books renamed/moved, duplicate names and matching digest with conflicting identity ask user instead of silently replacing. Saved checkpoint/bookmarks survive move, revoked provider and insufficient storage have visible actionable retry. No originals removed, exact rollback on cancel. |
| P1 Metadata & navigation | `Books.java`, `ChapterOrder.java`, `Mp4Chapters.java` implement user-controlled filters (started/finished/unstarted), local narrator/series and metadata corrections; optional diagnostic for unsupported format, malformed chapter refs or low-space import. Show explicit source status and affected track. | Japanese full-/half-width and mixed numerals, embedded duration/chapter bounds, duplicate chapter titles and audio decoder denial fixture; stable sorted track order, filters/search and accessibility, no broken book from rejected track. |
| P1 Portable notes engine | `PortableProgress.java` existing progress transfer. Extend versioned local contract only in coordination with sovo native/desktop; support optional user-created character notebook, notes export and private session-duration stats excluding pause/idle; no account or AI generation required. | Round trip two versions, 100 bookmarks/notes, same ID different edition conflict preview, older clients fail safely or preserve unknowns, no private media or network. E-ink does not redraw every clock tick; user can opt out. |
| P2 Provider / accessory support | Optional official Audiobookshelf sync/download and metadata import, separate network capability/privacy review; Android Auto only after policy/device support. Preserve SAF offline path as default and no network permission change until explicit scope/test approval. | Consent, supported server versions, offline cached audio, failed auth/URL, no duplicate job/progress, real headset/auto route. Do not claim available without native approval. |
| P2 Sleep refinement | Optional sensor nudge after fade or simple accessible timer extension, default off. Playback service keeps one timer state; no sensor capture outside this explicit session. | Synthetic event and real interactions: false-positive movement ignored, pause/resume starts once, timer end-of-chapter clamps exact position, disabled setting yields no sensors; check battery and BOOX. |

## Competitors and design

[Voice](https://github.com/PaulWoitaschek/Voice) and its [release notes](https://github.com/PaulWoitaschek/Voice/releases) show folder-once library, Audiobookshelf integration, optional fade nudge and file diagnostics. [Smart AudioBook Player](https://play.google.com/store/apps/details?id=ak.alizandro.smartaudiobookplayer) shows book statuses and character notes. [Listen Audiobook Player](https://play.google.com/store/apps/details?id=com.acmeandroid.listen) offers folder sync and bookmark progress across devices; [Audiobookshelf](https://audiobookshelf.org/docs/documentation/introduction/) documents server-side progress and chapter metadata. Use behavioral references, not GPL copying or protected audio. Differentiate via simple native local experience, secure SAF and e-ink responsiveness.

## Commercial and evidence limits

#26 mock purchase, #27 isolated billing and #29 official sample ads are drafts/test-only. No live ads/charge, no consent changes; BOOX/e-ink route ad-free, no forced cloud account. The owner does not need APK attachments. Device-ready signed artifact and actual Play release are separate stages. Keep app version, package name, permission and locale contracts; no GitHub Actions enablement.

## Shared data contract and physical listening gates

Use stable content fingerprint/edition ID with user-confirmed collision repair; no URI is a cross-platform ID. [Audiobookshelf server backups](https://audiobookshelf.org/docs/documentation/server-management/backups/) separates backups from media. Separate metadata/progress-only and explicit medium-inclusive archive with storage estimate, checksums, dry-run restore, atomic stage/validation and recoverable old state on failure. Android user-mediated picker/share only; no silent filesystem sweep or network permission expansion. One playback state machine (idle/preparing/playing/paused/interrupted/completed/failed), one session generation, bounded import/artwork decode. Test repeated play/seek/interrupt while loading, user disabled rewind setting, native notification/VoiceOver-equivalent TalkBack and BOOX. Future optional same-version authorized SRT/VTT local sidecar and imported document reference shared with Apple/desktop only after producer/consumer tests; no media or subtitle fetching.

See [LLM_PRODUCT_HANDOFF.md](LLM_PRODUCT_HANDOFF.md) for the implementation and evidence workflow.

## Competitor field research (January 2, 2027)

See [COMPETITOR_FIELD_NOTES.md](COMPETITOR_FIELD_NOTES.md) for observed competitor screenshots, publicly indexed YouTube walkthrough metadata, anecdotal Reddit friction, step-by-step workflow design and concrete additional acceptance tests. Resolve any overlapping candidates before coding; no new feature or runtime claim follows from these notes.

## BookPlayer and Apple Books audiobook study

See [BOOKPLAYER_APPLE_BOOKS_DEEP_DIVE.md](BOOKPLAYER_APPLE_BOOKS_DEEP_DIVE.md) for official visual evidence, GPLv3 behavior-only reference, independent feedback, source-gap matrix and exact implementation/acceptance gates. Prioritize playback correctness and native gesture UX before features; reconcile existing candidates, no release claims.

## Implementation queue (agent-ready, January 2, 2027)

This is the next work queue, not completed work. IDs are stable; the coding agent selects the first unblocked P0 task, then P1. Start by reading the current main, AGENTS.md, repo instructions, current open PR heads and review state. Reproduce against the exact source, pull relevant reviewed candidate changes into one isolated branch, don't double-apply a stack. Each task must produce a failing test or measurable baseline, implementation, passing regression, actual platform evidence where specified, and one scoped pushed PR. Do not work on Max's active checkout, run concurrent shared simulator/signing lanes, enable hosted CI, release/upload, use personal media, or change ads/payment/store settings. Authorized local or synthetic fixtures only. Record evidence in this same roadmap after completion: status (proposed/in progress/blocked/source-tested/native-tested/merged/released), base and final SHA, PR, exact command + result and test count, device/OS, before/after measurement, residual blocked gates and next task. Never label host-only or source checks native or production-ready. Update only the completed task status after verification; don't merge other people's work. Keep changes reversible and accessible.

### ANDSOVO-01 — P0, unify playback and private widget stack
- Main `356f5db0b7fb0eb865ba5eb898c638e316795f70`; #30 `47a763fe11281d70fd75db8f354a07d99805275d` stacked #23, alternative incorporates #28, 13/13 navigation + 9 widget host, actual unsigned SDK36/JDK21. Do not double-apply #28. `PlaybackService.java` OPEN/RESUME_LATEST/load/navigateToTrack, `LibraryActivity.java`, ResumeSelection candidate. 
- Implement/verify native actual route: empty widget opens library without title/cover, latest resumed after process death, paused chapter navigation stays paused, repeated widget tap doesn't restart, stale callback cannot advance. Run candidate `python3 tests/check-playback-navigation.py`, README javac ResumeSelectionTest, `bash build.sh` per documented SDK/JDK invocation; physical Android8/9/current + BOOX launcher and focus, no attached APK.

### ANDSOVO-02 — P0, focus, sleep and exact timeline
- Dep 01. `PlaybackService.java` ready/wantsPlay, load, play/pause/navigateToTrack, setSleep/checkSleep/pauseForSleep; existing track-boundary sleep guard. Add explicit origin/generation, duck vs route loss, no timer rearm from focus restore, stale prepare cannot resume wrong book. Chapter boundary inside same MP4 exact, no bleed next audio; terminated service persists.
- Deterministic host sequences: 100 interruption/seek/pause races, three tracks, audio boundary waveform, deliberate re-listen vs passive restore, BOOX low redraw. Actual native headset/phone call and Android media-service process kill with accurate resume; existing ChapterOrderTest and SkipTargetTest + candidate navigation regression.

### ANDSOVO-03 — P0, resilient chapter parser and SAF import
- Review #24 `cc06d8b6c33ece9ccefbc48b1edfebf24d61e224` first usable QuickTime chapter reference 14/14 host, #22 ordering. `Mp4Chapters.java`, `ChapterOrder.java`, `Books.java`, `OfflineImport.java`. Validate all candidate references bounded, malformed zero markers fall back playable no chapters, import review group multi-disc order natural, per-item failure/relink stable identity, no file mutation.
- README `javac --release 8 -d build/tests src/dev/sovo/player/ChapterOrder.java tests/ChapterOrderTest.java` then `java -cp build/tests dev.sovo.player.ChapterOrderTest`; existing Mp4ChaptersTest plus #24 fixtures, physical SAF revoked mid-copy, zero length/20+ files/low disk. No source deletion.

### ANDSOVO-04 — P1, player and library UX
- Dep 01/02. `LibraryActivity.java` main player, MediaSession state; one dominant transport, one scrubber, chapter/total remaining, explicit Undo/seek history, playback speed increments tested range/reset, new independent listen-through and private manual bookmarks. No duplicate labels/competing gestures. 
- Test 20h synthetic book, 3 separate books and narrators, chapter previous threshold, paused seek, reload exact position, escape Back, TalkBack, RTL, screen text scaling, BOOX no animation/high contrast. Measure input latency/resume and idle wakeups before/after; native not inferred.

### ANDSOVO-05 — P1, stable portable progress and editions
- Dep 03. `Books.java` IDs and `PortableProgress.java` existing progress JSON import/export (asks before replacing). Add versioned stable edition/content fingerprint, explicit unknown, source relink, event revision/conflict choice with deliberate rewind, never auto-reset or wrong narrator merge. Apple/desktop schema agreement.
- PortableProgressTest + new golden shared vectors, duplicate title/different narrators, SD card moved, stale/offline events, bookmark retention, cancellation/restore; actual two-device portable roundtrip only authorized files, no forced sync account.

### ANDSOVO-06 — P2, platform-safe polish
- Dep 01/04. Implement widget and Wear/car only with platform support (no availability claim yet), settings locally and accessibility; existing #29 ad QA/#27 billing remain separate test-only, BOOX permanently ad-free. No APK deliveries/no release.
- Run README candidate build and existing tests, local physical notification/headset/launcher, speech quality test `bash tests/reference/check-speech.sh "$AOSP_DYNAMICS_DSP" "$EIGEN_INCLUDE"` only with reviewed local dependencies; test restore no ads in player, log supported platform/unknowns.

## Android execution roadmap (2027-01-02)

See [Android product engine and native acceptance gates](ANDROID_PRODUCT_ROADMAP.md) for source-audited native priorities, exact candidate boundaries, Material/adaptive UI, device and Play gates. Existing numbered tasks remain authoritative; Android subtask suffixes refine them, no duplicate implementation. No Play publication or live commerce verified.

## Code candidate: scalable portable progress timeline (2027-01-02)

- [sovo-android #32](https://github.com/Somamill/sovo-android/pull/32), head `972f3323dc7c79eeb630ea5dcefd0e21c4384fa8`, main `356f5db0`. Refines ANDSOVO-05: binary search over cumulative endpoints instead of linear track scans when locating portable positions/bookmarks. Internal boundaries still select the next track; final boundary stays at final track end; input clamping unchanged.
- Actual Java source-file runner JDK21 with SDK36 type definitions and minimal bookmark fixture: 50,007 exact cases on 100,000 synthetic tracks, same checksum 2499800005; 483ms baseline→10ms candidate (illustrative host measurement, no physical performance claim). Existing JSON suite and Android native import/seek/device playback remain gate.
- Reconcile with #30 integrated widget/playback and current main, run `PortableProgressTest` on the project's supported host/Android SDK and actual portable import with multiple editions; no APK delivery, CI, or store ad/billing activation.

## Competitor video workflow pass 2 (2027-01-02)

See [VIDEO_RESEARCH_PASS_2.md](VIDEO_RESEARCH_PASS_2.md): five fresh video references with creator chapter metadata, two companion walkthroughs, separately inspected screenshots, original interface/reliability proposals and acceptance cases using existing task IDs. No claim of fresh playback/transcript observation where inaccessible, no source or release change.
