package dev.sovo.player;

import com.android.billingclient.api.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import android.app.Activity;

/** Candidate SDK boundary, not part of either APK. No client creation, flow
 * launch, acknowledgement, consumption or networking occurs automatically.
 * Caller must supply an explicitly authorized test-only connected client. */
public final class PlayBillingReviewAdapter {
    private final BillingClient client;
    private final BooleanSupplier gate;
    public PlayBillingReviewAdapter(BillingClient client, BooleanSupplier explicitLicenseTestGate) {
        this.client = Objects.requireNonNull(client);
        this.gate = Objects.requireNonNull(explicitLicenseTestGate);
    }
    private boolean enabled() { return gate.getAsBoolean(); }

    public interface Snapshot {
        void result(boolean ok, List<BillingReconciliation.Purchase> purchases);
    }
    public void queryOwned(Snapshot callback) {
        if (!enabled()) { callback.result(false, Collections.emptyList()); return; }
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP).build(), (result, purchases) -> {
                if (!enabled() || result.getResponseCode() != BillingClient.BillingResponseCode.OK || purchases == null) {
                    callback.result(false, Collections.emptyList()); return;
                }
                List<BillingReconciliation.Purchase> items = new ArrayList<>();
                for (Purchase p : purchases) {
                    BillingReconciliation.StoreState state = BillingReconciliation.StoreState.UNKNOWN;
                    if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED)
                        state = BillingReconciliation.StoreState.PURCHASED;
                    else if (p.getPurchaseState() == Purchase.PurchaseState.PENDING)
                        state = BillingReconciliation.StoreState.PENDING;
                    List<String> ids = new ArrayList<>();
                    boolean singleUnit = p.getProductsList().size() == 1;
                    for (Purchase.Product line : p.getProductsList()) {
                        ids.add(line.getProductId());
                        singleUnit &= line.getQuantity() == 1;
                    }
                    items.add(new BillingReconciliation.Purchase(p.getPackageName(), ids,
                        p.getPurchaseToken(), state, singleUnit));
                }
                callback.result(true, items);
            });
    }
    public interface Price { void result(String formatted); }
    /** Price query: a single available one-time offer only, never an arbitrary
        first price from a list. Multiple offers require future explicit UX. */
    public void queryPrice(Price callback) {
        if (!enabled()) { callback.result(null); return; }
        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(BillingReconciliation.PRODUCT).setProductType(BillingClient.ProductType.INAPP).build();
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder()
            .setProductList(Collections.singletonList(product)).build(), (result, details) -> {
                if (!enabled() || result.getResponseCode() != BillingClient.BillingResponseCode.OK || details == null
                    || details.getProductDetailsList().size() != 1) { callback.result(null); return; }
                ProductDetails p = details.getProductDetailsList().get(0);
                List<ProductDetails.OneTimePurchaseOfferDetails> offers = p.getOneTimePurchaseOfferDetailsList();
                ProductDetails.OneTimePurchaseOfferDetails offer = offers == null
                    ? p.getOneTimePurchaseOfferDetails() : offers.size() == 1 ? offers.get(0) : null;
                callback.result(BillingReconciliation.PACKAGE.equals(p.getPackageName()) && offer != null
                    && offer.getRentalDetails() == null && offer.getPreorderDetails() == null
                    ? BillingReconciliation.localizedPrice(p.getProductId(), p.getProductType(),
                        offer.getFormattedPrice()) : null);
            });
    }

    /** Dormant review source only. Future authorized license-test integration
     * must supply a gate proving explicit user action, idle Library, supported
     * phone, and fresh independently verified FREE. Never call from a player.
     * Play callbacks are only refresh triggers; never grant via launch result.
     * Grant/acknowledgement are server-side, never in this SDK adapter.
     */
    public interface Checkout { void accepted(boolean launched); }
    public void launchReviewPurchase(Activity host, String opaqueAccountBinding, Checkout callback) {
        if (!enabled() || !BillingReconciliation.PACKAGE.equals(host.getPackageName())
            || opaqueAccountBinding == null || !opaqueAccountBinding.matches("[A-Za-z0-9_-]{1,64}")) {
            callback.accepted(false); return;
        }
        QueryProductDetailsParams.Product target = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(BillingReconciliation.PRODUCT)
            .setProductType(BillingClient.ProductType.INAPP).build();
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder()
            .setProductList(Collections.singletonList(target)).build(), (result, details) -> {
                if (!enabled() || result.getResponseCode() != BillingClient.BillingResponseCode.OK
                    || details == null || details.getProductDetailsList().size() != 1) {
                    callback.accepted(false); return;
                }
                ProductDetails p = details.getProductDetailsList().get(0);
                List<ProductDetails.OneTimePurchaseOfferDetails> offers = p.getOneTimePurchaseOfferDetailsList();
                ProductDetails.OneTimePurchaseOfferDetails offer = offers == null
                    ? p.getOneTimePurchaseOfferDetails() : offers.size() == 1 ? offers.get(0) : null;
                if (!BillingReconciliation.PACKAGE.equals(p.getPackageName())
                    || !BillingReconciliation.PRODUCT.equals(p.getProductId())
                    || !BillingClient.ProductType.INAPP.equals(p.getProductType())
                    || offer == null || offer.getRentalDetails() != null || offer.getPreorderDetails() != null
                    || offer.getOfferToken() == null || offer.getOfferToken().isEmpty()) {
                    callback.accepted(false); return;
                }
                host.runOnUiThread(() -> {
                    if (!enabled() || host.isFinishing() || host.isDestroyed() || !host.hasWindowFocus()) {
                        callback.accepted(false); return;
                    }
                    BillingFlowParams.ProductDetailsParams item = BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(p).setOfferToken(offer.getOfferToken()).build();
                    BillingFlowParams params = BillingFlowParams.newBuilder()
                        .setProductDetailsParamsList(Collections.singletonList(item))
                        .setObfuscatedAccountId(opaqueAccountBinding).build();
                    BillingResult launched = client.launchBillingFlow(host, params);
                    callback.accepted(launched.getResponseCode() == BillingClient.BillingResponseCode.OK);
                });
            });
    }
}
