package dev.sovo.player;

import java.util.*;

/** Review-only, thread-confined reconciliation; never called by the shipping app. */
public final class BillingReconciliation {
    public static final String PACKAGE = "dev.sovo.player";
    public static final String PRODUCT = "dev.sovo.player.removeads.lifetime";
    public enum StoreState { PENDING, PURCHASED, UNKNOWN }
    public enum Entitlement { UNKNOWN, PENDING, PAID, FREE }
    public enum Grant { INVALID, UNAVAILABLE, DURABLE_UNACKNOWLEDGED, DURABLE_ACKNOWLEDGED }
    public static final class Purchase {
        final String packageName, token;
        final List<String> products;
        final StoreState state;
        final boolean singleUnit;
        public Purchase(String packageName, List<String> products, String token, StoreState state, boolean singleUnit) {
            this.packageName = packageName;
            this.products = products == null ? Collections.emptyList() : new ArrayList<>(products);
            this.token = token;
            this.state = state;
            this.singleUnit = singleUnit;
        }
        boolean validTarget() {
            return PACKAGE.equals(packageName) && products.size() == 1 && PRODUCT.equals(products.get(0))
                && singleUnit && token != null && !token.trim().isEmpty();
        }
    }
    /** The backend must authenticate the account, independently query Play, bind
        token/package/SKU, enforce non-consumable type, grant idempotently and
        durably, and inspect current acknowledgement. Never trust client flags. */
    public interface Backend {
        Grant verifyAndPersistGrant(String account, String packageName, String product, String token);
        boolean acknowledgeVerifiedGrant(String account, String packageName, String product, String token);
        boolean confirmNoEntitlement(String account, String packageName, String product);
    }
    private final Backend backend;
    private String account;
    private long generation;
    private Entitlement entitlement = Entitlement.UNKNOWN;
    private boolean online;
    private boolean acknowledged;
    public BillingReconciliation(Backend backend) { this.backend = Objects.requireNonNull(backend); }
    public Entitlement entitlement() { return entitlement; }
    public boolean acknowledgementComplete() { return acknowledged; }
    /** Start only for authenticated, explicitly authorized Play test integration. */
    public long beginRestore(String nextAccount, boolean networkAvailable) {
        generation++;
        account = nextAccount;
        online = networkAvailable;
        entitlement = Entitlement.UNKNOWN;
        acknowledged = false;
        return generation;
    }
    public void invalidate() {
        generation++; online = false; entitlement = Entitlement.UNKNOWN; acknowledged = false;
    }
    /** Result must be complete queryPurchasesAsync(INAPP), never a delta from
        PurchasesUpdatedListener. A callback is merely a refresh trigger. */
    public void applyOwnedSnapshot(long request, boolean ok, List<Purchase> owned) {
        if (request != generation || !online || account == null || account.trim().isEmpty()) return;
        generation++; // one result per request; replay cannot re-acknowledge
        entitlement = Entitlement.UNKNOWN;
        acknowledged = false;
        if (!ok || owned == null) return;
        List<Purchase> targets = new ArrayList<>();
        for (Purchase p : owned) {
            if (p == null) return;
            if (p.products.contains(PRODUCT)) {
                if (!p.validTarget()) return;
                targets.add(p);
            }
        }
        if (targets.size() > 1) return; // ambiguous; investigate server-side
        try {
            if (targets.isEmpty()) {
                if (backend.confirmNoEntitlement(account, PACKAGE, PRODUCT)) entitlement = Entitlement.FREE;
                return;
            }
            Purchase p = targets.get(0);
            if (p.state == StoreState.PENDING) { entitlement = Entitlement.PENDING; return; }
            if (p.state != StoreState.PURCHASED) return;
            Grant grant = backend.verifyAndPersistGrant(account, PACKAGE, PRODUCT, p.token);
            if (grant != Grant.DURABLE_ACKNOWLEDGED && grant != Grant.DURABLE_UNACKNOWLEDGED) return;
            entitlement = Entitlement.PAID; // durable grant precedes ack; never consume
            acknowledged = grant == Grant.DURABLE_ACKNOWLEDGED
                || backend.acknowledgeVerifiedGrant(account, PACKAGE, PRODUCT, p.token);
        } catch (RuntimeException unavailable) {
            // Keep a durable verified PAID grant ad-free; otherwise fail closed.
        }
    }
    /** This is a policy predicate, not an ad SDK request. Actual pilot disabled. */
    public boolean eligibleForLocalBanner(boolean explicitTestDistribution, boolean consent,
            boolean supportedDevice, boolean completedTask, boolean foreground, boolean idleLibrary) {
        return explicitTestDistribution && consent && supportedDevice && completedTask && foreground
            && idleLibrary && online && entitlement == Entitlement.FREE;
    }
    public static String localizedPrice(String product, String type, String formatted) {
        return PRODUCT.equals(product) && "inapp".equals(type) && formatted != null
            && !formatted.trim().isEmpty() ? formatted : null;
    }
}
