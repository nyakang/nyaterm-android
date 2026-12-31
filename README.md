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

- **SSH terminals** — multiple sessions, extra keys, quick commands, password/key/OTP authentication, jump hosts, port forwarding, and tmux attachment.
- **Tunnels** — open from the Sessions header or the Hosts menu on phones, or from the navigation rail on wide screens. Manage local and remote forwards across hosts. Save a rule for automatic startup or create it for one SSH session. Stopping a tunnel leaves its login preference unchanged.
- **SFTP and remote editing** — browse and transfer files, edit UTF-8 text up to 2 MiB, with syntax highlighting, local drafts, and conflict detection.
- **AI Agent** — use an OpenAI-compatible model to explain terminal output and execute commands with configurable approval policies.
- **Backups** — import desktop `.nya` backups and import/export encrypted Android `.nyaa` backups. Desktop compatibility with `.nyaa` is not guaranteed.
- **Appearance** — Miuix or Material 3, light/dark themes, dynamic colors, and customizable terminal fonts. English, Simplified Chinese, and Traditional Chinese interfaces.

## Getting started

Requires **Android 12 or later**. The main app does not require root.

1. Download the main app APK from [Releases](https://github.com/nyakang/nyaterm-android/releases), or build it below.
2. Add an SSH host or import a `.nya` backup on the **Hosts** page. Verify the host key on first connection.
3. Use **Files** for SFTP and remote editing. For AI assistance, configure your provider in **Agent → Settings** and select a connected session.

For long-running connections and transfers, allow notifications and adjust the app's battery restrictions as needed.

## Data and permissions

- Stored credentials and Agent API keys are encrypted with protection from Android Keystore.
- Agent accepts both HTTP and HTTPS. Choose HTTPS to prevent network observers from reading API keys and terminal context or changing model responses.
- Agent sends selected terminal context and conversation to your configured model provider. Commands use a separate SSH channel and do not inherit the terminal's temporary environment variables or virtual environments.
- Editor drafts are stored as plaintext in the app's private directory. Credentials, host data, Known Hosts, Agent provider data, and editor drafts are excluded from Android system backups.

Security reports: [SECURITY.md](SECURITY.md).

## Building from source

Use **JDK 21** and Android SDK **37.0 / 37.2**. Set `ANDROID_HOME` or configure `sdk.dir` in `local.properties`.

```bash
git clone https://github.com/nyakang/nyaterm-android.git
cd nyaterm-android
./gradlew :app:assembleDebug
```

## Optional: HyperOS Bridge

An experimental module for Focus notification / HyperIsland effects on supported HyperOS 3 devices. Requires **root + LSPosed / libxposed**; compatibility varies by ROM. The main app provides standard transfer notifications without it. The module is maintained and released independently in [nyaterm-hyperos-bridge](https://github.com/nyakang/nyaterm-hyperos-bridge); see that repository for installation, builds and compatibility reports.

## License and credits

[Apache License 2.0](LICENSE). Built with Kotlin and Jetpack Compose, using [Termux](https://github.com/termux/termux-app), [mwiede/JSch](https://github.com/mwiede/jsch), [Miuix](https://github.com/miuix-kotlin-multiplatform/miuix), and [Sora Editor](https://github.com/Rosemoe/sora-editor). Third-party components retain their [respective licenses](app/src/main/assets/licenses).

[Changelog](CHANGELOG.md) · [Report an issue](https://github.com/nyakang/nyaterm-android/issues) · [Contribute](CONTRIBUTING.md)
