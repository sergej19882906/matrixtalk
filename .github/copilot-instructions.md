# Copilot instructions

## Build, test, and lint

This is a Kotlin Multiplatform project with three Gradle modules: `:shared` (common UI, data and domain code for Android and Desktop), `:app` (Android shell) and `:desktop-app` (Compose Desktop entry point). Use the Gradle wrapper from the repository root:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :shared:testDebugUnitTest
.\gradlew.bat :desktop-app:compileKotlinDesktop
.\gradlew.bat :shared:desktopTest
.\gradlew.bat :desktop-app:run
```

The equivalent Linux/macOS commands use `./gradlew`. Run a single JVM test with its fully qualified class name:

```powershell
.\gradlew.bat :shared:desktopTest --tests "com.matrix.messenger.i18n.LocalizationTest"
```

Tests live in `shared/src/commonTest` (run by both `:shared:testDebugUnitTest` and `:shared:desktopTest`) and `shared/src/desktopTest` (JVM-only). There are no `app/src/test` or `app/src/androidTest` source sets.

Python checks used by CI and the release workflow:

```powershell
python -I -m unittest discover -s scripts -p 'test_*.py'
python -I scripts/validate_workflows.py .github/workflows
python -I -m unittest discover -s docker/tests -p 'test_*.py'
python -I scripts/release_metadata.py check --root .
```

ktlint is opt-in via `-Pktlint` and runs in advisory mode (reports are uploaded as artifacts, findings do not fail the build):

```powershell
.\gradlew.bat ktlintCheck -Pktlint --no-configuration-cache
```

CI (`.github/workflows/ci.yml`) runs release metadata and Python validation, builds the Android debug APK plus `:shared:testDebugUnitTest`, compiles Desktop and runs `:shared:desktopTest` plus a packaged-app smoke test, and validates `docker-compose.bridges.yml` (with and without `docker-compose.arm64.yml`) using `docker compose config`.

## Architecture

- `:shared/src/commonMain` contains the cross-platform app: models, repositories, ViewModels, Compose Multiplatform screens, navigation (`ui/navigation/AppNavigation.kt`, `Screen.kt`), Koin wiring (`di/SharedModule.kt`, exporting `sharedModule`), localization (`i18n/`: `AppStrings` with Russian, English and Belarusian dictionaries plus `LocalizationRuntime`) and feature flags.
- `MatrixRepository` / `MatrixRepositoryImpl` is the app-facing Matrix contract, backed by Trixnity 5.13.1-SNAPSHOT with vodozemac and Room persistence per account (`accounts/<id>/store/trixnity.db`); session/account metadata lives in `SessionStore`/`AccountRegistry`/`AccountStorage`. Keep SDK types behind repository interfaces.
- `:app` is the Android shell: `MatrixMessengerApp` starts Koin with `sharedModule`, configures WorkManager and installs the crash logger; `ui/MainActivity` hosts Compose and navigation; call activities (`CallActivity`, `IncomingCallActivity`), `service/CallService`, notification/push receivers (`receiver/`, `push/`) and telecom integration live here. The manifest disables the default WorkManager initializer because `MatrixMessengerApp` implements `Configuration.Provider`.
- `:desktop-app/src/desktopMain/kotlin/com/matrix/messenger/Main.kt` is the Desktop entry point (Compose `Window`/`Tray`, deep-link arguments, notifications) and also starts Koin with `sharedModule`. Packaging uses Compose Desktop (`packageMsi`, `packageDeb`, `packageDmg`, `createDistributable`).
- Platform differences use Kotlin `expect`/`actual`: shared declarations are in `shared/src/commonMain/kotlin/com/matrix/messenger/platform/Platform.kt`, implementations in `shared/src/androidMain` and `shared/src/desktopMain`.
- Screen state follows the existing MVVM pattern: immutable state in `StateFlow`, one-off actions via `UiEvent`/channels, ViewModels resolved through Koin (`viewModelOf`, `koinInject`/`koinViewModel`). There is no Hilt.
- Calls span `CallRepository`/`CallState` and `GroupCallRepository`, shared call UI/ViewModels (`ui/call/`), MatrixRTC/LiveKit/Element Call protocol code (`call/`), and platform WebRTC engines in `androidMain`/`desktopMain` (plus `CallService`/call activities on Android). Changes to call lifecycle or permissions may need coordinated updates across these layers.
- Bridges are server-side services, not client connections. The in-app catalog (`ui/bridges/BridgesScreen.kt`) lists 12 networks, 8 of which have published Docker images; server setup and configuration are documented in `docs/bridges.md` and defined in `docker-compose.bridges.yml`, `docker-compose.arm64.yml` and `docker/`. Validate Compose files as in `.github/workflows/ci.yml` (`validate-compose`).

## Repository conventions

- Keep shared code in `commonMain`; add platform code to `androidMain`/`desktopMain` through `expect`/`actual`. Keep Android-only components (activities, services, receivers, manifest entries) in `:app` and Windows/Linux/macOS shell code in `:desktop-app`.
- Follow the existing feature layout under `shared/src/commonMain/kotlin/com/matrix/messenger/ui/<feature>`; pass dependencies through constructors and wire them in `SharedModule.kt`.
- All user-visible strings go through `AppStrings`/`rememberAppStrings()`. When adding a key, update `i18n/Localization.kt` and all three dictionaries (`RuStrings.kt`, `EnStrings.kt`, `ByStrings.kt`); the compiler enforces parity.
- Keep `app/src/main/AndroidManifest.xml` aligned with declared activities, services, receivers and permissions.
- Never commit `.env`, `local.properties`, keystores, credentials, generated server config, or `.zcode` plan files.
- Version is defined once in root `gradle.properties` (`releaseVersion`, `androidVersionCode`); do not hardcode version numbers elsewhere. A release adds a `## X.Y.Z` section to `RELEASE_NOTES.md`, updates README examples, passes `.\gradlew.bat verifyReleaseMetadata -PreleaseTag=vX.Y.Z`, then tags `vX.Y.Z` and pushes `main` plus the tag. `.github/workflows/release.yml` builds the Android APK and Desktop MSI/DEB/DMG on tag push (or manual dispatch); `linux-appimage.yml` attaches the AppImage after publication; `docker.yml` publishes server and bridge images to GHCR.
- Dependency updates are pinned by `.github/dependabot.yml`. Upgrades parked there (Kotlin 2.2+/Compose 1.8+, Trixnity 4.10+, Koin 4.1+, navigation 2.9+, AGP 8.12+, Gradle 9.4+, KSP 2.1+, ktor 3.x, etc.) need a coordinated toolchain migration; do not remove ignore rules without migrating and verifying CI.
