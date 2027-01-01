package dev.sovo.player;

import java.util.Locale;

/**
 * Local mock only. No SDK, store account, product registration, price query,
 * network request or real payment. Production must replace this ledger with
 * a verified storefront entitlement, never treat mock state as a purchase.
 */
final class CommercePilot {
    static final String PRODUCT_ID = "dev.sovo.player.removeads.lifetime";
    static final String MOCK_PACKAGE = "dev.sovo.player.commercetest";

    enum Entitlement { UNKNOWN, VERIFIED_FREE, VERIFIED_PAID, PENDING, REFUNDED }
    enum Account { TEST_A, TEST_B }
    enum Outcome { SUCCESS, PENDING, CANCELLED, FAILED }
    enum Receipt { NONE, PENDING, PAID, REVOKED }

    interface Ledger {
        Receipt readMockReceipt(Account account);
        boolean writeMockReceipt(Account account, Receipt receipt);
    }

    /** Single fail-closed placement decision; no book data can enter it. */
    static boolean mayShowTestBanner(boolean testStore, boolean explicitTestMode,
            boolean consent, boolean online, boolean supportedPhone,
            boolean completedFirstTask, boolean libraryIdle, Entitlement state,
            boolean cachedMockPaid) {
        return testStore && explicitTestMode && consent && online && supportedPhone
            && completedFirstTask && libraryIdle && state == Entitlement.VERIFIED_FREE
            && !cachedMockPaid;
    }

    /** Unknown hardware, non-phones, tablets and known e-ink devices are excluded. */
    static boolean supportedPhone(boolean telephony, int smallestWidthDp,
            String manufacturer, String brand, String model, String product) {
        if (!telephony || smallestWidthDp <= 0 || smallestWidthDp >= 600) return false;
        String[] fields = {manufacturer, brand, model, product};
        StringBuilder identity = new StringBuilder();
        for (String field : fields) {
            if (field == null || field.trim().isEmpty() || "unknown".equalsIgnoreCase(field.trim()))
                return false;
            identity.append(' ').append(field.toLowerCase(Locale.ROOT));
        }
        String value = identity.toString();
        for (String excluded : new String[]{"boox","onyx","e-ink","eink","e_ink",
                "ereader","e-reader","bigme","hisense","moaan","dasung","kindle","pocketbook",
                "tolino","meebook","boyue","supernote","remarkable"})
            if (value.contains(excluded)) return false;
        return true;
    }

    static final class Attempt {
        private final Account account;
        private Attempt(Account account) { this.account = account; }
    }

    private final Ledger ledger;
    private Account account;
    private Entitlement state = Entitlement.UNKNOWN;
    private Attempt pending;
    private boolean cachedPaid;

    CommercePilot(Ledger ledger, Account account) {
        this.ledger = ledger;
        switchAccount(account);
    }

    Account account() { return account; }
    Entitlement state() { return state; }
    boolean cachedMockPaid() { return cachedPaid; }
    Attempt pendingAttempt() { return pending; }

    void switchAccount(Account next) {
        account = next;
        pending = null; // stale results must never apply to the next account
        state = Entitlement.UNKNOWN;
        cachedPaid = false; // UNKNOWN, not a fabricated paid receipt, on storage errors
        try { cachedPaid = ledger.readMockReceipt(account) == Receipt.PAID; }
        catch (RuntimeException ignored) {}
    }

    /** Offline transitions invalidate free verification; paid remains ad-free. */
    void observeConnectivity(boolean online) {
        if (!online && state == Entitlement.VERIFIED_FREE) state = Entitlement.UNKNOWN;
    }

    /** Fresh online mock verification/restore is the only way back to FREE. */
    boolean verifyAndRestore(boolean online) {
        if (!online || pending != null) return false;
        state = Entitlement.UNKNOWN;
        try {
            Receipt receipt = ledger.readMockReceipt(account);
            if (receipt == null) return false;
            cachedPaid = receipt == Receipt.PAID;
            if (receipt == Receipt.PENDING) {
                pending = new Attempt(account);
                state = Entitlement.PENDING;
            } else {
                // A freshly verified revoked mock receipt is now free.
                state = cachedPaid ? Entitlement.VERIFIED_PAID : Entitlement.VERIFIED_FREE;
            }
            return true;
        } catch (RuntimeException failure) {
            return false;
        }
    }

    Attempt startMockPurchase(boolean online) {
        if (!online || state != Entitlement.VERIFIED_FREE || cachedPaid || pending != null)
            return null;
        state = Entitlement.UNKNOWN;
        try {
            if (!ledger.writeMockReceipt(account, Receipt.PENDING)) return null;
            pending = new Attempt(account);
            state = Entitlement.PENDING;
            return pending;
        } catch (RuntimeException failure) {
            return null;
        }
    }

    /** Only the original active test attempt may update its test account. */
    boolean finishMockPurchase(Attempt attempt, Outcome outcome, boolean online) {
        if (attempt == null || attempt != pending || attempt.account != account) return false;
        if (outcome == null || outcome == Outcome.PENDING) return false;
        // Pending mock receipts survive restarts. No local success while offline.
        if (!online) return false;
        try {
            Receipt next = outcome == Outcome.SUCCESS ? Receipt.PAID : Receipt.NONE;
            if (!ledger.writeMockReceipt(account, next)) return false;
            pending = null;
            cachedPaid = next == Receipt.PAID;
            state = cachedPaid ? Entitlement.VERIFIED_PAID : Entitlement.UNKNOWN;
            return cachedPaid;
        } catch (RuntimeException failure) {
            return false;
        }
    }

    boolean refundMockPurchase(boolean online) {
        if (!online || pending != null || !cachedPaid || state != Entitlement.VERIFIED_PAID) return false;
        state = Entitlement.UNKNOWN;
        try {
            if (!ledger.writeMockReceipt(account, Receipt.REVOKED)) return false;
            cachedPaid = false;
            state = Entitlement.REFUNDED; // never assume refund means freshly verified FREE
            return true;
        } catch (RuntimeException failure) {
            return false;
        }
    }
}
