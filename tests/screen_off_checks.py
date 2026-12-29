"""Lock-screen commands must stay local, deliberate, and stoppable."""
from pathlib import Path
import re
base = Path(__file__).resolve().parents[1]
main = base / 'app/src/main'
java = main / 'java/cn/local/quickrecorder'
all_source = '\n'.join(p.read_text(encoding='utf-8') for p in main.rglob('*') if p.is_file())
for forbidden in ('RecordActivity', 'setTurnScreenOn', 'FLAG_TURN_SCREEN_ON', 'setShowWhenLocked', 'FLAG_SHOW_WHEN_LOCKED'):
    assert forbidden not in all_source, forbidden
# The only remaining old preference references delete it; never read or write a mode.
lines = [line for line in all_source.splitlines() if 'wakeMode' in line]
assert len(lines) == 2 and all('.remove("wakeMode")' in line for line in lines)
keys = (java / 'VolumeKeyService.java').read_text(encoding='utf-8')
assert 'e.isCanceled()' in keys and 'e.getEventTime()' in keys
assert keys.index('KEYCODE_VOLUME_DOWN') < keys.index('isKeyguardLocked()') < keys.index('Status.traceLeft(')
assert 'Status.trace(this, screenState(' in keys
assert 'startActivity(' not in keys
assert re.search(r'else if \(!Status.starting\)\s*\{\s*RecorderService.requestStart\(this\);\s*\}', keys)
assert 'stopService(new Intent(this, RecorderService.class))' in keys
assert 'return false;' in keys
recorder = (java / 'RecorderService.java').read_text(encoding='utf-8')
assert recorder.index('recorder.registerAudioRecordingCallback(') < recorder.index('recorder.start();')
assert 'config.isClientSilenced()' in recorder and 'recorder.unregisterAudioRecordingCallback(' in recorder
assert 'Status.inputSilenced = false;' in recorder
assert 'new Intent(this,MainActivity.class)' in recorder
assert '.setOngoing(true)' in recorder and '"停止并保存"' in recorder
dock = (java / 'RecordingDock.java').read_text(encoding='utf-8')
assert 'RecorderService.requestStart(a)' in dock
client = (java / 'LocalAdb.java').read_text(encoding='utf-8')
assert '.pair(RelayProtocol.LOCAL, port, code)' in client and '.connect(RelayProtocol.LOCAL, port)' in client
assert 'client.disconnect()' in client
protocol = (java / 'RelayProtocol.java').read_text(encoding='utf-8')
assert 'LOCAL = "127.0.0.1"' in protocol and 'InetAddress.getByName(LOCAL)' in protocol
reader = (java / 'VolumeDownReader.java').read_text(encoding='utf-8')
assert reader.index('VolumeInput.dedicated(') < reader.index('Os.open(')
assert 'OsConstants.O_RDONLY' in reader and 'OsConstants.O_NOFOLLOW' in reader
assert 'RecorderService' not in reader and 'MediaRecorder' not in reader
print('PASS: locked-only shortcut, no screen wake, loopback pairing, restricted reader and stop action')
