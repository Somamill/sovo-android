# sovo. Android product flow

Apply the [dot. product flow and retention guide](https://github.com/Somamill/dot-brand-kit/blob/main/docs/PRODUCT_FLOW.md) and keep the product's existing platform scope. This brief defines the next hypotheses to verify in the current app.

## First success

**User task:** Import and resume an audiobook on Android.

Use the Android folder picker and a clear optional sample path. Take the user from import to playback without an account. Persist Android URI access where supported.

## Useful return

Verify progress survives playback service interruption, process death and reboot. Make resume readable and immediate on BOOX.

## Signature experience

Use the same progress and playback semantics as Apple sovo. with Material controls. Keep listening and e-ink use uninterrupted.

## Acceptance evidence

**Measure:** First playback success, successful resume, last-position accuracy and blocked imports. Measure on both phone and the BOOX when supported.

Test revoked folder access, denied notification permission, offline use, media controls and high-contrast e-ink. Keep unnecessary animation out of the BOOX path.

## Before the next implementation

Observe the current first task on each supported platform. Write down the baseline, the change to test and one outcome before adding UI. Run the native flow with a fresh install and an existing user, then check offline use, a denied permission, interruption recovery and accessibility. For material updates, refresh the source evidence using the shared guide and record which decision it informs. Keep the current free path available.
