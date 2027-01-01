#!/usr/bin/env python3
"""Host policy, source separation and optional merged-manifest check for SDK review.

No ads are requested. To inspect an authorized local debug APK after building,
pass --apk and an official Android SDK apkanalyzer path before its first launch.
"""
import argparse
from pathlib import Path
import re
import shutil
import subprocess
from tempfile import TemporaryDirectory
import xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
REVIEW=ROOT/"ads-review"
MAIN=REVIEW/"app/src/main"
JAVA=MAIN/"java/dev/sovo/player"
SRC=ROOT/"src/dev/sovo/player"
A="{http://schemas.android.com/apk/res/android}"
T="{http://schemas.android.com/tools}"
APP="dev.sovo.player.adsreview"
APP_ID="ca-app-pub-3940256099942544~3347511713"
UNIT="ca-app-pub-3940256099942544/6300978111"
PERMISSIONS={"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE",
    APP+".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}

def check_source():
    manifest=ET.parse(MAIN/"AndroidManifest.xml").getroot()
    permissions={entry.get(A+"name") for entry in manifest.findall("uses-permission") if entry.get(T+"node")!="remove"}
    assert permissions=={"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE"}
    excluded={entry.get(A+"name") for entry in manifest.findall("uses-permission") if entry.get(T+"node")=="remove"}
    assert {"com.google.android.gms.permission.AD_ID","android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_FINE_LOCATION","android.permission.ACCESS_ADSERVICES_TOPICS",
        "com.android.vending.BILLING"}.issubset(excluded)
    app=manifest.find("application")
    assert app.get(A+"allowBackup")=="false" and app.get(A+"usesCleartextTraffic")=="false"
    assert app.find("meta-data").get(A+"value")==APP_ID
    assert len(app.findall("activity"))==1 and app.findall("service")==[] and app.findall("provider")==[]
    g=(REVIEW/"app/build.gradle").read_text()
    for marker in ("'dev.sovo.player.adsreview'","minSdk 26","compileSdk 36","targetSdk 36",
        "ads-mobile-sdk:1.7.0","user-messaging-platform:4.0.0","withBuildType('release')","variantBuilder.enable = false",
        "include 'BillingReconciliation.java', 'BillingReviewScenarios.java', 'CommercePilot.java'"):
        assert marker in g,marker
    assert "billingclient" not in g and "signingConfigs" not in g
    assert "8.13.2" in (REVIEW/"build.gradle").read_text()
    activity=(JAVA/"AdsReviewActivity.java").read_text()
    gate=(JAVA/"AdsReviewGate.java").read_text()
    assert set(re.findall(r"ca-app-pub-\d+[~/]\d+",gate))=={APP_ID,UNIT}
    assert "ca-app-pub-" not in activity
    assert "gate.begin(baseAllowed(),focused())" in activity
    assert "gate.initialize(token,baseAllowed(),focused(),canRequest())" in activity
    assert "gate.load(token,initialized,baseAllowed(),focused(),canRequest())" in activity
    assert "gate.show(token,true,baseAllowed(),focused(),canRequest())" in activity
    assert activity.count("MobileAds.initialize(")==1 and activity.count("view.loadAd(")==1
    assert activity.count("requestConsentInfoUpdate(")==1
    for marker in ("setCoarseLocationCollectionEnabled(false)","PublisherPrivacyPersonalizationState.DISABLED",
        "putPublisherFirstPartyIdEnabled(false)","approvedManifestPermissions()","CommercePilot.supportedPhone(",
        "loadAndShowConsentFormIfRequired","showPrivacyOptionsForm","fixture.invalidateFixture()",
        "old.destroy()","api>=33"):
        assert marker in activity or marker in gate,marker
    beginning=activity[activity.index("void onCreate("):activity.index("private int dp(")]
    assert "MobileAds.initialize" not in beginning and "getConsentInformation" not in beginning and "loadAd(" not in beginning
    assert "requestPermissions(" not in activity
    assert "ads-review" not in (ROOT/"build.sh").read_text()
    for p in SRC.glob("*.java"):
        assert "com.google.android.libraries.ads.mobile.sdk" not in p.read_text(),p
    for name in ("AndroidManifest.xml","AndroidManifest.commerce-test.xml"):
        text=(ROOT/name).read_text()
        assert "ca-app-pub-" not in text and "android.permission.INTERNET" not in text
    expected=set(re.findall(r"R.string.(ads_review_\w+)",activity))|{"ads_review_app"}
    locales=list((MAIN/"res").glob("values*/ads_review.xml"))
    assert len(locales)==12
    for path in locales:
        table={entry.get("name"):entry.text for entry in ET.parse(path).getroot()}
        assert table.keys()==expected and all(x and x.strip() for x in table.values()),path
    print(f"Isolated source, sample IDs, permission policy, 12 locales / {len(expected)} review labels and root build separation passed")

def check_jvm():
    java=shutil.which("java")
    if not java:raise SystemExit("Java runtime missing")
    javac=shutil.which("javac")
    compiler=[javac] if javac else [java,"-m","jdk.compiler/com.sun.tools.javac.Main"]
    with TemporaryDirectory(prefix="sovo-ads-review-") as tmp:
        subprocess.run([*compiler,"-source","8","-target","8","-encoding","UTF-8","-d",tmp,
            *[str(SRC/name) for name in ("BillingReconciliation.java","BillingReviewScenarios.java","CommercePilot.java")],
            str(JAVA/"AdsReviewGate.java"),str(REVIEW/"tests/dev/sovo/player/AdsReviewGateTest.java")],check=True)
        subprocess.run([java,"-cp",tmp,"dev.sovo.player.AdsReviewGateTest"],check=True)
        # Syntax parse the real SDK-facing Activity without pretending that the
        # Android/Google classes were resolved or the APK compiled.
        parse=Path(tmp)/"Parse.java"
        parse.write_text("""import java.util.*;import javax.tools.*;import com.sun.source.util.JavacTask;
public class Parse {
 public static void main(String[] paths) throws Exception {
  JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
  DiagnosticCollector<JavaFileObject> diagnostics=new DiagnosticCollector<>();
  try(StandardJavaFileManager files=compiler.getStandardFileManager(diagnostics,null,null)){
   JavacTask task=(JavacTask)compiler.getTask(null,files,diagnostics,List.of("-proc:none"),null,files.getJavaFileObjectsFromStrings(Arrays.asList(paths)));
   task.parse();
   for(Diagnostic<?> d:diagnostics.getDiagnostics())if(d.getKind()==Diagnostic.Kind.ERROR)throw new AssertionError(d.toString());
  }
  System.out.println("SDK-facing Activity Java syntax parsed (no Android/SDK type checking)");
 }
}
""")
        subprocess.run([*compiler,"-d",tmp,str(parse)],check=True)
        subprocess.run([java,"-cp",tmp,"Parse",str(JAVA/"AdsReviewActivity.java")],check=True)

def check_merged(apk,apkanalyzer):
    xml=subprocess.check_output([str(apkanalyzer),"manifest","print",str(apk)],text=True)
    root=ET.fromstring(xml)
    assert root.get("package")==APP,"unexpected APK application ID"
    declared={p.get(A+"name") for p in root.findall("uses-permission")+root.findall("uses-permission-sdk-23")}
    assert {"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE"}<=declared<=PERMISSIONS,declared
    app=root.find("application")
    assert app.get(A+"debuggable")=="true" and app.get(A+"allowBackup")=="false"
    assert APP_ID in [m.get(A+"value") for m in app.findall("meta-data") if m.get(A+"name")=="com.google.android.gms.ads.APPLICATION_ID"]
    for component in app:
        if component.tag in ("activity","activity-alias","service","receiver","provider") and component.get(A+"exported")=="true":
            assert component.tag=="activity" and component.get(A+"name")=="dev.sovo.player.AdsReviewActivity",component.attrib
    print("Merged debug manifest permission/exported-component review passed; still review providers/startup traffic before launch")

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk",type=Path)
    parser.add_argument("--apkanalyzer",type=Path)
    args=parser.parse_args()
    if bool(args.apk)!=bool(args.apkanalyzer):parser.error("Specify both --apk and --apkanalyzer")
    check_source();check_jvm()
    if args.apk:check_merged(args.apk,args.apkanalyzer)
    else:print("Merged manifest / native SDK not checked (no APK supplied)")

if __name__=="__main__":main()
