from pathlib import Path
import xml.etree.ElementTree as ET
base = Path(__file__).resolve().parents[1]
a = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(base/'app/src/main/AndroidManifest.xml').getroot()
t = '{http://schemas.android.com/tools}'
permissions = {x.get(a+'name') for x in manifest.findall('uses-permission') if x.get(t+'node') != 'remove'}
assert permissions == {
 'android.permission.RECORD_AUDIO','android.permission.POST_NOTIFICATIONS',
 'android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MICROPHONE',
 'android.permission.VIBRATE', 'android.permission.INTERNET','android.permission.ACCESS_NETWORK_STATE'}
app = manifest.find('application')
assert app.get(a+'allowBackup') == 'false'
assert app.get(a+'fullBackupContent') == 'false' and app.get(a+'usesCleartextTraffic') == 'false'
rules = ET.parse(base/'app/src/main/res/xml/data_extraction_rules.xml').getroot()
for mode in ['cloud-backup', 'device-transfer']:
    assert {'file', 'sharedpref'} <= {x.get('domain') for x in rules.find(mode).findall('exclude')
                                    if x.get('path') == '.'}
assert {x.get(a+'name'):x.get(a+'exported') for x in app.findall('activity')} == {'.MainActivity':'true'}
services = {x.get(a+'name'):x for x in app.findall('service')}
assert services['.RecorderService'].get(a+'foregroundServiceType') == 'microphone'
assert services['.RecorderService'].get(a+'exported') == 'false'
assert services['.VolumeKeyService'].get(a+'permission') == 'android.permission.BIND_ACCESSIBILITY_SERVICE'
assert {x.get(a+'name'):x.get(a+'exported') for x in app.findall('receiver')} == {'.PairingReceiver':'false'}
cfg = ET.parse(base/'app/src/main/res/xml/accessibility.xml').getroot()
assert cfg.get(a+'canRetrieveWindowContent') == 'false'
assert cfg.get(a+'canRequestFilterKeyEvents') == 'true'
assert cfg.get(a+'accessibilityEventTypes') is None
provider = app.find('provider')
assert provider.get(a+'exported') == 'false' and provider.get(a+'grantUriPermissions') == 'true'
assert provider.get(a+'authorities') == '${applicationId}.files'
release = (base/'app/build.gradle').read_text(encoding='utf-8')
assert "applicationId 'cn.local.quickrecorder.release'" in release
assert "versionName '1.0.1'" in release and "versionCode 11" in release
strings = ET.parse(base/'app/src/main/res/values/strings.xml').getroot()
assert app.get(a+'label') == '@string/app_name'
assert strings.find("string[@name='app_name']").text == 'TapRec'
assert "VERSION, CODE = '1.0.1', '11'" in (base/'tools/build_local.py').read_text(encoding='utf-8')
assert 'productFlavors' not in release
print('PASS: permission allowlist, private receiver and files, backup exclusions, microphone FGS, single release')
