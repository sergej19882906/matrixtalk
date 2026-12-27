# План перехода: libolm → vodozemac и Realm → другое хранилище

**Статус:** план (код приложения этим документом не меняется).
**Дата:** 2026-12-27. **Версия приложения на момент плана:** 1.64.2 (`net.folivo:trixnity-client:4.9.2`).

Два пункта — про фундамент приложения, а не про отдельные функции:

1. **libolm объявлен устаревшим**, matrix-org рекомендует **vodozemac**. Для мессенджера с E2EE это
   самый важный пункт: мы строим шифрование на библиотеке, которую больше не поддерживают, и у пользователя
   нет оснований нам доверять.
2. **MongoDB прекратила поддержку Realm SDK.** Trixnity удалил Realm-модуль в 4.12.0 («not actively
   maintained and does not work with current Kotlin versions») — то есть обновление SDK в любом случае
   уводит нас с Realm, даже если вопрос с крипто решать позже.

---

## 1. Что сейчас в проекте (проверено по коду)

| Слой | Сейчас | Где в проекте |
|------|--------|---------------|
| SDK | `net.folivo:trixnity-client:4.9.2` (последняя в `net.folivo` — 4.22.7 от 2025-11-07) | `shared/build.gradle.kts` |
| Крипто | libolm: `net.folivo:trixnity-olm` → `trixnity-olm-native` (нативные библиотеки, JNA) | транзитивно |
| Прямые вызовы olm-API | `OlmEncryptionService`, `OlmDecrypter` | `shared/src/commonMain/kotlin/com/matrix/messenger/call/e2ee/TrixnityRtcKeyTransport.kt` |
| Core-утилиты крипто | `SecureRandom`, `encryptAes256Ctr`, `decryptAes256Ctr`, `generatePbkdf2Sha512`, `hmacSha256` | `shared/src/commonMain/kotlin/com/matrix/messenger/data/crypto/RoomKeysExport.kt` |
| Хранилище | `net.folivo:trixnity-client-repository-realm:4.9.2` → `createRealmRepositoriesModule { directory(...) }`, каталог `accounts/<id>/realm` | `shared/src/{androidMain,desktopMain}/kotlin/com/matrix/messenger/platform/Platform.kt` |
| Фолбэк хранилища | `createInMemoryRepositoriesModule()` (приложение живёт без персистентности) | там же |
| Создание клиента | `MatrixClient.fromStore(repositoriesModule, mediaStore, configuration { modulesFactory })` | `data/repository/Accounts.kt`, `data/repository/MatrixRepositoryImpl.kt` |
| Инструменты | Kotlin 2.1.21, Compose 1.7.3, Ktor 2.3.13 (локальный API бота), kotlinx-serialization 1.9.0, kotlinx-datetime 0.6.2 | `shared/build.gradle.kts` |

**Объём контакта с SDK:** 40 файлов, 272 строки `import net.folivo.*`; из них 105 импортов в одном
`MatrixRepositoryImpl.kt`. Остальное — точечные места:

- `MatrixClient.fromStore` — 3 вызова (чтение записи аккаунта при миграции, восстановление сессии, вход);
- `createRealmRepositoriesModule` / `createInMemoryRepositoriesModule` — по одному месту на платформу;
- `createDefaultTrixnityModules()` + `scope.koinModule` — сборка DI клиента;
- `AccountStore` (чтение аккаунта из хранилища), `InMemoryMediaStore`, модуль медиа;
- `DefaultEventContentSerializerMappings` и наши регистрации типов событий (`data/call`, `data/sticker`,
  `data/location`, `data/voice`, `data/emote`, `data/bridge`, `data/retention`) — переедут на новый пакет;
- верификация SAS, бэкап ключей, dehydrated-устройства — через API клиента.

**Хорошая новость:** прямой olm-API используется только в одном месте — `TrixnityRtcKeyTransport`, а за ним
уже есть наш интерфейс `RtcKeyTransport` (`call/e2ee/RtcKeyTransport.kt`). Смена драйвера крипто — это
подмена одной реализации интерфейса, а не правка всего приложения.

---

## 2. Что есть в апстриме (проверено в Maven Central и в CHANGELOG GitLab)

Проект Trixnity живёт в **GitLab** (`gitlab.com/trixnity/trixnity`), с 5.0.0 группа артефактов
поменялась: `net.folivo` → **`de.connect2x`**.

| Что нужно | Есть в апстриме | Версия в Central |
|-----------|-----------------|-----------------|
| Драйвер крипто (абстракция) | `de.connect2x:trixnity-crypto-driver` | 5.0.0 |
| Драйвер **vodozemac** | `de.connect2x:trixnity-crypto-driver-vodozemac`, `trixnity-client-cryptodriver-vodozemac` | 5.0.0 |
| Драйвер libolm (для отката) | `trixnity-crypto-driver-libolm`, `trixnity-client-cryptodriver-libolm` | 5.0.0 |
| Бинарники vodozemac | `trixnity-vodozemac`, `trixnity-vodozemac-binaries` (libvodozemac 0.1.3 → **0.2.0** в 5.11.1) | 5.0.0 |
| Хранилище AndroidX Room | `trixnity-client-repository-room` (в 5.10.0 — «Update from room to room3») | 5.0.0 |
| Хранилище SQLDelight | `trixnity-client-repository-exposed` (+ `de.connect2x:sqlitenity`) | 5.0.0 |
| Realm | **удалён** в 4.12.0 и в 5.0.0 | — |

Прочие изменения 5.x, которые затронут нас: новое API создания `MatrixClient`, новая `NotificationService`
в SDK (у нас своя — `MessageNotificationWorker`), переход с kotlin-logging на lognity, Ktor 3, Kotlin 2.3,
интерфейс миграций БД (`Migration`, регистрируемые в DI).

**Важное ограничение по версиям:** на Maven Central из 5.x опубликован **только 5.0.0** (2026-01-23).
В CHANGELOG GitLab уже 5.13.0 (с обновлением libvodozemac до 0.2.0), и снапшоты публикуются в
GitLab-репозиторий пакетов (`publishAllPublicationsToGitLabRepository`), а релизы — в Central.
Значит, есть развилка: ждать публикации 5.x в Central, подключить зеркало GitLab или зафиксироваться
на 5.0.0. **Решение принимается на этапе 0** (см. §5), потому что от него зависит и объём правок,
и то, получим ли мы libvodozemac 0.2.0.

---

## 3. Целевое состояние

- `de.connect2x:trixnity-client:5.x` + драйвер **vodozemac**; libolm из зависимостей уходит
  (до последнего релиза 5.x драйвер libolm остаётся в проекте как запасной вариант — см. §5, этап 3).
- Хранилище: AndroidX Room (Android) и/или exposed/SQLDelight (desktop) — выбор в этапе 2;
  Realm-модуль остаётся **только** как зависимость для чтения старых данных на время миграции.
- Инструменты: Kotlin 2.3.x + Compose 1.9.x + Ktor 3.x. Это не отдельная «хотелка»: версия SDK
  тянет за собой Ktor 3 и Kotlin 2.3, а compose-плагин версионируется вместе с Kotlin, поэтому
  Compose 1.7.3 с плагином 2.3 не собирается. Значит, тулчейн — отдельный подэтап с собственным регрессионным
  прогоном (у нас 341 unit-тест и сборка Android/desktop).

---

## 4. Что переносить (миграция данных)

В одном Realm-файле на аккаунт лежит всё: `accounts/<id>/realm/*.realm`.

| Данные | Критичность | Комментарий |
|---------|-------------|--------------|
| **olm-аккаунт** (pickle) | критично | без него нет своих ключей; нужно понять, умеет ли vodozemac импортировать olm-pickle (см. §6) |
| **сессии megolm** (индексы и ключи) | критично | без них не читается история E2EE-комнат |
| device keys / one-time keys | критично | иначе не работает шифрование для собеседников |
| комнаты, участники, состояние | важно | без них чаты пустые до следующего sync (частично восстановится) |
| таймлайн | важно | история сообщений; часть восстановится при полном sync, но не вся |
| **outbox** (неотправленные) | важно | неотправленные сообщения пользователя не должны потеряться |
| состояние бэкапа ключей, verification | важно | иначе бэкап перезаписывается с нуля |
| notification state, черновики | не критично | восстановится |

Порядок миграции: **сначала экспорт из старого Realm** (отдельная зависимость, живёт только на время
миграции) → **импорт в новое хранилище** → проверка целостности (счётчики комнат/сессий/ключей, тестовое
чтение и отправка в E2EE-комнате) → переключение флага хранилища → удаление старого Realm **только после**
успешной проверки. Миграция обязана быть идемпотентной и возобновляемой после прерывания.

---

## 5. Этапы

Оценки — в человеко-днях, для одного разработчика, без учёта ревью и Releases.

### Этап 0. Разведка (1–2 дня)
> **Выполнено 2026-12-27 — отчёт в §9.** Проверены: инвентаризация контактов с SDK, импорт
> olm-pickle в vodozemac, выбор версии 5.x и таргетов, выбор хранилища. Решения и уточнённые
> оценки — в §9.3–§9.5.
- Инвентаризация всех точек контакта с SDK (список в §1) — он уже почти готов, нужно проверить по
  5.0.0 API.
- Проверить в vodozemac: импорт olm-аккаунта (pickle) и сессий; поведение при дегидратированном устройстве.
- Проверить в 5.x: что происходит с `AccountStore`, `NotificationService` (наша своя — пересекается ли),
  регистрацией custom event types, `EventContentSerializerMappings`.
- Решить вопрос версии 5.x (Central 5.0.0 vs GitLab-снапшоты) и вопрос KMP-целей: 5.x добавляет
  Kotlin/Wasm и iOS-таргеты, нам нужен только Android + desktop.
- **Критерий приёмки:** короткий прототип-отчёт в этом документе: что переносится без потерь,
  что требует ручного шага, какой драйвер и какое хранилище берём.

### Этап 1. Тулчейн и обновление SDK без смены крипто и хранилища (3–5 дней)
- Ветка `feat/sdk-5x`: Kotlin 2.3.x, Compose 1.9.x, Ktor 3.x, `de.connect2x:*:5.0.0`.
- Перенос 272 импортов (механическая правка `net.folivo` → `de.connect2x`, плюс переименования API).
- Адаптация: новое создание `MatrixClient`, новая `NotificationService` (либо отключаем, либо заменяем нашу),
  Ktor 3 в локальном API бота, изменения в `RoomKeyExport`/`RoomKeysExport.kt`, верификация, бэкап ключей.
- **Риски:** Material3/Compose-регрессии, изменения в `Timeline`/`RoomService`, поведение `outbox`.
- **Критерий приёмки:** приложение стартует, входит, показывает чаты, отправляет и принимает сообщения в
  обычной (не E2EE) комнате; все 341 unit-тест зелёные; сборка Android и desktop без ошибок.

### Этап 2. Хранилище: Realm → Room/exposed (5–10 дней)
- Выбрать хранилище: критерии — миграция существующих данных, KMP-цели (Android + JVM), размер APK,
  производительность на Android, лицензия и поддержка, наличие тестовых артефактов у апстрима.
- Подключить новое хранилище **параллельно** со старым (флаг + два каталога).
- Миграция данных по §4: экспорт из Realm → импорт в новое хранилище → проверка → переключение.
- Оставить Realm-зависимость только до окончания миграции; удалить её отдельным коммитом.
- **Риски:** неполный перенос outbox/сессий; «тихий» сбой истории.
- **Критерий приёмки:** на реальном устройстве с непустой историей после обновления приложения: чаты,
  история сообщений, E2EE-комнаты и бэкап ключей работают; откат на старый Realm возможен.

### Этап 3. Крипто: libolm → vodozemac (5–8 дней)
- Подключить `trixnity-client-cryptodriver-vodozemac` + бинарники vodozemac (Android и desktop-таргеты),
  убрать libolm из зависимостей (драйвер libolm оставить в проекте только как временный откат).
- Переписать `TrixnityRtcKeyTransport` под интерфейс `RtcKeyTransport` (он у нас уже есть) на API драйвера;
  проверить, что ключи групповых звонков (MSC4143) шифруются и принимаются так же, как раньше.
- Миграция крипто-состояния: olm-аккаунт и сессии (см. §6) — либо импорт через vodozemac, либо безопасный
  сброс сессий с сохранением ключей (требует проверки совместимости с Element!).
- **Риски:** потеря доступа к старой переписке; несовместимость с клиентами на libolm (протокол не меняется,
  но проверить обязательно).
- **Критерий приёмки:** чтение и отправка в E2EE-комнатах, пересылка ключей, проверка SAS, бэкап ключей,
  дегидратация устройств, реакции и правки, групповые звонки — на matrix.org **и** на своём Synapse,
  вторым клиентом — Element (не Trixnity!).

### Этап 4. Проверка и выпуск (2–4 дня)
- Тест-план: matrix.org + Synapse + Element X как второй клиент; сценарии из §3 этапа 3.
- Метрики до/после: время старта, размер APK, время синка, размер базы, потребление памяти.
- Релиз: 1.65.0 с флагом «новая крипто/новое хранилище» и **возможностью отката**; через релиз —
  включение по умолчанию и удаление старого кода.

### Этап 5. Уборка (1–2 дня)
- Удалить Realm-зависимость и код миграции, мёртвые обёртки, старые импорты.
- Обновить документацию (README, этот план) и примечания к релизу.

---

## 6. Открытые вопросы (проверить на этапах 0–3)

> Пункты 1, 3 и 5 закрыты разведкой 2026-12-27 — см. §9.2 (импорт pickle), §9.3 (версия и таргеты),
> §9.4 (хранилище). Остальные перечислены ниже.

1. **Импорт olm-аккаунта в vodozemac.** Есть ли в vodozemac API импорта pickle/сессий? Если нет — нужен
   безопасный путь «потерять только сессии, но не ключи», и это надо согласовать с поведением Element.
2. **Совместимость с Element.** Element (libolm) и мы (vodozemac) должны читать друг друга: протокол
   не меняется, но проверять надо на реальных комнатах, а не только в своих тестах.
3. **Готовность vodozemac на Android.** 16 KB страниц памяти (Android 15/16) — на libolm это чинили в
   Trixnity 4.19.0; для vodozemac нужно проверить свои бинарники.
4. **Выбор хранилища** и миграция данных: Room или exposed/SQLDelight; у обоих есть нюансы с KMP-таргетами.
5. **Версия 5.x**: Central (5.0.0) или GitLab-зеркало (5.13.0 с libvodozemac 0.2.0).
6. **Наш собственный `NotificationService`**: в 5.x в SDK появился свой — не дублировать ли работу.

---

## 7. Риски и митигации

| Риск | Вероятность | Митигация |
|------|-------------|-----------|
| Потеря доступа к старой E2EE-истории при смене драйвера | средняя | этап 0 (проверка импорта), безопасный сброс сессий, бэкап базы перед обновлением, флаг отката |
| Неполный перенос данных при смене хранилища | средняя | сверка счётчиков, тест чтения/отправки, идемпотентная миграция, удаление Realm только после проверки |
| Сломанная сборка из-за Kotlin/Compose/Ktor | высокая | этап 1 отдельным коммитом и отдельным регрессионным прогоном (341 тест, Android + desktop) |
| Несовместимость с Element | низкая | проверка в тест-плане этапа 4, вторым клиентом — Element |
| Рост APK/времени старта | средняя | замер до/после (этап 4), при необходимости — отдельные бинарники vodozemac по ABI |
| Опоздание публикации 5.x в Central | средняя | зеркало GitLab или фиксация на 5.0.0 (с проверкой libvodozemac 0.1.3 → 0.2.0) |

---

## 8. Что можно сделать уже сейчас, не дожидаясь миграции

1. **Не расширять поверхность olm-API.** Сейчас olm используется только за интерфейсом `RtcKeyTransport`
   — это уже готовая точка подмены. Нужно следить, чтобы новый код не импортировал
   `net.folivo.trixnity.crypto.olm.*` напрямую.
2. **Обновлять olm-бинарники, пока идёт миграция** (последняя версия с olm — Trixnity 4.22.7; там же
   обновлены бинарники под 16 KB страниц). Это не решает проблему устаревания, но закрывает известные
   дыры в платформе.
3. **Держать зависимости в одном месте.** Список `net.folivo:*` — в одном блоке `shared/build.gradle.kts`;
   при переезде на `de.connect2x` меняется один блок, а не 40 файлов.
4. **Не накапливать привязку к Realm.** Данные приложения (настройки, черновики, история звонков) уже
   лежат в JSON, а не в Realm, — это правильно: при смене хранилища они не пострадают.

---

## 9. Этап 0. Разведка — отчёт (2026-12-27)

Разведка выполнена без правок кода приложения. Ниже — проверенные факты и принятые решения.

### 9.1. Инвентаризация контактов с SDK

| Модуль SDK | Импортов | Что берём |
|------------|---------|-----------|
| `net.folivo.trixnity.core` | 177 | классы содержимого событий (`NameEventContent`, `PowerLevelsEventContent`, `EncryptedFile`, `MessageEventContent`…), API сериализации (`DefaultEventContentSerializerMappings`, `EventContentSerializerMapping`), модели (`EventId`, `UserId`, `RoomId`, `Membership`, `PushRule`…) |
| `net.folivo.trixnity.client` | 65 | `MatrixClient`, `fromStore`, `AccountStore`, `KeyStore`, `KeyService`, `KeyBackupService`, `VerificationService`, `UserService`, `Room`, `TimelineEvent`, `OlmCryptoStore`, `InMemoryMediaStore`, `createDefaultTrixnityModules`, DSL-хелперы (`room`, `encrypt`, `react`, `replace`, `reply`, `emote`) |
| `net.folivo.trixnity.clientserverapi` | 17 | модели запросов/ответов клиент-серверного API |
| `net.folivo.trixnity.crypto` | 13 | **olm-API**: `OlmEncryptionService`, `OlmDecrypter`, `OlmInboundGroupSession`; core-утилиты: `SecureRandom`, `StoredInboundMegolmSession`, `encryptAes256Ctr`, `decryptAes256Ctr`, `generatePbkdf2Sha512`, `hmacSha256`, `sha256` |
| `net.folivo.trixnity.utils` | 4 | утилиты |
| `net.folivo.trixnity.olm` | 1 | `import net.folivo.trixnity.olm.*` в `MatrixRepositoryImpl.kt:150` |

Итого **277 строк импортов в 40 файлах**; 105 из них — в одном `MatrixRepositoryImpl.kt`.

**Точки, где правка не механическая** (их 9, всё остальное — перенос пакета `net.folivo` → `de.connect2x`):

1. `MatrixClient.fromStore(...)` — 3 вызова: `Accounts.kt:344` (чтение записи аккаунта при миграции), `MatrixRepositoryImpl.kt:803` (восстановление сессии), `:1382` (вход). В 5.0.0 — «New API for creating a MatrixClient».
2. `createRealmRepositoriesModule { directory(...) }` и `createInMemoryRepositoriesModule()` — по одному месту в `androidMain` и `desktopMain` (`platform/Platform.kt`).
3. `createDefaultTrixnityModules()` + `scope.koinModule` — сборка DI клиента; в 5.x добавляется `Migration` (миграции БД, регистрируемые в DI) — это то, что нам нужно для этапа 2.
4. `AccountStore.getAccount()` — чтение аккаунта из хранилища.
5. `OlmCryptoStore` — хранилище крипто; в 5.x оно становится драйвер-специфичным.
6. **`OlmInboundGroupSession.unpickle(pickleKey, stored.pickled)`** (`MatrixRepositoryImpl.kt:2870`) — чтение сохранённых входящих megolm-сессий.
7. **`OlmInboundGroupSession.import(sessionKey)`** (`:2895`) — импорт megolm-сессии из экспортированного ключа.
8. `OlmEncryptionService` / `OlmDecrypter` — `call/e2ee/TrixnityRtcKeyTransport.kt:21,24` (ключи групповых звонков, MSC4143).
9. `Room`/`TimelineEvent`/`getState`/… — чтение таймлайна и состояния комнат (5.x переходит на `room3`).

**Хорошая новость:** olm-API используется только в двух местах, и оба уже за нашими интерфейсами
(`RtcKeyTransport` — для ключей звонков; `MatrixRepositoryImpl` — для сессий). Прямого
«просочивания» olm в UI нет.

### 9.2. Импорт olm-pickle и сессий в vodozemac — главный результат разведки

**На стороне Rust-библиотеки всё есть:**

- `vodozemac::olm::Account::from_libolm_pickle()` — появился в **0.11.0** (2026-09-11): принимает
  pickle-аккаунт libolm и восстанавливает ключи (в CHANGELOG vodozemac 0.11.0 — починка счётчика
  one-time-ключей именно в этом методе).
- `InboundGroupSession` умеет распаковывать **libolm-pickle мегалм-сессий** (vodozemac 0.3.0, «Allow
  GroupSessions to be unpickled from libolm pickles»).
- `src/utilities/libolm_compat.rs` — модуль `unpickle_libolm(pickle, pickle_key, pickle_version)`:
  расшифровка и разбор libolm-pickle (за feature-флагом `libolm-compat`).
- Актуальная версия библиотеки — **0.12.0** (2026-12-02); Trixnity 5.11.1 использует биндинг
  `libvodozemac 0.2.0`.

**На стороне опубликованного Kotlin-биндинга — этого НЕТ.** Публичный API `trixnity-vodozemac`
(проверено по klib-дампу `trixnity-vodozemac/api/trixnity-vodozemac.klib.api`):

| Класс | Есть | Нет (а нужно нам) |
|-------|------|------------------|
| `Account` | `pickle()`, `createInboundSession()`, `createOutboundSession()`, `dehydratedDevice()`, `sign()`, `generateOneTimeKeys()`, `markKeysAsPublished()`, `identityKeys`, `oneTimeKeys`, `fallbackKey` | **`fromLibolmPickle()` / `fromPickle()`** — нет |
| `Session` (olm) | `pickle()`, `createOutboundSession()`, `sign()` | **`fromPickle()`** — нет |
| `InboundGroupSession` | `pickle()`, `unpickle` нет, `decrypt()`, `exportAt()`, `advanceTo()`, `merge()`, `compare()` | **`unpickle()` и `import()`** — нет |
| `PickleKey`, `ExportedSessionKey`, `SessionKey`, `GroupSession`, `SasBytes`, ключи curve/ed25519 | есть | — |

**Следствие (важно для продукта):** переключение драйвера на vodozemac **опубликованными**
средствами = **новое устройство** у пользователя:
- нельзя импортировать olm-аккаунт → меняются ed25519/curve25519-ключи → сервер видит новое устройство →
  нужна повторная верификация (SAS) и новая идентичность в комнатах;
- нельзя распаковать сохранённые входящие megolm-сессии → история E2EE-комнат недоступна сразу.

**Что спасает историю:** **бэкап ключей** (`m.megolm_backup`) — у нас он есть (своя реализация
экспорта в `data/crypto/RoomKeysExport.kt`, свой бэкап на стороне сервера). После смены идентичности
сессии восстанавливаются из бэкапа, а не пересылаются заново. Это обязательный сценарий этапа 3
(и он же объясняет пользователю, что происходит).

**Варианты, как снять блокер (в порядке предпочтения):**

1. **Апстрим (правильный путь).** Попросить maintainers Trixnity (и/или vodozemac) выставить в биндинг
   `from_libolm_pickle` / `unpickle` / `import` — в Rust они уже есть, нужен только uniffi-экспорт.
   Задача — в апстрим, не у нас; наш код при этом не меняется.
2. **Собственный шим.** Собрать маленький uniffi/Rust-модуль с этими тремя функциями (libvodozemac уже
   собран как зависимость Trixnity — нужен только свой слой). Оценка: 2–4 дня + своя сборка нативных
   библиотек под Android/desktop → **отклоняем**: это своя крипто-зависимость, которую придётся
   поддерживать.
3. **Принять «новое устройство».** Переключаем драйвер без импорта; историю поднимаем из бэкапа ключей,
   предупреждаем пользователя и просим пере-верифицироваться. Реализуемо на текущих биндингах.

**Рекомендация:** идти по варианту 1, а до его появления — вариант 3 как «рабочий, но с потерей
идентичности». Вариант 2 не берём.

### 9.3. Версия 5.x и KMP-таргеты — решение

**Доступность версий:**

| Источник | Что доступно |
|----------|--------------|
| Maven Central (`de.connect2x`) | **только 5.0.0** (2026-01-23) — `trixnity-client`, `trixnity-crypto-driver-vodozemac`, `trixnity-client-cryptodriver-vodozemac`, `trixnity-client-repository-room`, `trixnity-client-repository-exposed`, `trixnity-vodozemac` + бинарники |
| GitLab (`gitlab.com/connect2x/trixnity/trixnity`) | main = **5.13.0** (CHANGELOG), снапшоты — в репозитории пакетов GitLab (`publishAllPublicationsToGitLabRepository`), релизы — в Central |
| `net.folivo` (старая группа) | до 4.22.7 (2025-11-07) — последняя с libolm |

**Решение по версии:** **фиксируемся на 5.0.0 из Central** (Kotlin 2.2.21, Koin 4.1.1, lognity 1.2.1,
androidx.room 2.8.4) и **подписываемся на публикацию 5.x в Central** (она идёт автоматически по
тегу). Зеркало GitLab не подключаем: оно сделает сборку невоспроизводимой. Если в 5.x-релизе
появится поддержка импорта pickle (п. 9.2) — обновляемся и берём вариант 1.

**Таргеты (наши нужны: Android + desktop JVM):**

| Модуль | Цели |
|--------|-------|
| `trixnity-client` 5.0.0 | common + jvm + android + ios + js + wasm |
| `trixnity-vodozemac` (API) | **только android + jvm** — ровно наши два таргета; **iOS-таргетов нет** |
| `trixnity-libolm` | android, jvm, ios, js, linux, macos, mingw — iOS есть |
| `trixnity-client-repository-room` | common + **android** + **jvm** + ios + linux/macos native |
| `trixnity-client-repository-exposed` | **только jvm** (SQLDelight/`sqlitenity`) |

**Следствие для плана iOS** (`docs/IOS-PORT-PLAN.md`): iOS-версия **не может** перейти на vodozemac —
биндинга под iOS нет. Для iOS остаётся libolm до тех пор, пока биндинг не получит iOS-таргет. Это
следствие надо внести в план iOS-порта.

**Тулчейн (следствие версии SDK):** 5.0.0 требует **Kotlin 2.2.21** (у нас 2.1.21) и **Koin 4.1.1**
(у нас 4.0.4). Compose-плагин версионируется вместе с Kotlin, поэтому Compose придётся поднять
(сейчас 1.7.3; coil 3.1.0 у нас закреплён именно потому, что coil 3.2+ требует Compose 1.8).
**Решение:** тулчейн — отдельный подэтап 1a (Kotlin 2.2.21 + Compose 1.9.x + Ktor 3.x + Koin 4.1.1),
с обязательным регрессионным прогоном (341 unit-тест + сборка Android и desktop).

### 9.4. Хранилище — решение

Выбираем **AndroidX Room (`trixnity-client-repository-room`) для обеих платформ**: модуль имеет
jvm- и android-варианты, то есть один код магазина и **один путь миграции** для Android и desktop.
`exposed` (SQLDelight) — только jvm, то есть только desktop; два разных магазина = две миграции,
лишняя работа.

Дополнительно: в 5.0.0 появился интерфейс `Migration` с регистрацией миграций в DI — наш этап 2
может использовать его для переноса данных на уровне SDK (а не вручную через «экспорт из Realm»).
Это нужно проверить в пилоте: умеет ли `Migration` переносить произвольные данные (olm-аккаунт,
сессии, outbox) или только схему.

### 9.5. Что изменилось в плане после разведки

| Было в плане | Стало |
|---------------|--------|
| «проверить импорт pickle в vodozemac» | **Проверено:** в Rust есть (`Account::from_libolm_pickle`, `unpickle` мегалм-сессий), в опубликованном Kotlin-биндинге — **нет**. Блокер внешний, снимается апстримом |
| «выбрать версию 5.x» | **5.0.0 из Central**; 5.x-релизы — по подписке; зеркало GitLab не используем |
| «выбрать KMP-таргеты» | Android + desktop JVM; **vodozemac не имеет iOS-таргета** → план iOS-порта надо править |
| «выбрать хранилище» | **AndroidX Room** для обеих платформ |
| отдельный этап «миграция данных» | миграцию делаем через `Migration` из 5.x, если он переносит нужные данные; иначе — экспорт из Realm |
| «5–8 дней на крипто» | **оценка растёт**: без импорта pickle это не «переключение драйвера», а «новая идентичность + восстановление из бэкапа» → 7–12 дней |
| — | новый пункт: **сверить с Element** (второй клиент) — обязателен в этапе 3 |

### 9.6. Открытые вопросы, которые остались (для этапа 1 и дальше)

1. Умеет ли `Migration` из 5.x переносить произвольные данные (olm-аккаунт, сессии, outbox) —
   проверить в пилоте этапа 1.
2. Какая версия Compose нужна для Kotlin 2.2.21 (проверить совместимость плагина) и когда можно
   поднять coil обратно до 3.3+ (нужен Compose 1.8+).
3. Меняется ли `AccountStore`/`KeyStore`/`OlmCryptoStore` в 5.x настолько, что наш код миграции
   аккаунта (`Accounts.kt`) придётся переписывать (а не только переименовать).
4. Что именно делает новая `NotificationService` SDK и не дублирует ли она нашу
   (`MessageNotificationWorker`) — если дублирует, часть нашей логики можно убрать.
5. Формат `m.room_key.withheld` и `excludeUntrustedDevices` (5.12.0) — нужно ли нам включать
   `excludeUntrustedDevices`, чтобы вести себя как Element.
