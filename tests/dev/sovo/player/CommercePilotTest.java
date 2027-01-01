package dev.sovo.player;

import java.util.EnumMap;

/** Exercises production mock gate and ledger transitions without an SDK. */
public final class CommercePilotTest {
    private static int assertions;
    static void check(boolean value, String description) {
        assertions++;
        if (!value) throw new AssertionError(description);
    }

    static final class MemoryLedger implements CommercePilot.Ledger {
        final EnumMap<CommercePilot.Account, CommercePilot.Receipt> receipts =
            new EnumMap<>(CommercePilot.Account.class);
        boolean failRead, failWrite;
        public CommercePilot.Receipt readMockReceipt(CommercePilot.Account slot) {
            if (failRead) throw new IllegalStateException("fixture");
            CommercePilot.Receipt receipt = receipts.get(slot);
            return receipt == null ? CommercePilot.Receipt.NONE : receipt;
        }
        public boolean writeMockReceipt(CommercePilot.Account slot, CommercePilot.Receipt receipt) {
            if (failWrite) return false;
            receipts.put(slot, receipt);
            return true;
        }
    }

    static boolean banner(CommercePilot pilot) {
        return CommercePilot.mayShowTestBanner(true,true,true,true,true,true,true,
            pilot.state(),pilot.cachedMockPaid());
    }

    static void gates() {
        int allowed = 0;
        for (int mask = 0; mask < 128; mask++) {
            for (CommercePilot.Entitlement state : CommercePilot.Entitlement.values()) {
                for (boolean cache : new boolean[]{false,true}) {
                    boolean actual = CommercePilot.mayShowTestBanner(
                        (mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,
                        (mask&32)!=0,(mask&64)!=0,state,cache);
                    boolean expected = mask == 127 && state == CommercePilot.Entitlement.VERIFIED_FREE && !cache;
                    check(actual == expected, "gate " + mask + " " + state + " cache=" + cache);
                    if (actual) allowed++;
                }
            }
        }
        check(allowed == 1, "exact one eligible input combination");
        check(!CommercePilot.mayShowTestBanner(true,true,true,true,true,true,true,null,false),"null entitlement");
        check(CommercePilot.supportedPhone(true,360,"Google","google","Pixel 8","shiba"),"supported phone");
        check(!CommercePilot.supportedPhone(true,360,"Onyx","BOOX","Palma","palma"),"BOOX phone");
        check(!CommercePilot.supportedPhone(true,360,"BIGME","bigme","HiBreak","hibreak"),"eink phone");
        check(!CommercePilot.supportedPhone(true,700,"Google","google","Tablet","tangorpro"),"tablet");
        check(!CommercePilot.supportedPhone(false,360,"Google","google","Pixel 8","shiba"),"no telephony");
        check(!CommercePilot.supportedPhone(true,0,"Google","google","Pixel 8","shiba"),"invalid width");
        check(!CommercePilot.supportedPhone(true,360,"unknown","google","Pixel 8","shiba"),"unknown device");
        check(!CommercePilot.supportedPhone(true,360,null,"google","Pixel 8","shiba"),"missing device");
    }

    static void transitions() {
        CommercePilot.Account a = CommercePilot.Account.TEST_A, b = CommercePilot.Account.TEST_B;
        MemoryLedger l = new MemoryLedger();
        CommercePilot p = new CommercePilot(l,a);
        check(!banner(p),"first run ad-free until verify");
        check(!p.verifyAndRestore(false) && !banner(p),"offline verify fails closed");
        check(p.verifyAndRestore(true) && banner(p),"fresh verified free");
        p.observeConnectivity(false);
        check(!banner(p) && p.state()==CommercePilot.Entitlement.UNKNOWN,"offline invalidates free");
        check(p.verifyAndRestore(true) && banner(p),"fresh verification restores free");
        CommercePilot.Attempt checkout = p.startMockPurchase(true);
        check(checkout!=null && !banner(p),"pending suppresses");
        check(l.readMockReceipt(a)==CommercePilot.Receipt.PENDING,"pending persisted");
        check(!p.finishMockPurchase(checkout,CommercePilot.Outcome.PENDING,true) && !banner(p),"leave pending");
        check(!p.finishMockPurchase(checkout,CommercePilot.Outcome.SUCCESS,false) && !banner(p),"offline success rejected");
        CommercePilot restarted = new CommercePilot(l,a);
        check(!banner(restarted),"pending process restart fails closed");
        check(restarted.verifyAndRestore(true) && restarted.state()==CommercePilot.Entitlement.PENDING,"restore pending");
        check(restarted.pendingAttempt()!=null,"restore pending token");
        check(!restarted.finishMockPurchase(checkout,CommercePilot.Outcome.SUCCESS,true),"stale token rejected");
        check(restarted.finishMockPurchase(restarted.pendingAttempt(),CommercePilot.Outcome.SUCCESS,true),"mock verified success");
        check(!banner(restarted) && restarted.cachedMockPaid(),"paid suppresses");
        check(l.readMockReceipt(a)==CommercePilot.Receipt.PAID,"paid durable");
        restarted = new CommercePilot(l,a);
        check(!banner(restarted) && restarted.cachedMockPaid(),"cached paid after restart");
        check(!restarted.verifyAndRestore(false) && !banner(restarted),"offline cached paid");
        check(restarted.verifyAndRestore(true) && !banner(restarted),"restored verified paid");
        check(restarted.refundMockPurchase(true) && !banner(restarted),"refund still suppresses");
        check(restarted.state()==CommercePilot.Entitlement.REFUNDED,"refund explicit state");
        check(l.readMockReceipt(a)==CommercePilot.Receipt.REVOKED,"durable revoke");
        check(restarted.verifyAndRestore(true) && banner(restarted),"fresh verified free after refund");
        CommercePilot.Attempt cancel = restarted.startMockPurchase(true);
        check(!restarted.finishMockPurchase(cancel,CommercePilot.Outcome.CANCELLED,true),"cancel no purchase");
        check(!banner(restarted) && l.readMockReceipt(a)==CommercePilot.Receipt.NONE,"cancel clears pending, unknown");
        check(restarted.verifyAndRestore(true) && banner(restarted),"verify after cancel");
        CommercePilot.Attempt failed = restarted.startMockPurchase(true);
        check(!restarted.finishMockPurchase(failed,CommercePilot.Outcome.FAILED,true),"failure no purchase");
        check(!banner(restarted),"failure suppresses");
        check(restarted.verifyAndRestore(true) && banner(restarted),"verify after failure");
        CommercePilot.Attempt oldAccount = restarted.startMockPurchase(true);
        restarted.switchAccount(b);
        check(!banner(restarted),"account switch suppresses");
        check(!restarted.finishMockPurchase(oldAccount,CommercePilot.Outcome.SUCCESS,true),"old account token rejected");
        check(l.readMockReceipt(b)==CommercePilot.Receipt.NONE,"no cross-account purchase");
        check(restarted.verifyAndRestore(true) && banner(restarted),"fresh other-account free");
        CommercePilot.Attempt bPurchase = restarted.startMockPurchase(true);
        l.failWrite=true;
        check(!restarted.finishMockPurchase(bPurchase,CommercePilot.Outcome.SUCCESS,true),"storage failure cannot grant paid");
        check(!banner(restarted),"storage failure remains pending");
        l.failWrite=false;
        check(restarted.finishMockPurchase(bPurchase,CommercePilot.Outcome.SUCCESS,true),"durable retry success");
        restarted.switchAccount(a);
        check(!banner(restarted) && restarted.verifyAndRestore(true) && restarted.state()==CommercePilot.Entitlement.PENDING,
            "switch back preserves original pending");
        check(!restarted.finishMockPurchase(restarted.pendingAttempt(),CommercePilot.Outcome.CANCELLED,true),"cancel original pending");
        restarted.switchAccount(b);
        check(restarted.verifyAndRestore(true) && !banner(restarted),"paid other account independent");
        l.failRead=true;
        restarted.switchAccount(a);
        check(!banner(restarted),"unreadable receipt store suppresses");
        check(!restarted.verifyAndRestore(true) && !banner(restarted),"failed fresh verify suppresses");
    }

    public static void main(String[] args) {
        gates(); transitions();
        System.out.println("PASS CommercePilot " + assertions + " assertions");
    }
}
