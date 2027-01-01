package dev.sovo.player;

import java.util.*;
import static dev.sovo.player.BillingReconciliation.*;

public final class BillingReconciliationTest {
    static int assertions;
    static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError("case " + assertions); }
    static final class Fake implements Backend {
        Grant grant = Grant.DURABLE_UNACKNOWLEDGED;
        boolean free, ack = true, fail;
        int verifies, acks, confirms;
        String lastAccount;
        public Grant verifyAndPersistGrant(String a, String p, String s, String token) {
            verifies++; lastAccount = a;
            check(PACKAGE.equals(p) && PRODUCT.equals(s) && "fixture".equals(token));
            if (fail) throw new IllegalStateException();
            return grant;
        }
        public boolean acknowledgeVerifiedGrant(String a, String p, String s, String token) {
            acks++; check(verifies > 0 && grant == Grant.DURABLE_UNACKNOWLEDGED);
            check(a.equals(lastAccount) && PACKAGE.equals(p) && PRODUCT.equals(s));
            return ack;
        }
        public boolean confirmNoEntitlement(String a, String p, String s) {
            confirms++; check(PACKAGE.equals(p) && PRODUCT.equals(s)); return free;
        }
    }
    static Purchase purchase(StoreState state) {
        return new Purchase(PACKAGE, Collections.singletonList(PRODUCT), "fixture", state, true);
    }
    static void restore(BillingReconciliation r, List<Purchase> list) {
        r.applyOwnedSnapshot(r.beginRestore("fixture-A", true), true, list);
    }
    static void run() {
        for (StoreState state : StoreState.values()) for (Grant grant : Grant.values())
            for (boolean ack : new boolean[]{false,true}) {
                Fake f = new Fake(); f.grant = grant; f.ack = ack;
                BillingReconciliation r = new BillingReconciliation(f);
                restore(r, Collections.singletonList(purchase(state)));
                boolean valid = state == StoreState.PURCHASED &&
                    (grant == Grant.DURABLE_ACKNOWLEDGED || grant == Grant.DURABLE_UNACKNOWLEDGED);
                check(r.entitlement() == (valid ? Entitlement.PAID : state == StoreState.PENDING
                    ? Entitlement.PENDING : Entitlement.UNKNOWN));
                check(f.verifies == (state == StoreState.PURCHASED ? 1 : 0));
                check(f.acks == (valid && grant == Grant.DURABLE_UNACKNOWLEDGED ? 1 : 0));
                check(r.acknowledgementComplete() == (valid && (ack || grant == Grant.DURABLE_ACKNOWLEDGED)));
                check(!r.eligibleForLocalBanner(true,true,true,true,true,true));
            }
        Fake f = new Fake(); BillingReconciliation r = new BillingReconciliation(f);
        f.free = true;
        restore(r, Collections.emptyList());
        check(r.entitlement() == Entitlement.FREE);
        for(int n=0;n<64;n++) check(r.eligibleForLocalBanner((n&1)!=0,(n&2)!=0,(n&4)!=0,
            (n&8)!=0,(n&16)!=0,(n&32)!=0) == (n==63));
        // Pending -> purchased on a complete subsequent query, restore on restart.
        restore(r, Collections.singletonList(purchase(StoreState.PENDING)));
        check(r.entitlement()==Entitlement.PENDING && f.acks==0);
        restore(r, Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.PAID && f.acks==1);
        f.grant=Grant.DURABLE_ACKNOWLEDGED;
        r=new BillingReconciliation(f);
        restore(r, Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.PAID && f.acks==1);
        // Canceled, refunded/voided, or no owned purchases require backend proof of free.
        f.free=false; restore(r, Collections.emptyList());
        check(r.entitlement()==Entitlement.UNKNOWN);
        f.free=true; restore(r, Collections.emptyList());
        check(r.entitlement()==Entitlement.FREE);
        r.invalidate(); check(!r.eligibleForLocalBanner(true,true,true,true,true,true));
        long a=r.beginRestore("fixture-A",true), b=r.beginRestore("fixture-B",true);
        r.applyOwnedSnapshot(a,true,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.UNKNOWN);
        r.applyOwnedSnapshot(b,true,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.PAID && "fixture-B".equals(f.lastAccount));
        int before=f.verifies;
        r.applyOwnedSnapshot(b,true,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(f.verifies==before); // duplicate callback
        for (Purchase bad : Arrays.asList(new Purchase("wrong.pkg",Collections.singletonList(PRODUCT),"fixture",StoreState.PURCHASED,true),
            new Purchase(PACKAGE,Arrays.asList(PRODUCT,"foreign"),"fixture",StoreState.PURCHASED,true),
            new Purchase(PACKAGE,Collections.singletonList(PRODUCT)," ",StoreState.PURCHASED,true),
            new Purchase(PACKAGE,Collections.singletonList(PRODUCT),"fixture",StoreState.PURCHASED,false))) {
            restore(r, Collections.singletonList(bad)); check(r.entitlement()==Entitlement.UNKNOWN && f.verifies==before);
        }
        restore(r,Arrays.asList(purchase(StoreState.PURCHASED),purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.UNKNOWN && f.verifies==before);
        r.applyOwnedSnapshot(r.beginRestore("fixture-A",true),false,Collections.emptyList());
        check(r.entitlement()==Entitlement.UNKNOWN);
        r.applyOwnedSnapshot(r.beginRestore("fixture-A",false),true,Collections.emptyList());
        check(r.entitlement()==Entitlement.UNKNOWN);
        f.fail=true; restore(r,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(r.entitlement()==Entitlement.UNKNOWN && f.acks==1);
        check("€4,99".equals(localizedPrice(PRODUCT,"inapp","€4,99")));
        check("¥1,200".equals(localizedPrice(PRODUCT,"inapp","¥1,200")));
        check(localizedPrice(PRODUCT,"subs","¥999")==null);
        check(localizedPrice("wrong","inapp","¥999")==null);
        check(localizedPrice(PRODUCT,"inapp"," ")==null);
        Fake retry=new Fake(); retry.ack=false;
        BillingReconciliation retrying=new BillingReconciliation(retry);
        restore(retrying,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(retrying.entitlement()==Entitlement.PAID && !retrying.acknowledgementComplete() && retry.acks==1);
        retry.ack=true;
        restore(retrying,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(retrying.entitlement()==Entitlement.PAID && retrying.acknowledgementComplete() && retry.acks==2);
        retry.grant=Grant.DURABLE_ACKNOWLEDGED;
        restore(retrying,Collections.singletonList(purchase(StoreState.PURCHASED)));
        check(retrying.acknowledgementComplete() && retry.acks==2);
    }
    public static void main(String[] args) { run(); System.out.println("PASS " + assertions + " assertions"); }
}
