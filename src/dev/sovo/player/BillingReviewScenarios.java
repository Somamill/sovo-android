package dev.sovo.player;

import java.text.NumberFormat;
import java.util.*;
import static dev.sovo.player.BillingReconciliation.*;

/** Disposable fixture only. No account, query, book, provider, or real payment. */
final class BillingReviewScenarios {
    enum Record { NONE, PENDING, PURCHASED, REVOKED }
    private final Map<String, Record> receipts = new HashMap<>();
    private final Set<String> granted = new HashSet<>(), acknowledged = new HashSet<>();
    private String account = "fixture-A";
    private final BillingReconciliation model = new BillingReconciliation(new Backend() {
        public Grant verifyAndPersistGrant(String a, String p, String sku, String token) {
            if (!valid(a,p,sku,token) || receipts.get(a) != Record.PURCHASED) return Grant.INVALID;
            granted.add(a);
            return acknowledged.contains(a) ? Grant.DURABLE_ACKNOWLEDGED : Grant.DURABLE_UNACKNOWLEDGED;
        }
        public boolean acknowledgeVerifiedGrant(String a, String p, String sku, String token) {
            return valid(a,p,sku,token) && granted.contains(a) && acknowledged.add(a);
        }
        public boolean confirmNoEntitlement(String a, String p, String sku) {
            return PACKAGE.equals(p) && PRODUCT.equals(sku) && account.equals(a)
                && (receipts.get(a) == Record.NONE || receipts.get(a) == Record.REVOKED);
        }
        private boolean valid(String a, String p, String sku, String token) {
            return account.equals(a) && PACKAGE.equals(p) && PRODUCT.equals(sku)
                && ("fixture-token-" + a).equals(token);
        }
    });
    BillingReviewScenarios() {
        receipts.put("fixture-A", Record.NONE);
        receipts.put("fixture-B", Record.NONE);
    }
    Entitlement status() { return model.entitlement(); }
    boolean accountB() { return "fixture-B".equals(account); }
    boolean acknowledged() { return model.acknowledgementComplete(); }
    // Separate QA app invalidates freshness on offline/background; fixture receipts remain.
    void invalidateFixture() { model.invalidate(); }
    void toggleAccount() {
        account = accountB() ? "fixture-A" : "fixture-B";
        model.invalidate();
    }
    void restore() {
        Record receipt = receipts.get(account);
        List<Purchase> items = Collections.emptyList();
        if (receipt == Record.PENDING || receipt == Record.PURCHASED) {
            items = Collections.singletonList(new Purchase(PACKAGE, Collections.singletonList(PRODUCT),
                "fixture-token-" + account, receipt == Record.PENDING ? StoreState.PENDING : StoreState.PURCHASED, true));
        }
        model.applyOwnedSnapshot(model.beginRestore(account, true), true, items);
    }
    void pendingFixture() {
        if (status() != Entitlement.FREE) return;
        receipts.put(account, Record.PENDING);
        restore();
    }
    void completeFixture() {
        if (status() != Entitlement.PENDING && status() != Entitlement.FREE) return;
        receipts.put(account, Record.PURCHASED);
        restore();
    }
    void cancelFixture() {
        if (receipts.get(account) == Record.PENDING) receipts.put(account, Record.NONE);
        model.invalidate();
    }
    void refundFixture() {
        if (receipts.get(account) != Record.PURCHASED) return;
        receipts.put(account, Record.REVOKED);
        granted.remove(account);
        acknowledged.remove(account);
        model.invalidate();
    }
    static String fixturePrice(Locale locale) {
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(Currency.getInstance("JPY"));
        format.setMaximumFractionDigits(0);
        return localizedPrice(PRODUCT, "inapp", format.format(999));
    }
}
