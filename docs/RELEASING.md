# Выпуск SDK 2.0.6

Версия плагина должна совпадать в pubspec.yaml, Android Gradle и iOS podspec. Нативные зависимости имеют собственные версии.
Инструкции установки и настройки приложения находятся в README.md;
изменения интеграции звонков — в docs/MIGRATION_2.md.

1. Сверьте версии в pubspec.yaml, Android Gradle и iOS podspec. Для плагина 2.0.6 нужны Android SDK 2.0.5 и iOS SDK 2.0.4.
2. На Flutter 3.47+ выполните `flutter pub get`, `flutter analyze`, `flutter test` и отдельно `flutter test` в example.
3. Соберите Android и iOS приложения с подключенным плагином и Android SDK 2.0.5 и iOS SDK 2.0.4.
4. Проверьте `flutter pub publish --dry-run` и содержимое архива.
5. Workflow `flutter-sdk-release` запускается вручную; параметр `publish` управляет публикацией в pub.dev.

Flutter-пакет подключает Android SDK из публичного Maven-репозитория. CocoaPods компилирует Swift-исходники iOS SDK внутри плагина. Для отдельного Notification Service Extension подключите PushPlatformExtension из того же Git-тега по примеру в README.md.

При обновлении iOS SDK укажите версию, тег, SHA тега и коммита в `ios/native-sdk.lock.json`. Выполните `python3 scripts/update-bundled-ios.py --ios-repo ../pushpilot-sdk-ios`. Добавьте в коммит весь каталог `ios/Bundled` с лицензией и манифестом и сам lock-файл.

## Обязательные условия выпуска

1. Сохраните прежние локальные правки отдельными коммитами в отправленных ветках; синхронизируйте основные каталоги с main.
2. Подготовьте версии, lockfile, runtime metadata, документацию и генерируемые файлы до финального коммита. Отправьте все коммиты выпуска.
3. Дождитесь успешного CI PR, затем успешного CI main после merge.
4. Создайте новый тег vVERSION на проверенном коммите. Существующие опубликованные теги не перезаписывайте.
5. Дождитесь успешных проверок тега. До этого GitHub Release не публикуется.
6. Опубликуйте стабильный GitHub Release и проверьте последующие workflow, если они запускаются публикацией.
7. Проверьте все затронутые основные каталоги и worktree: `git status --porcelain --untracked-files=all` должен быть пуст, все коммиты должны быть доступны в origin.

Красная или незавершенная обязательная проверка блокирует публикацию. Наличие незакоммиченных файлов блокирует публикацию и завершение работы. Публикация пакетов в реестры выполняется отдельной штатной процедурой; GitHub Release сам по себе ее не запускает.

В ветках и pull request CI собирает Android по SHA из матрицы `.github/workflows/ci.yml`. Локальная команда — `python3 scripts/verify-consumer.py --platform android --native-source ../pushpilot-sdk-android`. iOS всегда проверяется командой `python3 scripts/verify-consumer.py --platform ios` с исходниками из пакета.

Проверка по тегу, ручная проверка и выпуск сверяют комплект iOS с публичным Git-тегом и проверяют AAR в Maven. Если Android SDK ещё не опубликован, сначала выпустите его через `./scripts/publish-maven.sh` из репозитория Android. Для проверки обеих зависимостей используйте `python3 scripts/verify-native-publication.py`.
