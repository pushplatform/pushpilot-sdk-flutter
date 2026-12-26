# Выпуск Flutter SDK

## GitHub Release

1. Укажите одну и ту же новую версию в `pubspec.yaml`, `android/build.gradle.kts` и `ios/push_platform_flutter.podspec`. Добавьте в `CHANGELOG.md` заголовок вида `# 2.0.6 — 2026-12-25` и описание изменений.
2. Отправьте изменения в `main`. В Actions дождитесь успешного `flutter-sdk-ci`. Для основной ветки CI проверяет приложение с публичной Android-зависимостью из Maven и встроенными исходниками iOS.
3. После успешной проверки GitHub Actions запускает `GitHub Release`. Он создает тег `v<версия>` на проверенном коммите и стабильный релиз с текстом из CHANGELOG. Отдельно создавать тег не нужно.

Если в main уже есть более свежий коммит, workflow дождется его собственного запуска CI. Для pull request, других веток, тегов и ручных запусков CI релиз не создается. Если версия уже выпущена, повторная сборка сохраняет ее тег и описание. Для исправлений кода поднимите версию.

Если тег создан, но шаг создания релиза завершился с ошибкой, повторите неудачный запуск GitHub Release. Существующий тег можно использовать только для того же коммита.

## Ручная публикация на pub.dev

Только владелец пакета запускает публикацию со своего компьютера. GitHub Actions не отправляет пакеты на pub.dev. Выберите тег готового релиза, проверьте содержимое пакета и подтвердите отправку в терминале.

```bash
git fetch origin tag v2.0.6
git switch --detach v2.0.6
flutter pub get
flutter pub publish --dry-run
flutter pub publish
git switch main
```

Замените `v2.0.6` на нужный тег. Перед переключением сохраните локальные изменения.

## Нативные зависимости

Flutter-пакет подключает Android SDK из публичного Maven-репозитория. CocoaPods компилирует Swift-исходники iOS SDK внутри плагина. Для отдельного Notification Service Extension подключите PushPlatformExtension из того же Git-тега по примеру в README.md.

При обновлении iOS SDK укажите версию, тег, SHA тега и коммита в `ios/native-sdk.lock.json`. Выполните `python3 scripts/update-bundled-ios.py --ios-repo ../pushpilot-sdk-ios`. Добавьте в коммит весь каталог `ios/Bundled` с лицензией и манифестом и сам lock-файл.

В рабочих ветках и pull request CI собирает Android по SHA из матрицы `.github/workflows/ci.yml`. Локальная команда — `python3 scripts/verify-consumer.py --platform android --native-source ../pushpilot-sdk-android`. iOS проверяется командой `python3 scripts/verify-consumer.py --platform ios`.

Для проверки публичных зависимостей используйте `python3 scripts/verify-native-publication.py`. Если Android SDK еще не опубликован, сначала выпустите его через `./scripts/publish-maven.sh` из репозитория Android.
