# Android commerce — isolated MOCK pilot only

This implements the first fake-provider UI/state experiment from the
[dot. roadmap](https://github.com/Somamill/dot-brand-kit/blob/main/docs/ROADMAP.md)
and the [shared test commerce policy draft #52](https://github.com/Somamill/dot-brand-kit/pull/52)
(variant `sovo.android`, scope and placement only; no shared actual entitlement).
It does **not** monetize the current app. No AdMob SDK, ad unit, server, Play
Billing library, storefront SKU registration, account login, analytics,
payment or production signing is included. The normal APK/AAB, direct-download APK
and BOOX experience remain ad-free; the normal manifest has no internet or
billing permission.

## Separate build and local test

With the existing JDK 17 / Android SDK and Build Tools 36.0.0 setup, build:

```sh
bash build.sh commerce-test-apk
```

The unsigned output is `build/sovo-android-commerce-test-unsigned.apk`.
It uses the distinct `dev.sovo.player.commercetest` package, app label
"sovo. Commerce TEST", and an isolated local profile. The build refuses
production signing variables. For hands-on development use a **disposable
test-only** signing key, not the normal sovo. key. Do not publish or upload
this APK to Google Play. The ordinary `apk` and `aab` modes still use
the original manifest and compile the explicit mock flag off.

On a supported non-e-ink phone (test-only heuristic: telephony, less than
600dp smallest width, known manufacturer/model/product and known e-ink
makers excluded):

1. On the isolated idle test Library, mock settings and explicit Restore
   are available before the first task, including without consenting to ads.
   Nothing is advertised or offered for purchase. Use disposable audio you
   own. Import a book and actually play it once, then pause and return to
   the Library overview.
2. The mock panel says no real payment. Mock consent is off and entitlement
   unknown. Choose **Mock consent, accounts and scenarios**, grant mock
   consent explicitly, and choose **Restore / verify mock purchase** while
   the test device has validated connectivity. Only after the first task,
   the confirmed-free, consented mock account can show one local labeled
   banner and its mock removal offer.
3. **Remove Ads once · ¥999 MOCK** opens an explicit fake checkout. Choose a
   fake success, pending, cancellation or failure. No money changes hands.
   A success writes an isolated persistent local mock receipt and immediately
   suppresses the banner. Pending receipts also persist across restart.
4. Switch between fake account A and B to test account isolation, then
   restore/verify. Switching or backgrounding requires new FREE verification.
   Simulate a refund/revoke, then explicitly verify fresh FREE status before
   a banner can reappear. Cancel/failure and storage errors never imply a
   verified free or paid result. Offline/pending/error/unknown states
   suppress banners. No arbitrary test account maps to a real person or
   storefront account.
5. Start playback, enter the player, search, start an import, remove a book,
   transfer its position, background the app or open a modal. No mock banner
   is eligible there. The view uses existing refresh/lifecycle callbacks;
   playback changes originating outside the Activity are observed at the
   existing 750ms refresh interval. BOOX, known e-readers, unknown devices,
   tablets and unsupported phones never get the panel. Empty libraries
   can only access the explicit test settings/Restore controls, never a
   mock banner or removal offer.

Only the local mock rendering view and the finite gate see consent,
entitlement, connectivity, device/placement eligibility and completion flags.
No book title, URI, author, filename, listening history, identifier, or
recording is passed to a provider; no provider or SDK call exists. The test
manifest grants **ACCESS_NETWORK_STATE** only to read connectivity
capabilities, not INTERNET or Play billing. The mock receipt and completion
flags use isolated preferences with backups disabled. Test controls are
deliberately English; no production-facing strings or supported locales
are changed.

The proposed future one-time Play SKU is
`dev.sovo.player.removeads.lifetime`, target ¥999 in Japan. This is a
**provisional mock amount**, not an actual localized storefront price or
registered product. Production must fetch price and state from the real
Play Billing storefront, verify and acknowledge durable non-consumable
entitlements, and handle actual account changes, pending purchases,
refunds/revocation and reinstall. It must not rely on these local
mock receipts. A separate approved Play build would be required.

## Host regression

```sh
mkdir -p build/tests
javac --release 8 -d build/tests src/dev/sovo/player/CommercePilot.java tests/dev/sovo/player/CommercePilotTest.java
java -cp build/tests dev.sovo.player.CommercePilotTest
python3 tests/check-commerce-pilot.py
```

The 1,331 host assertions cover exhaustive combinations of the seven
placement flags, entitlement state, cached receipt, device exclusions,
fresh verification, durable pending/paid receipts, simulated process
restart, account switch and stale result rejection, cancellation/failure,
refund and offline/storage cases. The source/manifest gate verifies mock
build isolation and normal manifest permissions. Native Android compile,
actual APK inspection and phone/BOOX interaction checks remain required;
the isolated cloud host has no Android SDK/device and host Java testing
does not establish a working native interface.

## Before any real ads or purchase

Follow the approved commercial policy and [Google Play Billing integration](https://developer.android.com/google/play/billing/integrate),
[AdMob test ads](https://developers.google.com/admob/android/test-ads) and
[consent guidance](https://developers.google.com/admob/android/privacy).
Use official test units only for the next integration phase. Real ads,
account creation, legal agreements, product registration, pricing,
publication, signing and monetization require separate approval and
verification. Measure import-to-play, resume, complaints, crashes, latency
and retention before considering expansion. Keep the listening path free
and the BOOX/direct APK experiences ad-free.
