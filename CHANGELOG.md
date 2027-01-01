# Changelog

All notable changes to NyaTerm Android will be documented in this file.

## [Unreleased]

## [0.1.10] - 2027-01-01

Improve remote file browsing, compact layouts and in-app update discovery. Requires Android 12 / API 31 or later.

### Added

- Check the latest GitHub release from the app's Update settings page, read its release notes, and open the APK or release page for download.

### Changed

- Separate remote directory navigation, search and selection controls, and keep file actions clear of the keyboard and navigation bar.
- Improve compact and adaptive layouts across files, editors, sessions, Agent, settings, hosts, tunnels and terminals, with clearer connection labels.
- Refresh README screenshots and document remote file controls.

### Testing

- Add regression coverage for update parsing, update state, compact file browsing, path editing, command filtering and connection labels.

## [0.1.9] - 2026-12-31

Manage SSH tunnels across hosts from one screen. On phones, open Tunnels from the Sessions header or the Hosts menu. On wider screens, use the navigation rail. Requires Android 12 / API 31 or later.

### Added

- Start, stop, retry and edit saved or session-only SSH forwards. View errors for each session. Stopping a tunnel leaves its automatic startup setting unchanged (#21).
- Tap Properties in the file actions dialog to copy the full remote path (#17).

### Changed

- Agent now accepts public and local HTTP providers without a separate setting or prompt. Anyone on the network path can read API keys, prompts and terminal context or change command suggestions. Use HTTPS to protect requests and responses (#20).

### Fixed

- Restore saved IPv4 and IPv6 forwards at login and preserve forwarding changes when merging host edits (#18, #19).

## [0.1.8] - 2026-12-27

This release improves SSH file access, remote editing, Agent commands and adaptive layouts. Requires Android 12 / API 31 or later.

### Added

- Add saved port-forwarding profiles with an editor for local, remote and dynamic forwarding.
- Add SSH shell and SCP fallbacks for hosts where SFTP is unavailable, including remote metadata and symbolic-link handling.
- Let Agent command requests use the configured execution flow with clearer command cards and confirmations.

### Changed

- Harmonize Material 3 and Miuix layouts across hosts, files, quick commands and Agent screens.
- Improve remote editor recovery, file actions and terminal startup forwarding behavior.

### Fixed

- Improve SSH fallback reliability and preserve usable file and editor actions when a transport changes.
- Refine adaptive controls, typography and localized file-transfer messages across phone and larger-window layouts.

## [0.1.7] - 2026-12-15

This release adds more control over SSH sessions, terminal input and remote files. Requires Android 12 / API 31 or later.

### Added

- Run commands after login with an optional delay, a separate Exec channel and an opt-in reconnect setting. Choose IPv4, IPv6 or dual-stack port forwarding (#3).
- Customize the extra keyboard with function keys and adjustable arrow-key repeat. Terminal text now scales from 5 to 32 sp in single steps (#4).
- Enable one-tap sending per quick command and adjust the command panel opacity in Input settings (#5).
- Edit remote permissions using checkboxes or octal values. Recursive changes support separate file and directory modes and skip symbolic links (#6).

### Fixed

- When SFTP is unavailable, show OpenWrt setup guidance and try SSH shell commands and SCP. Open symbolic links to browse directories or edit target files (#2).
- Request local network access on Android 17 when connecting to local SSH and SFTP hosts.

## [0.1.6] - 2026-12-13

This update improves menu readability and numeric editing in both themes. Requires Android 12 / API 31 or later.

### Fixed

- Prevent underlying text from showing through popup menus. Long menus now scroll to keep actions accessible on short screens.
- Keep displayed and saved values in sync when typing or pasting into SSH port and OTP fields.
- Show all five navigation icons in theme previews and reserve space for the floating add button below the last host.

### Changed

- Animate the Miuix host menus from their buttons and highlight the selected destination in the navigation rail.
- Let search fields and headers grow with larger text. Theme previews now reflect side navigation and floating bottom bars.

## [0.1.5] - 2026-12-13

A refreshed interface for phones and larger windows. Requires Android 12 / API 31 or later.

### Added

- Both themes switch to a navigation rail at 600dp. At 840dp and above, expand the rail to see destination labels. Terminals and editors retain their full screen.

### Changed

- Refresh Miuix navigation, cards, dialogs and search with Glass components and Symbols.
- Enable background blur by default on supported devices while respecting saved preferences.
- Update Material 3 text fields, search controls and theme previews.

### Fixed

- Improve single-choice dialog layout for long lists and smaller windows.

### Testing

- Verified search, theme switching, preference retention and navigation on Android 15 with simulated window widths. Android 12 and physical tablet layouts remain unverified.

## [0.1.4] - 2026-11-29

Local logs and diagnostics for troubleshooting SSH, terminals, file transfers and the Agent. Requires Android 12 / API 31 or later.

### Added

- Add a Logs and diagnostics settings page with recording controls, a 30-minute detailed mode, event search, level/module filters, and paginated event details.
- Record structured local events, crash summaries and previous process exits, with manual ZIP export and log clearing.
- Keep diagnostic records on the device without automatic uploads, exclude credentials and user content, and bound log storage with rotation and seven-day retention.

### Changed

- Organize presentation code into feature packages to simplify maintenance.

### Testing

- Add regression coverage for diagnostic privacy, storage limits, filtering, export, crash handling and integration points, plus device tests for diagnostic controls and export.

### Known limitations

- SSH Agent authentication is not implemented yet.
- The optional HyperOS Bridge remains experimental and ROM-dependent; download it from its independent repository.
- Device validation primarily covers Android 15; Android 12 / 12L device compatibility and upgrades from the published alpha have not been fully verified.

## [0.1.3] - 2026-11-28

Reliability fixes for SSH terminals, remote editing and the Agent. Requires Android 12 / API 31 or later.

### Changed

- Move the optional HyperOS Bridge to [its own repository](https://github.com/nyakang/nyaterm-hyperos-bridge) with independent builds and releases. Future NyaTerm releases contain only the main application APK; historical releases are unchanged.
- Document notification protocol v1 for independently maintained adapters.

### Fixed

- Restore the SSH key editor dialog on settings detail pages, including Miuix navigation overlays.
- Reject stale file actions after changing directories or connections.
- Preserve recoverable editor drafts when Save As fails, prevent stale draft writes, and reduce redundant editor snapshots.
- Bound terminal output queues and improve cleanup after disconnection or failed writes.
- Decode UTF-8 paths reported by the terminal through OSC 7 correctly.
- Limit oversized Agent responses and parse streamed replies incrementally for more reliable response handling.

### Testing

- Add regression coverage for SSH key editing, editor lifecycle and draft recovery, stale file actions, terminal queues, disconnects and Agent response limits.

### Known limitations

- SSH Agent authentication is not implemented yet.
- The optional HyperOS Bridge remains experimental and ROM-dependent; download it from its independent repository.
- Device validation primarily covers Android 15; Android 12 / 12L device compatibility and upgrades from the published alpha have not been fully verified.

## [0.1.2] - 2026-11-28

Settings and navigation fixes, with simpler quick-command actions. Requires Android 12 / API 31 or later.

### Changed

- Move quick-command creation to a floating action button and place import and category management in the header menu.
- Refresh screenshots and simplify the English and Chinese READMEs.

### Fixed

- Use anchored dropdowns for Miuix settings choices and provide a popup host on settings detail pages.
- Distribute floating navigation tabs evenly across the available width.

### Testing

- Expand device UI test coverage for Miuix settings dropdowns.

### Known limitations

- SSH Agent authentication is not implemented yet.
- The optional HyperOS Bridge remains experimental and ROM-dependent.
- Device validation primarily covers Android 15; Android 12 / 12L device compatibility and upgrades from the published alpha have not been fully verified.

## [0.1.1] - 2026-11-28

Interface refinements for settings, terminals, quick commands and the Agent. Requires Android 12 / API 31 or later.

### Changed

- Group preferences into clearer settings pages, refresh theme previews, and add compact terminal extra-key height controls.
- Streamline the quick-command sheet layout and simplify Agent header actions and the welcome state.
- Simplify host management by removing favorites and recent-connection filters.

### Fixed

- Correct system inset coverage and coordinate status/navigation bar appearance with the active interface.

### Testing

- Expand device UI test coverage for settings navigation, quick commands and terminal interactions, with unit tests for terminal extra-key heights.

### Known limitations

- SSH Agent authentication is not implemented yet.
- The optional HyperOS Bridge remains experimental and ROM-dependent.
- Device validation primarily covers Android 15; Android 12 / 12L device compatibility and upgrades from the published alpha have not been fully verified.

## [0.1.0] - 2026-11-28

First stable Android release, with SSH terminals, SFTP transfers, remote editing, encrypted backups, quick commands, and an OpenAI-compatible Agent. Requires Android 12 / API 31 or later.

### Added

- A categorized quick-command library with desktop `.nya` import, Android backup support, legacy snippet migration, full-screen editing, and session-bound parameter/send previews.

- Host favorites, recent successful connections, SSH quick connect, inline key import and actionable form validation.
- Terminal scrollback search, parameterized snippets, paste confirmation, accessible modifier locking and standard/compact key sizes.
- Directory filtering/sorting, per-connection bookmarks, multi-select deletion, transfer speed/ETA and editor conflict previews.
- Encrypted Android `.nyaa` exports, import previews and merge strategies with isolated credential IDs and failure rollback.
- Optional encrypted Agent history, host search, explicit Markdown conversation export, outgoing-context review and explanation of selected terminal text.
- Saved SSH jump chains with per-hop host-key verification, local/remote forwarding, tmux attachment and fold-aware terminal panes.

- Session-specific Agent conversations and input drafts retained in memory across switching and disconnection, with offline reading and a confirmation before clearing a conversation.
- A terminal shortcut to the selected session's Agent, a return-to-terminal action, and explicit host/user/port labels in the terminal, file browser and Agent.
- Reconnect actions for ended sessions using saved host credentials or a newly entered password, retaining the previous output and normal SSH host-key checks. Reconnection starts a new shell and keeps the previous Agent conversation separate.

### Fixed

- Preserve authentication data when an import fails instead of clearing secrets before installation.
- Serialize first creation of the application master key across repository instances and check durable secret writes.
- Preserve existing credentials when replacement fails and serialize workspace updates to prevent stale writes from losing changes.
- Require approval for Agent commands that expose process environments, and cancel blocked HTTP requests promptly.
- Keep file connections bound to the active session's original connection settings and prevent incomplete Agent tool-call histories.

- Prevent disconnected sessions from being silently replaced by another Agent execution target; disable command approval and sending for unavailable sessions.
- Discard canceled streaming replies before allowing a session switch.
- Display the resolved SSH account username when it differs from the saved host username.

### Known limitations

- SSH Agent authentication is not implemented yet.
- The optional HyperOS Bridge remains experimental and ROM-dependent.
- Device validation primarily covers Android 15; Android 12 / 12L device compatibility and upgrades from the published alpha have not been fully verified.

## [0.1.0-alpha.1] - 2026-11-27

First public alpha baseline.

### Added

- Native SSH terminal sessions with TOFU / Known Hosts verification.
- Host management, categories, search, saved credentials, SSH keys and OTP.
- SFTP file browser and foreground file transfers.
- Remote text editing with syntax highlighting, recoverable local drafts and conflict detection.
- Import of encrypted and legacy NyaTerm desktop backups.
- English, Simplified Chinese and Traditional Chinese interfaces.
- Session-to-files navigation and remote working-directory awareness.
- Theme support for Material 3 and Miuix, including Monet, blur and floating navigation.
- Terminal color schemes, bundled terminal fonts and extra keys.
- OpenAI-compatible terminal Agent with streaming output, tool calls and command execution policies.
- Optional HyperOS 3 / LSPosed bridge for enhanced file-transfer notifications.

### Security

- Sensitive credentials are encrypted with an application master key protected by Android Keystore.
- Sensitive host/authentication/Agent data is excluded from Android backup and device transfer.
- Remote AI endpoints require HTTPS; localhost may use HTTP.
- SSH host-key verification remains enabled.

### Packaging

- Signed main app and optional HyperOS Bridge APKs, with SHA-256 checksums and automated release verification.

- The unused Termux local-subprocess JNI library `libtermux.so` is excluded from NyaTerm APKs. NyaTerm uses JSch for remote PTY transport and does not use Termux's native local `TerminalSession`, avoiding the upstream 16 KB page-alignment blocker.

### Known limitations

- SSH Agent authentication is not implemented yet.
- HyperOS Bridge support is experimental and ROM-dependent.
- Device/UI automation coverage is still limited.
