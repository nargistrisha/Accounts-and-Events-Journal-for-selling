package com.householdhelp.register;

import android.app.Activity;
import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONObject;

/**
 * Google Play Billing for the Google Play build.
 *   journal_lifetime_unlock  = one-time product (Rs 799, never expires)
 *   journal_yearly_premium   = subscription (Rs 299 / year)
 * On every launch/resume it asks Google Play which of these the signed-in Play account owns.
 * The answer is cached (Keystore-encrypted) so the app also works offline:
 *   - lifetime stays unlocked until Play clearly says it is no longer owned (for example, refunded)
 *   - a yearly subscription is trusted offline for up to 10 days after the last successful check
 * Play shows its own checkout, which offers UPI, cards, net banking and Play balance in India.
 */
final class PlayBilling implements PurchasesUpdatedListener {
    static final String LIFETIME = "journal_lifetime_unlock", YEARLY = "journal_yearly_premium";
    private static final long OFFLINE_SUB_OK = 10L * 86400000L;

    interface Changed { void onChanged(); }

    private final Activity act;
    private final SecureStore st;
    private final Changed changed;
    private BillingClient bc;
    private final Map<String, ProductDetails> details = new HashMap<>();
    private String err = "";
    private boolean busy = false, connecting = false;

    PlayBilling(Activity a, SecureStore s, Changed c) {
        act = a; st = s; changed = c;
        bc = BillingClient.newBuilder(a.getApplicationContext())
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build();
        connect();
    }

    private void connect() {
        if (connecting) return;
        connecting = true;
        try {
            bc.startConnection(new BillingClientStateListener() {
                @Override public void onBillingSetupFinished(BillingResult r) {
                    connecting = false;
                    if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) { err = ""; refresh(); }
                    else { err = "Google Play billing is not available (" + r.getResponseCode() + ")."; changed.onChanged(); }
                }
                @Override public void onBillingServiceDisconnected() { connecting = false; /* auto-reconnect is on */ }
            });
        } catch (Exception e) { connecting = false; err = "Google Play billing could not start."; }
    }

    /** Asks Google Play what this account owns, and loads the localized prices. */
    void refresh() {
        if (bc == null || !bc.isReady()) { connect(); return; }
        if (busy) return;
        busy = true;
        final boolean[] ok = {false, false};          // did the INAPP / SUBS query succeed
        final boolean[] has = {false, false};
        final int[] left = {2};
        queryOwned(BillingClient.ProductType.INAPP, LIFETIME, 0, ok, has, left);
        queryOwned(BillingClient.ProductType.SUBS, YEARLY, 1, ok, has, left);
        loadDetails(BillingClient.ProductType.INAPP, LIFETIME);
        loadDetails(BillingClient.ProductType.SUBS, YEARLY);
    }

    private void queryOwned(String type, final String productId, final int slot, final boolean[] ok, final boolean[] has, final int[] left) {
        bc.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build(), (br, list) -> {
            boolean good = br.getResponseCode() == BillingClient.BillingResponseCode.OK;
            ok[slot] = good;
            if (good && list != null) for (Purchase p : list) {
                if (p.getProducts().contains(productId) && p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                    has[slot] = true;
                    ack(p);
                }
            }
            synchronized (left) {
                if (--left[0] == 0) { finishQuery(ok, has); }
            }
        });
    }

    private void finishQuery(boolean[] ok, boolean[] has) {
        try {
            JSONObject c = cache();
            long now = System.currentTimeMillis();
            if (ok[0]) c.put("lifetime", has[0]);              // only a successful answer can change it
            if (ok[1]) { c.put("yearly", has[1]); if (has[1]) c.put("subOk", now); }
            if (ok[0] || ok[1]) c.put("checked", now);
            st.put("play", c.toString());
        } catch (Exception e) { }
        busy = false;
        changed.onChanged();
    }

    private void ack(Purchase p) {
        if (p.isAcknowledged()) return;
        bc.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(), br -> { });
    }

    private void loadDetails(String type, String id) {
        QueryProductDetailsParams.Product pr = QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(type).build();
        bc.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(Arrays.asList(pr)).build(), (br, res) -> {
            List<ProductDetails> l = res == null ? null : res.getProductDetailsList();
            if (l != null) for (ProductDetails d : l) details.put(d.getProductId(), d);
            changed.onChanged();
        });
    }

    /** Opens Google Play's own purchase screen. */
    void buy(final String productId) {
        act.runOnUiThread(() -> {
            try {
                ProductDetails d = details.get(productId);
                if (d == null || bc == null || !bc.isReady()) { err = "Google Play is not ready. Check your internet connection and try again."; changed.onChanged(); refresh(); return; }
                BillingFlowParams.ProductDetailsParams.Builder b = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d);
                if (BillingClient.ProductType.SUBS.equals(d.getProductType())) {
                    List<ProductDetails.SubscriptionOfferDetails> offers = d.getSubscriptionOfferDetails();
                    if (offers == null || offers.isEmpty()) { err = "The yearly plan is not set up in Google Play yet."; changed.onChanged(); return; }
                    ProductDetails.SubscriptionOfferDetails pick = offers.get(0);
                    for (ProductDetails.SubscriptionOfferDetails o : offers)           // prefer the plain paid offer (no free-trial phase)
                        if (o.getPricingPhases().getPricingPhaseList().size() == 1) { pick = o; break; }
                    b.setOfferToken(pick.getOfferToken());
                }
                BillingResult r = bc.launchBillingFlow(act, BillingFlowParams.newBuilder().setProductDetailsParamsList(Arrays.asList(b.build())).build());
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) { err = "Could not open Google Play (" + r.getResponseCode() + ")."; changed.onChanged(); }
            } catch (Exception e) { err = "Could not open Google Play."; changed.onChanged(); }
        });
    }

    @Override public void onPurchasesUpdated(BillingResult r, List<Purchase> list) {
        int code = r.getResponseCode();
        if (code == BillingClient.BillingResponseCode.OK && list != null) {
            for (Purchase p : list) if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) ack(p);
            refresh();
        } else if (code == BillingClient.BillingResponseCode.USER_CANCELED) {
            err = "";
        } else if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            err = ""; refresh();
        } else {
            err = "The purchase did not go through (" + code + ").";
        }
        changed.onChanged();
    }

    private JSONObject cache() {
        try { String s = st.get("play"); if (s != null) return new JSONObject(s); } catch (Exception e) { }
        return new JSONObject();
    }

    /** JSON for the web app: what is owned (from the encrypted cache), the prices, and any message. */
    String state() {
        try {
            JSONObject c = cache();
            long now = System.currentTimeMillis();
            String premium = "";
            if (c.optBoolean("lifetime")) premium = "lifetime";
            else if (c.optBoolean("yearly") && now - c.optLong("subOk", 0) < OFFLINE_SUB_OK && now >= c.optLong("subOk", 0) - 86400000L) premium = "yearly";
            JSONObject pr = new JSONObject();
            ProductDetails l = details.get(LIFETIME), y = details.get(YEARLY);
            if (l != null && l.getOneTimePurchaseOfferDetails() != null) pr.put("lifetime", l.getOneTimePurchaseOfferDetails().getFormattedPrice());
            if (y != null && y.getSubscriptionOfferDetails() != null && !y.getSubscriptionOfferDetails().isEmpty()) {
                List<ProductDetails.PricingPhase> ph = y.getSubscriptionOfferDetails().get(0).getPricingPhases().getPricingPhaseList();
                pr.put("yearly", ph.get(ph.size() - 1).getFormattedPrice());
            }
            return new JSONObject().put("premium", premium).put("prices", pr).put("checked", c.optLong("checked", 0) > 0)
                .put("ready", bc != null && bc.isReady()).put("err", err).toString();
        } catch (Exception e) { return "{\"premium\":\"\",\"prices\":{},\"checked\":false,\"ready\":false,\"err\":\"\"}"; }
    }

    void end() { try { if (bc != null) bc.endConnection(); } catch (Exception e) { } }
}
