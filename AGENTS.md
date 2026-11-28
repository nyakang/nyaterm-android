# Repository Guidelines

## Project Structure & Module Organization

NyaTerm is an Android SSH/SFTP client built with Kotlin and Jetpack Compose.

- `app/src/main/java/com/nyakang/nyaterm/`: application code; `core/` contains domain logic and `ui/` contains presentation code.
- `app/src/main/res/` and `app/src/main/assets/`: localized strings, drawables, fonts, editor grammars, and licenses.
- `app/src/test/`: JVM tests and backup fixtures; `app/src/androidTest/`: device and Compose UI tests.
- Optional HyperOS Bridge is maintained separately in [nyaterm-hyperos-bridge](https://github.com/nyakang/nyaterm-hyperos-bridge); the notification contract is documented in `docs/bridge-notification-protocol.md`.
- `gradle/libs.versions.toml`: dependency catalog; `scripts/`: release and transfer tooling; `docs/`: workflow and release documentation.

## Build, Test, and Development Commands

Use JDK 21, Android SDK 37.0 / 37.2, and Build Tools 37.0.0. Configure `ANDROID_HOME` or `sdk.dir` in `local.properties`. Python tooling requires Python 3.11+.

- `./gradlew :app:compileDebugKotlin`: quick compilation check.
- `./gradlew :app:assembleDebug`: build the main application debug APK.
- `./gradlew :app:installDebug`: install on a connected Android 12+ device/emulator; launch NyaTerm from the launcher.
- `./gradlew :app:testDebugUnitTest`: run JVM tests.
- `./gradlew :app:lintDebug`: run Android Lint.
- `./gradlew :app:connectedDebugAndroidTest`: run instrumentation tests on a connected device/emulator.
- `python3 -m unittest discover -s scripts -p 'test_release.py'`: test release tooling.

See `docs/releasing.md` for full CI verification, including release builds and native-library packaging checks.

## Coding Style & Naming Conventions

Match surrounding Kotlin/Java code: four-space indentation, `PascalCase` types and composables, `camelCase` functions/properties, and `snake_case` Android resources. Retain trailing commas where used. Keep domain logic in `core/` and preserve module boundaries. Android Lint is configured; no dedicated formatter is configured.

## Testing Guidelines

Use JUnit 4 and coroutine test utilities for logic, and AndroidX/Compose testing for UI. Name classes `*Test` and methods descriptively, such as `parent_stopsAtRoot`. Add focused tests for logic changes; no numeric coverage threshold is configured. Verify IME, terminal gestures, SSH, services, and HyperOS behavior on suitable devices when possible. Report only verification actually performed.

## Commit & Pull Request Guidelines

Follow existing Conventional Commit-style subjects, e.g. `fix(terminal): preserve IME focus`. Keep changes focused. PRs should describe behavior changes, link relevant issues, list verification, and include screenshots for UI changes.

## Security & Compatibility

Never commit signing keys, credentials, or local configuration. Preserve SSH host-key verification and backup compatibility. HyperOS features require capability checks and standard Android fallbacks. Follow `CONTRIBUTING.md` and `SECURITY.md`.
