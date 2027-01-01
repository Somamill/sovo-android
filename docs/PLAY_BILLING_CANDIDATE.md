# Play Billing review candidate — 0.2.0-billing-review

**Review-only source; no real ads, billing dependency, SDK initialization, payment or production release.**
This draft depends on [mock commerce #26](https://github.com/Somamill/sovo-android/pull/26).
The existing direct APK/AAB manifest, playback/import/service code, widget,
credentials, accounts and signing remain unchanged. No additional permissions.
The source-level candidate is based on the current [Play Billing Library
9.2.1, 2026-12-08](https://developer.android.com/google/play/billing/release-notes).
SKU hypothesis: `dev.sovo.player.removeads.lifetime` (one-time
non-consumable), ¥999 desired price, never an embedded live checkout price.

## Existing player → local review entry point

Build #26’s independent unsigned app `bash build.sh commerce-test-apk`,
package `dev.sovo.player.commercetest`, only with a disposable signing key.
In idle foreground Library on a supported phone, open **Play Billing review**.
This is a separate disposable local scenario, not an actual Play account.
The source test button is guarded by the existing compile-time false default
and test-only package ID; the dialog closes if Library becomes busy,
playback starts (at the existing placement callback), or app backgrounds.
No book, listening, media, user account or file information enters review.
The dialog can restore local fixture A/B, pending → verified purchased,
cancel, refund, or switch accounts. A dynamically formatted fixture price is
clearly marked as not Play price. Real Store price must come from
ProductDetails formatted price. 12 review locale resources; existing
production interface strings and playback code unchanged.

The `BillingReconciliation` model requires complete INAPP ownership
snapshot, exact package/product, single line and quantity, authenticated
verification at the independent backend, a durable grant before ack,
and separate confirmation before FREE. Pending, stale callback, unknown,
offline, error, refund awaiting fresh verification or account changes
all suppress ads. No ads exist in this dialog at all. Only the pre-existing
mock pilot can show a test-only local banner behind its separate consent,
first task, phone and idle eligibility checks. Fake receipts and the
disposable fixture are never a production entitlement.

## Actual Play API source boundary, not linked into current build

`billing-candidate/sdk/dev/sovo/player/PlayBillingReviewAdapter.java`
maps official BillingClient complete `queryPurchasesAsync(INAPP)`,
one-product `queryProductDetailsAsync` and localized offer price, and
contains the dormant `launchBillingFlow` method for a future **explicitly
authorized Play license tester**. It requires an injected test gate and
exact app/package/product, fresh product details, a unique non-rental/
non-preorder offer, valid opaque account-binding token, foreground focused
activity, and the main thread. It is outside `src/` and is not compiled into
any active APK/AAB; no BillingClient construction or actual invocation is
present. The fake package cannot pass the real package check. No launch
result is purchase proof. A future update listener must only trigger a
complete requery; real client and connection/reconnect/close lifecycle
still need authorized implementation. SDK integration and test
track/identities must be explicitly reviewed before adding a dependency.
Never add Billing permission or SDK to direct/BOOX builds.

The backend interface is a **contract, not a deployed backend**: independently
verify Play purchase tokens via authenticated Google Developer API, exact
product/package/account, quantity, non-consumable, current status,
durable idempotent grant and acknowledgement state. Do not grant from
client assertions; acknowledge only after verification and delivery.
Retry failed ack within Play's required window; never consume. Reconcile
revocations/refunds via RTDN/Voided Purchases and query on foreground,
restore and callback. A complete client empty list alone is not FREE.
Use a serial worker, not the playback/UI thread, with generation guards
and verified account binding; offline/unavailable stays ad-free.
No tokens in logs and no user music/book data. Registration, privacy,
payments/tax, consent, real Play license tests (including pending, refund,
cross-device restore, localized prices, account switch), native
APK/device/BOOX/accessibility and playback interruption checks remain
required. Never sell removal until an actual authorized ad exists.

## Tests

```sh
mkdir -p /tmp/sovo-billing-review-classes
javac --release 8 -encoding UTF-8 -d /tmp/sovo-billing-review-classes \
  src/dev/sovo/player/BillingReconciliation.java src/dev/sovo/player/BillingReviewScenarios.java \
  tests/dev/sovo/player/BillingReconciliationTest.java tests/dev/sovo/player/BillingReviewScenariosTest.java
java -cp /tmp/sovo-billing-review-classes dev.sovo.player.BillingReconciliationTest
java -cp /tmp/sovo-billing-review-classes dev.sovo.player.BillingReviewScenariosTest
python3 tests/check-billing-review.py
```

Official [integration](https://developer.android.com/google/play/billing/integrate),
[security](https://developer.android.com/google/play/billing/security),
and [testing](https://developer.android.com/google/play/billing/test).
Host Java only; Android SDK and device unavailable on this Linux computer.
The SDK adapter is source-reviewed against official API references, not SDK-compiled.

Host evidence: 238 reconciliation assertions, 19 actual dialog-scenario model assertions,
2 static tests (180 localized labels, manifest/build/placement/source checks). The
cloud JDK 21 compiler module lacked `--release 8` resources; it compiled
with `-source 8 -target 8` and ran both Java entry points. The project-pinned
JDK/Android device remain the native build gate.


## Separate actual SDK sample review

The isolated [Google test-banner review](../ads-review/README.md) extends this
local reconciliation fixture into a separate debug-only QA project. It does
not add a dependency or network request to this billing dialog, player,
normal direct APK/AAB, or mock commerce app. No fixture is a production
entitlement, no real ad account or live payment is used, and the SDK/device
and merged-manifest gate remains unverified until an authorized native build.
