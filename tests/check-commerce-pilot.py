"""Deterministic source/build-isolation checks. Does not build an Android APK."""
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
NS = '{http://schemas.android.com/apk/res/android}'
normal = ET.parse(ROOT / 'AndroidManifest.xml').getroot()
mock = ET.parse(ROOT / 'AndroidManifest.commerce-test.xml').getroot()
assert normal.attrib['package'] == 'dev.sovo.player'
assert mock.attrib['package'] == 'dev.sovo.player.commercetest'
normal_perms = {x.attrib[NS+'name'] for x in normal.findall('uses-permission')}
mock_perms = {x.attrib[NS+'name'] for x in mock.findall('uses-permission')}
assert mock_perms - normal_perms == {'android.permission.ACCESS_NETWORK_STATE'}
assert normal_perms <= mock_perms
assert not any(p.endswith('.INTERNET') or 'BILLING' in p.upper() for p in mock_perms)
assert mock.find('application').attrib[NS+'allowBackup'] == 'false'
assert mock.find('application/activity').attrib[NS+'name'] == 'dev.sovo.player.LibraryActivity'
assert mock.find('application/service').attrib[NS+'name'] == 'dev.sovo.player.PlaybackService'
assert mock.find('application/service').attrib[NS+'exported'] == 'false'
build = (ROOT / 'build.sh').read_text()
assert 'manifest=AndroidManifest.xml\nmock=false' in build
assert 'manifest=AndroidManifest.commerce-test.xml\n  mock=true' in build
assert '--custom-package dev.sovo.player' in build
assert 'sovo-android-commerce-test-unsigned.apk' in build
assert 'sovo-android-unsigned.apk' in build
assert 'CommerceBuild { static final boolean MOCK = %s;' in build
subprocess.run(['bash','-n',str(ROOT/'build.sh')], check=True)
env = dict(os.environ, SOVO_ANDROID_KEYSTORE='dummy-not-a-key', SOVO_ANDROID_STORE_PASS_FILE='')
result = subprocess.run(['bash',str(ROOT/'build.sh'),'commerce-test-apk'],env=env,capture_output=True,text=True)
assert result.returncode == 2 and 'Mock commerce APK is unsigned' in result.stderr
result = subprocess.run(['bash',str(ROOT/'build.sh'),'commerce-test-apk','aab'],capture_output=True,text=True)
assert result.returncode == 2 and 'Usage:' in result.stderr
activity=(ROOT/'src/dev/sovo/player/LibraryActivity.java').read_text()
ui=(ROOT/'src/dev/sovo/player/CommercePilotPanel.java').read_text()
assert 'CommerceBuild.MOCK && CommercePilot.MOCK_PACKAGE.equals(getPackageName())' in activity
assert '!playerOpen && !copying && importingFolders == 0 && commerceLibraryWork == 0' in activity
assert '!commerceSearchActive && !state.playing' in activity
assert 'commercePilot.observedPlayback(state.playing)' in activity
assert 'feedback == R.string.import_ready' in activity
assert 'CommerceBuild.MOCK && CommercePilot.MOCK_PACKAGE.equals(host.getPackageName())' in ui
assert 'NET_CAPABILITY_VALIDATED' in ui and 'host.hasWindowFocus()' in ui
assert 'MOCK ADVERTISEMENT' in ui and '¥999 MOCK' in ui
assert 'CommercePilot.mayShowTestBanner(' in ui
assert 'visible(remove, eligible)' in ui and 'if (!bannerEligible(online())) return;' in ui
assert 'restore.setEnabled(connected && model.pendingAttempt() == null)' in ui
assert 'imported && played && hasBooks' in ui
assert 'commerce_mock_test_only' in ui and 'mockReceipt.' in ui
assert 'new java.net' not in ui and 'HttpURLConnection' not in ui and 'WebView' not in ui
print('PASS separate test manifest, no Internet/Billing, unsigned guard, exclusive package/build gate, idle Library wiring (static only)')
