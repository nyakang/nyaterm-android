package com.nyakang.nyaterm.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipInputStream
import org.json.JSONObject

internal fun extractSnapshotRedb(zipBytes: ByteArray): ByteArray {
    try {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && entry.name == SNAPSHOT_REDB_NAME) {
                    return readLimited(zip)
                }
            }
        }
    } catch (error: NyaBackupImportException) {
        throw error
    } catch (error: Throwable) {
        throw NyaBackupImportException(NyaBackupImportError.INVALID_FILE, error)
    }
    throw NyaBackupImportException(NyaBackupImportError.SNAPSHOT_MISSING)
}

/**
 * redb values are stored verbatim. The sessions value is serialized by serde_json from
 * SessionsConfig, which may start with "custom_icons" on GPUI.
 */
internal fun extractSessionsEntity(redb: ByteArray): JSONObject? {
    for (needle in SESSION_ROOT_PREFIXES) {
        var searchFrom = 0
        while (searchFrom < redb.size) {
            val start = redb.indexOf(needle, searchFrom)
            if (start < 0) break
            val endExclusive = findJsonObjectEnd(redb, start)
            if (endExclusive > start) {
                val candidate = runCatching {
                    JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
                }
                    .getOrNull()
                if (candidate?.optJSONArray("connections") != null) {
                    return candidate
                }
            }
            searchFrom = start + 1
        }
    }
    return null
}

internal fun extractPasswordsEntity(redb: ByteArray): JSONObject? {
    var searchFrom = 0
    while (searchFrom < redb.size) {
        val start = redb.indexOf(PASSWORDS_ROOT_PREFIX, searchFrom)
        if (start < 0) break
        val endExclusive = findJsonObjectEnd(redb, start)
        if (endExclusive > start) {
            val candidate = runCatching {
                JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
            }
                .getOrNull()
            if (candidate?.optJSONArray("passwords") != null) {
                return candidate
            }
        }
        searchFrom = start + 1
    }
    return null
}

internal fun extractKeysEntity(redb: ByteArray): JSONObject? {
    var searchFrom = 0
    while (searchFrom < redb.size) {
        val start = redb.indexOf(KEYS_ROOT_PREFIX, searchFrom)
        if (start < 0) break
        val endExclusive = findJsonObjectEnd(redb, start)
        if (endExclusive > start) {
            val candidate = runCatching {
                JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
            }
                .getOrNull()
            if (candidate?.optJSONArray("keys") != null) {
                return candidate
            }
        }
        searchFrom = start + 1
    }
    return null
}

internal fun extractOtpEntity(redb: ByteArray): JSONObject? {
    var searchFrom = 0
    while (searchFrom < redb.size) {
        val start = redb.indexOf(OTP_ROOT_PREFIX, searchFrom)
        if (start < 0) break
        val endExclusive = findJsonObjectEnd(redb, start)
        if (endExclusive > start) {
            val candidate = runCatching {
                JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
            }
                .getOrNull()
            val entries = candidate?.optJSONArray("entries")
            if (
                entries != null &&
                    (entries.length() == 0 ||
                        (entries.optJSONObject(0)?.has("otp_type") == true &&
                            entries.optJSONObject(0)?.has("secret") == true))
            ) {
                return candidate
            }
        }
        searchFrom = start + 1
    }
    return null
}

internal fun extractSnapshotMasterKey(redb: ByteArray, masterPassword: String): ByteArray? {
    val wrappingKeys =
        listOf(masterPassword, masterPassword.trim()).distinct().flatMap { password ->
            MASTER_KEY_PREFIXES.map { prefix ->
                MessageDigest.getInstance("SHA-256")
                    .digest((prefix + password).toByteArray(Charsets.UTF_8))
            }
        }
    try {
        var runStart = -1
        for (index in 0..redb.size) {
            val isCandidateByte = index < redb.size && redb[index].isBase64Byte()
            if (isCandidateByte) {
                if (runStart < 0) runStart = index
                continue
            }
            if (runStart < 0) continue

            val length = index - runStart
            if (length == WRAPPED_MASTER_KEY_BASE64_LENGTH) {
                val encoded = String(redb, runStart, length, Charsets.US_ASCII)
                val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                if (raw != null && raw.size > GCM_NONCE_BYTES + GCM_TAG_BYTES) {
                    for (wrappingKey in wrappingKeys) {
                        val plaintext = decryptAesGcm(raw, wrappingKey)
                        if (plaintext?.size == MASTER_KEY_BYTES) {
                            return plaintext
                        }
                    }
                }
            }
            runStart = -1
        }
        return null
    } finally {
        wrappingKeys.forEach { it.fill(0) }
    }
}

internal fun readLimited(input: InputStream): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > MAX_PAYLOAD_BYTES) {
            throw NyaBackupImportException(NyaBackupImportError.FILE_TOO_LARGE)
        }
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

internal fun ByteArray.isZipPayload(): Boolean =
    size >= 4 &&
        this[0] == 'P'.code.toByte() &&
        this[1] == 'K'.code.toByte() &&
        this[2] == 0x03.toByte() &&
        this[3] == 0x04.toByte()

internal fun ByteArray.indexOf(needle: ByteArray, fromIndex: Int): Int {
    if (needle.isEmpty()) return fromIndex.coerceAtMost(size)
    val lastStart = size - needle.size
    var index = fromIndex.coerceAtLeast(0)
    while (index <= lastStart) {
        var matched = true
        for (needleIndex in needle.indices) {
            if (this[index + needleIndex] != needle[needleIndex]) {
                matched = false
                break
            }
        }
        if (matched) return index
        index += 1
    }
    return -1
}

internal fun Byte.isBase64Byte(): Boolean {
    val value = toInt() and 0xff
    return value in 'A'.code..'Z'.code ||
        value in 'a'.code..'z'.code ||
        value in '0'.code..'9'.code ||
        value == '+'.code ||
        value == '/'.code ||
        value == '='.code
}

internal fun findJsonObjectEnd(bytes: ByteArray, start: Int): Int {
    if (start !in bytes.indices || bytes[start] != '{'.code.toByte()) return -1

    var depth = 0
    var inString = false
    var escaped = false
    for (index in start until bytes.size) {
        val value = bytes[index].toInt() and 0xff
        if (inString) {
            when {
                escaped -> escaped = false
                value == '\\'.code -> escaped = true
                value == '"'.code -> inString = false
            }
            continue
        }

        when (value) {
            '"'.code -> inString = true
            '{'.code -> depth += 1
            '}'.code -> {
                depth -= 1
                if (depth == 0) return index + 1
                if (depth < 0) return -1
            }
        }
    }
    return -1
}
