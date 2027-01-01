package dev.sovo.player;
import java.util.Locale;
import static dev.sovo.player.BillingReconciliation.Entitlement.*;
public final class BillingReviewScenariosTest {
    static int assertions;
    static void check(boolean ok) { assertions++; if (!ok) throw new AssertionError("case " + assertions); }
    public static void main(String[] args) {
        BillingReviewScenarios f = new BillingReviewScenarios();
        check(f.status()==UNKNOWN); f.completeFixture(); check(f.status()==UNKNOWN);
        f.restore(); check(f.status()==FREE); f.pendingFixture(); check(f.status()==PENDING);
        f.toggleAccount(); check(f.status()==UNKNOWN && f.accountB());
        f.restore(); check(f.status()==FREE); f.toggleAccount(); f.restore(); check(f.status()==PENDING);
        f.completeFixture(); check(f.status()==PAID && f.acknowledged());
        f.restore(); check(f.status()==PAID && f.acknowledged());
        f.toggleAccount(); f.restore(); check(f.status()==FREE);
        f.toggleAccount(); f.restore(); check(f.status()==PAID);
        f.refundFixture(); check(f.status()==UNKNOWN); f.restore(); check(f.status()==FREE);
        f.pendingFixture(); f.cancelFixture(); check(f.status()==UNKNOWN); f.restore(); check(f.status()==FREE);
        for (Locale locale : new Locale[]{Locale.JAPAN, Locale.GERMANY,Locale.US,new Locale("ar")})
            check(BillingReviewScenarios.fixturePrice(locale)!=null && !BillingReviewScenarios.fixturePrice(locale).isEmpty());
        System.out.println("PASS "+assertions+" scenario assertions");
    }
}
