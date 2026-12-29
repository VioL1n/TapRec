"""Check file sharing, diagnostics and the actual light/dark UI palette."""
from pathlib import Path
import re
base = Path(__file__).resolve().parents[1]
java = base / 'app/src/main/java/cn/local/quickrecorder'


def source(name):
    return (java / (name + '.java')).read_text(encoding='utf-8')


library = source('RecordingList')
provider = source('RecordingProvider')
status = source('Status')
assert 'getPackageName()+".files/"' in library and 'getPackageName()+".files"' in provider
assert 'FLAG_GRANT_READ_URI_PERMISSION' in library and 'FLAG_GRANT_WRITE_URI_PERMISSION' not in library
assert 'uri.getPathSegments().size()!=1' in provider and '!"r".equals(mode)' in provider
assert 'ParcelFileDescriptor.MODE_READ_ONLY' in provider and 'name.matches(' in provider
assert 'getLong("traceUntil", 0)' in status and 'left > 0 && left <= TRACE_MS' in status
assert 'Math.min(7000, history.length())' in status
assert 'remove("traceUntil")' in source('SettingsScreen')
assert 'refresh.run()' in source('HelpScreens')
print('PASS: app-specific read-only export and bounded diagnostics')


def luminance(h):
    values = [int(h[i:i+2], 16)/255 for i in (0, 2, 4)]
    r, g, b = [c/12.92 if c <= .04045 else ((c+.055)/1.055)**2.4 for c in values]
    return .2126*r+.7152*g+.0722*b


def contrast(fg, bg):
    lo, hi = sorted((luminance(fg), luminance(bg)))
    assert (hi+.05)/(lo+.05) >= 4.5, (fg, bg, (hi+.05)/(lo+.05))


colors = re.findall(r'(\w+) = dark \? 0xff(\w{6}) : 0xff(\w{6});', source('Ui'))
for mode in [0, 1]:
    palette = {name: pair[mode] for name, *pair in colors}
    for bg in ['background', 'surface']:
        for fg in ['text', 'muted', 'tint', 'danger', 'positive']:
            contrast(palette[fg], palette[bg])
    contrast(['091827', 'ffffff'][mode], palette['tint'])
print('PASS: light/dark body, secondary, action and button text contrast >= 4.5:1')
