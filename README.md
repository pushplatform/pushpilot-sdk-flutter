# PushPilot Flutter SDK

Плагин push_platform_flutter подключает нативные iOS и Android SDK как зависимости. Дополнительные записи native SDK в основной target Podfile не нужны. Dart API предоставляет регистрацию установки, пользователя, разрешения и события уведомлений.

## Формы инициализации

Выполните один из вариантов один раз при запуске приложения.
`debugMode: true` включает диагностику; для обычной работы используйте `false`.

```dart
final sdk = PushPlatformFlutter.instance;
await sdk.initialize(const InitializeOptions(
  applicationId: 'YOUR_APPLICATION_UUID',
  debugMode: true,
));

await sdk.initialize('YOUR_APPLICATION_UUID');
```

## Ключи и сертификаты

В кабинете PushPilot выберите приложение и откройте «Интеграция» → «Push-провайдеры». Настройте только нужные каналы. Если в команде уже есть действующие ключи, используйте их с разрешения владельца.

> Закрытые ключи, пароли и сервисные токены храните в защищенном месте. Не добавляйте их в приложение, примеры кода или Git.

### Apple · APNs

#### Регистрация приложения

1. Войдите с Apple Account и [вступите в Apple Developer Program](https://developer.apple.com/programs/enroll/) как физическое лицо или организация. Если компания уже участвует в программе, попросите приглашение в ее команду. Для выпуска ключа или сертификата нужна роль Account Holder или Admin.
2. В Certificates, Identifiers & Profiles откройте Identifiers. Выберите существующий или [зарегистрируйте новый App ID](https://developer.apple.com/help/account/identifiers/register-an-app-id/) с точным Bundle ID из Xcode. Включите Push Notifications для App ID и в Xcode → Signing & Capabilities у приложения.
3. Выберите один способ авторизации. Для нового подключения рекомендуем ключ `.p8`. Если уже используете сертификат APNs, подойдет `.p12`.

#### Ключ .p8

1. В Apple Developer откройте Keys → «+». Задайте имя, включите Apple Push Notification service и нажмите Configure. Выберите окружение, соответствующее подписи сборки. Для ключа Topic Specific укажите нужные темы приложения.
2. [Зарегистрируйте ключ](https://developer.apple.com/help/account/keys/create-a-private-key) и нажмите Download. Сохраните файл `.p8` в защищенном месте. Повторно скачать его нельзя.
3. Скопируйте Key ID из карточки ключа и [Team ID](https://developer.apple.com/help/glossary/team-id/) из Membership details. В PushPilot выберите APNs → «Ключ .p8», укажите Bundle ID, Team ID и Key ID, загрузите файл и сохраните настройки.

#### Сертификат .p12

1. На Mac откройте «Связку ключей». Через Ассистент сертификации [создайте запрос CSR](https://developer.apple.com/help/account/certificates/create-a-certificate-signing-request/) и сохраните его на диск.
2. В Apple Developer откройте Certificates → «+», выберите Apple Push Notification service SSL для нужного App ID и загрузите CSR. [Скачайте сертификат](https://developer.apple.com/help/account/capabilities/communicate-with-apns-using-a-tls-certificate) и откройте файл `.cer` на том же Mac.
3. В разделе «Мои сертификаты» выберите сертификат APNs вместе с его закрытым ключом. Экспортируйте их в `.p12` и задайте пароль. Если ключа под сертификатом нет, откройте связку ключей, в которой создавали CSR.
4. В PushPilot выберите APNs → «Сертификат .p12», укажите Bundle ID, загрузите файл и введите пароль экспорта. Обновите сертификат до истечения срока действия.

### Google · FCM

1. Войдите в [Firebase Console](https://console.firebase.google.com/) с аккаунтом Google. Создайте проект или откройте существующий. Выберите Android и [зарегистрируйте приложение](https://firebase.google.com/docs/android/setup) с точным `applicationId` из Gradle.
2. Скачайте `google-services.json` и положите его в модуль приложения рядом с `build.gradle` или `build.gradle.kts`. В нативном проекте это обычно `app/`, во Flutter и React Native — `android/app/`.
3. В Project settings → Cloud Messaging проверьте, что включен Firebase Cloud Messaging API (V1). Если он отключен, откройте управление API в Google Cloud и включите его для этого проекта.
4. В Project settings → Service accounts выберите [Generate new private key](https://firebase.google.com/docs/admin/setup) → Generate key. Загрузите полученный **Service Account JSON** в PushPilot → FCM. Этот файл содержит закрытый ключ и остается на сервере.

> Оба JSON-файла должны относиться к одному проекту Firebase. В приложение попадает только `google-services.json`.

### RuStore Push

**Подпись для RuStore и Huawei.** В каталоге Android-проекта выполните `./gradlew :app:signingReport` и найдите SHA-256 нужной сборки. Если магазин переподписывает приложение, возьмите отпечаток из его консоли. Нужен [сертификат установленной версии](https://developer.android.com/studio/publish/app-signing).

1. [Зарегистрируйтесь в RuStore Консоли](https://www.rustore.ru/help/developers/developer-account/registration-developer) как физическое лицо или от имени компании. Пройдите подтверждение для выбранного типа аккаунта.
2. В [RuStore Консоли](https://console.rustore.ru/) откройте Инструменты → Push-уведомления → Проекты → [Создать проект](https://www.rustore.ru/help/sdk/push-notifications/test-push-notifications). Укажите название, имя пакета и отпечаток SHA-256 сертификата подписи приложения.
3. Сохраните проект и скопируйте [ID проекта и сервисный токен](https://www.rustore.ru/help/sdk/push-notifications/send-push-notifications) в PushPilot → RuStore Push. Для приложения понадобится только ID проекта. Укажите его в `AndroidManifest.xml` в поле `com.pushplatform.rustore.project_id`.

### Huawei Push Kit

1. Создайте HUAWEI ID или войдите с существующим. [Зарегистрируйтесь как разработчик](https://developer.huawei.com/consumer/en/doc/start/registration-and-verification-0000001053628148/) и пройдите проверку личности или организации.
2. В [AppGallery Connect](https://developer.huawei.com/consumer/en/service/josp/agc/index.html) откройте My projects, выберите или создайте проект и добавьте Android-приложение. Укажите имя пакета из Gradle и SHA-256 сертификата подписи.
3. В Project settings → Manage APIs включите Push Kit. В General information найдите App ID и данные OAuth 2.0 для отправки с сервера. В PushPilot → Huawei Push Kit сохраните **App ID**, **Client ID** и **Client Secret**.
4. Скачайте актуальный [agconnect-services.json](https://developer.huawei.com/consumer/en/doc/appgallery-connect-Guides/agc-remoteconfig-obtain-files-0000001332958069/) для Android, по возможности выбрав Do not include key. Поместите файл в модуль приложения и [подключите плагин AppGallery Connect](https://developer.huawei.com/consumer/en/doc/tools-guides/push-integration-0000001070929216/). Не публикуйте файл с секретами в Git.

### Проверка подключения

После подключения SDK разрешите уведомления на своем устройстве. Проверьте активную подписку в «Аудитория» → «Пользователи и устройства» → «Подписки». Отправьте одно уведомление на эту установку и проверьте результат в «Отправках». При сохранении PushPilot проверяет формат данных. Успешная отправка подтверждает доступ к провайдеру.

## Требования и установка

Flutter 3.24+, Dart 3.5+, Android API 21+ или iOS 13+. Для сборки Android нужен JDK 17, Kotlin Gradle plugin 2.0+ и установленный Android SDK; для iOS — macOS, Xcode и CocoaPods. Состав поставки и процедура обновления описаны в [документации релиза](https://github.com/pushplatform/pushpilot-sdk-flutter/blob/main/docs/UNIFIED_APPLICATIONS.md).

Добавьте GitHub-релиз в `pubspec.yaml`:

```yaml
dependencies:
  flutter:
    sdk: flutter
  push_platform_flutter:
    git:
      url: https://github.com/pushplatform/pushpilot-sdk-flutter.git
      ref: v2.0.6
```

Затем выполните `flutter pub get`.

Нативные зависимости подключает плагин:

- Android: `ru.pushplatform:sdk-android` из [публичного Maven-репозитория](https://github.com/pushplatform/pushpilot-sdk-android/tree/maven), **не из Maven Central**. AndroidX, Firebase Messaging и OkHttp разрешаются транзитивно.
- iOS SDK 2.0.4 входит в плагин. Если раньше вы вручную добавляли PushPlatformSDK и PushPlatformExtension в основной target Runner, удалите эти записи. Для отдельного расширения оставьте зависимость из Git, как показано ниже.

Для запуска примера в каталоге `example` нужен Flutter 3.47+ и Dart 3.13+.


Dart-import `package:push_platform_flutter/push_platform_flutter.dart`, публичный API, имя модуля плагина `push_platform_flutter` и нативные типы `PushPlatform` сохранены.

## Настройка Android

В обычном Flutter-проекте репозитории `google()` и `mavenCentral()` уже настроены, а публичный Maven URL SDK добавляет плагин. Если ваше приложение централизует репозитории через `dependencyResolutionManagement` и `RepositoriesMode.PREFER_SETTINGS`, добавьте туда:

```kotlin
repositories {
    google()
    mavenCentral()
    maven {
        url = uri("https://raw.githubusercontent.com/pushplatform/pushpilot-sdk-android/maven/")
        content { includeModule("ru.pushplatform", "sdk-android") }
    }
}
```

С `FAIL_ON_PROJECT_REPOS` плагин несовместим, поскольку объявляет собственные репозитории; используйте `PREFER_SETTINGS` с настройкой выше.

Для **доставки FCM** зарегистрируйте Android-приложение с вашим `applicationId` в Firebase, добавьте свой `google-services.json` в `android/app/` и подключите официальный Gradle-плагин `com.google.gms.google-services` в проекте и модуле приложения. Альтернатива — самостоятельная нативная инициализация Firebase. Настройте соответствующий FCM provider на сервере PushPilot. Для установки и сборки пакета Firebase-конфигурация не требуется.

Разрешения `INTERNET` и `POST_NOTIFICATIONS`, а также FCM service приходят из манифеста нативного SDK. На Android 13+ вызовите `requestPermissions()` из активного приложения. При наличии другого FCM service, например `firebase_messaging`, согласуйте обработку сообщений: два service не гарантируют получение одного события обоими SDK.

## Настройка iOS

1. Укажите `platform :ios, '13.0'` или выше в `ios/Podfile` и тот же deployment target у Runner. Если Podfile еще нет, создайте стандартный Flutter Podfile для CocoaPods. Swift Package Manager для этого Flutter-плагина не реализован.
2. Выполните `cd ios` и `pod install`; затем откройте `Runner.xcworkspace`.
3. Для реальных уведомлений включите **Push Notifications** у Bundle ID и в Xcode Signing & Capabilities. На сервере PushPilot настройте APNs provider для того же Bundle ID и окружения. APNs ключи остаются на сервере.
4. `AppDelegate` должен наследовать `FlutterAppDelegate` и передавать ему lifecycle callbacks через `super`. Назначьте `UNUserNotificationCenter.current().delegate = self` в `application(_:didFinishLaunchingWithOptions:)`, чтобы Flutter передавал foreground-уведомления и нажатия плагину. Если у вас свой delegate уведомлений, явно согласуйте маршрутизацию с Flutter.
5. Для silent push включите **Background Modes → Remote notifications**; отдельную нативную обработку фонового обновления реализует приложение. Для VoIP включите **Background Modes → Voice over IP** и настройте VoIP topic на сервере.

Плагин передает APNs callbacks нативному SDK. Токены не нужно получать или отправлять через Dart.

### Подтверждение доставки при закрытом приложении

iOS показывает баннер, не запуская приложение. `received` отправляет `PushPlatformExtension` (отдельный pod). Плагин target не создает. Без него баннер и нажатие остаются.

1. Откройте `ios/Runner.xcworkspace`. **File → New → Target → Notification Service Extension**. **Don't Activate**. Deployment Target как у Runner, не ниже iOS 13.
2. Bundle ID extension — bundle ID приложения плюс `.PushPlatformNotificationService`. Для `com.example.app` это `com.example.app.PushPlatformNotificationService`.
3. **App Groups** на Runner и на extension: `group.com.example.app.pushplatform`.
4. Добавьте отдельный target extension и замените NotificationService.swift кодом ниже. В extension используйте `import PushPlatformExtension`.

```ruby
target 'PushPlatformNotificationServiceExtension' do
	pod 'PushPlatformExtension', :git => 'https://github.com/pushplatform/pushpilot-sdk-ios.git', :tag => 'v2.0.4'
end
```

```swift
import UserNotifications
import PushPlatformExtension

class NotificationService: UNNotificationServiceExtension {
    var contentHandler: ((UNNotificationContent) -> Void)?
    var receivedRequest: UNNotificationRequest!
    var bestAttemptContent: UNMutableNotificationContent?

    override func didReceive(_ request: UNNotificationRequest, withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        self.receivedRequest = request
        self.contentHandler = contentHandler
        bestAttemptContent = request.content.mutableCopy() as? UNMutableNotificationContent
        if let bestAttemptContent {
            PushPlatformExtension.didReceive(receivedRequest, with: bestAttemptContent, withContentHandler: contentHandler)
        } else {
            contentHandler(request.content)
        }
    }

    override func serviceExtensionTimeWillExpire() {
        if let contentHandler, let bestAttemptContent,
           PushPlatformExtension.serviceExtensionTimeWillExpireRequest(receivedRequest, with: bestAttemptContent) {
            contentHandler(bestAttemptContent)
        }
    }
}
```

Extension не меняет баннер. При инициализации SDK сохраняет идентификаторы приложения и подписки в App Group.

## Минимальный пример

Получите UUID приложения PushPilot. Ключ серверной отправки хранится на сервере и не передается в SDK. `applicationId` ниже — UUID приложения **PushPilot**, а не Android package name или iOS Bundle ID. Замените `YOUR_APPLICATION_UUID` UUID своего приложения. Административные и приватные provider credentials остаются на сервере.

```dart
import 'dart:async';
import 'package:flutter/material.dart';
import 'package:push_platform_flutter/push_platform_flutter.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const MaterialApp(home: PushDemo()));
}

class PushDemo extends StatefulWidget {
  const PushDemo({super.key});

  @override
  State<PushDemo> createState() => _PushDemoState();
}

class _PushDemoState extends State<PushDemo> {
  StreamSubscription<PushMessage>? _subscription;
  String _status = 'Нажмите для подключения';

  Future<void> _connect() async {
    try {
      final sdk = PushPlatformFlutter.instance;
      _subscription ??= sdk.onPushReceived.listen((message) {
        if (mounted) setState(() => _status = message.title ?? 'Уведомление');
      }, onError: (Object error) {
        if (mounted) setState(() => _status = 'Ошибка потока уведомлений');
      });
      await sdk.initialize(InitializeOptions(
        applicationId: 'YOUR_APPLICATION_UUID',
        debugMode: false,
      ));
      final allowed = await sdk.requestPermissions();
      await sdk.login(userId: 'user-123', metadata: {'role': 'customer'});
      if (mounted) setState(() => _status = allowed ? 'Готово' : 'Разрешение не выдано');
    } catch (error) {
      if (mounted) setState(() => _status = 'Не удалось подключить PushPilot');
    }
  }

  @override
  void dispose() {
    _subscription?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    body: Center(child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(_status),
        ElevatedButton(onPressed: _connect, child: const Text('Подключить')),
      ],
    )),
  );
}
```

`await initialize()` завершается после ответа сервера о регистрации installation; при ошибке бросает `PlatformException`. Дождитесь его перед `login`, `logout` и запросом разрешений. `environment` принимает `production`, `development` или синоним `sandbox`; signing/APNs entitlement на iOS настраивается отдельно. Для выхода вызовите `await sdk.logout()`. ID зарегистрированного устройства доступен через `await sdk.deviceId`.

События состояния: `sdk.onStateChange`; звонков iOS: `sdk.onVoIPCallReceived`; звонков Android: `sdk.onCallReceived`. Последние два потока доступны только на соответствующей платформе. Отменяйте подписки при завершении работы экрана.

## Ограничения

- Поддерживаются только Android и iOS. Web и desktop не реализованы. На Flutter 3.47.4 совместимость с AGP 9 обеспечивается флагами стандартного Flutter-шаблона `android.newDsl=false` и `android.builtInKotlin=false`; плагин пока использует Kotlin Gradle Plugin. Более поздняя обязательная миграция Flutter на Built-in Kotlin потребует обновления плагина.
- `userId` возвращает `null` на обеих платформах; храните текущего пользователя в приложении. `login(userId, metadata)` передает metadata в тело login, и сервер записывает ее в теги.
- `onPushReceived` — только доставка. Клик приходит в `onNotificationOpened`. Показ в foreground — в `onNotificationWillDisplay`; `preventDefault()` до возврата обработчика скрывает баннер, звук и бейдж. `getDeviceToken()` возвращает последний APNs или FCM токен. Обновление токена приходит в `onPushToken`.
- Silent push не гарантирует запуск Dart-кода в фоне. Доставка зависит от FCM/APNs, разрешений и ограничений ОС.
- Android SDK получает текущий FCM-токен при инициализации и регистрирует его на сервере. `getDeviceToken()` и `onPushToken` отдают этот токен в Dart. `getPermissionStatus()` возвращает `granted`, `denied` или `not-determined`.
- Событие звонка не предоставляет аудиотранспорт или управление разговором. Полноэкранный интерфейс звонка на Android этот Flutter API не настраивает. В 2.0 iOS не создает PushKit или CallKit при обычной инициализации. Приложение настраивает нативный CallKit/CallKeep и передает VoIP-токен через `PushPlatform.shared.registerVoIPToken`. Альтернатива — `startVoIPNotifications(handler:)`, чей нативный handler немедленно сообщает звонок системному CallKit. `registerForVoIP()` проверяет наличие этой интеграции и возвращает ошибку, если она не настроена. Dart callback не может заменить нативный handler при холодном запуске.
- Повторные попытки сетевых операций и дедупликация выполняются нативными SDK. Их очереди и кеши имеют ограничения; инициализация и регистрация повторяются нативным SDK после восстановления сети.
- `debugMode` предназначен для разработки: нативные логи могут содержать пользовательские идентификаторы. Для FCM подключите Firebase-конфигурацию приложения.

[Пример](https://github.com/pushplatform/pushpilot-sdk-flutter/tree/main/example), [исходники](https://github.com/pushplatform/pushpilot-sdk-flutter), [Issues](https://github.com/pushplatform/pushpilot-sdk-flutter/issues). Лицензия — MIT.


### Текущая поставка · 2.0.6

Обновление: `flutter pub upgrade push_platform_flutter`, затем в `ios` — `pod install`. Сохраняйте Podfile.lock и пересоберите приложение.

`initialize` принимает application id, `InitializeOptions` или map с `applicationId`, `debugMode` и необязательным `foregroundBannerFallback`. Секретный ключ не нужен. Нативные зависимости — `ru.pushplatform:sdk-android:2.0.5` и `PushPlatformSDK` 2.0.4.

Открытие уведомления нативный SDK сообщает сам: при клике, в том числе при холодном старте, он отправляет `PUT /notifications/{id}`; до `initialize` открытие ждет в очереди. `PushMessage.notificationId` в потоках клика и показа содержит id из ответа `POST /notifications`; поле `notification_id` в `data` не попадает.

### Unified applications

One PushPilot application contains iOS, Android and Web providers. Use the application ID in SDKs. Keep the permanent application key in server code for sending notifications; device registration does not require that key. Rotate or revoke it in the console.
Omit `environment` during initialization. iOS derives APNs transport from the simulator/build entitlement; Android uses the unified registration scope. The optional legacy argument remains compatible.
Native SDKs report actual model, OS/SDK/app version, language, time zone, permission and physical/simulator/emulator kind (unknown where unavailable). Test subscription is an independent console marker. Metadata refreshes on foreground and permission changes.

## Диагностика

Откройте «Разработка → Диагностика → SDK» в кабинете PushPilot. Отчет включает ID приложения, платформу, код ошибки и версии SDK, приложения и ОС при наличии. В отчет не включаются токены, содержимое уведомлений, текст исключения и ID устройства. Одинаковый код отправляется не чаще раза в 15 минут в рамках одного процесса. Повторы при сбое сети хранятся в памяти.

```dart
PushPlatformFlutter.instance.onRegistrationError.listen((code) {
  debugPrint(code);
});
```

## RuStore Push и Huawei Push Kit

Дополнительные каналы доступны для Android API 23+. Обычная установка с FCM остается прежней.
[Настройка провайдеров и проверка доставки](https://pushpilot.ru/docs/quick-start/flutter/android-channels).

Включите нужные модули в `android/gradle.properties` и пересоберите приложение.
Для этого режима Gradle выберет общее ядро 2.0.6 через зависимости адаптеров.

```properties
pushpilot.rustore=true
pushpilot.huawei=true
```

Подключите GitHub Maven и репозитории выбранных провайдеров там же, где объявлены Google и Maven Central. Для сборок с централизованными репозиториями это `dependencyResolutionManagement.repositories` в settings.gradle. Если приложение использует `allprojects.repositories` в android/build.gradle, добавьте их туда. Для Groovy используйте блоки `maven { url = uri("…") }`.

```kotlin
maven("https://raw.githubusercontent.com/pushplatform/pushpilot-sdk-android/maven/") {
    content { includeGroup("ru.pushplatform") }
}
maven("https://nexus-external.rustore.ru/repository/maven-rustore-exposed/")
maven("https://developer.huawei.com/repo/")
```

- RuStore — в `<application>` добавьте `<meta-data android:name="com.pushplatform.rustore.project_id" android:value="YOUR_PROJECT_ID" />`. Сверьте package name и подпись с проектом RuStore.
- Huawei — включите Push Kit в AppGallery Connect, настройте SHA-256, подключите плагин `com.huawei.agconnect` и добавьте `agconnect-services.json` в модуль приложения.
- Сервисный токен RuStore и Client Secret Huawei задаются в кабинете PushPilot. Не добавляйте их в приложение.
- По умолчанию для одной установки выбирается один канал в порядке FCM, Huawei, RuStore. Меняйте приоритет в настройках приложения. Android-вызовы VoIP используют FCM.
