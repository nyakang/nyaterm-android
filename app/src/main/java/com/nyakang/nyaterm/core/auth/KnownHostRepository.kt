package com.nyakang.nyaterm.core.auth

import android.content.Context
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import org.json.JSONObject

data class KnownHostRecord(
    val hostIdentifier: String,
    val host: String,
    val port: Int,
    val keyType: String,
    val publicKeyBase64: String,
    val fingerprintSha256: String,
    val firstSeenAtMs: Long,
    val lastSeenAtMs: Long,
)

class KnownHostRepository(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    fun find(hostIdentifier: String): KnownHostRecord? {
        val normalized = normalize(hostIdentifier)
        val raw = preferences.getString(normalized, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val endpoint = parseEndpoint(normalized)
            KnownHostRecord(
                hostIdentifier = normalized,
                host = json.optString("host").takeIf(String::isNotBlank) ?: endpoint.first,
                port = json.optInt("port", endpoint.second),
                keyType = json.getString("keyType"),
                publicKeyBase64 = json.getString("publicKeyBase64"),
                fingerprintSha256 = json.getString("fingerprintSha256"),
                firstSeenAtMs = json.getLong("firstSeenAtMs"),
                lastSeenAtMs = json.getLong("lastSeenAtMs"),
            )
        }.getOrNull()
    }

    fun save(record: KnownHostRecord) {
        val normalized = normalize(record.hostIdentifier)
        val json = JSONObject()
            .put("host", record.host.trim().lowercase())
            .put("port", record.port)
            .put("keyType", record.keyType)
            .put("publicKeyBase64", record.publicKeyBase64)
            .put("fingerprintSha256", record.fingerprintSha256)
            .put("firstSeenAtMs", record.firstSeenAtMs)
            .put("lastSeenAtMs", record.lastSeenAtMs)
        preferences.edit().putString(normalized, json.toString()).commit()
    }

    fun remove(hostIdentifier: String) {
        preferences.edit().remove(normalize(hostIdentifier)).commit()
    }

    fun clear() {
        preferences.edit().clear().commit()
    }

    fun list(): List<KnownHostRecord> =
        preferences.all.keys.mapNotNull(::find).sortedBy(KnownHostRecord::hostIdentifier)

    companion object {
        fun fromKey(
            hostIdentifier: String,
            key: ByteArray,
            nowMs: Long = System.currentTimeMillis(),
        ): KnownHostRecord {
            val normalized = normalize(hostIdentifier)
            val endpoint = parseEndpoint(normalized)
            val encoded = Base64.getEncoder().encodeToString(key)
            val digest = MessageDigest.getInstance("SHA-256").digest(key)
            val fingerprint = "SHA256:" +
                Base64.getEncoder().withoutPadding().encodeToString(digest)
            return KnownHostRecord(
                hostIdentifier = normalized,
                host = endpoint.first,
                port = endpoint.second,
                keyType = parseKeyType(key),
                publicKeyBase64 = encoded,
                fingerprintSha256 = fingerprint,
                firstSeenAtMs = nowMs,
                lastSeenAtMs = nowMs,
            )
        }

        fun normalize(hostIdentifier: String): String =
            hostIdentifier.trim().lowercase()

        fun parseEndpoint(hostIdentifier: String): Pair<String, Int> {
            val normalized = normalize(hostIdentifier)
            if (normalized.startsWith("[")) {
                val closingBracket = normalized.indexOf(']')
                if (closingBracket > 1) {
                    val host = normalized.substring(1, closingBracket)
                    val port = normalized
                        .substring(closingBracket + 1)
                        .removePrefix(":")
                        .toIntOrNull()
                        ?.takeIf { it in 1..65535 }
                        ?: DEFAULT_SSH_PORT
                    return host to port
                }
            }
            if (normalized.count { it == ':' } == 1) {
                val host = normalized.substringBeforeLast(':')
                val port = normalized.substringAfterLast(':').toIntOrNull()
                if (host.isNotEmpty() && port != null && port in 1..65535) {
                    return host to port
                }
            }
            return normalized to DEFAULT_SSH_PORT
        }

        private fun parseKeyType(key: ByteArray): String {
            if (key.size < Int.SIZE_BYTES) return "unknown"
            val length = ByteBuffer.wrap(key, 0, Int.SIZE_BYTES).int
            if (length <= 0 || length > key.size - Int.SIZE_BYTES || length > MAX_KEY_TYPE_BYTES) {
                return "unknown"
            }
            return runCatching {
                String(key, Int.SIZE_BYTES, length, Charsets.US_ASCII)
            }.getOrDefault("unknown")
        }

        private const val PREFERENCES_NAME = "nyaterm_known_hosts_v2"
        private const val MAX_KEY_TYPE_BYTES = 128
        private const val DEFAULT_SSH_PORT = 22
    }
}
