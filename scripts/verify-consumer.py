"""Build an isolated Flutter consumer with public dependencies or explicit branch sources."""
from pathlib import Path
import argparse, json, os, re, shutil, subprocess, tempfile
parser = argparse.ArgumentParser()
parser.add_argument('--platform', choices=['ios', 'android'], required=True)
parser.add_argument('--published', action='store_true', help='Install this version from pub.dev instead of local plugin source')
parser.add_argument('--native-source', type=Path, help='Build against checked-out native sources for branch CI only')
args = parser.parse_args()
source = args.native_source.resolve() if args.native_source else None
if source and args.published:
    parser.error('Published consumers must resolve native dependencies from public registries')
root = Path(__file__).resolve().parent.parent
version = re.search(r'^version: (.+)$', (root / 'pubspec.yaml').read_text(), re.M)[1]
consumer = Path(tempfile.mkdtemp(prefix='pushpilot-flutter-consumer-'))
print(f'Isolated consumer retained at {consumer}', flush=True)
env = dict(os.environ, CP_HOME_DIR=str(consumer / '.cocoapods'), CP_CACHE_DIR=str(consumer / '.pod-cache'), COCOAPODS_DISABLE_STATS='true', GIT_CONFIG_GLOBAL='/dev/null', GIT_CONFIG_NOSYSTEM='1', GIT_TERMINAL_PROMPT='0')
def run(*command):
    return subprocess.run(command, cwd=consumer, env=env, check=True)
run('flutter', 'create', '--platforms=' + args.platform, '--project-name=pushpilot_consumer', '--org=com.pushplatform.verify', '--no-pub', str(consumer))
if args.platform == 'ios':
    # Exercise the actual CocoaPods integration even if Flutter defaults to SwiftPM.
    manifest = consumer / 'pubspec.yaml'
    text = manifest.read_text()
    manifest.write_text(re.sub(r'^flutter:$', 'flutter:\n  config:\n    enable-swift-package-manager: false', text, count=1, flags=re.M))
if args.published:
    run('flutter', 'pub', 'add', 'push_platform_flutter:' + version)
else:
    run('flutter', 'pub', 'add', 'push_platform_flutter', '--path', str(root))
# Reference the public Dart API so the native plugin is included in the app.
main = consumer / 'lib/main.dart'
main.write_text("import 'package:push_platform_flutter/push_platform_flutter.dart';\n" + main.read_text())
if args.platform == 'ios':
    podfile = consumer / 'ios/Podfile'
    if not podfile.exists():
        sdk = Path(shutil.which('flutter')).resolve().parent.parent
        shutil.copyfile(sdk / 'packages/flutter_tools/templates/cocoapods/Podfile-ios', podfile)
    if source:
        target = "target 'Runner' do"
        text = podfile.read_text()
        assert text.count(target) == 1, 'Expected one Runner target'
        local = ''.join(f'\n  pod "{pod}", :path => {json.dumps(str(source))}' for pod in ['PushPlatformExtension', 'PushPlatformSDK'])
        podfile.write_text(text.replace(target, target + local))
    subprocess.run(['pod', 'install'] + ([] if source else ['--repo-update']), cwd=consumer / 'ios', env=env, check=True)
    run('flutter', 'build', 'ios', '--simulator', '--debug', '--no-codesign')
    lock = json.loads(subprocess.check_output(['ruby', '-ryaml', '-rjson', '-e', 'puts JSON.generate(YAML.load_file(ARGV[0]))', str(consumer / 'ios/Podfile.lock')], text=True))
    native = re.search(r"s\.dependency 'PushPlatformSDK', '([^']+)'", (root / 'ios/push_platform_flutter.podspec').read_text())[1]
    pods = [p if isinstance(p, str) else next(iter(p)) for p in lock['PODS']]
    for name in ['PushPlatformSDK', 'PushPlatformExtension']:
        assert f'{name} ({native})' in pods, 'Wrong public pod version'
        if source:
            external = lock['EXTERNAL SOURCES'][name]
            assert (consumer / 'ios' / (external.get('path') or external[':path'])).resolve() == source, 'Unexpected pod path'
            continue
        assert name not in lock.get('EXTERNAL SOURCES', {}), 'Native SDK source override hides a registry failure'
        assert any(name in names for repo, names in lock['SPEC REPOS'].items() if repo in ['trunk', 'https://cdn.cocoapods.org/']), 'Native SDK must resolve from public CocoaPods'
else:
    if source:
        # Use the same AAR and generated POM as the SDK, without signing or publishing.
        version_android = (source / 'VERSION').read_text().strip()
        subprocess.run(['./gradlew', ':sdk:assembleRelease', ':sdk:generatePomFileForReleasePublication'],
                       cwd=source, env=env, check=True)
        repo = consumer / 'native-maven'
        coordinate = repo / 'ru/pushplatform/sdk-android' / version_android
        coordinate.mkdir(parents=True)
        for extension, artifact in [('aar', 'outputs/aar/sdk-release.aar'), ('pom', 'publications/release/pom-default.xml')]:
            shutil.copyfile(source / 'sdk/build' / artifact, coordinate / f'sdk-android-{version_android}.{extension}')
        build = consumer / 'android/build.gradle.kts'
        # Exclusive routing prevents Gradle falling back to a previously cached public artifact.
        with build.open('a') as out:
            out.write("""
allprojects {
    repositories {
        exclusiveContent {
            forRepository {
                maven {
                    url = uri(%s)
                    metadataSources { mavenPom(); ignoreGradleMetadataRedirection() }
                }
            }
            filter { includeModule("ru.pushplatform", "sdk-android") }
        }
    }
}
""" % json.dumps(repo.as_uri()))
    run('flutter', 'build', 'apk', '--debug')
    result = subprocess.check_output(['./gradlew', ':app:dependencyInsight', '--dependency', 'ru.pushplatform:sdk-android', '--configuration', 'debugRuntimeClasspath', '--console=plain'], cwd=consumer / 'android', text=True)
    native = re.search(r'ru.pushplatform:sdk-android:([^"\s]+)', (root / 'android/build.gradle.kts').read_text())[1]
    if source:
        assert native == version_android, 'Plugin and source versions differ'
    assert f'ru.pushplatform:sdk-android:{native}' in result, 'Wrong Maven version'
    print(result)
print(f"Consumer build passed: Flutter {version}, {args.platform}, published={args.published}, native={source or 'public'}")
