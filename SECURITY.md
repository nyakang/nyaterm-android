# Security Policy

NyaTerm is a remote terminal application and treats connection credentials, host identity, remote command execution, and imported backup data as security-sensitive surfaces.

## Reporting a vulnerability

Please do not publish credentials, private keys, API keys, exploit payloads containing real secrets, or other sensitive reproduction data in a public issue.

Use the repository host's private security advisory or private maintainer contact when available. If a public issue is the only available channel, describe the affected component and impact without including secret material, then move sensitive details to a private channel before sharing them.

Useful reports include:

- affected NyaTerm version / commit;
- Android and device / ROM version;
- exact security boundary that can be bypassed;
- minimal reproduction steps;
- whether the issue requires local access, root, LSPosed, network position, or user interaction.

## Security boundaries

The project intends to preserve these boundaries:

- SSH host keys are verified through Known Hosts / TOFU and are not silently accepted.
- Saved SSH credentials and Agent API keys are encrypted with an application master key protected by Android Keystore.
- Sensitive connection/authentication data is excluded from Android cloud backup and device transfer.
- Agent providers accept HTTP and HTTPS on any network. Use HTTPS for confidentiality and integrity. With HTTP, anyone on the network path can read API keys, prompts and terminal context or alter responses, including command suggestions. The app does not prompt before using an HTTP URL.
- Agent command auto-execution is restricted by configurable policy and command-risk classification.
- [HyperOS Bridge](https://github.com/nyakang/nyaterm-hyperos-bridge) is maintained independently as an optional rooted/LSPosed component and is not part of the trust boundary of stock Android. Report module-specific vulnerabilities using [its security policy](https://github.com/nyakang/nyaterm-hyperos-bridge/blob/master/SECURITY.md).

A change that weakens one of these guarantees should be treated as a security-sensitive change and documented explicitly.
