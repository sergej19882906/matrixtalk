# iosApp

Фаза 0 iOS-порта (см. `docs/IOS-PORT-PLAN.md`): пустое SwiftUI-приложение.
Compose UI придёт сюда на фазе 2, когда у `shared` появятся iOS-таргеты.

## Что нужно

- macOS с Xcode 16+;
- [XcodeGen](https://github.com/yonaskolb/XcodeGen) (`brew install xcodegen`):
  `MatrixTalk.xcodeproj` не хранится в репозитории, он генерируется из `project.yml`;
- Apple Developer Program для запуска на устройстве и TestFlight
  (симулятор работает и без аккаунта).

## Сборка на macOS

```bash
cd iosApp
xcodegen generate
open MatrixTalk.xcodeproj
# или из терминала:
xcodebuild -project MatrixTalk.xcodeproj -scheme MatrixTalk \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

Для запуска на устройстве: выбрать Team в Signing & Capabilities
(`CODE_SIGN_STYLE: Automatic`), после чего Xcode создаст provisioning profile.

## Сборка на GitHub

`.github/workflows/ios.yml` собирает приложение на `macos-15` при изменениях в
`iosApp/**` и вручную (`workflow_dispatch`): `xcodegen` + `xcodebuild` для
симулятора без подписи. Подписанная сборка и TestFlight - отдельный шаг, нужны
секреты (`IOS_CERTIFICATE_BASE64`, `IOS_CERTIFICATE_PASSWORD`,
`IOS_PROVISIONING_PROFILE_BASE64`, `APPSTORE_API_KEY_ID`, `APPSTORE_API_ISSUER_ID`,
`APPSTORE_API_PRIVATE_KEY`).

## Сертификаты (делает владелец Apple-аккаунта)

1. Apple Developer Program.
2. App ID `com.matrix.messenger.ios` с entitlements по фазам
   (Push Notifications, Background Modes, VoIP - позже).
3. Сертификат распределения (`.p12` + пароль) и provisioning profile.
4. Секреты в GitHub - по списку выше.

Ни сертификаты, ни приватные ключи в репозиторий не попадают.
