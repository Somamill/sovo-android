package dev.sovo.player;

import static dev.sovo.player.BillingReconciliation.Entitlement.*;

/** Pure policy and actual local fixture transitions; no SDK, account or network. */
public final class AdsReviewGateTest {
    private static int assertions;
    private static void check(boolean result,String message){assertions++;if(!result)throw new AssertionError(message);}
    private static AdsReviewGate begin(){AdsReviewGate g=new AdsReviewGate();check(g.begin(true,true)>0,"begin");return g;}
    private static void ready(AdsReviewGate g,long token){
        check(g.consent(token,true,true,true),"fresh consent");
        check(g.initialize(token,true,true,true),"initialize once");
    }
    public static void main(String[] args){
        for(String pkg:new String[]{AdsReviewGate.PACKAGE,"dev.sovo.player","dev.sovo.player.commercetest",null})
        for(boolean debug:new boolean[]{false,true})for(boolean phone:new boolean[]{false,true})
        for(int api:new int[]{26,32,33,36})for(int width:new int[]{0,319,320,400})
        for(boolean front:new boolean[]{false,true})for(boolean online:new boolean[]{false,true})
        for(BillingReconciliation.Entitlement state:BillingReconciliation.Entitlement.values()){
            boolean expected=AdsReviewGate.PACKAGE.equals(pkg)&&debug&&phone&&api>=33&&width>=320&&front&&online&&state==FREE;
            check(AdsReviewGate.baseAllowed(pkg,debug,phone,api,width,front,online,state)==expected,"gate matrix");
        }
        check(!CommercePilot.supportedPhone(true,450,"ONYX","BOOX","Palma","palma"),"BOOX");
        check(!CommercePilot.supportedPhone(true,400,"Bigme","Bigme","HiBreak","hibreak"),"eink");
        check(!CommercePilot.supportedPhone(false,400,"Google","Google","Pixel","pixel"),"not telephony");
        check(!CommercePilot.supportedPhone(true,600,"Google","Google","Tablet","tablet"),"tablet");
        check(!CommercePilot.supportedPhone(true,400,"unknown","Google","Pixel","pixel"),"unknown");
        check(CommercePilot.supportedPhone(true,400,"Google","Google","Pixel","pixel"),"phone");
        AdsReviewGate g=new AdsReviewGate();
        check(g.phase()==AdsReviewGate.Phase.IDLE,"default no opt-in");
        check(g.begin(false,true)<0&&g.begin(true,false)<0,"no consent attempt without placement");
        g=begin();long t=g.token();
        check(g.begin(true,true)<0,"single consent request");
        check(!g.initialize(t,true,true,true)&&!g.load(t,true,true,true,true),"no direct init/load");
        check(!g.consent(t,false,true,true),"cached canRequestAds on UMP error not enough");
        check(g.phase()==AdsReviewGate.Phase.IDLE,"error fail-closed");
        g=begin();t=g.token();
        check(!g.consent(t,true,false,true),"fresh UMP denied");
        check(g.phase()==AdsReviewGate.Phase.IDLE,"consent denied closes");
        g=begin();t=g.token();
        check(g.environment(true,false),"focus loss permitted only during consent form");
        check(g.consent(t,true,true,true),"capture fresh consent while dialog dismisses");
        check(!g.initialize(t,true,false,true),"still not focused");
        check(g.phase()==AdsReviewGate.Phase.READY,"wait for focus");
        check(g.initialize(t,true,true,true),"focus returned");
        check(!g.initialize(t,true,true,true),"duplicate init denied");
        check(g.load(t,true,true,true,true),"one load");
        check(!g.load(t,true,true,true,true),"duplicate load denied");
        check(g.show(t,true,true,true,true),"one visible sample");
        check(g.phase()==AdsReviewGate.Phase.VISIBLE,"visible");
        check(!g.environment(true,false),"focus loss destroys visible");
        check(!g.show(t,true,true,true,true),"late callback ignored");
        g=begin();t=g.token();ready(g,t);
        check(!g.load(t,false,true,true,true),"SDK init failure");
        check(g.phase()==AdsReviewGate.Phase.IDLE,"init fail closed");
        g=begin();t=g.token();ready(g,t);
        check(!g.load(t,true,true,true,false),"privacy change before load");
        g=begin();t=g.token();ready(g,t);
        check(g.load(t,true,true,true,true),"start load");
        check(!g.show(t,false,true,true,true),"no fill/error closes");
        g=begin();t=g.token();ready(g,t);
        check(g.load(t,true,true,true,true),"start load");
        check(!g.show(t,true,false,true,true),"offline/paid/unverified changes block");
        g=begin();t=g.token();ready(g,t);
        g.stop();long latest=g.begin(true,true);
        check(!g.consent(t,true,true,true)&&!g.load(t,true,true,true,true),"stale old token");
        check(g.consent(latest,true,true,true),"new token works");
        check(!g.environment(false,true),"entitlement loss during consent-ready");
        check(!g.initialize(latest,true,true,true),"no revival");
        g=begin();t=g.token();check(!g.environment(false,false),"background invalidates pending form");
        check(!g.consent(t,true,true,true),"background callback stale");

        BillingReviewScenarios fixture=new BillingReviewScenarios();
        check(fixture.status()==UNKNOWN,"fixture default unknown");
        fixture.restore();check(fixture.status()==FREE,"explicit local no-entitlement verification");
        fixture.pendingFixture();check(fixture.status()==PENDING,"pending not free");
        fixture.completeFixture();check(fixture.status()==PAID&&fixture.acknowledged(),"durably verified paid fixture");
        fixture.invalidateFixture();check(fixture.status()==UNKNOWN,"background invalidates freshness");
        fixture.restore();check(fixture.status()==PAID,"paid receipt preserved across background");
        fixture.refundFixture();check(fixture.status()==UNKNOWN,"refund does not immediately mean free");
        fixture.restore();check(fixture.status()==FREE,"explicit verified restoration after revoke");
        fixture.pendingFixture();fixture.cancelFixture();check(fixture.status()==UNKNOWN,"cancel not free");
        fixture.restore();check(fixture.status()==FREE,"explicit restore after cancel");
        fixture.toggleAccount();check(fixture.status()==UNKNOWN,"account switch invalidates");
        fixture.restore();check(fixture.status()==FREE,"other account verified separately");
        System.out.println(assertions+" ad-review policy and local fixture assertions passed");
    }
}
