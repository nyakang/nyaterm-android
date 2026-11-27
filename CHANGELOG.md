# Changelog

All notable changes to NyaTerm Android will be documented in this file.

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
