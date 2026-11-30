# Android edition

## First milestone

This repository owns the Android port. Keep `dev.sovo.player` and preserve the signing identity of the existing APK. Before enrolling in Play App Signing, compare the installed APK certificate, the existing signer and Play's app-signing and upload certificate plan. Replacing a distribution signer breaks updates. Keep the current APK route usable and build a Play App Bundle separately. Validate import, playback in the background, media controls, process death, phone and BOOX rendering, and the twelve locale resources.

## Local validation

Follow the shared [Android porting standard](https://github.com/Somamill/dot-brand-kit/blob/main/docs/ANDROID_PORTING.md) and [local signing guide](https://github.com/Somamill/mac-development-tools/blob/main/ANDROID_RELEASE.md). Run background builds and unit tests before exercising storage and lifecycle on physical Android devices. Use the product's dot. tokens, icon, accessibility and twelve-language baseline. Keep GitHub Actions off and credentials outside all repositories.
