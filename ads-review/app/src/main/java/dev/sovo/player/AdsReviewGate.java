package dev.sovo.player;

/** Pure, main-thread-confined gate for the independent sample-ID review app. */
final class AdsReviewGate {
    static final String PACKAGE="dev.sovo.player.adsreview";
    static final String APP_ID="ca-app-pub-3940256099942544~3347511713";
    static final String BANNER_ID="ca-app-pub-3940256099942544/6300978111";
    enum Phase { IDLE, CONSENT, READY, INITIALIZING, LOADING, VISIBLE }
    private long generation;
    private Phase phase=Phase.IDLE;

    // API 33+ only for ad network QA because older Android does not enforce the
    // same AD_ID permission boundary. The independent app itself installs on 26+.
    static boolean baseAllowed(String pkg,boolean debug,boolean phone,int api,int widthDp,
            boolean foreground,boolean online,BillingReconciliation.Entitlement state) {
        return PACKAGE.equals(pkg)&&debug&&phone&&api>=33&&widthDp>=320&&foreground&&online
            &&state==BillingReconciliation.Entitlement.FREE;
    }
    Phase phase(){return phase;}
    long token(){return generation;}
    boolean current(long expected){return phase!=Phase.IDLE&&generation==expected;}
    long begin(boolean base,boolean focused) {
        if (!base||!focused||phase!=Phase.IDLE) return -1;
        phase=Phase.CONSENT;
        return ++generation;
    }
    boolean consent(long token,boolean success,boolean canRequest,boolean base) {
        if (!current(token)||phase!=Phase.CONSENT) return false;
        if (!success||!canRequest||!base) {stop();return false;}
        phase=Phase.READY;
        return true;
    }
    boolean initialize(long token,boolean base,boolean focused,boolean canRequest) {
        if (!current(token)||phase!=Phase.READY) return false;
        if (!base||!canRequest) {stop();return false;}
        if (!focused) return false; // wait for UMP form dismissal/focus, never initialize behind it
        phase=Phase.INITIALIZING;
        return true;
    }
    boolean load(long token,boolean initialized,boolean base,boolean focused,boolean canRequest) {
        if (!current(token)||phase!=Phase.INITIALIZING) return false;
        if (!initialized||!base||!focused||!canRequest) {stop();return false;}
        phase=Phase.LOADING;
        return true;
    }
    boolean show(long token,boolean loaded,boolean base,boolean focused,boolean canRequest) {
        if (!current(token)||phase!=Phase.LOADING) return false;
        if (!loaded||!base||!focused||!canRequest){stop();return false;}
        phase=Phase.VISIBLE;
        return true;
    }
    // Consent dialogs may remove focus while still foreground. All later stages
    // (including the visible ad) require focus and tear down on any loss.
    boolean environment(boolean base,boolean focused) {
        if (phase==Phase.IDLE) return false;
        if (!base||(!focused&&phase!=Phase.CONSENT&&phase!=Phase.READY)) {stop();return false;}
        return true;
    }
    void stop(){generation++;phase=Phase.IDLE;}
}
