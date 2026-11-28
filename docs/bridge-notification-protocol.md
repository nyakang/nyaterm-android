# Transfer notification protocol v1

NyaTerm emits vendor-neutral metadata on its normal Android transfer notifications.
Optional adapters such as [HyperOS Bridge](https://github.com/nyakang/nyaterm-hyperos-bridge)
consume these notifications without a source dependency on the application.
This document is the authoritative v1 contract; the protocol version is independent
of either APK's release version.

## Envelope and fields

Consumers accept only notifications from `com.nyakang.nyaterm` on channel
`file_transfers`. All keys below have prefix `com.nyakang.nyaterm.extra.`.

| Suffix | Android Bundle type | v1 meaning / consumer default |
| --- | --- | --- |
| `BRIDGE_VERSION` | Int | Required, exactly `1`; other or missing versions are ignored. |
| `TRANSFER_KIND` | String | Required, exactly `file_transfer`. |
| `TRANSFER_FILE_NAME` | String | Required, nonblank file/display name. |
| `TRANSFER_TITLE` | String | Title fallback, default empty string. |
| `TRANSFER_PRESENTATION_ID` | String | Optional stable presentation identity, default null. |
| `TRANSFER_DIRECTION` | String | `upload`, `download`, or `mixed`; absent/unrecognized values map to unknown. The producer emits `mixed` when no single direction applies. |
| `TRANSFER_BYTES` | Long | Transferred bytes; default zero, clamped to at least zero. |
| `TRANSFER_TOTAL_BYTES` | Long | Optional total; absent means unknown, present values clamped to at least zero. |
| `TRANSFER_PROGRESS` | Int | Optional producer percentage in 0–100; the current Bridge reads standard Android progress instead. |
| `TRANSFER_ACTIVE_COUNT` | Int | Concurrent tasks; default one, clamped to at least one. |

`Notification.EXTRA_TITLE` takes precedence over `TRANSFER_TITLE` when non-null.
`Notification.EXTRA_TEXT` supplies content text, with an empty-string fallback.
Progress comes from `Notification.EXTRA_PROGRESS` and `EXTRA_PROGRESS_MAX` only
when the maximum is positive, progress is nonnegative and
`EXTRA_PROGRESS_INDETERMINATE` is false. The consumer computes integer percentage,
clamps to 0–100, and otherwise treats progress as unknown. The first notification
action, when present, is the primary action; adapters reuse its PendingIntent.

## Compatibility and failure behavior

Unknown extra fields are ignored. Additive optional fields with safe defaults may
remain on v1. Removing fields, changing types or changing existing semantics
requires a new protocol version. Ship a Bridge that accepts old and new versions
before changing the producer's version. The current Bridge accepts only v1.

Validate the source package and channel before using metadata. These values are
notification metadata, not an authorization channel for arbitrary commands.
Malformed payloads or unsupported SystemUI hooks must skip enhancement and allow
the original notification through. The application continues to work without
Bridge, root or LSPosed, using its standard notification fallback.

The protocol itself is vendor-neutral. HyperOS focus payloads and SystemUI hooks
are adapter details and do not belong in this contract.

## Migration baseline

The split retains the producer and consumer behavior from NyaTerm commit
`3a4150295612f45014fa8bc20577a84411aa625e` (application version `0.1.2`, code `4`).
This records a source compatibility baseline, not a claim of ROM/device testing.
