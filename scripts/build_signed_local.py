"""Build a release-signed local APK from the current working tree (Windows/Linux/macOS)."""
import argparse
import getpass
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path
import xml.etree.ElementTree as ET

from signing_recovery import decrypt_bundle, signing_dir, unb64

ROOT = Path(__file__).resolve().parent.parent

def run(*args, **kwargs):
    return subprocess.run([str(x) for x in args], check=True, **kwargs)

def capture(*args):
    return run(*args, stdout=subprocess.PIPE, text=True, encoding='utf-8', errors='replace').stdout

def cert_digests(report):
    result = set(re.findall(r'^Signer #\d+ certificate SHA-256 digest:\s*([0-9a-f]{64})\s*$', report, re.I | re.M))
    if not result:
        raise ValueError('No verified signer certificate found')
    return {value.lower() for value in result}

def package_version(report):
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", report, re.M)
    if not match:
        raise ValueError('Cannot identify APK package and version code')
    return match[1], int(match[2])

def verify_update(reference, candidate):
    if reference[0] != candidate[0]:
        raise ValueError('Package name mismatch')
    if candidate[1] < reference[1]:
        raise ValueError('Candidate version code is lower than reference APK')
    if reference[2] != candidate[2]:
        raise ValueError('Signing certificate mismatch; do not install this APK')

def sdk_default():
    for name in ('ANDROID_SDK_ROOT', 'ANDROID_HOME', 'ANDROID_SDK'):
        if os.environ.get(name):
            return Path(os.environ[name])
    if os.name == 'nt':
        return Path(os.environ.get('LOCALAPPDATA', str(Path.home() / 'AppData' / 'Local'))) / 'Android' / 'Sdk'
    if sys.platform == 'darwin':
        return Path.home() / 'Library' / 'Android' / 'sdk'
    return Path.home() / 'Android' / 'Sdk'

def jdk_tool(name):
    exe = name + ('.exe' if os.name == 'nt' else '')
    if os.environ.get('JAVA_HOME'):
        path = Path(os.environ['JAVA_HOME']) / 'bin' / exe
        if path.is_file():
            return path
    path = shutil.which(exe)
    if not path:
        raise ValueError(f'{name} not found; install JDK 17+ and set JAVA_HOME or PATH')
    return path

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--sdk', type=Path, default=sdk_default())
    p.add_argument('--android-jar', type=Path)
    p.add_argument('--build-tools', type=Path)
    p.add_argument('--signing-dir', type=Path, default=signing_dir())
    p.add_argument('--reference-apk', type=Path, help='Currently installed/GitHub-signed APK; default signing-dir/reference.apk')
    p.add_argument('--out', type=Path, default=ROOT / 'out-local')
    a = p.parse_args()
    sdk = a.sdk.resolve()
    android = (a.android_jar or sdk / 'platforms/android-34/android.jar').resolve()
    bt = (a.build_tools or sdk / 'build-tools/34.0.0').resolve()
    suffix = '.exe' if os.name == 'nt' else ''
    aapt = bt / ('aapt2' + suffix); align = bt / ('zipalign' + suffix)
    d8 = bt / 'lib/d8.jar'; signer = bt / 'lib/apksigner.jar'
    xposed = ROOT / 'libs/libxposed-api-102.jar'
    ref = (a.reference_apk or a.signing_dir / 'reference.apk').resolve()
    for dep in (android, aapt, align, d8, signer, xposed, ref,
                a.signing_dir / 'recovery-private.pem', a.signing_dir / 'signing-backup.json'):
        if not dep.is_file():
            raise ValueError(f'Missing dependency or signing file: {dep}')
    java, javac = jdk_tool('java'), jdk_tool('javac')
    def fingerprint(apk):
        return cert_digests(capture(java, '-jar', signer, 'verify', '--print-certs', apk))
    ref_info = (*package_version(capture(aapt, 'dump', 'badging', ref)), fingerprint(ref))
    values = dict(line.split('=', 1) for line in (ROOT / 'version.properties').read_text().splitlines() if '=' in line and not line.startswith('#'))
    mod = ROOT / 'module'
    out = a.out.resolve(); out.mkdir(parents=True, exist_ok=True)
    apk = out / ('LTPO-X-COS-v' + values['versionName'] + '-local.apk')
    if apk.resolve() == ref:
        raise ValueError('Output would overwrite the reference APK')
    if int(values['versionCode']) < ref_info[1]:
        raise ValueError('Local version code is lower than the reference APK')
    try:
        secrets = decrypt_bundle((a.signing_dir / 'recovery-private.pem').read_bytes(),
                                 getpass.getpass('Recovery-key passphrase: ').encode('utf-8'),
                                 (a.signing_dir / 'signing-backup.json').read_text(encoding='ascii'))
    except Exception:
        raise ValueError('Could not decrypt signing backup; check file and passphrase') from None
    # Private temporary directory; never put the keystore in the repo or final output.
    with tempfile.TemporaryDirectory(prefix='ltpoxcos-build-') as tmp:
        work = Path(tmp)
        for name in ('classes', 'dex'):
            (work / name).mkdir()
        print('[1/6] Compiling Java', flush=True)
        sources = sorted((mod / 'src').rglob('*.java'))
        sources.append(Path(capture(sys.executable, ROOT / 'scripts/generate_build_info.py', work / 'generated').strip()))
        args = work / 'sources.txt'
        args.write_text('\n'.join('"' + f.as_posix() + '"' for f in sources) + '\n', encoding='utf-8')
        run(javac, '--release', '11', '-encoding', 'UTF-8', '-cp', str(android) + os.pathsep + str(xposed), '-d', work / 'classes', '@' + str(args))
        print('[2/6] Generating DEX', flush=True)
        with zipfile.ZipFile(work / 'classes.jar', 'w', zipfile.ZIP_STORED) as jar:
            for f in (work / 'classes').rglob('*.class'):
                jar.write(f, f.relative_to(work / 'classes').as_posix())
        run(java, '-cp', d8, 'com.android.tools.r8.D8', '--release', '--min-api', '29', '--lib', android, '--output', work / 'dex', work / 'classes.jar')
        print('[3/6] Compiling and linking resources', flush=True)
        run(aapt, 'compile', '--dir', mod / 'res', '-o', work / 'res.zip')
        ns = 'http://schemas.android.com/apk/res/android'; ET.register_namespace('android', ns)
        manifest = ET.parse(mod / 'AndroidManifest.xml')
        manifest.getroot().set('{' + ns + '}versionCode', values['versionCode'])
        manifest.getroot().set('{' + ns + '}versionName', values['versionName'])
        manifest.write(work / 'AndroidManifest.xml', encoding='utf-8', xml_declaration=True)
        run(aapt, 'link', '-o', work / 'base.apk', '-I', android, '--manifest', work / 'AndroidManifest.xml', work / 'res.zip')
        print('[4/6] Packaging and aligning', flush=True)
        with zipfile.ZipFile(work / 'base.apk') as base, zipfile.ZipFile(work / 'unsigned.apk', 'w', zipfile.ZIP_DEFLATED) as dst:
            for name in base.namelist():
                dst.writestr(name, base.read(name), compress_type=zipfile.ZIP_STORED if name == 'resources.arsc' else zipfile.ZIP_DEFLATED)
            for dex in sorted((work / 'dex').glob('classes*.dex')):
                dst.write(dex, dex.name)
            for f in (mod / 'assets').rglob('*'):
                if f.is_file():
                    rel = f.relative_to(mod / 'assets').as_posix()
                    dst.write(f, 'assets/' + rel)
                    if rel.startswith('META-INF/'):
                        dst.write(f, rel)
        run(align, '-f', '-p', '4', work / 'unsigned.apk', work / 'aligned.apk')
        print('[5/6] Signing with recovered release key', flush=True)
        key = work / 'release.jks'
        fd = os.open(key, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
        with os.fdopen(fd, 'wb') as f:
            f.write(unb64(secrets['RELEASE_KEYSTORE_BASE64']))
        env = os.environ.copy()
        env['LTPO_KS_PASS'] = secrets['RELEASE_KEYSTORE_PASSWORD']
        env['LTPO_KEY_PASS'] = secrets['RELEASE_KEY_PASSWORD']
        try:
            # Passwords are not placed on the command line.
            run(java, '-jar', signer, 'sign', '--ks', key, '--ks-key-alias', secrets['RELEASE_KEY_ALIAS'],
                '--ks-pass', 'env:LTPO_KS_PASS', '--key-pass', 'env:LTPO_KEY_PASS',
                '--out', work / 'signed.apk', work / 'aligned.apk', env=env)
        finally:
            key.unlink(missing_ok=True)
            env.pop('LTPO_KS_PASS', None); env.pop('LTPO_KEY_PASS', None)
            secrets.clear()
        print('[6/6] Verifying resources and update compatibility', flush=True)
        run(align, '-c', '-p', '4', work / 'signed.apk')
        run(sys.executable, ROOT / 'scripts/check_apk_resources.py', work / 'signed.apk')
        candidate = (*package_version(capture(aapt, 'dump', 'badging', work / 'signed.apk')), fingerprint(work / 'signed.apk'))
        verify_update(ref_info, candidate)
        # Publish only a fully verified candidate. Replace atomically on same filesystem.
        with tempfile.NamedTemporaryFile(dir=out, prefix='.verified-', delete=False) as f:
            pending = Path(f.name)
        try:
            shutil.copyfile(work / 'signed.apk', pending)
            pending.replace(apk)
        finally:
            pending.unlink(missing_ok=True)
    print('Package, version code and signing certificate verified against reference APK.')
    print('Signer SHA-256:', ', '.join(sorted(candidate[2])))
    print('Build complete:', apk)
    print('APK SHA-256:', hashlib.sha256(apk.read_bytes()).hexdigest())

if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        # Do not echo subprocess arguments or signing details on failure.
        if isinstance(error, subprocess.CalledProcessError):
            raise SystemExit(f'Build tool failed (exit code {error.returncode}).') from None
        raise SystemExit(str(error)) from None
