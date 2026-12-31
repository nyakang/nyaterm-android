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
    <th width="33%">SSH hosts</th>
    <th width="33%">Remote files</th>
    <th width="33%">Agent in a live session</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/hosts-miuix-light.png" alt="Search and filter saved hosts by category in Miuix" width="300"></td>
    <td><img src="docs/screenshots/remote-files.png" alt="SFTP directory with search, bookmarks, and sorting controls" width="300"></td>
    <td><img src="docs/screenshots/agent-welcome.png" alt="Agent suggestions for a connected SSH session" width="300"></td>
  </tr>
  <tr>
    <th>Extra keys</th>
    <th>Material 3 appearance</th>
    <th>Agent settings</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/key-layout.png" alt="Terminal key layout editor with two rows of extra keys" width="300"></td>
    <td><img src="docs/screenshots/appearance-material.png" alt="Material 3 theme preview, dynamic color, and interface scale" width="300"></td>
    <td><img src="docs/screenshots/agent-settings.png" alt="Model provider, context limits, and command approval policy" width="300"></td>
  </tr>
</table>

## Features

- **SSH terminals** support multiple sessions, password, key and OTP authentication, jump hosts, and tmux. Drag extra keys to reorder them under **Settings → Keyboard & input → Key layout**.
- **Quick commands** let you save, categorize, and pin commands. Tap **+** in **Settings → Quick commands** to add one. In the terminal, append a command for review or send and execute it immediately.
- **Tunnels** are available from the Sessions header or the Hosts menu on phones, and from the navigation rail on wide screens. Save local and remote forwards for automatic startup or create them for one SSH session. Stopping a tunnel leaves its login preference unchanged.
- **Remote files** let you browse directories and transfer files over SFTP. Bookmark paths, sort by name, modification time, or size, and long-press a file or directory to select multiple entries.
- **Remote editing** supports UTF-8 text files up to 2 MiB, with syntax highlighting, find and replace, local drafts, and conflict detection.
- **AI Agent** uses an OpenAI-compatible model to explain terminal output and execute commands with configurable approval policies.
- **Backups** support importing desktop `.nya` files and importing or exporting encrypted Android `.nyaa` files. Desktop compatibility with `.nyaa` is not guaranteed.
- **Appearance** options include Miuix and Material 3, light and dark themes, dynamic colors, interface scaling, and terminal fonts. The interface is available in English, Simplified Chinese, and Traditional Chinese.

## Getting started

Requires **Android 12 or later**. The main app does not require root.

1. Download the main app APK from [Releases](https://github.com/nyakang/nyaterm-android/releases), or build it below.
2. Add an SSH host or import a `.nya` backup on the **Hosts** page. On first connection, verify the host key fingerprint through a trusted channel.
3. Tap **Files** on a running session card or choose **⋮ → Browse files** in the terminal. You can also select a saved host directly on the **Files** page.
4. For AI assistance, configure your provider in **Agent → Settings**. Check the selected session before sending a message.

For long-running connections and transfers, allow notifications and adjust the app's battery restrictions as needed.

### App updates

By default, NyaTerm checks GitHub Releases for a stable version when the app enters the foreground, at most once every 24 hours. A small dot on **Settings** marks a new version. Open **Settings → App updates** to clear the dot, read the release notes, check manually or turn off automatic checks. Tapping Download opens the official APK in your browser. If the APK is unavailable, open the release page instead.

### Browsing and editing remote files

The Files header shows the protocol and connection address. If the server does not offer SFTP, NyaTerm tries SSH Exec. Editing and permission changes are disabled when file metadata is incomplete.

| Task | Where to find it |
| --- | --- |
| Jump to a directory or bookmark it | Tap the path bar to enter a path. Tap the bookmark icon to save or open a favorite directory. |
| Sort entries | Tap the sort icon at the end of the path bar to sort by name (A–Z), newest first, or largest first. Directories always appear before files. |
| Filter and select files | Tap Search to filter the current directory by filename. Long-press an entry to start selecting, or choose **⋮ → Select visible** to select all matches. Press Back to leave selection mode. |
| Upload or create | Tap **+** in the header to upload files or create a file or folder. |
| Edit text | Tap a file and choose **Edit text**. The editor toolbar offers undo, redo, indent, word wrap, and find and replace. Open its **⋮** menu for **Save as** and **Reload**. |
| Check transfers or drafts | Open **⋮** in the Files header and choose **Transfers** or **Editor drafts**. If you came from a session, choose **Open linked terminal** to return to it. |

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
