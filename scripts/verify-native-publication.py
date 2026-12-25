"""Block wrapper releases whose declared native dependencies are not public."""
from pathlib import Path
import argparse, hashlib, json, re, subprocess, tempfile
parser = argparse.ArgumentParser()
parser.add_argument("--versions-only", action="store_true", help="Check plugin metadata for source builds")
args = parser.parse_args()
root = Path(__file__).resolve().parent.parent
read = lambda name: (root / name).read_text()
version = re.search(r"^version: (.+)$", read('pubspec.yaml'), re.M)[1]
podspec = read('ios/push_platform_flutter.podspec')
assert re.search(r"s\.version\s*=\s*'([^']+)'", podspec)[1] == version, 'Flutter/pod versions differ'
assert re.search(r'^version = "([^"]+)"', read('android/build.gradle.kts'), re.M)[1] == version, 'Flutter/Gradle versions differ'
lock = json.loads(read('ios/native-sdk.lock.json'))
ios = lock['version']
assert lock['tag'] == 'v' + ios and lock['repository'] == 'https://github.com/pushplatform/pushpilot-sdk-ios.git'
bundle = root / 'ios/Bundled/PushPlatformSDK'
manifest = json.loads((bundle / 'manifest.json').read_text())
digests = manifest.pop('sha256')
assert manifest == lock, 'Bundled iOS SDK differs from lock'
assert 'LICENSE' in digests and 'Sources/PushPlatformExtension/AppGroupStore.swift' in digests
assert 'Sources/PushPlatformSDK/PushPlatform.swift' in digests
assert {p.relative_to(bundle).as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
        for p in bundle.rglob('*') if p.is_file() and p != bundle / 'manifest.json'} == digests, 'Bundled SDK files differ'
assert f'static let version = "{ios}"' in (bundle / 'Sources/PushPlatformSDK/Core/DiagnosticReporter.swift').read_text()
android = re.search(r'ru.pushplatform:sdk-android:([^"\s]+)', read('android/build.gradle.kts'))[1]
if args.versions_only:
    print(f'Flutter {version} declares iOS {ios} and Android {android}. Source builds follow.')
    raise SystemExit(0)

def get(url):
    return subprocess.check_output(['curl', '--fail', '--location', '--silent', '--show-error', '--retry', '3', '--max-time', '60', url])


def check_ios():
    with tempfile.TemporaryDirectory() as repo:
        subprocess.run(['git', 'clone', '--depth', '1', '--branch', lock['tag'], '--quiet',
                        '--no-checkout', lock['repository'], repo], check=True)
        subprocess.run(['python3', str(root / 'scripts/update-bundled-ios.py'), '--ios-repo', repo, '--check'], check=True)


def check_android():
    base = f'https://raw.githubusercontent.com/pushplatform/pushpilot-sdk-android/maven/ru/pushplatform/sdk-android/{android}/sdk-android-{android}'
    module = json.loads(get(base + '.module'))
    assert module['component']['group'] == 'ru.pushplatform' and module['component']['module'] == 'sdk-android' and module['component']['version'] == android, 'Wrong Maven coordinate'
    aar = get(base + '.aar')
    assert hashlib.sha256(aar).hexdigest() == get(base + '.aar.sha256').decode().strip(), 'AAR checksum differs'
    files = [f for variant in module['variants'] for f in variant.get('files', []) if f['name'].endswith('.aar')]
    assert files and all(f['size'] == len(aar) and f['sha256'] == hashlib.sha256(aar).hexdigest() for f in files), 'AAR/module differs'


errors = []
try:
    check_ios()
except (AssertionError, KeyError, ValueError, subprocess.CalledProcessError) as error:
    errors.append(f'iOS Git tag {ios} verification failed — {error}')
try:
    check_android()
except (AssertionError, KeyError, ValueError, subprocess.CalledProcessError) as error:
    errors.append(f'Maven sdk-android {android} verification failed — {error}')
if errors:
    errors.append('Check scripts/publish-maven.sh in pushpilot-sdk-android before publishing Flutter.')
    raise SystemExit('\n'.join(errors))
print(f'Flutter {version}: bundled iOS {ios} + Maven {android} verified')
