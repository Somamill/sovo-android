package dev.sovo.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Separate unsigned test-profile UI, never instantiated in the normal APK/AAB. */
final class CommercePilotPanel {
    private final Activity host;
    private final SharedPreferences prefs;
    private final CommercePilot model;
    private boolean foreground, idle, hasBooks, consent, imported, played;
    private LinearLayout panel;
    private AlertDialog billingReview;
    private TextView banner, status;
    private Button remove, restore;
    private static final int INK = 0xff17241b;

    CommercePilotPanel(Activity host) {
        this.host = host;
        prefs = host.getSharedPreferences("commerce_mock_test_only", Activity.MODE_PRIVATE);
        consent = flag("mockConsent");
        imported = flag("completedMockImport");
        played = flag("observedMockPlayback");
        CommercePilot.Account account = flag("mockAccountB")
            ? CommercePilot.Account.TEST_B : CommercePilot.Account.TEST_A;
        model = new CommercePilot(new CommercePilot.Ledger() {
            @Override public CommercePilot.Receipt readMockReceipt(CommercePilot.Account slot) {
                // Malformed or unreadable state throws; policy fails closed.
                return CommercePilot.Receipt.valueOf(
                    prefs.getString("mockReceipt." + slot.name(), CommercePilot.Receipt.NONE.name()));
            }
            @Override public boolean writeMockReceipt(CommercePilot.Account slot, CommercePilot.Receipt receipt) {
                return prefs.edit().putString("mockReceipt." + slot.name(), receipt.name()).commit();
            }
        }, account);
    }

    private boolean flag(String name) {
        try { return prefs.getBoolean(name, false); }
        catch (RuntimeException corrupted) { return false; }
    }
    private boolean writeFlag(String name, boolean value) {
        try { return prefs.edit().putBoolean(name, value).commit(); }
        catch (RuntimeException failure) { return false; }
    }

    private int dp(int n) { return Math.round(n * host.getResources().getDisplayMetrics().density); }
    private TextView text(String value) {
        TextView view = new TextView(host);
        view.setText(value);
        view.setTextColor(INK);
        view.setTextSize(14);
        view.setPadding(dp(10), dp(8), dp(10), dp(8));
        return view;
    }
    private Button button(String value) {
        Button view = new Button(host);
        view.setAllCaps(false);
        view.setTextColor(INK);
        view.setText(value);
        view.setBackgroundTintList(ColorStateList.valueOf(0xffe2e9e1));
        view.setMinHeight(dp(48));
        return view;
    }

    View newView() {
        panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        panel.addView(text("COMMERCE TEST ONLY · no network ad request, no real payment"));
        status = text("");
        panel.addView(status);
        banner = text("MOCK ADVERTISEMENT · local test banner only");
        banner.setBackgroundColor(0xffe2e9e1);
        banner.setVisibility(View.GONE);
        panel.addView(banner);
        remove = button("Remove Ads once · ¥999 MOCK");
        remove.setOnClickListener(view -> {
            if (!bannerEligible(online())) return;
            CommercePilot.Attempt attempt = model.startMockPurchase(true);
            update();
            if (attempt != null) checkout(attempt);
        });
        panel.addView(remove);
        restore = button("Restore / verify mock purchase");
        restore.setOnClickListener(view -> {
            if (!controlsAvailable()) return;
            model.verifyAndRestore(online());
            update();
        });
        panel.addView(restore);
        Button settings = button("Mock consent, accounts and scenarios");
        settings.setOnClickListener(view -> { if (controlsAvailable()) settings(); });
        panel.addView(settings);
        Button review = button(host.getString(R.string.billing_review_open));
        review.setOnClickListener(v -> {
            if (!controlsAvailable() || (billingReview != null && billingReview.isShowing())) return;
            billingReview = BillingReviewPanel.show(host);
            if (billingReview != null) billingReview.setOnDismissListener(dialog -> { billingReview = null; update(); });
        });
        panel.addView(review);
        return panel;
    }

    private boolean enabled() {
        // Build-time flag AND isolated application ID. No user/external intent can
        // enable the pilot in a normal direct-download or production Store build.
        return CommerceBuild.MOCK && CommercePilot.MOCK_PACKAGE.equals(host.getPackageName());
    }

    private boolean supportedPhone() {
        return CommercePilot.supportedPhone(
            host.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
            host.getResources().getConfiguration().smallestScreenWidthDp,
            Build.MANUFACTURER, Build.BRAND, Build.MODEL, Build.PRODUCT);
    }

    private boolean online() {
        if (!enabled()) return false;
        try {
            ConnectivityManager service = host.getSystemService(ConnectivityManager.class);
            Network network = service == null ? null : service.getActiveNetwork();
            NetworkCapabilities capabilities = network == null ? null : service.getNetworkCapabilities(network);
            return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    void imported() {
        if (enabled() && !imported)
            imported = writeFlag("completedMockImport", true);
    }

    void observedPlayback(boolean actuallyPlaying) {
        if (enabled() && imported && !played && actuallyPlaying)
            played = writeFlag("observedMockPlayback", true);
    }

    void updatePlacement(boolean resumed, boolean libraryIdle, boolean nonemptyLibrary) {
        foreground = resumed;
        if ((!resumed || !libraryIdle) && billingReview != null) billingReview.dismiss();
        if (!resumed) model.observeConnectivity(false); // re-verify FREE after background
        idle = libraryIdle;
        hasBooks = nonemptyLibrary;
        update();
    }

    private boolean controlsAvailable() {
        // Explicit restore/settings are available even before the first task.
        // The banner and paid-removal offer each require the stricter gate.
        return enabled() && supportedPhone() && foreground && idle && host.hasWindowFocus();
    }

    private static void visible(View view, boolean visible) {
        int desired = visible ? View.VISIBLE : View.GONE;
        if (view.getVisibility() != desired) view.setVisibility(desired);
    }

    private boolean bannerEligible(boolean connected) {
        return CommercePilot.mayShowTestBanner(
            CommercePilot.MOCK_PACKAGE.equals(host.getPackageName()), CommerceBuild.MOCK,
            consent, connected, supportedPhone(), imported && played && hasBooks,
            controlsAvailable(), model.state(), model.cachedMockPaid());
    }

    private void update() {
        if (panel == null) return;
        boolean controls = controlsAvailable();
        boolean connected = online();
        model.observeConnectivity(connected);
        boolean eligible = bannerEligible(connected);
        // The local view is the entire fake provider. No identifier, title, book,
        // history, SDK call or network request is involved, even while eligible.
        visible(banner, eligible);
        visible(remove, eligible); // shared policy: only show removal offer with eligible fake banner
        visible(panel, controls);
        if (controls) {
            String next = "Mock " + model.account().name() + " · " + model.state().name()
                + (model.cachedMockPaid() ? " · local paid receipt" : "")
                + (consent ? " · mock consent granted" : " · consent not granted")
                + (connected ? " · online" : " · offline");
            if (!next.contentEquals(status.getText())) status.setText(next);
            remove.setEnabled(eligible);
            restore.setEnabled(connected && model.pendingAttempt() == null);
        }
    }

    private void checkout(CommercePilot.Attempt attempt) {
        // User selected a mock scenario, not a real checkout. Hide panel behind
        // dialogs via window focus and the placement callback.
        String[] outcomes = {"Simulate verified success (no charge)", "Leave mock purchase pending",
            "Simulate cancel", "Simulate failure"};
        AlertDialog dialog = new AlertDialog.Builder(host)
            .setTitle("MOCK checkout · ¥999 target only · no payment")
            .setItems(outcomes, (ignored, choice) -> {
                CommercePilot.Outcome result = new CommercePilot.Outcome[]{
                    CommercePilot.Outcome.SUCCESS, CommercePilot.Outcome.PENDING,
                    CommercePilot.Outcome.CANCELLED, CommercePilot.Outcome.FAILED}[choice];
                model.finishMockPurchase(attempt, result, online());
                update();
            })
            .setNegativeButton("Cancel mock checkout", (ignored, which) -> {
                model.finishMockPurchase(attempt, CommercePilot.Outcome.CANCELLED, online());
                update();
            }).create();
        dialog.setOnCancelListener(ignored -> {
            model.finishMockPurchase(attempt, CommercePilot.Outcome.CANCELLED, online());
            update();
        });
        dialog.setOnDismissListener(ignored -> update());
        dialog.show();
    }

    private void settings() {
        String[] actions = {consent ? "Revoke mock consent" : "Grant mock consent",
            "Switch to test account A", "Switch to test account B", "Resolve pending mock purchase",
            "Simulate refund / revoke of mock paid receipt"};
        AlertDialog dialog = new AlertDialog.Builder(host)
            .setTitle("Local test scenarios — no real account or payments")
            .setItems(actions, (ignored, choice) -> {
                if (choice == 0) {
                    boolean next = !consent;
                    if (writeFlag("mockConsent", next)) consent = next;
                    else consent = false;
                } else if (choice == 1 || choice == 2) {
                    CommercePilot.Account next = choice == 1
                        ? CommercePilot.Account.TEST_A : CommercePilot.Account.TEST_B;
                    if (writeFlag("mockAccountB", choice == 2))
                        model.switchAccount(next);
                } else if (choice == 3) {
                    CommercePilot.Attempt attempt = model.pendingAttempt();
                    if (attempt != null && online()) checkout(attempt);
                } else if (choice == 4) {
                    model.refundMockPurchase(online());
                }
                update();
            }).setNegativeButton("Close test settings", null).create();
        dialog.setOnDismissListener(ignored -> update());
        dialog.show();
    }
}
