package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.host.HostProfile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class NyaBackupImportError {
    INVALID_FILE,
    WRONG_PASSWORD,
    SNAPSHOT_MISSING,
    NO_SSH_HOSTS,
    FILE_TOO_LARGE,
    READ_FAILED,
    CREDENTIALS_FAILED,
}

class NyaBackupImportException(
    val reason: NyaBackupImportError,
    cause: Throwable? = null,
) : Exception(reason.name, cause)

@kotlinx.serialization.Serializable
data class NyaImportedAccount(
    val id: String,
    val name: String,
    val username: String,
    val password: String?,
)

@kotlinx.serialization.Serializable
data class NyaImportedSshKey(
    val id: String,
    val name: String,
    val privateKey: String,
    val passphrase: String?,
    val certificate: String?,
)

@kotlinx.serialization.Serializable
data class NyaImportedOtp(
    val id: String,
    val type: OtpType,
    val issuer: String,
    val username: String,
    val secret: String,
    val algorithm: OtpAlgorithm,
    val digits: Int,
    val periodSeconds: Long,
    val counter: Long,
)

@kotlinx.serialization.Serializable
data class NyaBackupImportResult(
    val hosts: List<HostProfile>,
    val categories: List<String>,
    val passwordsByHostId: Map<String, String>,
    val accounts: List<NyaImportedAccount>,
    val sshKeys: List<NyaImportedSshKey>,
    val otpAccounts: List<NyaImportedOtp>,
    val skippedConnections: Int,
)

/** Decodes the portable SSH entities shared by Tauri and GPUI backups. */
internal class NyaBackupDecoder {
    fun decode(encrypted: ByteArray, masterPassword: String): NyaBackupImportResult {
        if (encrypted.size > MAX_PAYLOAD_BYTES) {
            throw NyaBackupImportException(NyaBackupImportError.FILE_TOO_LARGE)
        }
        val decrypted = NyaBackupEncryption.decrypt(encrypted, masterPassword)
        if (AndroidBackupCodec.isNative(decrypted)) {
            try { return AndroidBackupCodec.decode(decrypted) } finally { decrypted.fill(0) }
        }
        val redb = if (decrypted.isZipPayload()) extractSnapshotRedb(decrypted) else decrypted
        val masterKey = extractSnapshotMasterKey(redb, masterPassword)
        try {
            val sessions = extractSessionsEntity(redb)
                ?: throw NyaBackupImportException(NyaBackupImportError.SNAPSHOT_MISSING)
            return parseHosts(
                sessions = sessions,
                masterKey = masterKey,
                accounts = extractPasswordsEntity(redb)?.let { parseSavedAccounts(it, masterKey) }.orEmpty(),
                sshKeys = extractKeysEntity(redb)?.let { parseSshKeys(it, masterKey) }.orEmpty(),
                otpAccounts = extractOtpEntity(redb)?.let { parseOtpAccounts(it, masterKey) }.orEmpty(),
            )
        } finally {
            masterKey?.fill(0)
            redb.fill(0)
            decrypted.fill(0)
        }
    }

    private fun extractSnapshotRedb(zipBytes: ByteArray): ByteArray {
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
     * redb values are stored verbatim. The sessions value is serialized by
     * serde_json from SessionsConfig, which may start with "custom_icons" on GPUI.
     */
    private fun extractSessionsEntity(redb: ByteArray): JSONObject? {
        for (needle in SESSION_ROOT_PREFIXES) {
            var searchFrom = 0
            while (searchFrom < redb.size) {
                val start = redb.indexOf(needle, searchFrom)
                if (start < 0) break
                val endExclusive = findJsonObjectEnd(redb, start)
                if (endExclusive > start) {
                    val candidate = runCatching {
                        JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
                    }.getOrNull()
                    if (candidate?.optJSONArray("connections") != null) {
                        return candidate
                    }
                }
                searchFrom = start + 1
            }
        }
        return null
    }

    private fun extractPasswordsEntity(redb: ByteArray): JSONObject? {
        var searchFrom = 0
        while (searchFrom < redb.size) {
            val start = redb.indexOf(PASSWORDS_ROOT_PREFIX, searchFrom)
            if (start < 0) break
            val endExclusive = findJsonObjectEnd(redb, start)
            if (endExclusive > start) {
                val candidate = runCatching {
                    JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
                }.getOrNull()
                if (candidate?.optJSONArray("passwords") != null) {
                    return candidate
                }
            }
            searchFrom = start + 1
        }
        return null
    }

    private fun extractKeysEntity(redb: ByteArray): JSONObject? {
        var searchFrom = 0
        while (searchFrom < redb.size) {
            val start = redb.indexOf(KEYS_ROOT_PREFIX, searchFrom)
            if (start < 0) break
            val endExclusive = findJsonObjectEnd(redb, start)
            if (endExclusive > start) {
                val candidate = runCatching {
                    JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
                }.getOrNull()
                if (candidate?.optJSONArray("keys") != null) {
                    return candidate
                }
            }
            searchFrom = start + 1
        }
        return null
    }

    private fun extractOtpEntity(redb: ByteArray): JSONObject? {
        var searchFrom = 0
        while (searchFrom < redb.size) {
            val start = redb.indexOf(OTP_ROOT_PREFIX, searchFrom)
            if (start < 0) break
            val endExclusive = findJsonObjectEnd(redb, start)
            if (endExclusive > start) {
                val candidate = runCatching {
                    JSONObject(String(redb, start, endExclusive - start, Charsets.UTF_8))
                }.getOrNull()
                val entries = candidate?.optJSONArray("entries")
                if (entries != null &&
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

    private fun extractSnapshotMasterKey(redb: ByteArray, masterPassword: String): ByteArray? {
        val wrappingKeys = listOf(masterPassword, masterPassword.trim()).distinct().flatMap { password ->
            MASTER_KEY_PREFIXES.map { prefix ->
                MessageDigest.getInstance("SHA-256").digest((prefix + password).toByteArray(Charsets.UTF_8))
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

    private fun parseSavedAccounts(
        passwords: JSONObject,
        masterKey: ByteArray?,
    ): List<NyaImportedAccount> {
        val array = passwords.optJSONArray("passwords") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id").trim()
                if (id.isEmpty()) continue
                val password = item.stringValue("password")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> decryptSecret(encrypted, masterKey) }
                add(
                    NyaImportedAccount(
                        id = id,
                        name = item.stringValue("name").trim().ifEmpty { item.stringValue("username").trim() },
                        username = item.stringValue("username").trim(),
                        password = password,
                    )
                )
            }
        }
    }

    private fun parseSshKeys(
        keys: JSONObject,
        masterKey: ByteArray?,
    ): List<NyaImportedSshKey> {
        val array = keys.optJSONArray("keys") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id").trim()
                val name = item.stringValue("name").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val privateKey = item.stringValue("key")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> decryptSecret(encrypted, masterKey) }
                    ?: continue
                val passphrase = item.stringValue("passphrase")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> decryptSecret(encrypted, masterKey) }
                val certificate = item.stringValue("cert")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> decryptSecret(encrypted, masterKey) }
                add(
                    NyaImportedSshKey(
                        id = id,
                        name = name,
                        privateKey = privateKey,
                        passphrase = passphrase,
                        certificate = certificate,
                    )
                )
            }
        }
    }

    private fun parseOtpAccounts(
        otp: JSONObject,
        masterKey: ByteArray?,
    ): List<NyaImportedOtp> {
        val array = otp.optJSONArray("entries") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.stringValue("id").trim()
                if (id.isEmpty()) continue
                val secret = item.stringValue("secret")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> decryptSecret(encrypted, masterKey) }
                    ?: continue
                val type = when (item.stringValue("otp_type").lowercase()) {
                    "hotp" -> OtpType.HOTP
                    else -> OtpType.TOTP
                }
                val algorithm = when (item.stringValue("algorithm", "SHA1").uppercase()) {
                    "SHA256" -> OtpAlgorithm.SHA256
                    "SHA512" -> OtpAlgorithm.SHA512
                    else -> OtpAlgorithm.SHA1
                }
                add(
                    NyaImportedOtp(
                        id = id,
                        type = type,
                        issuer = item.stringValue("issuer").trim(),
                        username = item.stringValue("username").trim(),
                        secret = secret,
                        algorithm = algorithm,
                        digits = item.optInt("digits", 6).coerceIn(6, 8),
                        periodSeconds = item.optLong("period", 30L).coerceAtLeast(1L),
                        counter = item.optLong("counter", 0L).coerceAtLeast(0L),
                    )
                )
            }
        }
    }

    private fun parseHosts(
        sessions: JSONObject,
        masterKey: ByteArray?,
        accounts: List<NyaImportedAccount>,
        sshKeys: List<NyaImportedSshKey>,
        otpAccounts: List<NyaImportedOtp>,
    ): NyaBackupImportResult {
        val connections = sessions.optJSONArray("connections") ?: JSONArray()
        val groups = parseGroups(sessions.optJSONArray("groups") ?: JSONArray())
        val groupsById = groups.associateBy(ImportedGroup::id)
        val categories = groups
            .mapNotNull { resolveGroupPath(it.id, groupsById) }
            .distinct()
        val accountsById = accounts.associateBy(NyaImportedAccount::id)
        val sshKeyIds = sshKeys.mapTo(mutableSetOf(), NyaImportedSshKey::id)
        val otpIds = otpAccounts.mapTo(mutableSetOf(), NyaImportedOtp::id)
        val hosts = mutableListOf<HostProfile>()
        val passwordsByHostId = mutableMapOf<String, String>()
        var skipped = 0

        for (index in 0 until connections.length()) {
            val connection = connections.optJSONObject(index)
            if (connection == null || connection.stringValue("type") != "ssh") {
                skipped += 1
                continue
            }

            val host = connection.stringValue("host").trim()
            val name = connection.stringValue("name").trim()
            val port = connection.optInt("port", DEFAULT_SSH_PORT)
            if (host.isEmpty() || name.isEmpty() || port !in 1..65535) {
                skipped += 1
                continue
            }

            val sourceId = connection.stringValue("id").trim()
            val icon = connection
                .stringValue("icon")
                .trim()
                .takeIf(String::isNotEmpty)
                ?.takeIf { !it.startsWith("data:image/", ignoreCase = true) }
                ?.takeIf { it.length <= MAX_PORTABLE_ICON_KEY_LENGTH }
            val hostId = sourceId.ifEmpty { UUID.randomUUID().toString() }
            val auth = connection.optJSONObject("auth")
            val rawAccountId = auth
                ?.stringValue("account_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: auth
                    ?.stringValue("password_id")
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
            val accountId = rawAccountId?.takeIf(accountsById::containsKey)
            val authMode = when (auth?.stringValue("mode", "password")) {
                "none" -> SshAuthMode.NONE
                "key" -> SshAuthMode.PUBLIC_KEY
                "agent" -> SshAuthMode.AGENT
                else -> SshAuthMode.PASSWORD
            }
            val inlineCiphertext = auth
                ?.stringValue("password")
                ?.takeIf(String::isNotEmpty)
            val inlinePassword = inlineCiphertext
                ?.let { value ->
                    // GPUI exports load_sessions(): has_password=false means
                    // plaintext inside the already encrypted backup envelope.
                    // Older snapshots can still contain an encrypted value.
                    if (auth.opt("has_password") == false) {
                        decryptSecretOrNull(value, masterKey) ?: value
                    } else {
                        decryptSecret(value, masterKey)
                    }
                }
            if (inlinePassword != null) passwordsByHostId[hostId] = inlinePassword
            val passwordSource = when {
                auth?.stringValue("password_source") == "account" ->
                    if (accountId != null) PasswordSource.ACCOUNT else PasswordSource.PROMPT
                inlineCiphertext != null -> PasswordSource.CONNECTION
                auth?.stringValue("password_source") == "connection" -> PasswordSource.PROMPT
                accountId != null -> PasswordSource.ACCOUNT
                else -> PasswordSource.PROMPT
            }
            val keyId = auth
                ?.stringValue("key_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(sshKeyIds::contains)
            val otpId = auth
                ?.stringValue("otp_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(otpIds::contains)

            hosts += HostProfile(
                id = hostId,
                name = name,
                hostname = host,
                port = port,
                username = connection.stringValue("username", DEFAULT_SSH_USER).trim(),
                category = connection.stringValue("group_id")
                    .trim()
                    .takeIf(String::isNotEmpty)
                    ?.let { resolveGroupPath(it, groupsById) },
                icon = icon,
                iconAutoDetect = connection.optBoolean("icon_auto_detect", icon == null),
                auth = SshAuthConfig(
                    mode = authMode,
                    accountId = accountId,
                    useAccountUsername = auth?.stringValue("username_source") != "connection",
                    passwordSource = passwordSource,
                    keyId = keyId,
                    otpId = otpId,
                    autoFillOtp = auth?.optBoolean("auto_fill_otp", false) ?: false,
                    allowRuntimePrompt = true,
                ),
            )
        }

        if (hosts.isEmpty()) {
            throw NyaBackupImportException(NyaBackupImportError.NO_SSH_HOSTS)
        }

        return NyaBackupImportResult(
            hosts = hosts,
            categories = categories,
            passwordsByHostId = passwordsByHostId,
            accounts = accounts,
            sshKeys = sshKeys,
            otpAccounts = otpAccounts,
            skippedConnections = skipped,
        )
    }

    // JSONObject.optString turns JSON null into the literal "null" on Android.
    private fun JSONObject.stringValue(name: String, fallback: String = ""): String =
        opt(name) as? String ?: fallback

    private fun decryptSecret(encoded: String, masterKey: ByteArray?): String {
        return decryptSecretOrNull(encoded, masterKey)
            ?: throw NyaBackupImportException(NyaBackupImportError.CREDENTIALS_FAILED)
    }

    private fun decryptSecretOrNull(encoded: String, masterKey: ByteArray?): String? {
        val plaintext = masterKey?.let { key ->
            val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
            raw?.let { decryptAesGcm(it, key) }
        } ?: return null
        return try {
            String(plaintext, Charsets.UTF_8)
        } finally {
            plaintext.fill(0)
        }
    }

    private fun decryptAesGcm(payload: ByteArray, key: ByteArray): ByteArray? {
        if (payload.size < GCM_NONCE_BYTES + GCM_TAG_BYTES || key.size != MASTER_KEY_BYTES) {
            return null
        }
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, payload, 0, GCM_NONCE_BYTES),
            )
            cipher.doFinal(payload, GCM_NONCE_BYTES, payload.size - GCM_NONCE_BYTES)
        }.getOrNull()
    }

    private fun parseGroups(groups: JSONArray): List<ImportedGroup> = buildList {
        for (index in 0 until groups.length()) {
            val group = groups.optJSONObject(index) ?: continue
            val id = group.stringValue("id").trim()
            val name = group.stringValue("name").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            add(
                ImportedGroup(
                    id = id,
                    name = name,
                    parentId = group.stringValue("parent_id")
                        .trim()
                        .takeIf(String::isNotEmpty),
                )
            )
        }
    }

    private fun resolveGroupPath(
        groupId: String,
        groupsById: Map<String, ImportedGroup>,
    ): String? {
        val names = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        var currentId: String? = groupId
        while (currentId != null && visited.add(currentId)) {
            val group = groupsById[currentId] ?: break
            names += group.name
            currentId = group.parentId
        }
        return names
            .asReversed()
            .takeIf(List<String>::isNotEmpty)
            ?.joinToString(CATEGORY_PATH_SEPARATOR)
    }

    private data class ImportedGroup(
        val id: String,
        val name: String,
        val parentId: String?,
    )

    private fun readLimited(input: InputStream): ByteArray {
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

    private fun ByteArray.isZipPayload(): Boolean =
        size >= 4 &&
            this[0] == 'P'.code.toByte() &&
            this[1] == 'K'.code.toByte() &&
            this[2] == 0x03.toByte() &&
            this[3] == 0x04.toByte()

    private fun ByteArray.indexOf(needle: ByteArray, fromIndex: Int): Int {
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

    private fun Byte.isBase64Byte(): Boolean {
        val value = toInt() and 0xff
        return value in 'A'.code..'Z'.code ||
            value in 'a'.code..'z'.code ||
            value in '0'.code..'9'.code ||
            value == '+'.code ||
            value == '/'.code ||
            value == '='.code
    }

    private fun findJsonObjectEnd(bytes: ByteArray, start: Int): Int {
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

    private companion object {
        const val SNAPSHOT_REDB_NAME = "snapshot.redb"
        const val GCM_NONCE_BYTES = 12
        const val GCM_TAG_BYTES = 16
        const val GCM_TAG_BITS = 128
        const val MASTER_KEY_BYTES = 32
        // 12-byte nonce + 32-byte master key + 16-byte tag, encoded as Base64.
        const val WRAPPED_MASTER_KEY_BASE64_LENGTH = 80
        const val MAX_PORTABLE_ICON_KEY_LENGTH = 128
        const val DEFAULT_SSH_PORT = 22
        const val DEFAULT_SSH_USER = "root"
        const val CATEGORY_PATH_SEPARATOR = " / "
        const val MAX_PAYLOAD_BYTES = 64 * 1024 * 1024

        val MASTER_KEY_PREFIXES = listOf(
            "nyaterm-key-wrap-v1:",
            "dragonfly-key-wrap-v1:",
        )
        val SESSION_ROOT_PREFIXES = listOf(
            """{"custom_icons":""".toByteArray(Charsets.UTF_8),
            """{"groups":""".toByteArray(Charsets.UTF_8),
            """{"connections":""".toByteArray(Charsets.UTF_8),
        )
        val PASSWORDS_ROOT_PREFIX = """{"passwords":""".toByteArray(Charsets.UTF_8)
        val KEYS_ROOT_PREFIX = """{"keys":""".toByteArray(Charsets.UTF_8)
        val OTP_ROOT_PREFIX = """{"entries":""".toByteArray(Charsets.UTF_8)
    }
}
