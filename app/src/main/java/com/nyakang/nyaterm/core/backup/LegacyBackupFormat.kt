package com.nyakang.nyaterm.core.backup

internal const val SNAPSHOT_REDB_NAME = "snapshot.redb"
internal const val GCM_NONCE_BYTES = 12
internal const val GCM_TAG_BYTES = 16
internal const val GCM_TAG_BITS = 128
internal const val MASTER_KEY_BYTES = 32
// 12-byte nonce + 32-byte master key + 16-byte tag, encoded as Base64.
internal const val WRAPPED_MASTER_KEY_BASE64_LENGTH = 80
internal const val MAX_PORTABLE_ICON_KEY_LENGTH = 128
internal const val DEFAULT_SSH_PORT = 22
internal const val DEFAULT_SSH_USER = "root"
internal const val CATEGORY_PATH_SEPARATOR = " / "
internal const val MAX_PAYLOAD_BYTES = 64 * 1024 * 1024

internal val MASTER_KEY_PREFIXES =
    listOf(
        "nyaterm-key-wrap-v1:",
        "dragonfly-key-wrap-v1:",
    )
internal val SESSION_ROOT_PREFIXES =
    listOf(
        """{"custom_icons":""".toByteArray(Charsets.UTF_8),
        """{"groups":""".toByteArray(Charsets.UTF_8),
        """{"connections":""".toByteArray(Charsets.UTF_8),
    )
internal val PASSWORDS_ROOT_PREFIX = """{"passwords":""".toByteArray(Charsets.UTF_8)
internal val KEYS_ROOT_PREFIX = """{"keys":""".toByteArray(Charsets.UTF_8)
internal val OTP_ROOT_PREFIX = """{"entries":""".toByteArray(Charsets.UTF_8)
