<p align="center">
  <img src="docs/images/nyaterm.svg" alt="NyaTerm" width="128" height="128">
</p>

<h1 align="center">NyaTerm Android</h1>

<p align="center">
  <em>/ˈnjaː tɜːrm/</em>
</p>

<p align="center">
  <strong>Bring your remote terminal workflow to Android.</strong><br>
  <a href="https://nyaterm.app"><strong>nyaterm.app</strong></a> ·
  <a href="https://github.com/nyakang/nyaterm"><strong>Desktop edition</strong></a>
</p>

<p align="center">
  SSH terminals · SFTP file management · Remote text editing · AI Agent<br>
  Built with Kotlin and Jetpack Compose, with native Miuix and Material 3 interfaces.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 12 and later">
  <img src="https://img.shields.io/badge/Status-Stable-22C55E?style=flat-square" alt="Stable">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin / Jetpack Compose">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-0EA5E9?style=flat-square" alt="Apache License 2.0"></a>
</p>

<p align="center">
  <strong>English</strong> · <a href="README.zh-CN.md">简体中文</a>
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#getting-started">Getting started</a> ·
  <a href="#building-from-source">Building from source</a> ·
  <a href="https://github.com/nyakang/nyaterm-android/issues">Report an issue</a>
</p>

---

## What is NyaTerm Android

NyaTerm Android is the native Android client for [NyaTerm](https://nyaterm.app). Connect to servers, inspect terminal output, transfer files, edit remote configuration, or let an Agent help troubleshoot problems, all from your phone.

> The current stable version is **0.1.1**, requiring **Android 12 / API 31 or later**. The Android and desktop editions do not yet have feature parity.

## Why NyaTerm Android

- **Remote work from your phone** — connect to hosts, use terminals, transfer files, and edit configuration in one app.
- **Terminal controls for touchscreens** — extra keys, text selection, multiple sessions, and customizable terminal appearance.
- **AI with session context** — explain output, analyze errors, and approve and run commands according to your execution policy.
- **Bring your desktop configuration** — import SSH hosts and authentication data from NyaTerm `.nya` backups.
- **Choose your native interface** — Miuix or Material 3, dynamic colors, and English and Chinese interfaces.

## Screenshots

<table>
  <tr>
    <th width="33%">Miuix · Host management</th>
    <th width="33%">Material 3 · Dark mode</th>
    <th width="33%">Agent · Models and execution policy</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/hosts-miuix-light.png" alt="Miuix light interface with host search, categories, and saved connections" width="300"></td>
    <td><img src="docs/screenshots/hosts-material-dark.png" alt="Material 3 dark interface with a host list and floating navigation bar" width="300"></td>
    <td><img src="docs/screenshots/agent-settings.png" alt="Agent settings for model providers, context length, and command approval policy" width="300"></td>
  </tr>
  <tr>
    <th>Quick commands · Categories and pins</th>
    <th>Agent · Start screen</th>
    <th>Settings · Appearance and terminal controls</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/quick-commands.png" alt="Quick-command library with search, categories, pinned commands, and backup import" width="300"></td>
    <td><img src="docs/screenshots/agent-welcome.png" alt="Agent start screen before connecting a terminal, with new conversation, history, and model settings controls" width="300"></td>
    <td><img src="docs/screenshots/settings-miuix.png" alt="Miuix settings for appearance, terminal, keyboard, security, quick commands, and Agent" width="300"></td>
  </tr>
</table>

## Features

### SSH terminals and host management

- **Native terminal** — powered by JSch and Termux Terminal Emulator, with terminal resizing, scrollback, text selection, and copy/paste.
- **Mobile input** — extra keys for Esc, Tab, Ctrl-C, and arrows, plus configurable fonts, text size, terminal colors, and haptic feedback.
- **Multiple sessions** — view and switch between active sessions, with a foreground service to maintain background connections.
- **Reconnect** — reconnect from an ended terminal or the session list using saved host settings, entering a password again when needed. A new shell is created and previous session output is retained.
- **Host management** — save SSH connections, browse by category, search hosts, and choose operating system or distribution icons.
- **Authentication management** — password, SSH private key, and OTP support, with centralized accounts, keys, and trusted host identities.

- **Productivity** — quick connect, scrollback snapshot search, a categorized quick-command library with desktop backup import, parameter and send previews, and accessible standard/compact extra keys.
- **Advanced SSH** — saved jump hosts, session-scoped local/remote forwarding, and optional automatic tmux attachment. Wide windows and separating folds support a session-list/terminal split view.

See [workflow controls and limits](docs/workflows.md) for entry points, backup scope, and persistence behavior.

### SFTP files and remote editing

Select an SSH session on the Files page to browse remote directories, create files and folders, rename, delete, upload, and download. Filter and sort the current directory, bookmark paths, or select multiple entries for confirmed deletion. Transfer tasks include a progress bar, average speed, estimated remaining time, cancellation, retry after failure, and foreground notifications.

Choose **Edit text** from a file's menu to edit remote configuration directly:

- UTF-8 text, with or without a BOM, up to **2 MiB**.
- Syntax highlighting for Shell, JSON, YAML, XML, and JavaScript; plain text for other files.
- Line numbers, find and replace, undo/redo, indentation, and word wrap.
- Automatically saved local drafts, recoverable offline through **Editor drafts** on the Files page.
- Explicit local-draft versus remote-save status, with a bounded line comparison when conflicts occur.
- Remote change detection before saving, with reload, save-as, or confirmed overwrite when a conflict occurs; symbolic links are read-only.

The editor prefers a temporary file in the same directory followed by atomic replacement. Direct overwrite requires confirmation when that approach is unavailable. See the [remote editor documentation](docs/remote-editor.md) for draft recovery and file attribute preservation limits. Regular file uploads refuse to overwrite existing files.

### AI Agent

The Agent uses terminal context from the selected SSH session to explain output, analyze errors, generate commands, and carry out multi-step tasks.

- **Custom models** — connect to an OpenAI-compatible Chat Completions API with your own base URL, model, and API key.
- **Streaming responses** — Markdown rendering, native tool calls, and a JSON compatibility protocol.
- **Session continuity** — open the current terminal in Agent and keep separate conversations and drafts for each session. Disconnected conversations remain readable and drafts editable. History stays in memory by default; optionally enable encrypted local history for process restart recovery. Restored proposals cannot execute, and a reconnected session starts a separate conversation.
- **Context review** — review outgoing terminal output and history before sending; explain selected output directly from the terminal selection menu.
- **Command approval** — distinguishes read-only, modifying, and dangerous commands, with separate handling for sensitive reads.
- **Execution policies** — strict, balanced, or permissive policies, with configurable automatic execution steps, terminal context, and conversation length.

Commands run through a separate SSH execution channel and use exit codes to determine results. On Unix hosts they follow the known working directory, but do not inherit temporary environment variables or virtual environments from the interactive terminal. When you use the Agent, the selected terminal context and conversation are sent to your configured model provider.

### Migrate from desktop

Import NyaTerm **`.nya` backups**, including Argon2id-encrypted GPUI backups and legacy Tauri / Dragonfly backups.

Restore SSH hosts, groups, account passwords, SSH keys, and OTP entries while preserving authentication source settings. Import quick commands separately from Settings → Quick commands, without restoring hosts or credentials; see [quick commands](docs/quick-commands.md). Unsupported connection types are skipped. Android can also export encrypted `.nyaa` backups. Imports now show a preview with merge, skip matching endpoints, or replace options. `.nyaa` is an Android format, not a desktop compatibility promise.

### Make it yours

- **Miuix / Material 3** interface styles.
- Light, dark, and system themes, plus AMOLED dark mode with Material styling.
- Monet dynamic colors, custom theme colors, and palettes.
- Optional floating navigation, blur, liquid glass, and predictive back gestures.
- Interface scaling and independent terminal font and color settings.
- English, Simplified Chinese, and Traditional Chinese interfaces.

## Getting started

1. Install an APK; see [Building from source](#building-from-source) to build your own.
2. Add an SSH host on the **Hosts** page with its address, port, username, and authentication method, or import a `.nya` backup from the menu.
3. Verify and accept the host key on first connection, then start using the terminal.
4. Select a session on the **Files** page to browse, transfer, or edit remote files.
5. For AI assistance, configure a model provider in **Agent → Settings**, test and save the connection, then select a connected session to start chatting.

The main app does not require root. Android background restrictions can still affect long-running connections. For persistent sessions or file transfers, allow notifications and adjust the system's battery restrictions for NyaTerm as needed.

## Security and data

- **Host verification** — Known Hosts / TOFU workflow with `StrictHostKeyChecking=ask`.
- **Credential protection** — stored passwords, private keys, OTP secrets, and Agent API keys are encrypted with an application master key, which is protected by an AES-GCM key in Android Keystore.
- **Backup boundaries** — authentication data, host data, Known Hosts, and Agent provider data are excluded from Android cloud backup and device transfer; editor drafts are also excluded from system backups.
- **Model connections** — AI providers require HTTPS; HTTP is allowed only for localhost.

Editor drafts contain plaintext file contents in the app's private directory and are excluded from system backups. For security reports, see [SECURITY.md](SECURITY.md).

## Building from source

### Prerequisites

| Component | Requirement |
| --- | --- |
| JDK | Java 21 |
| Python | 3.11+ for CI and release tooling |
| Android SDK | API 37.2 for the main app; API 37 for HyperOS Bridge |
| Gradle | Use the included `./gradlew` wrapper |
| Development tools | Android Studio or command-line tools compatible with the current Android Gradle Plugin |

Dependency versions are listed in [gradle/libs.versions.toml](gradle/libs.versions.toml). Install the required platforms with SDK Manager:

```bash
sdkmanager "platforms;android-37.0" "platforms;android-37.2" "platform-tools"
```

Clone the project, point `ANDROID_HOME` to your Android SDK or set `sdk.dir=/path/to/Android/Sdk` in the root `local.properties`, then build:

```bash
git clone https://github.com/nyakang/nyaterm-android.git
cd nyaterm-android
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install directly on a connected Android device:

```bash
./gradlew :app:installDebug
```

### Tests and checks

These tasks match [GitHub Actions CI](.github/workflows/ci.yml):

```bash
python3 -m unittest discover -s scripts -p 'test_release.py'
python3 scripts/release.py check
./gradlew --no-daemon --stacktrace --continue -PunsignedRelease=true \
  :app:testDebugUnitTest :hyperos-bridge:testDebugUnitTest \
  :app:lintDebug :hyperos-bridge:lintDebug \
  :app:lintRelease :hyperos-bridge:lintRelease \
  :app:verifyDebugApkNativeLibs :app:verifyReleaseApkNativeLibs \
  :hyperos-bridge:assembleDebug :hyperos-bridge:assembleRelease
```

See the [remote editor documentation](docs/remote-editor.md#verification) for real SFTP integration tests and editor device tests.

### Release signing

Create `sign.properties` in the repository root with your signing key settings:

```properties
KEYSTORE_FILE=key.jks
KEYSTORE_PASSWORD=your-store-password
KEY_ALIAS=your-key-alias
KEY_PASSWORD=your-key-password
```

```bash
./gradlew -PrequireReleaseSigning=true :app:assembleRelease :hyperos-bridge:assembleRelease
```

`sign.properties`, `*.jks`, and `*.keystore` are excluded by `.gitignore`. Both modules share signing settings and the version declared in `gradle.properties`.

## Technology and project structure

The core stack includes Kotlin, Jetpack Compose, Miuix, Material 3, Coroutines / StateFlow, mwiede/JSch, Termux Terminal Emulator / View, and Sora Editor / TextMate.

```text
app/src/main/
  java/com/nyakang/nyaterm/
    core/       # SSH, terminal, hosts, auth, backups, files, and Agent
    service/    # Terminal session and file transfer foreground services
    ui/         # Compose screens, themes, and editor integration
  assets/       # Editor grammars and third-party licenses
hyperos-bridge/ # Optional HyperOS notification enhancement module
docs/           # Feature documentation and device screenshots
scripts/        # SFTP and device test tools
README.md       # English
README.zh-CN.md # 简体中文
```

The main application ID is `com.nyakang.nyaterm`. The app uses Termux for terminal emulation and rendering, with SSH / PTY transport handled by JSch. Builds exclude the unused `libtermux.so` and check this through `verifyDebugApkNativeLibs` / `verifyReleaseApkNativeLibs`, avoiding that library's 16 KB page-size compatibility issue.

## Optional: HyperOS Bridge

`hyperos-bridge` is an experimental LSPosed module that enhances file transfer notifications with Focus notification / HyperIsland effects on supported HyperOS 3 systems.

- Requires **root + LSPosed / libxposed**, with application ID `com.nyakang.nyaterm.hyperosbridge`.
- Depends on private HyperOS SystemUI implementations; compatibility varies by ROM and may break after system updates.
- The main app provides standard Android file transfer notifications when the module is absent or its hooks are unavailable.

Build the module separately:

```bash
./gradlew :hyperos-bridge:assembleDebug
```

## Current scope

The Android edition currently focuses on **SSH remote terminal workflows**. Desktop features such as local shells, Telnet, Serial, RDP, VNC, tunnels, and cloud sync are not currently available here. SSH agent authentication is also not implemented.

HyperOS Bridge remains experimental, and UI automation and device integration test coverage is limited. See [CHANGELOG.md](CHANGELOG.md) for version history.

## Contributing

Issue reports, interaction improvements, translations, and tests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) before submitting changes. For changes involving SSH, authentication, `.nya` compatibility, terminal input, or private HyperOS APIs, describe the compatibility and security implications.

## License and credits

NyaTerm Android is licensed under the [Apache License 2.0](LICENSE). Thanks to these open-source projects:

- [NyaTerm](https://github.com/nyakang/nyaterm) — the desktop project and `.nya` backup format.
- [Termux](https://github.com/termux/termux-app) — terminal emulation and rendering components.
- [mwiede/JSch](https://github.com/mwiede/jsch) — SSH and SFTP implementations.
- [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix) — native Compose UI components.
- [Sora Editor](https://github.com/Rosemoe/sora-editor) — remote text editing and TextMate grammar support.

Third-party components retain their respective licenses. Licenses for bundled fonts, editor components, and grammars are available in [app/src/main/assets/licenses](app/src/main/assets/licenses). Operating system, distribution, and vendor names or icons are used for identification; their trademarks belong to their respective owners.
