"""Build a standalone developer APK using SDK tools and JDK 17+."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
from urllib.request import urlopen
import xml.etree.ElementTree as ET
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'build-local' / 'test'
LIBS = ROOT / '.toolchain' / 'embedded'
BASE = 'cn.local.quickrecorder'
VERSION, CODE = '1.0', '10'
SDK = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or '.')
TOOLS = SDK / 'build-tools' / '36.0.0'
PLATFORM = SDK / 'platforms' / 'android-36' / 'android.jar'
JAVA = Path(os.environ.get('JAVA_HOME', '.')) / 'bin'
SUFFIX = '.exe' if os.name == 'nt' else ''
JIT = 'https://jitpack.io/com/github/MuntashirAkon/'
MAVEN = 'https://repo.maven.apache.org/maven2/org/'
ARTIFACTS = {
    'libadb.aar': (JIT + 'libadb-android/3.1.1/libadb-android-3.1.1.aar',
                   'e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58'),
    'spake2.aar': (JIT + 'spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar',
                   '8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb'),
    'conscrypt.aar': (MAVEN + 'conscrypt/conscrypt-android/2.5.3/conscrypt-android-2.5.3.aar',
                      '551ae4e301c571760d1791e647db6ed1dcb10d34dcae7aa12b67f220f2ce98d1'),
    'bc.jar': (MAVEN + 'bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar',
               '0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e'),
    'ann.jar': ('https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar',
                '97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553'),
}


def run(*args):
    subprocess.run([str(arg) for arg in args], cwd=ROOT, check=True)


def jdk(command):
    return JAVA / (command + SUFFIX)


def dependencies(work):
    LIBS.mkdir(parents=True, exist_ok=True)
    jars, natives = [], {}
    for name, (url, expected) in ARTIFACTS.items():
        file = LIBS / name
        if not file.exists():
            print('Downloading', name, flush=True)
            with urlopen(url, timeout=60) as response:
                data = response.read()
            if hashlib.sha256(data).hexdigest() != expected:
                raise ValueError('Unexpected checksum for ' + name)
            file.write_bytes(data)
        if hashlib.sha256(file.read_bytes()).hexdigest() != expected:
            raise ValueError('Check cached dependency ' + name)
        if file.suffix == '.aar':
            with ZipFile(file) as archive:
                jar = work / (file.stem + '.jar')
                jar.write_bytes(archive.read('classes.jar'))
                jars.append(jar)
                for path in archive.namelist():
                    if path.startswith('jni/') and path.endswith('.so'):
                        natives['lib/' + path[4:]] = archive.read(path)
        elif name != 'ann.jar':
            jars.append(file)
    return jars, natives


def manifest(output):
    """This path has no manifest merger, so strip dependency removal directives."""
    ET.register_namespace('android', 'http://schemas.android.com/apk/res/android')
    package = BASE + '.release.dev'
    text = (ROOT / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
    doc = ET.fromstring(text.replace('${applicationId}', package))
    doc.set('package', BASE)
    for node in list(doc):
        if node.get('{http://schemas.android.com/tools}node') == 'remove':
            doc.remove(node)
    ET.ElementTree(doc).write(output, encoding='utf-8')
    return package


def sign(aligned, apk):
    signer = (jdk('java'), '-jar', TOOLS / 'lib/apksigner.jar')
    if 'QR_KEYSTORE' in os.environ:
        key = Path(os.environ['QR_KEYSTORE']).resolve()
        alias = os.environ['QR_KEY_ALIAS']
        if not key.is_file() or not os.environ.get('QR_STOREPASS'):
            raise ValueError('Set QR_KEYSTORE, QR_KEY_ALIAS and QR_STOREPASS')
    else:
        key = ROOT / '.test-signing/test.jks'
        alias = 'androiddebugkey'
        key.parent.mkdir(exist_ok=True)
        os.environ['QR_STOREPASS'] = 'android'
        if not key.is_file():
            run(jdk('keytool'), '-genkeypair', '-keystore', key, '-storepass:env', 'QR_STOREPASS',
                '-keypass:env', 'QR_STOREPASS', '-alias', alias, '-keyalg', 'RSA', '-keysize', '3072',
                '-validity', '3650', '-dname', 'CN=QuickRecorder Local Test,O=Local Test,C=CN')
    run(*signer, 'sign', '--ks', key, '--ks-key-alias', alias, '--ks-pass', 'env:QR_STOREPASS',
        '--v4-signing-enabled', 'false', '--out', apk, aligned)
    run(*signer, 'verify', '--verbose', '--print-certs', apk)


def build(work):
    version = VERSION + '-local'
    apk = OUT / ('QuickRecorder-' + version + '.apk')
    generated, classes, dex = [work / name for name in ('generated', 'classes', 'dex')]
    for folder in (generated, classes, dex):
        folder.mkdir()
    jars, natives = dependencies(work)
    manifest_file = work / 'AndroidManifest.xml'
    package = manifest(manifest_file)
    aapt = TOOLS / ('aapt2' + SUFFIX)
    align = TOOLS / ('zipalign' + SUFFIX)
    unsigned, aligned = work / 'unsigned.apk', work / 'aligned.apk'
    res = work / 'resources.zip'
    run(aapt, 'compile', '--dir', 'app/src/main/res', '-o', res)
    dev = work / 'dev.zip'
    run(aapt, 'compile', '--dir', 'app/src/debug/res', '-o', dev)
    run(aapt, 'link', '-o', unsigned, '-I', PLATFORM, '--manifest', manifest_file,
        '--min-sdk-version', '29', '--target-sdk-version', '36', '--version-code', CODE,
        '--version-name', version, '--rename-manifest-package', package, '--java', generated,
        '-A', ROOT / 'third_party', res, '-R', dev)
    sources = sorted(p for folder in (ROOT / 'app/src/main/java', generated)
                     for p in folder.rglob('*.java'))
    annotations = LIBS / 'ann.jar'
    classpath = os.pathsep.join(map(str, [PLATFORM, *jars, annotations]))
    run(jdk('javac'), '-encoding', 'UTF-8', '-source', '17', '-target', '17',
        '-classpath', classpath, '-d', classes, *sources)
    app_jar = work / 'classes.jar'
    run(jdk('jar'), '--create', '--file', app_jar, '-C', classes, '.')
    run(jdk('java'), '-Xmx3g', '-cp', TOOLS / 'lib/d8.jar', 'com.android.tools.r8.D8',
        '--lib', PLATFORM, '--min-api', '29', '--output', dex,
        '--classpath', annotations, app_jar, *jars)
    with ZipFile(unsigned, 'a', ZIP_DEFLATED) as archive:
        for item in sorted(dex.glob('classes*.dex')):
            archive.write(item, item.name)
        for name, data in natives.items():
            archive.writestr(name, data)
    run(align, '-f', '4', unsigned, aligned)
    sign(aligned, apk)
    run(align, '-c', '4', apk)
    print(hashlib.sha256(apk.read_bytes()).hexdigest(), apk)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.parse_args()
    if not PLATFORM.is_file() or not TOOLS.is_dir() or not jdk('javac').is_file():
        parser.error('Set JAVA_HOME and ANDROID_HOME to JDK 17+ and SDK 36 with Build Tools 36.0.0')
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as tmp:
        build(Path(tmp))
