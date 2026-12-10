# sovo. Android development

## Product flow and retention

Before changing onboarding, a primary workflow or an upgrade prompt, read [this app’s product flow brief](PRODUCT_FLOW.md). It defines the first task, useful return, and acceptance evidence.

## Cross-platform product requirements

Apply the [dot. Apple and Android product standard](https://github.com/Somamill/dot-brand-kit/blob/main/docs/CROSS_PLATFORM_STANDARD.md) to future work and release checks. Start with listening position, bookmarks and library metadata. Preserve offline playback and verify sign-in and local recovery on supported BOOX devices.

Run builds and tests locally with the project-pinned Android SDK. Keep GitHub Actions off. See [README](README.md) for the current build instructions.

## Swipe gestures

Swipe horizontally across the Now Playing title to use the same back 15 seconds or forward 30 seconds actions as the visible controls. Mirror the direction in RTL. Keep the seek bar and vertical scrolling independent.
