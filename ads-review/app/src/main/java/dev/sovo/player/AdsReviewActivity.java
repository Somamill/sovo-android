package dev.sovo.player;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.google.android.libraries.ads.mobile.sdk.MobileAds;
import com.google.android.libraries.ads.mobile.sdk.banner.AdSize;
import com.google.android.libraries.ads.mobile.sdk.banner.AdView;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAd;
import com.google.android.libraries.ads.mobile.sdk.banner.BannerAdRequest;
import com.google.android.libraries.ads.mobile.sdk.common.AdLoadCallback;
import com.google.android.libraries.ads.mobile.sdk.common.LoadAdError;
import com.google.android.libraries.ads.mobile.sdk.common.RequestConfiguration;
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Independent debug-only QA screen. No Library, player, book data, receipt or real Play account. */
public final class AdsReviewActivity extends Activity {
    private final AdsReviewGate gate=new AdsReviewGate();
    // Disposable process-local fixture survives Activity recreation, never becomes a real receipt.
    private static final BillingReviewScenarios fixture=new BillingReviewScenarios();
    private final Handler clock=new Handler(Looper.getMainLooper());
    private final ExecutorService sdkWorker=Executors.newSingleThreadExecutor();
    private static final Object SDK_LOCK=new Object();
    private static boolean sdkInitialized; // guarded by SDK_LOCK, this review process only
    private volatile long initPermit=-1;
    private boolean resumed,networkRegistered,privacyRequired,manifestApproved;
    private ConsentInformation consent;
    private LinearLayout content,adArea;
    private FrameLayout slot;
    private TextView status;
    private Button run,restore,privacy;
    private AdView ad;
    private Runnable deadline;
    private int notice=R.string.ads_review_blocked;
    private final ConnectivityManager.NetworkCallback connection=new ConnectivityManager.NetworkCallback(){
        @Override public void onLost(@NonNull Network network){runOnUiThread(()->{
            if(foreground()){fixture.invalidateFixture();stop(R.string.ads_review_stopped);}
        });}
        @Override public void onCapabilitiesChanged(@NonNull Network network,@NonNull NetworkCapabilities caps){
            runOnUiThread(()->environmentChanged());
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        manifestApproved=approvedManifestPermissions();
        // An intent, saved state or launch never opts into a network request.
        ScrollView scroll=new ScrollView(this);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12),dp(16),dp(12),dp(16));content.setBackgroundColor(Color.WHITE);
        scroll.addView(content);setContentView(scroll);
        TextView heading=text(getString(R.string.ads_review_app));heading.setTextSize(24);content.addView(heading);
        content.addView(text(getString(R.string.ads_review_notice)));
        status=text("");status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);content.addView(status);
        restore=button(R.string.billing_review_restore,()->{
            if (reviewContext()) changeFixture(()->fixture.restore());
        });
        button(R.string.billing_review_pending_action,()->changeFixture(()->fixture.pendingFixture()));
        button(R.string.billing_review_complete,()->changeFixture(()->fixture.completeFixture()));
        button(R.string.billing_review_cancel,()->changeFixture(()->fixture.cancelFixture()));
        button(R.string.billing_review_refund,()->changeFixture(()->fixture.refundFixture()));
        button(R.string.billing_review_switch,()->changeFixture(()->fixture.toggleAccount()));
        run=button(R.string.ads_review_run,this::requestSample);
        button(R.string.ads_review_stop,()->stop(R.string.ads_review_stopped));
        privacy=button(R.string.ads_review_privacy,this::privacyOptions);
        privacy.setVisibility(View.GONE);
        adArea=new LinearLayout(this);adArea.setOrientation(LinearLayout.VERTICAL);
        TextView label=text(getString(R.string.ads_review_label));label.setGravity(Gravity.CENTER);
        adArea.addView(label);
        slot=new FrameLayout(this);adArea.addView(slot,new LinearLayout.LayoutParams(-1,dp(50)));
        adArea.setVisibility(View.GONE);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(20);
        content.addView(adArea,params);
        content.post(this::update);
    }

    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(0xff17241b);
        t.setPadding(dp(4),dp(8),dp(4),dp(8));t.setTextSize(16);return t;
    }
    private Button button(int title,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setMinHeight(dp(48));
        b.setOnClickListener(v->action.run());content.addView(b);return b;
    }
    @SuppressWarnings("deprecation")
    private boolean approvedManifestPermissions(){
        try{
            PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),PackageManager.GET_PERMISSIONS);
            boolean internet=false,network=false;
            if(info.requestedPermissions==null)return false;
            for(String permission:info.requestedPermissions){
                if("android.permission.INTERNET".equals(permission))internet=true;
                else if("android.permission.ACCESS_NETWORK_STATE".equals(permission))network=true;
                else if(!(getPackageName()+".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION").equals(permission))return false;
            }
            return internet&&network;
        }catch(PackageManager.NameNotFoundException|RuntimeException blocked){return false;}
    }
    private boolean debug(){
        return manifestApproved&&BuildConfig.DEBUG&&(getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0
            &&AdsReviewGate.PACKAGE.equals(getPackageName());
    }
    private boolean phone(){
        return CommercePilot.supportedPhone(getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
            getResources().getConfiguration().smallestScreenWidthDp,
            Build.MANUFACTURER,Build.BRAND,Build.MODEL,Build.PRODUCT);
    }
    private int widthDp(){
        if(content==null)return 0;
        return (int)((content.getWidth()-content.getPaddingLeft()-content.getPaddingRight())
            /getResources().getDisplayMetrics().density);
    }
    private boolean online(){
        if(!networkRegistered)return false;
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            Network active=cm==null?null:cm.getActiveNetwork();
            NetworkCapabilities caps=active==null?null:cm.getNetworkCapabilities(active);
            return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                &&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }catch(RuntimeException blocked){return false;}
    }
    private boolean foreground(){return resumed&&!isFinishing()&&!isDestroyed();}
    private boolean focused(){return foreground()&&hasWindowFocus();}
    private boolean reviewContext(){return debug()&&phone()&&Build.VERSION.SDK_INT>=33&&focused()&&online();}
    private boolean baseAllowed(){
        return AdsReviewGate.baseAllowed(getPackageName(),debug(),phone(),Build.VERSION.SDK_INT,
            widthDp(),foreground(),online(),fixture.status());
    }
    private boolean canRequest(){
        try{return consent!=null&&consent.canRequestAds();}catch(RuntimeException unavailable){return false;}
    }

    @Override protected void onResume(){
        super.onResume();resumed=true;
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            if(cm!=null&&!networkRegistered){cm.registerDefaultNetworkCallback(connection);networkRegistered=true;}
        }catch(RuntimeException unavailable){networkRegistered=false;}
        environmentChanged();
    }
    @Override protected void onPause(){
        resumed=false;
        if(networkRegistered){
            try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(connection);}
            catch(RuntimeException ignored){}
            networkRegistered=false;
        }
        fixture.invalidateFixture();
        stop(R.string.ads_review_stopped);
        super.onPause();
    }
    @Override protected void onDestroy(){
        initPermit=-1;gate.stop();releaseAd();clock.removeCallbacksAndMessages(null);sdkWorker.shutdownNow();
        super.onDestroy();
    }
    @Override public void onWindowFocusChanged(boolean value){
        super.onWindowFocusChanged(value);
        if(content!=null)environmentChanged();
    }
    private void environmentChanged(){
        if(content==null||isDestroyed())return;
        if(!online())fixture.invalidateFixture();
        if(gate.phase()!=AdsReviewGate.Phase.IDLE){
            if(!gate.environment(baseAllowed(),focused()))stop(R.string.ads_review_stopped);
            else if(gate.phase()==AdsReviewGate.Phase.READY)maybeInitialize(gate.token());
            else if((gate.phase()==AdsReviewGate.Phase.LOADING||gate.phase()==AdsReviewGate.Phase.VISIBLE)&&!canRequest())
                stop(R.string.ads_review_stopped);
        }
        update();
    }
    private void changeFixture(Runnable action){
        // Any restore, account switch, pending, refund or cancellation closes the
        // current ad before changing the local reconciliation state.
        stop(R.string.ads_review_stopped);
        action.run();
        if(!reviewContext())fixture.invalidateFixture();
        update();
    }
    private void requestSample(){
        long token=gate.begin(baseAllowed(),focused());
        if(token<0)return;
        notice=R.string.ads_review_consent;update();
        try{
            consent=UserMessagingPlatform.getConsentInformation(this);
            ConsentRequestParameters parameters=new ConsentRequestParameters.Builder().build();
            consent.requestConsentInfoUpdate(this,parameters,()->runOnUiThread(()->consentUpdated(token)),
                error->runOnUiThread(()->fail(token)));
        }catch(RuntimeException|LinkageError blocked){fail(token);}
    }
    private void consentUpdated(long token){
        if(!gate.current(token)||gate.phase()!=AdsReviewGate.Phase.CONSENT)return;
        if(!baseAllowed()||!focused()){fail(token);return;}
        try{
            privacyRequired=consent.getPrivacyOptionsRequirementStatus()
                ==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
            update();
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(this,error->runOnUiThread(()->consentFinished(token,error==null)));
        }catch(RuntimeException|LinkageError blocked){fail(token);}
    }
    private void consentFinished(long token,boolean success){
        if(!gate.current(token))return;
        if(!success){fail(token);return;}
        try{
            privacyRequired=consent.getPrivacyOptionsRequirementStatus()
                ==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
            // Fresh successful update AND required form completion; never rely
            // on an old cached canRequestAds() after an error.
            if(gate.consent(token,true,canRequest(),baseAllowed()))maybeInitialize(token);
            else stop(R.string.ads_review_failed);
            update();
        }catch(RuntimeException|LinkageError blocked){fail(token);}
    }
    private void privacyOptions(){
        // Privacy options are available even for a paid fixture. No new ad
        // session is created when the form closes.
        if(!reviewContext()||!privacyRequired||consent==null)return;
        stop(R.string.ads_review_stopped);
        try{UserMessagingPlatform.showPrivacyOptionsForm(this,error->runOnUiThread(()->{
            if(isDestroyed())return;
            notice=error==null?R.string.ads_review_stopped:R.string.ads_review_failed;
            update();
        }));}catch(RuntimeException|LinkageError blocked){notice=R.string.ads_review_failed;update();}
    }
    private void maybeInitialize(long token){
        if(!gate.initialize(token,baseAllowed(),focused(),canRequest())){
            if(gate.phase()==AdsReviewGate.Phase.IDLE)stop(R.string.ads_review_failed);
            return;
        }
        notice=R.string.ads_review_initializing;initPermit=token;update();
        timeout(token,30_000);
        final Context app=getApplicationContext();
        try{sdkWorker.execute(()->{
            boolean ok=false;
            try{
                synchronized(SDK_LOCK){
                    if(initPermit!=token)return; // explicit authorization canceled before SDK work
                    if(!sdkInitialized){
                        RequestConfiguration config=new RequestConfiguration.Builder()
                            .setCoarseLocationCollectionEnabled(false)
                            .setPublisherPrivacyPersonalizationState(RequestConfiguration.PublisherPrivacyPersonalizationState.DISABLED)
                            .build();
                        MobileAds.initialize(app,new InitializationConfig.Builder(AdsReviewGate.APP_ID)
                            .setRequestConfiguration(config).disableSdkCrashReporting().build());
                        sdkInitialized=true;
                    }
                    // Official API is available after initialization. Do not load
                    // even a sample ad if the privacy setting cannot persist.
                    ok=MobileAds.putPublisherFirstPartyIdEnabled(false);
                }
            }catch(RuntimeException|LinkageError blocked){ok=false;}
            final boolean initialized=ok;
            runOnUiThread(()->loadSample(token,initialized));
        });}catch(RuntimeException unavailable){fail(token);}
    }
    private void loadSample(long token,boolean initialized){
        if(!gate.current(token))return;
        if(!gate.load(token,initialized,baseAllowed(),focused(),canRequest())){
            stop(R.string.ads_review_failed);return;
        }
        initPermit=-1;
        try{
            notice=R.string.ads_review_loading;
            AdView view=new AdView(this);ad=view;
            view.setVisibility(View.INVISIBLE);
            slot.addView(view,new FrameLayout.LayoutParams(dp(320),dp(50),Gravity.CENTER));
            adArea.setVisibility(View.VISIBLE);
            timeout(token,25_000);
            // One official fixed-size sample request only; no custom targeting,
            // mediation, paid events, refresh loop or retry.
            view.loadAd(new BannerAdRequest.Builder(AdsReviewGate.BANNER_ID,AdSize.BANNER).build(),
                new AdLoadCallback<BannerAd>(){
                    @Override public void onAdLoaded(@NonNull BannerAd banner){
                        runOnUiThread(()->{
                            if(!gate.current(token)||ad!=view)return;
                            if(!gate.show(token,true,baseAllowed(),focused(),canRequest())){
                                stop(R.string.ads_review_failed);return;
                            }
                            view.setVisibility(View.VISIBLE);
                            notice=R.string.ads_review_visible;update();
                            timeout(token,20_000); // deliberate short review; do not leave sample ads refreshing
                        });
                    }
                    @Override public void onAdFailedToLoad(@NonNull LoadAdError unused){
                        runOnUiThread(()->fail(token));
                    }
                });
            update();
        }catch(RuntimeException|LinkageError blocked){fail(token);}
    }
    private void timeout(long token,long milliseconds){
        if(deadline!=null)clock.removeCallbacks(deadline);
        deadline=()->{if(gate.current(token))stop(R.string.ads_review_stopped);};
        clock.postDelayed(deadline,milliseconds);
    }
    private void fail(long token){if(gate.current(token))stop(R.string.ads_review_failed);}
    private void releaseAd(){
        if(deadline!=null)clock.removeCallbacks(deadline);deadline=null;
        AdView old=ad;ad=null;
        if(old!=null){slot.removeView(old);try{old.destroy();}catch(RuntimeException ignored){}}
        if(adArea!=null)adArea.setVisibility(View.GONE);
    }
    private void stop(int message){
        initPermit=-1;gate.stop();releaseAd();notice=message;
        if(!isDestroyed())update();
    }
    private void update(){
        if(status==null||isDestroyed())return;
        int state;
        switch(fixture.status()){
            case FREE:state=R.string.billing_review_free;break;
            case PAID:state=R.string.billing_review_paid;break;
            case PENDING:state=R.string.billing_review_pending;break;
            default:state=R.string.billing_review_unknown;
        }
        String next=getString(state)+" · "+getString(fixture.accountB()?R.string.billing_review_account_b:R.string.billing_review_account_a)
            +"\n"+getString(notice);
        if(!next.contentEquals(status.getText()))status.setText(next);
        run.setEnabled(gate.phase()==AdsReviewGate.Phase.IDLE&&baseAllowed()&&focused());
        restore.setEnabled(reviewContext());
        privacy.setVisibility(privacyRequired?View.VISIBLE:View.GONE);privacy.setEnabled(reviewContext());
    }
}
