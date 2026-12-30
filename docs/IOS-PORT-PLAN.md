# План iOS-порта MatrixTalk

Дата: 2026-12-24. Статус: план, кода ещё нет. Отдельный проект: не смешивается
с фичами этапов 0–4.

## 1. Цель и принципы

Перенести MatrixTalk на iOS (iPhone, затем iPad), максимально переиспользуя
`shared/commonMain`. Оценка: **8–12+ недель**; критический путь - звонки и push.

Принципы:

- одна кодовая база UI (Compose Multiplatform), платформенные части - через
  `expect/actual`;
- каждый этап заканчивается работающим приложением (не «всё сразу»);
- iOS-специфика не попадает в общие файлы без `expect/actual`;
- звонки и push - отдельные подпроекты с собственными рисками;
- ветка/проект `ios-port`, релизы iOS не блокируют Android/Desktop.

## 2. Исходное состояние (факты из репозитория)

- Таргеты сейчас: только `androidTarget` и `jvm("desktop")` (`shared/build.gradle.kts`).
- В `commonMain` ~50 `expect`-объявлений в ~15 файлах (Platform, Storage, Crypto,
  Voice, VoicePlayback, PushLifecycle, LocationProvider, VideoTrackView,
  WebRtcEngine, ElementCallScreen, PinHash, CallPermissions, AtomicFile,
  VideoRecorder).
- JVM-код в `commonMain` (17 файлов с JVM-зависимостями):
  - okhttp: `ProxyHttpClientFactory.kt`, `LiveKitSignalClient.kt`;
  - `java.*`: `Accounts.kt`, `LiveKitEngine.kt`, `LiveKitSignalClient.kt`;
  - `javax.crypto`: `call/e2ee/MediaKeys.kt`;
  - плюс точечные JVM-вызовы без импортов (`MessageDigest`, `File`, `System.*`,
    `String.format`).
- Зависимости с iOS-артефактами (проверено на Maven Central): Trixnity 4.9.2
  (client, repository-realm, csapi), Realm Kotlin, Ktor Darwin 2.3.12,
  Compose UI UIKit 1.7.1, Koin 4.0.0, kotlinx-coroutines 1.9.0, Coil 3.0.4.
- **Блокер:** `navigation-compose:2.8.0-alpha10` не публикует `iosarm64` (404).
  Проверено на Maven Central: iOS-артефакты навигации есть только начиная с
  `2.10.0-alpha01` (последняя — `2.10.0`). Обновление навигации затрагивает все
  платформы, поэтому это отдельный шаг с проверкой Android/Desktop.
- Звонки: собственный LiveKit-движок над `org.webrtc` (Android) и
  `webrtc-java` (Desktop). На iOS нужен свой `RtcPlatform`/`WebRtcEngine` actual.
- Push на Android: UnifiedPush/ntfy. На iOS UnifiedPush недоступен: нужен APNs.
- Desktop tray/notifications к iOS не относятся.

## 3. Целевая структура

```
shared/
  src/commonMain        общий код (без JVM-зависимостей)
  src/commonTest        общие тесты (работают и в iosSimulatorTest)
  src/androidMain       Android actuals
  src/desktopMain       Desktop actuals
  src/iosMain           iOS actuals (iosArm64, iosSimulatorArm64, iosX64)
  src/jvmMain           общий JVM-код (okhttp-фабрика, WebRTC-обвязка desktop)
app/                    Android (не меняется)
desktop-app/            Desktop (не меняется)
iosApp/                 Xcode-проект: SwiftUI-оболочка + Compose UIViewController
```

Модуль `shared` получает таргеты `iosArm64`, `iosSimulatorArm64`, `iosX64` и
стандартную иерархию (`iosMain`). Xcode-проект подключает собранный
`Shared.framework` (или через CocoaPods/SwiftPM-обвязку).

## 4. Фазы

### Фаза 0. Подготовка (неделя 1)

- macOS-машина и/или macOS CI-раннер, Xcode 16+, JDK 17.
- Apple Developer Program, сертификаты, provisioning profiles, App ID
  `com.matrix.messenger.ios`.
- Ветка `ios-port`, пустой `iosApp` в Xcode, структура проекта.
- **DoD:** пустое приложение на симуляторе запускается из Xcode.

### Фаза 1. KMP: iOS-таргеты и чистота commonMain (1–2 недели)

- Добавить iOS-таргеты в `shared`, подключить `ktor-client-darwin` для iosMain.
- Вынести JVM-код из `commonMain`:
  - okhttp-фабрика и `LiveKitSignalClient` → `jvmMain` (или `androidMain`+`desktopMain`),
    для iOS - Darwin/NSURLSession реализация;
  - `Accounts.kt`, `LiveKitEngine.kt` - заменить `java.util.concurrent` на
    корутины/`atomicfu` или разнести по source set;
  - `MediaKeys.kt` (`javax.crypto`) → `expect/actual`: JVM - `javax.crypto`,
    iOS - CommonCrypto (`CCCrypt`, `CCHmac`);
  - `MessageDigest`, `File`, `System.*`, `String.format` → `expect/actual` или
    kotlinx-datetime.
- Проверить Realm на iOS (file protection, путь хранилища).
- Поднять навигацию до версии с iOS или выбрать замену.
- **DoD:** `:shared:compileKotlinIosSimulatorArm64` зелёный; общие тесты
  (`commonTest`) проходят на iOS-симуляторе.

### Фаза 2. Платформенные actual и минимальное приложение (1–2 недели)

Простые actuals: `openUrl`, `platformLabel`, `appVersionName`, `logError`,
`readAppLogs`, пути и файловые операции (`NSFileManager`), атомарная запись,
`Crypto` (CommonCrypto + `SecRandomCopyBytes`), `PinHash` (PBKDF2/Keychain).

Средние: `rememberFilePicker` (UIDocumentPicker), `exportFile` (UIActivityViewController),
`VoiceRecorder`/`VoicePlayback` (AVAudioRecorder/AVAudioPlayer), `LocationProvider`
(CLLocationManager), `VideoTrackView` (UIView + WebRTC), `ElementCallScreen`
(WKWebView), `CallPermissions` (AVCaptureDevice.requestAccess), `PinHash`,
`PushLifecycle` (APNs-состояние).

- Минимальное приложение: вход (пароль/SSO/регистрация), список чатов, чат,
  отправка текста и медиа, настройки.
- Тема/локализация/безопасное хранилище токенов (Keychain).
- **DoD:** можно войти и переписываться с другим аккаунтом.

### Фаза 3. UI-адаптация и уведомления (1–2 недели)

- Безопасные зоны, клавиатура, жест «назад»/свайпы, жизненный цикл,
  rotate/iPad, темная тема.
- Deep links (`matrixtalk://`), восстановление сессии, PIN-лок.
- `UNUserNotificationCenter`: локальные уведомления, разрешение, категории,
  inline reply (UNNotificationAction), открытие нужной комнаты.
- **DoD:** уведомления и переходы работают, приложение не падает при
  сворачивании.

### Фаза 4. Push и звонки в фоне (1–2 недели)

- APNs: регистрация pusher в homeserver (`POST /pushers/set`, `app_id`,
  `pushkey`, `data.url`), push-шлюз (собственный или Sygnal/ntfy iOS).
- Background modes: `remote-notification`, `audio`, `voip`; обработка
  data-only push, `mutable-content`.
- PushKit для VoIP-push → **обязательно** сообщить о звонке в CallKit, иначе
  iOS завершит приложение.
- CallKit: входящий/исходящий звонок, `CXProvider`, `CXAnswerCallAction`,
  интеграция с текущим `CallRepository`.
- Маршрутизация push по аккаунту (в отличие от Android, здесь можно сразу
  учитывать все аккаунты).
- **DoD:** push доставляется при закрытом приложении; входящий звонок 1:1
  показывается в системном UI.

### Фаза 5. Звонки (2–4 недели, главный риск)

- 1:1: `WebRtcEngine` actual на Google WebRTC iOS framework или LiveKit Swift
  SDK; `AVAudioSession` (audio/video), переключение камер, динамик.
- Групповые: LiveKit Swift SDK. Из Kotlin Swift-API напрямую недоступен:
  нужен тонкий ObjC/Swift-мост или отдельная Swift-реализация RTC-слоя с
  интерфейсом для общего кода.
- Демонстрация экрана: только через Broadcast Upload Extension - вне рамок
  первой версии.
- **DoD:** 1:1 аудио/видео и групповой звонок работают; звонок продолжается в
  фоне (background audio + CallKit).
- Если примитивов нет - решение о смене RTC-слоя принимается отдельно
  (как с Sliding Sync/SDK).

### Фаза 6. Стабилизация и релиз (1 неделя)

- Производительность/память, краши, тесты на симуляторе и устройствах.
- Privacy manifest (`PrivacyInfo.xcprivacy`), required reason APIs,
  `NSMicrophoneUsageDescription`/`NSCameraUsageDescription`,
  `UIBackgroundModes`, export compliance.
- Подпись, TestFlight, затем App Store review.
- CI: macOS-раннер для компиляции и тестов; подписанная сборка - по тегу с
  секретами (App Store Connect API key).

## 5. Оценка по фазам

| Фаза | Недели | Риск |
|---|---|---|
| 0. Подготовка | 1 | низкий |
| 1. Таргеты и commonMain | 1–2 | средний (JVM-утечки, навигация) |
| 2. Actuals + минимальное приложение | 1–2 | средний |
| 3. UI и уведомления | 1–2 | низкий–средний |
| 4. Push + CallKit | 1–2 | высокий (APNs-шлюз, entitlements) |
| 5. Звонки | 2–4 | очень высокий |
| 6. Стабилизация и релиз | 1 | средний |
| **Итого** | **8–14+** | |

## 6. Риски

1. **RTC на iOS** (высокий): нативный мост, аудио-сессия, CallKit, LiveKit
   Swift SDK из Kotlin. Может потребовать Swift-слоя.
2. **Push-инфраструктура**: нужен APNs-шлюз; ntfy на iOS не даёт мгновенной
   доставки. Нужен план для self-hosted пользователей.
3. **VoIP push**: нарушение правил CallKit ведёт к прекращению приложения.
4. **Compose iOS 1.7.1**: зрелость версии, производительность шрифтов/анимаций;
   навигация без iosarm64-артефакта.
5. **Realm/Trixnity на iOS**: защита файлов, память, краши нативного слоя.
6. **App Store**: background modes, privacy manifest, review звонков и push.
7. **CI**: macOS-раннеры дорогие и медленные; подпись требует секретов.

## 7. Что вне рамок первой версии

- Демонстрация экрана на iOS (Broadcast Upload Extension).
- Desktop-специфичные функции (трей).
- Полный паритет фич Android/Desktop: сначала мессенджер, затем звонки.

## 8. Решение о старте

Порт имеет смысл начинать после того, как:
1) навигация и Compose iOS-версия подтверждены рабочим образцом;
2) решён вопрос push-шлюза;
3) есть macOS-машина/CI и аккаунт разработчика.

Первые три фазы (1–5 недель) дают работающий мессенджер на iPhone без звонков;
звонки - отдельный этап с собственным решением по RTC-слою.

## 9. CI на GitHub Actions

macOS-раннеры в проекте уже используются (`release.yml` собирает DMG на
`macos-15-intel`), отдельная инфраструктура не нужна.

| Триггер | Что собирается | Подпись |
|---|---|---|
| PR / push в `main` | `:shared:compileKotlinIosSimulatorArm64`, общие тесты на симуляторе, `xcodebuild -sdk iphonesimulator` | не нужна |
| тег `ios-vX.Y.Z` | `xcodebuild archive` + `exportArchive` (ipa), загрузка в TestFlight | сертификат `.p12`, provisioning profile, App Store Connect API key |
| ручной запуск | как тег, с выбором ветки | те же секреты |

Секреты репозитория: `IOS_CERTIFICATE_BASE64`, `IOS_CERTIFICATE_PASSWORD`,
`IOS_PROVISIONING_PROFILE_BASE64`, `APPSTORE_API_KEY_ID`, `APPSTORE_API_ISSUER_ID`,
`APPSTORE_API_PRIVATE_KEY`. Как и для Android/Windows/macOS DMG, секреты не
выводятся в журнал.

Ограничения:

- симулятор не заменяет устройство: PushKit, CallKit, APNs, камера и микрофон
  проверяются только на реальном iPhone;
- macOS-минуты дороже (×10 для приватных репозиториев; публичный бесплатен);
- TestFlight требует Apple Developer Program, App ID и entitlements
  (Push Notifications, Background Modes, VoIP).

### 9.1. Разработка без Mac (полностью на GitHub)

Разрабатывать iOS-порт можно без macOS-машины, весь цикл - через GitHub:

- **Компиляция и тесты.** `.github/workflows/ios.yml` (в этом же коммите)
  собирает `:shared:compileKotlinIosSimulatorArm64`, `:shared:compileKotlinIosArm64`
  и гоняет общие тесты на симуляторе раннера `macos-15`. Пока iOS-таргетов нет,
  workflow запускается вручную (`workflow_dispatch`) и корректно завершается
  сообщением «targets not configured»; после фазы 1 добавляется триггер на
  push/PR в `ios-port`.
- **Артефакты.** Сборки скачиваются из артефактов workflow. Установка на
  устройство - через TestFlight (после настройки подписи, раздел 9) или
  AltStore/Sideloadly для dev-сборок.
- **Подпись и TestFlight.** Настраивается один раз: сертификат и provisioning
  в секреты, fastlane/match (или xcodebuild + App Store Connect API key) в
  workflow по тегу `ios-vX.Y.Z`. Секрета «нужен Mac для подписи» не существует -
  подпись это просто файлы в Secrets.

Цена отказа от Mac:

- отладка на устройстве - по CI-логам и TestFlight-фидбеку, без LLDB/Instruments
  под рукой (PushKit, CallKit, камера проверяются только на железе);
- медленный цикл: сборка iOS-раннером 10-20 минут вместо минут локальной
  инкрементальной сборки; экономить помогает Gradle-кэш и узкие задачи
  (compile вместо assemble);
- минут macOS для приватного репо в 10 раз дороже; публичный репозиторий
  бесплатен.

CI не входит в критический путь: сначала `iosApp`-проект (фаза 0), затем
симуляторная сборка, затем подпись.
