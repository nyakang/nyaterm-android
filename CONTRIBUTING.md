# Contributing to NyaTerm Android

Thanks for contributing to NyaTerm Android.

## Development setup

Requirements:

- JDK 21
- Python 3.11+ for CI and release tooling
- Android SDK with API 37.0 / 37.2 and Build Tools 37.0.0
- Android Studio / command-line Android tooling capable of building the current AGP version

Useful commands:

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

See the [CI and release guide](docs/releasing.md) for the complete verification command, downloadable artifacts, and the tag-based release process.

## Contribution principles

- Prefer small, focused changes.
- Preserve existing module boundaries and data compatibility.
- Do not disable SSH host-key verification to simplify connection flows.
- Treat credentials, private keys, OTP data, Known Hosts and AI API keys as sensitive.
- Keep `.nya` import behavior compatible unless a migration is explicitly designed.
- For Compose changes, consider state ownership, recomposition, gestures and navigation transitions.
- For terminal changes, consider IME, selection, scrollback, resize and AndroidView lifecycle.
- For coroutine changes, consider cancellation, scope ownership and application/activity lifecycle.
- HyperOS-specific behavior must have capability checks and a safe fallback to standard Android behavior.

## Tests

Add or update focused unit tests when changing pure logic. Runtime-sensitive changes such as IME, terminal touch handling, blur, foreground services, SSH behavior or HyperOS hooks should also be verified on a suitable Android device when possible.

A pull request should not claim device verification unless it was actually performed.

## Third-party code

When adapting code from another project:

- verify its license is compatible;
- preserve required copyright / attribution notices;
- add or update `THIRD_PARTY_NOTICES.md` when appropriate;
- avoid copying product-specific business logic that NyaTerm does not need.

## Commit scope

Keep unrelated refactors out of feature/fix commits. Commit messages in this repository generally use a concise Conventional Commit-like form, for example:

```text
feat(files): add background transfer notifications
fix(terminal): preserve IME focus
refactor(ui): unify settings presentation
```

## Optional HyperOS Bridge

Maintain and report ROM/LSPosed adapter issues in [the Bridge repository](https://github.com/nyakang/nyaterm-hyperos-bridge).
Changes to app-emitted metadata must preserve the [notification protocol](docs/bridge-notification-protocol.md).
Coordinate breaking protocol changes with the adapter before changing the producer.
