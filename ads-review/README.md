# sovo. — isolated Google test-banner review

**0.2.0-ads-review source candidate, not a normal sovo APK, Play release, or revenue integration.**
Stacked on the existing mock billing review (#27), this independent Gradle app
has the application ID `dev.sovo.player.adsreview`. It uses only the three
existing local fixture/policy classes and their review labels, not the audiobook
Library, player, widgets, service, import, storage, or Play Billing SDK.
The existing direct-download/BOOX, production AAB and mock commerce APK builds
are unchanged. The release variant is disabled and no production signing or
publication configuration exists.

## What is implemented

Google's currently recommended [GMA Next-Gen SDK](https://developers.google.com/admob/android/next-gen/quick-start)
**1.7.0** and [UMP](https://developers.google.com/admob/android/privacy)
**4.0.0** are pinned only in this QA project. The SDK supports API 24+/compile
35+; the project uses the existing app's min 26, compile/target 36 and build tools
36.0.0. AGP 8.13.2 / Gradle 8.13 / JDK 17 is compatible with API 36
([Android tool compatibility](https://developer.android.com/build/releases/about-agp)).
The test-only network path is deliberately further restricted to API 33+ to
avoid the older advertising-ID permission semantics; no ad requests on older
phones, BOOX/e-ink, tablets, non-phones, unknown identities or narrow screens.

1. The separate debug app opens ad-free. All local fixture states begin unknown,
   and no launcher intent, saved state, or Activity lifecycle automatically grants
   permission to make an SDK request.
2. On a supported, validated-online, focused QA phone, restore the disposable
   local billing fixture explicitly. Only a currently verified FREE fixture
   permits the **Run sample banner** action. Pending, paid, canceled, refund
   awaiting restore, unknown, account switch, offline/background changes all
   suppress the banner. Local fake receipts survive Activity recreation during
   this review process, but reset on process death. They are not real Play
   receipts or a substitute for independent verification.
3. The tester explicitly presses Run after the disclosure that Google receives a
   sample network request. Request a fresh UMP consent update and complete any
   required form. Error/denial/unknown or unavailable consent stays ad-free,
   regardless of stale cached `canRequestAds()`. If privacy options are required,
   the accessible Privacy options button opens that form; current ads are
   removed first and there is no automatic new request after it closes.
4. Only with fresh consent, current FREE fixture and focused/online placement,
   initialize the SDK on a worker, using the official sample application ID
   `ca-app-pub-3940256099942544~3347511713`. Pass privacy-protective request
   configuration at initialization. No production AdMob account is bound.
5. Verify the publisher first-party ID disable result before loading one fixed
   320×50 sample banner `ca-app-pub-3940256099942544/6300978111`
   ([Google test ads](https://developers.google.com/admob/android/next-gen/test-ads),
   [fixed sizes](https://developers.google.com/admob/android/next-gen/banner/fixed-size)).
   The explicit label is TEST ADVERTISEMENT; no custom click/impression or paid
   event handling. On ad load failure or timeout, do not retry automatically.
   A successful visible sample is removed after 20 seconds or any eligibility
   loss. The SDK may manage its own request/refresh internals while active;
   this screen initiates only one load per explicit Run and destroys the view
   and its in-flight requests on exit. Focus may be lost during UMP form
   presentation, but no SDK load or visible banner is allowed without focus;
   if UMP pauses the Activity, the user must re-restore/re-run explicitly.
   Stale callbacks cannot re-enable a stopped banner.

No mediation dependency, ad preloading, user interests, account/device ID
parameter, book title, listening state, file or audio is supplied to the SDK.
The QA manifest requests INTERNET and ACCESS_NETWORK_STATE only; merge
removals cover Advertising ID, location, privacy-sandbox ad services and
other tracking permissions. A runtime permission allowlist also blocks the
QA network path if the merged manifest differs (the app's own AndroidX
signature receiver permission is allowed). Coarse location and ad personalization
are disabled in [RequestConfiguration](https://developers.google.com/admob/android/next-gen/targeting);
[the publisher first-party ID](https://developers.google.com/admob/android/next-gen/privacy/strategies)
is explicitly disabled immediately after SDK initialization and before banner
load; failure to persist that setting blocks the load. The SDK's crash handler
registration is disabled. The SDK/UMP are third-party network components, not
an offline/no-collection guarantee: they may use network/device diagnostics
and their own consent data, including initialization work which cannot be
canceled once entered. The shared test application may have no configured UMP
messages or approved privacy setup, so an actual sample request may remain
unavailable. Never substitute a real ID or bypass UMP to make the test pass.

## Build only on an authorized development machine

Use a disposable test emulator or authorized Android development phone with no
personal media/accounts. Install the exact JDK/Gradle/Android versions above
using official tooling. No wrapper binary is bundled. From repo root:

```sh
python3 tests/check-ads-review.py
gradle -p ads-review --no-daemon :app:assembleDebug
APK=ads-review/app/build/outputs/apk/debug/app-debug.apk
python3 tests/check-ads-review.py --apk "$APK" \
  --apkanalyzer "$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"
```

This separately signed debug artifact uses the local Android debug key, never
the production key. **Before first launch**, inspect the actual merged APK
manifest ([manifest merger](https://developer.android.com/build/manage-manifests),
[APK Analyzer](https://developer.android.com/tools/apkanalyzer)), all SDK providers
and exported components. The script checks package, debug status, exact sample
metadata, permission allowlist, no extra exported component and no backup;
unexpected declarations fail closed. Do not broaden permissions to force a
banner. Review transitive dependency and SDK startup behavior; in an isolated
network-controlled test environment verify no unsolicited SDK traffic on
cold start before enabling a sample request. If a dependency self-initializes
or fetches before the explicit opt-in, stop and resolve that before further
testing. Source review alone cannot establish merged permissions or runtime
privacy. Only after that review, install on the authorized test device,
test the explicit disclosed sample path, and exercise UMP required/optional
privacy flows, error/no-fill/offline/denied, background/focus loss, stale
callback, pending/paid/refund/restore and re-selection, small/RTL/large text
and BOOX exclusion. Do not click production ads, enable an ad account, or
try a real billing purchase in this app.

## Host evidence / production gates

Host tests: 4,166 actual JVM policy and local-fixture assertions, source
separation/sample IDs/permissions and 13 labels across 12 draft review locales,
existing 238 billing reconciliation, 19 review scenarios and 1,331 commerce
pilot assertions all passed. The Activity Java parser checks syntax only.
The merged APK/SDK API linking, actual UMP, banner rendering, permissions,
startup traffic, accessibility and device acceptance have **not** been verified:
the Linux host lacks Android SDK, Gradle and adb. No SDK call, sample request,
account change, payment, release or CI run occurred.

A future monetization release requires separately approved store-specific
placement, current verified purchase/restore entitlement backend, local privacy
policy/consent data handling, ad-network account ownership/payment and
eligibility decisions, price display from live Store ProductDetails, native
license tests, paid/offline/unknown always ad-free, platform size/placement
and actual BOOX/reader/player exclusion. Never sell removal before a real,
approved removable benefit exists. Direct/BOOX distribution stays ad-free.
This sample-only QA project is not that release and must never be submitted.
