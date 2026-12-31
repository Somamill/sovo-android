# sovo. Android roadmap

The priority is a dependable player for personal audiobooks on Android phones, tablets and BOOX. Keep offline playback available without an account. These are future milestones.

## What comparable apps offer

| App | Google Play signal, checked 1 December 2026 | Relevant capabilities |
| --- | --- | --- |
| [Smart AudioBook Player](https://play.google.com/store/apps/details?id=ak.alizandro.smartaudiobookplayer&hl=en_US&gl=US) | 5M+ downloads | Saved per-book progress, bookmarks, playback history, sleep controls, widget and Chromecast. |
| [Voice](https://play.google.com/store/apps/details?id=de.ph1b.audiobook&hl=en_US&gl=US) | 500K+ downloads | Folder import, playback speed, bookmarks, sleep fade, volume boost and Android Auto with a local-first experience. |
| [Listen Audiobook Player](https://play.google.com/store/apps/details?id=com.acmeandroid.listen&hl=en_US&gl=US) | 100K+ downloads | Embedded chapters, folder browsing and search, bookmark and position sync, Audiobookshelf, and Android Auto. |

These are cumulative store buckets. They do not indicate current usage or the reason people installed an app.

## Build order

1. **Core playback.** Add chapter navigation for M4B, per-book speed, bookmarks and a sleep timer with chapter-end and fade. Verify resume after process exit, headset and notification actions, audio focus and chapter changes. Keep controls usable with TalkBack, large text and BOOX e-ink.
2. **Library and import.** Add embedded tags and covers, search, and clear feedback for partial or interrupted imports. Group multi-disc books automatically where evidence is strong, preserve originals, and offer corrections. Verify with mixed MP3 and M4B, missing metadata, translated titles, duplicate editions and low storage.
3. **Optional cross-platform progress.** Start with position, bookmarks and selected metadata using a shared sovo. account on Apple and Android. Apple and Google sign-in need registered clients and a backend. Keep imported audio and local playback available offline. Test account switching, deletion, two-device conflicts and interrupted connectivity with real accounts.
4. **Personal servers and listening routes.** Assess Audiobookshelf authenticated downloads and progress write-back first, then Android Auto and widgets. Evaluate Jellyfin, casting, silence trimming and loudness leveling after the core experience is stable.

On repository main, local folder imports, saved playback position and the media notification are the starting point. Compact player UI and cloud file imports are tracked in [PR #1](https://github.com/Somamill/sovo-android/pull/1), [PR #3](https://github.com/Somamill/sovo-android/pull/3) and [PR #5](https://github.com/Somamill/sovo-android/pull/5). Provider file imports are separate from playback-progress sync.
