"""Run platform-independent key, pairing, resource and UI checks from the repository root."""
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / 'app/src/main/java/cn/local/quickrecorder'
TESTS = ROOT / 'tests'


def tool(command):
    if os.environ.get('JAVA_HOME'):
        return str(Path(os.environ['JAVA_HOME']) / 'bin' / (command + ('.exe' if os.name == 'nt' else '')))
    return command


def run(*args):
    subprocess.run(args, check=True, cwd=ROOT)


if __name__ == '__main__':
    for name in ['icon_checks', 'static_checks', 'screen_off_checks', 'ui_checks']:
        run(sys.executable, str(TESTS / (name + '.py')))
    classes = ['DoublePress', 'VolumeInput', 'PairingInput', 'RelayProtocol']
    suites = ['DoublePressTest', 'cn.local.quickrecorder.VolumeInputTest', 'cn.local.quickrecorder.PairingTest']
    with TemporaryDirectory() as out:
        run(tool('javac'), '-encoding', 'UTF-8', '-d', out,
            *(str(SRC / (c + '.java')) for c in classes),
            *(str(TESTS / (s.split('.')[-1] + '.java')) for s in suites))
        for suite in suites:
            run(tool('java'), '-cp', out, suite)
