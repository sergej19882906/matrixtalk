# Оценка: Simplified Sliding Sync поверх текущего клиента

> **Историческая оценка 4.x.** В pinned 5.13.1 модели Sliding Sync/MSC4186 также не найдены,
> но доказательства про injection надо сверять с текущим `MatrixClient.create`, а не с `loginWith/fromStore`.
> 4.22.7 — последняя inspected версия линии `net.folivo 4.x`, а не последняя Trixnity вообще.

Дата: 2026-12-24. Версия, использованная для этого аудита: Trixnity 4.9.2. Для проверки актуальности
дополнительно просмотрены исходники Trixnity 4.22.7 с Maven Central.

Это отдельная оценка: она не смешивается с фичами этапа 4 и ничего не меняет в коде.

## Короткий вывод

Добавить Simplified Sliding Sync (MSC4186) поверх Trixnity без форка SDK нельзя:
в SDK нет ни эндпоинта/моделей Sliding Sync, ни точки внедрения в sync-цикл.
Возможные пути - локальный патч/форк Trixnity, ожидание upstream или замена SDK
на matrix-rust-sdk - это отдельные архитектурные решения, а не фичи MatrixTalk.

## Что проверено

| Проверка | Результат |
|---|---|
| `trixnity-clientserverapi-model` 4.9.2 | Только `sync/Sync.kt` (GET /sync), классов Sliding Sync нет |
| `trixnity-clientserverapi-model` 4.22.7 (последняя) | То же: Sliding Sync отсутствует |
| `trixnity-clientserverapi-client` 4.9.2 | `SyncApiClient` - обёртка над GET /sync (`sync()`), цикл `start()`/`startOnce()` в `SyncApiClientImpl` |
| `trixnity-client` 4.22.7 | Упоминаний Sliding Sync нет |
| Точка инъекции | `MatrixClientServerApiClientImpl.sync` - `val`, создаётся в конструкторе; `MatrixClient.loginWith`/`fromStore` сами создают API-клиент |

## Почему «просто добавить» не получится

1. **Нет модели ответа.** Sliding sync отвечает иначе: `lists`, `rooms`
   (`required_state`, `timeline` с лимитами, `name`/`unread_notifications`),
   `extensions` (`to_device`, `device_lists`, `e2ee`, `account_data`, `receipts`,
   `typing`). Модули Trixnity потребляют `Sync.Response` (`rooms.join` с
   `state`/`timeline`/`account_data`/`ephemeral`, `to_device`, `device_lists`).
   Нужен маппинг Sliding Sync → `Sync.Response`.
2. **Нет точки внедрения.** Sync-цикл принадлежит `SyncApiClientImpl` внутри
   `MatrixClient`; заменить его можно только форком или рефлексией.
3. **E2EE завязан на полноту sync.** `device_lists` и `to_device` обрабатываются
   клиентскими модулями при разборе `Sync.Response`. Потерять их при маппинге
   легко, а цена - неработающие ключи и расшифровка.
4. **Разная модель хранения.** Sliding sync - это серверный отбор комнат и
   состояния; стор Trixnity рассчитан на полный поток и сам решает, что хранить.
   Частичный поток рискует оставить «дыры» в состоянии комнат.

## Что можно сделать без замены SDK

- **Классический sync с фильтром** (`lazy_load_members`, лимит timeline) -
  уменьшает объём, но это не Sliding Sync.
- **Форк/патч Trixnity**: реализовать Sliding Sync клиент и маппинг в
  `Sync.Response`, затем поддерживать форк при обновлениях (сейчас проект на
  4.9.2). Потребуется покрыть `to_device`, `device_lists`, `account_data` и
  тесты на эквивалентность обычному sync.
- **Ждать upstream**: в 4.22.7 поддержки нет.

## Замена SDK (отдельное решение)

matrix-rust-sdk с биндингами:

- Android - официальные биндинги есть;
- Desktop JVM - официально нет, нужна собственная обвязка.

Плюсы: Sliding Sync, E2EE «из коробки», производительность.
Минусы: переписывание слоя данных, потеря текущих наработок (MatrixRTC/LiveKit,
кастомные события, локальная логика), смена модели хранения. Это отдельный
архитектурный проект, а не фича.

## Рекомендация

Не смешивать с этапом 4. Оставить классический sync; при желании снизить объём -
фильтры sync. Решение о форке Trixnity или переходе на matrix-rust-sdk принимать
отдельно, с отдельным планом миграции и критериями выхода.
