# Этап 0 — проверка возможностей и матрица совместимости

> **Исторический отчёт для Trixnity 4.9.2, а не текущая документация.** В 5.13.1 sticky sync/store API уже есть, но MatrixTalk пока читает только timeline; Android screen sharing и локальные bot SSE/transaction endpoints реализованы; локализация — RU/EN/BE; RTC использует `OlmEventHandler`. Актуальное состояние см. в `README.md`.

Дата проверки: 2026-12-23. Версия Trixnity: **4.9.2** (версия, использованная для этого исторического аудита).
Метод: инспекция классов в кэше Gradle (`trixnity-clientserverapi-*-jvm-4.9.2.jar`,
`trixnity-client-jvm-4.9.2.jar`, `trixnity-core-jvm-4.9.2.jar`) через `javap`, плюс обзор
собственного кода в `shared/src/commonMain` и `shared/src/{androidMain,desktopMain}`.

## Возможности SDK и текущего приложения

| Возможность | Trixnity 4.9.2 | Реализовано в MatrixTalk | Решение / ограничение |
|---|---|---|---|
| SSO / OIDC вход | Да: `LoginType.SSO` (+ `IdentityProvider`), `AuthenticationApiClient.getSsoUrl(...)`, `uia.AuthenticationType.SSO`, `GetOIDCRequestToken` | Да: кнопка SSO на экране входа, discovery через `GET /login`, провайдер открывается в браузере (Custom Tabs на Android), callback `matrixtalk://sso/callback`, завершение через `m.login.token` | OIDC-native discovery `m.authentication` в модели 4.9.2 отсутствует: используется классический SSO-redirect. Проверено на уровне кода и юнит-тестов; нужен прогон на реальном сервере. Флаг `SSO` (теперь **включён** по умолчанию). |
| QR-верификация устройств | Нет: в 4.9.2 есть только SAS (`SasMethod`, `ActiveSasVerification*`, `VerificationService`), классов QR (`m.qr_code.*`) нет | Нет | Не реализуем до появления поддержки в SDK или собственного протокольного слоя. Верификация остаётся через SAS / recovery key. |
| MSC4354 (залипающие/sticky события) | Нет в 4.9.2: секцию `msc4354_sticky` в /sync SDK не разбирает | Отправка/обновление/очистка `m.rtc.member` sticky-событий, delayed leave, чтение из таймлайна и слияние с legacy-членством (этап 3) | Приём ограничен таймлайном: события из sticky-секции /sync недоступны. Клиенты Element X/Web в matrix_2_0-комнатах могут не показывать часть состояния. |
| Регистрация через UIA | Да: `register(...)` возвращает `Result<UIA<Register.Response>>`, есть `uia.AuthenticationRequest` (password, email, msisdn, recaptcha, registration token, fallback, dummy, SSO), request-token эндпоинты для email/msisdn | Да: мастер регистрации с UIA-этапами dummy, terms, email identity, registration token; recaptcha/неизвестные этапы уходят в веб-fallback | Внешняя регистрация в Element Web остаётся запасным путём (кнопка на экране). Для recaptcha нужен WebView, поэтому нативно она не решается. |
| Сброс пароля | Частично: есть `getEmailRequestTokenForPassword`, `getMsisdnRequestTokenForPassword`, `changePassword(...): UIA<Unit>`; готовой оркестрации «забыл пароль» нет | Да: экран «Забыли пароль?» — письмо-подтверждение, затем новый пароль через UIA с email identity | Оркестрация UIA живёт в `AuthRepositoryImpl`/`ForgotPasswordViewModel`, SDK не даёт её готовой. |
| Демонстрация экрана | Desktop: `ScreenSource`, `listScreenSources()` (JNI `dev.onvoid.webrtc...ScreenCapturer`), `startCall(..., screenShareSourceId)`, `DesktopWebRtcEngine.addScreenShare`, `DesktopLiveKitRtc` | Desktop: да (личные звонки и групповые через LiveKit) | Ограничение ОС: на macOS нужно разрешение Screen Recording, на Wayland — portal (через X11/fallback). |
| Демонстрация экрана | Android: `ScreenCapturerAndroid` в сборке webrtc-sdk, MediaProjection | Android: да — личные 1:1 звонки (`ScreenCapturerAndroid` в `AndroidWebRtcEngine`, `CallScreenShareService` с типом `mediaProjection`) и групповые через LiveKit; согласие MediaProjection расходуется один раз, кадры идут видео-треком с `isScreencast`, захват завершается при завершении звонка | Личные 1:1 на Android захватывают весь экран без выбора окна (`screenShareUsesPicker() = false`); Desktop по-прежнему выбирает источник. |

## Матрица совместимости

| Возможность | Synapse | Element X | Element Call | Element Web |
|---|---|---|---|---|
| Вход по паролю / access token | Да (`/_matrix/client/v3/login`) | Да | — | Да |
| Восстановление сессии, sync, outbox | Да | Да | — | Да |
| E2EE (Olm/Megolm), доверие устройств | Да | Да: SAS, cross-signing, recovery key | — | Да: SAS, cross-signing, recovery key, QR |
| QR-верификация | — | Да (эталон) | — | Да |
| Верификация SAS / ключом восстановления | — | Да (эталон) | — | Да |
| Key backup (серверный) | Да | Да | — | Да; статус и подсказки в MatrixTalk |
| Экспорт/импорт комнатных ключей | — | Частично | — | Да, формат Element |
| Push (HTTP pusher, `event_id_only`, ntfy/UnifiedPush) | Да | Свой push-шлюз | — | Web push |
| UIA: смена пароля, деактивация | Да | Да | — | Да |
| Регистрация через UIA | Да | Да | — | Да |
| Сброс пароля по email | Да | Да | — | Да |
| SSO / OIDC | Зависит от конфигурации (OIDC/MSC3824) | Да | — | Да |
| MSC3488 live location | Да (расширение) | Да | — | Да |
| MSC3401 / MatrixRTC групповые звонки | Да (нужны rtc transports / LiveKit) | Да | Эталон (LiveKit SFU) | Да (через Element Call) |
| Виджет Element Call | Да (widget URL) | Да | Да | Да |
| MSC4354 sticky события / matrix_2_0 | Зависит от версии | Да | — | Да |
| Потоки (threads), реакции, опросы, spaces | Да | Да | — | Да |
| Звонки 1:1 (m.call.*, VoIP v0 + party_id) | Да | Да | — | Да |
| Демонстрация экрана | — | — | Через Element Call | Да |

Что это значит на практике:

- **Synapse** — основной целевой сервер: все используемые функции MatrixTalk поддерживаются.
  Для Element Call/нативных групповых звонков на сервере должны быть настроены RTC transports
  и LiveKit SFU.
- **Element X** — основной эталон клиента: совместимы E2EE, SAS, recovery key, key backup,
  threads, spaces, MSC3488, MatrixRTC. MatrixTalk не умеет QR-верификацию и sticky-события
  MSC4354 — в matrix_2_0-комнатах возможны расхождения отображения.
- **Element Call** — запускается как веб-виджет (`ElementCallScreen`) и как нативный
  MatrixRTC-клиент (LiveKit). Оба пути зависят от флагов `WIDGETS` / `E2EE_CALLS`.
  Desktop умеет шарить экран; Android — пока нет.
- **Element Web** — используется для создания аккаунта (редирект на `/#/register`),
  управления ключами/резервными копиями. Формат экспорта комнатных ключей совместим.

## Feature flags (рискованные функции)

Флаги хранятся в `settings.json` (`featureFlags: Map<String, Boolean>`) и доступны в
«Настройки → Экспериментальные функции». Значения по умолчанию выбраны консервативно.

| Флаг | Ключ | По умолчанию | Что отключает |
|---|---|---|---|
| `E2EE_CALLS` | `e2ee_calls` | включён | Личные аудио/видео звонки, демонстрацию экрана, нативные групповые звонки (MatrixRTC) |
| `WIDGETS` | `widgets` | включён | Веб-виджеты, включая Element Call |
| `SSO` | `sso` | включён | Вход через SSO/OIDC (кнопка скрыта, если сервер не поддерживает) |

Отключение флага скрывает соответствующие пункты UI; серверные данные и история не
затрагиваются. Значения читаются при старте Android и Desktop и реактивно обновляются
в UI (`FeatureFlags.flags`).

## Остаточные пробелы после этапа 0

1. ~~Собственная регистрация с UIA и сброс пароля~~ — сделано на этапе 2.
2. ~~SSO/OIDC callback flow~~ — сделано на этапе 2 (классический SSO-redirect).
3. QR-верификация — в Trixnity 4.9.2 отсутствует.
4. MSC4354 — в Trixnity 4.9.2 отсутствует.
5. Демонстрация экрана на Android — нужен MediaProjection + FGS.

## Локализация (этап 1)

Каталог строк: `shared/src/commonMain/kotlin/com/matrix/messenger/i18n/Localization.kt`
(интерфейс `AppStrings`, реализации `RuStrings`/`EnStrings`, объект `Localization`,
composable `rememberAppStrings()`). Язык по умолчанию `ru`, поддерживается `en`;
выбор сохраняется в `SessionStore` и применяется везде, где используется
`rememberAppStrings()` (Compose) или `Localization.strings.value` (уведомления,
каналы, ViewModel-снекбары).

Переведены на ресурсы (RU/EN):

- Экраны входа (`LoginScreen`), главное (`HomeScreen`), чат (`ChatScreen`) —
  все видимые строки, диалоги, меню, accessibility-подписи.
- Настройки (`SettingsScreen`) — разделы, переключатели, диалоги деактивации
  аккаунта, смены пароля, email/телефон, PIN, прокси, push rules, key backup,
  экспорт логов; для приватных композиторов (`MediaDeviceSelector`,
  `PinSetupDialog`, `PushRulesSection`) добавлен `rememberAppStrings()`.
- Остальные экраны: `DevicesScreen`, `RoomSettingsScreen`, `RoomsCatalogScreen`,
  `SpaceChildrenScreen`, `SpacesScreen`, `SpaceDetailScreen`, `ThreadScreen`,
  `RoomMediaScreen`, `SearchScreen`, `CallScreen`, `GroupCallScreen`,
  `IncomingGroupCallDialog`, `PinLockScreen`, `ReactionPicker`, `BridgesScreen`,
  `ElementCallScreen` — все видимые строки, подписи и тексты диалогов.
- Сообщения ViewModel: `ChatViewModel`, `HomeViewModel`, `LoginViewModel`,
  `SettingsViewModel`, `CallViewModel`, `GroupCallViewModel`,
  `RoomSettingsViewModel`, `DevicesViewModel`, `ThreadViewModel`,
  `SpacesViewModel` — через `currentStrings` и `withDetail(prefix, detail)`.
- Промежуточные/внутренние строки: `MatrixRepositoryImpl` (ошибки входа,
  сессий, верификации, HTML-экспорт), `EventDescriptions`, `PollProtocol`,
  `Accounts`, `RoomKeysExport`, `GroupCallRepository`, `CallRepository`,
  `TimeFormat` (даты/дни недели), `PollContent`, `Platform` (Android/Desktop).
- Уведомления Android: названия/описания каналов (`NotificationChannels`),
  подписи действий inline reply / mark as read.
- Deep links: подтверждения и тексты (`AppNavigation`).
- Рабочий стол: подписи трей-меню, уведомления, ответы.

Остаточные (намеренно не переведены):

- Ключевые слова поиска эмодзи в `ReactionPicker` — двуязычные внутренние
  данные (поиск работает по обоим языкам); UI-подписи пикера переведены.
- Комментарии в коде не локализуются.

Полнота проверена инвентаризацией: в `shared/src/**` (commonMain/androidMain/
desktopMain) вне `i18n/Localization.kt` не осталось кириллических строковых
литералов. Для новых строк нужно добавить свойства в интерфейс `AppStrings`
и реализации `RuStrings`/`EnStrings` — компилятор проверит отсутствие/дубликаты.

## Этап 2 — Аккаунт и безопасность

Реализовано в этой ветке (изменения не закоммичены):

| Пункт | Реализация | Ограничения |
|---|---|---|
| Сброс пароля | `ForgotPasswordScreen` + `ForgotPasswordViewModel`: запрос письма (`/account/password/email/requestToken`), затем смена пароля через `POST /account/password` с UIA `m.login.email.identity` (`AuthRepositoryImpl`) | Нужен email, привязанный к аккаунту, и работающая отправка почты на homeserver. Письмо подтверждает адрес; пока ссылка не открыта, сервер снова возвращает шаг UIA. |
| Регистрация | `RegisterScreen` + `RegisterViewModel`: имя/пароль, UIA-этапы `m.login.dummy`, `m.login.terms` (политики с ссылками), `m.login.email.identity` (письмо + подтверждение), `m.login.registration_token`, `m.login.password`; `m.login.recaptcha`/неизвестные шаги → веб-fallback (`/auth/<stage>/fallback/web?session=...`) + «Проверить снова» | Для recaptcha нужен WebView, поэтому она нативно не проходится. Кнопка «Открыть регистрацию в браузере» остаётся. Закрытую сервером регистрацию видно по `GET /register`. |
| SSO/OIDC | Кнопка «Войти через SSO» на `LoginScreen` (флаг `SSO`): discovery `GET /login` → список провайдеров, redirect `matrixtalk://sso/callback?hs=...`, открытие в браузере/Custom Tabs, завершение через `m.login.token` (`MatrixRepository.loginWithSso`) | OIDC-native discovery `m.authentication` в Trixnity 4.9.2 нет. Desktop получает callback только как аргумент командной строки (нужна регистрация схемы в ОС). |
| QR-верификация устройств | Не реализована | В Trixnity 4.9.2 нет QR-классов (`m.qr_code.*`); ручная реализация протокола не входит в этап. Доступны SAS-верификация и recovery key. |
| QR-вход (MSC4108) | Не реализован | Нет поддержки в SDK; опция не показывается, чтобы не обещать недоступное. |

Deep link: Android-манифест принимает `matrixtalk://sso` (intent-filter),
`MainActivity` кладёт URI в `SsoCallbackBus`; Desktop разбирает первый аргумент.
`LoginViewModel` завершает вход и открывает домашний экран.

Тесты: `shared/src/commonTest/.../AuthUiaTest.kt` проверяет разбор UIA-ответа,
выбор flow, сборку `auth`-объекта, SSO redirect/callback.

## Этап 3 — Звонки

### 1. Демонстрация экрана на Android

Реализовано для групповых звонков (LiveKit):

- `rememberScreenSharePermission()` (expect/actual в `platform`) запрашивает системный диалог
  MediaProjection; `ScreenCapturePermission` (androidMain) хранит согласие и отдаёт его один раз.
- `AndroidRtcPlatform.createScreenShareTrack` создаёт `ScreenCapturerAndroid` с видеотреком
  (`isScreencast = true`); остановка захвата завершает и MediaProjection.
- `GroupCallService` работает с типом `mediaProjection` (разрешение
  `FOREGROUND_SERVICE_MEDIA_PROJECTION`), поэтому Android 14+ разрешает захват.
- Шаринг останавливается при сворачивании приложения (`GroupCallScreen`, Lifecycle ON_STOP)
  и при завершении звонка (`LiveKitRoom.close` освобождает трек).

Личные 1:1 звонки на Android:

- Меню чата «Демонстрация экрана» сначала запрашивает согласие MediaProjection
  (`rememberScreenSharePermission()`), затем запускает `CallScreenShareService`
  (foreground service типа `mediaProjection`) и разрешения только на микрофон.
- `AndroidWebRtcEngine.startCall(..., screenShareSourceId != null)` забирает согласие
  `ScreenCapturePermission.consume()`, создаёт `ScreenCapturerAndroid` с
  `factory.createVideoSource(true)` (`isScreencast`) и добавляет видео-трек в
  `PeerConnection` вместо камеры.
- `CallSession.hasScreenShare` помечает такой звонок; UI не зеркалит превью экрана и
  скрывает кнопки камеры/смены камеры. Завершение звонка освобождает захват и
  останавливает foreground-сервис.

### 2. MSC4354 sticky events

Реализовано:

- `StickyMembership` и `StickyMemberMap` (эфемерная карта из addendum MSC4354): побеждает
  событие с наибольшим `origin_server_ts + duration`, при равенстве — больший event id;
  истёкшие отбрасываются; `unsigned.msc4354_sticky_duration_ttl_ms` приоритетнее собственной
  длительности.
- Отправка/обновление `m.rtc.member` с `?org.matrix.msc4354.sticky_duration_ms=3600000`,
  очистка — leave-событие с тем же `sticky_key` (редакция не рекомендуется самим MSC).
- Delayed leave (MSC4140 + MSC4354) и его перезапуск; поддержка сервера проверяется по
  `GET /versions` (`org.matrix.msc4354`) — иначе query-параметр был бы проигнорирован и события
  копились бы вечно.
- Чтение `m.rtc.member` из таймлайна (для этого зарегистрирован типизированный контент) и
  слияние с legacy-членством по устройству.
- В зашифрованных комнатах sticky-контент уходит только зашифрованным через
  `RoomEventEncryptionService`.

Ограничения:

- Trixnity 4.9.2 не отдаёт секцию `msc4354_sticky` из /sync: sticky-события вне таймлайна
  не видны; sticky-объект не входит в модель события, поэтому для входящих принимается
  рекомендуемый срок жизни 1 час.
- Слот `m.rtc.slot` и `m.rtc.member` живут рядом с legacy state event; старые клиенты
  по-прежнему видят legacy-членство.

### 3. E2EE медиа групповых звонков (готово)

Реализовано:

- `call/e2ee/MediaKeys.kt`: `Hkdf` (RFC 5869, SHA-256), `MediaKeyDerivation` (соль
  `LKFrameEncryptionKey`, 128 нулевых байт info, ключ 128 бит, keyring 256) и
  `MediaKeyring` — параметры MSC4143/4195;
- `call/e2ee/LiveKitFrame` (в `MediaKeys.kt`) — кадровый формат LiveKit:
  `незашифрованный заголовок | AES-GCM | IV (12) | длина IV | индекс ключа`, IV =
  `ssrc | timestamp | timestamp - счётчик`, заголовок аутентифицирован как AAD;
- `call/e2ee/RtcEncryptionKeyMessage` — to-device сообщение `m.rtc.encryption_key` и
  нестабильное `io.element.call.encryption_keys` с legacy-полями `member`/`claimed_device_id`;
- `call/e2ee/TrixnityRtcKeyTransport` — раздача и приём медиаключей только
  Olm-шифрованными (`OlmEncryptionService.encryptOlm` + `OlmDecrypter.subscribe`),
  ключ в открытом виде не принимается;
- `call/e2ee/RtcMediaKeyCoordinator` — жизненный цикл ключей: свой ключ на входе,
  ротация при выходе участника и при входе участника в ключ старше 10 с, проверка
  `room_id`/`member_id`/`claimed_device_id`/пользователя отправителя, буфер ключей,
  чьё членство ещё неизвестно, публикация ключей под всеми идентичностями участника
  (`user:device` и sha256 по MSC4195);
- `call/livekit/*` — медиаключи доходят до медиа-слоя: `LiveKitRoom.setMediaKeys` →
  `LiveKitEngine` → `RtcPeerConnection` (на Android и Desktop);
- Android: нативный `org.webrtc.FrameCryptor` (AES-GCM) с `FrameCryptorKeyProvider`,
  которому ключи отдаются в исходном виде, а вывод кадрового ключа делает нативный код
  через HKDF-SHA256 (тот же, что у LiveKit);
- Desktop: собственный `RTCEncodedFrameTransformer` поверх `LiveKitFrame` (в
  webrtc-java нативных примитивов шифрования кадров нет);
- тесты: векторы RFC 5869, векторы вывода ключа и кадра из JavaScript-SDK LiveKit,
  keyring, обмен ключами, кадры, base64, жизненный цикл ключей.

Замечания по транспорту:

- В сборке Stream WebRTC 1.3.10 фабрика `FrameCryptorFactory` не принимает алгоритм
  вывода ключа, а нативный код умеет только PBKDF2 — с ней медиа не читалось бы
  Element Call (JS-SDK LiveKit выводит ключ через HKDF). Поэтому Android переведён на
  сборку `io.github.webrtc-sdk:android` (тот же пакет `org.webrtc`, тот же API), где
  есть `FrameCryptorKeyDerivationAlgorithm.HKDF` и размер ключа.
- Формат кадра совпадает с LiveKit (проверено по векторам JavaScript-SDK), поэтому
  медиа читается Element Call и наоборот.

## Боты (application services)

Реализовано:

- `data/model/BotRules.kt` — `BotRule` (считать ботом, скрывать сообщения, бейдж, команды) и
  `BotRules` аккаунта; правило бота важнее эвристики Element («bot» в имени);
- `AccountPreferencesStore` — правила хранятся вместе с настройками аккаунта
  (`accounts/<id>/settings.json`), как и остальные предпочтения;
- `MatrixRepository.botRules` / `knownBots` / `saveBotRules` — правила и список ботов; боты
  мостов находятся по состоянию `m.bridge` комнат, остальные добавляются по Matrix ID;
- `ui/bots/BotsScreen.kt` — экран «Боты» (меню аккаунта): общий переключатель сообщений,
  правила каждого бота, добавление и удаление бота;
- чат — сообщения заглушённых ботов не показываются, но видно их количество и их можно открыть;
  бейдж «БОТ» ставится по правилу;
- команды бота (`!tg`, `!discord`) подставляются в поле ввода, а в настройках комнаты-моста
  отправляются боту одной кнопкой;
- `AuthRepository.loginAsApplicationService` — вход как бот: `m.login.application_service` с
  токеном application service в заголовке `Authorization` (так сервер и узнаёт сервис),
  затем обычный вход по выданному токену — у бота своя сессия и свой аккаунт.

- `call/bots/BotService.kt` — локальный Matrix API бота: клиент сам работает ботом и отдаёт
  наружу (на 127.0.0.1) часть client-server API — `whoami`, `joined_rooms`, список комнат,
  сообщения комнаты, отправку сообщения и упрощённый `sync` (курсор — метка времени
  последнего события). Каждый запрос требует токен из настроек, сервер не слышен вне
  loopback; программа бота говорит с клиентом, а не с homeserver, и учётные данные бота
  не покидают устройство.

Не реализовано:

- протокол application service на стороне homeserver (`/_matrix/app/v1/transactions`):
  homeserver не пушит события в клиент, программа бота забирает их опросом локального
  `sync`;
- бот не создаёт комнаты и не отвечает на приглашения сам: это делает клиент.

## Этап 4 — Контент и экосистема

### 1. URL-превью (готово)

- Запрос через `GET /_matrix/client/v1/media/preview_url` активным `MatrixClient`:
  ссылка никогда не открывается напрямую, только через homeserver.
- Кэш в `MatrixRepositoryImpl` (`ConcurrentHashMap`, до 128 записей): прокрутка ленты
  не повторяет запросы.
- Приватность: настройка «Предпросмотр ссылок» в настройках, по умолчанию
  **выключена** (`SessionStore.urlPreviewsEnabled`). Пока она выключена, ни одна ссылка
  не покидает устройство.
- Карточка в ленте (`UrlPreviewCard`): картинка (mxc через `MatrixMedia` или https),
  заголовок, описание, сайт; показывается для первого http(s)-URL текстового сообщения.
- Тесты: `UrlPreviewTest` (поиск ссылок, разбор OpenGraph, пустые ответы).

### 2. Matrix Widgets (Android — встроенный WebView, Desktop — браузер)

- Ядро `data/widget/Widgets.kt`: чтение `m.widgets`/`im.vector.modular.widgets`,
  widget URL с параметрами MSC1236 (`widgetId`, `parentUrl`, `room_id`, `userId`,
  `deviceId`, `baseUrl`, `theme`, `language`), разбор/сборка postMessage-сообщений
  widget API и список поддерживаемых версий. `RoomWidgetsEventContent` и его
  сериализатор зарегистрированы в `customEventContentSerializerMappings`.
- Репозиторий: `getRoomWidgets(roomId)` читает `m.widgets`, при отсутствии —
  legacy `im.vector.modular.widgets`.
- UI: пункт «Виджеты» в меню чата (`FeatureFlag.WIDGETS`) открывает
  `WidgetScreen` со списком виджетов комнаты. Android загружает выбранный виджет
  в `WebView` (только HTTPS, JS-мост отвечает на `supported_api_versions` и
  `get_widget_config`); Desktop открывает URL в системном браузере (встроенный
  браузер требует JCEF, которого нет в офлайн-зависимостях).
- Тесты: `WidgetsTest` (разбор списка, сериализация account data, параметры URL,
  ответы на запросы).
- Ограничение: полный widget API Element не обещается; виджеты, требующие
  произвольного обмена через виджет-API (создание/изменение состояния комнаты и
  т. п.), поддерживаются частично.

### 3. Мультиаккаунтные ограничения (частично)

- Desktop: фоновый цикл синхронизирует все вошедшие аккаунты каждые 2 минуты и
  показывает уведомления в трее (с этапа 1); отдельного счётчика непрочитанных для
  неактивных аккаунтов нет.
- Android: входящие звонки обрабатываются только для активного аккаунта
  (`CallRepository` и Telecom-интеграция привязаны к активному клиенту). Маршрутизация
  звонков неактивных аккаунтов требует переработки push/VoIP-архитектуры и не
  реализована.
