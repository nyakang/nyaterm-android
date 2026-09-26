package com.nyakang.nyaterm.core.backup

import android.content.Context
import android.net.Uri
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.host.HostProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.crypto.AEADBadTagException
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
}

class NyaBackupImportException(
    val reason: NyaBackupImportError,
    cause: Throwable? = null,
) : Exception(reason.name, cause)

data class NyaImportedAccount(
    val id: String,
    val name: String,
    val username: String,
    val password: String?,
)

data class NyaImportedSshKey(
    val id: String,
    val name: String,
    val privateKey: String,
    val passphrase: String?,
    val certificate: String?,
)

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

data class NyaBackupImportResult(
    val hosts: List<HostProfile>,
    val categories: List<String>,
    val passwordsByHostId: Map<String, String>,
    val accounts: List<NyaImportedAccount>,
    val sshKeys: List<NyaImportedSshKey>,
    val otpAccounts: List<NyaImportedOtp>,
    val skippedConnections: Int,
)

/**
 * Imports the SSH portion of a desktop NyaTerm .nya backup.
 *
 * Desktop backups are AES-256-GCM encrypted using
 * SHA-256("nyaterm-cloud-snapshot-v1:" + masterPassword). The decrypted payload
 * is normally a zip containing snapshot.redb. The redb snapshot stores each
 * portable entity as a UTF-8 JSON value; for Android we currently restore the
 * sessions entity and map SSH saved connections plus their group hierarchy to
 * [HostProfile].
 *
 * Keep this implementation aligned with:
 * temp/nyaterm-tauri/src-tauri/src/core/backup.rs
 * temp/nyaterm-tauri/src-tauri/src/core/cloud_sync/crypto.rs
 * temp/nyaterm-tauri/src-tauri/src/core/portable_snapshot/codec.rs
 */
class NyaBackupImporter(
    private val context: Context,
) {
    suspend fun importHosts(uri: Uri, masterPassword: String): NyaBackupImportResult =
        withContext(Dispatchers.IO) {
            val encrypted = try {
                context.contentResolver.openInputStream(uri)?.use(::readLimited)
                    ?: throw NyaBackupImportException(NyaBackupImportError.READ_FAILED)
            } catch (error: NyaBackupImportException) {
                throw error
            } catch (error: Throwable) {
                throw NyaBackupImportException(NyaBackupImportError.READ_FAILED, error)
            }

            val decrypted = decryptSnapshot(encrypted, masterPassword)
            val redb = if (decrypted.isZipPayload()) {
                extractSnapshotRedb(decrypted)
            } else {
                decrypted
            }
            val sessions = extractSessionsEntity(redb)
                ?: throw NyaBackupImportException(NyaBackupImportError.SNAPSHOT_MISSING)
            val masterKey = extractSnapshotMasterKey(redb, masterPassword)
            val accounts = extractPasswordsEntity(redb)
                ?.let { parseSavedAccounts(it, masterKey) }
                .orEmpty()
            val sshKeys = extractKeysEntity(redb)
                ?.let { parseSshKeys(it, masterKey) }
                .orEmpty()
            val otpAccounts = extractOtpEntity(redb)
                ?.let { parseOtpAccounts(it, masterKey) }
                .orEmpty()

            parseHosts(
                sessions = sessions,
                masterKey = masterKey,
                accounts = accounts,
                sshKeys = sshKeys,
                otpAccounts = otpAccounts,
            )
        }

    private fun decryptSnapshot(ciphertext: ByteArray, masterPassword: String): ByteArray {
        if (masterPassword.isEmpty() || ciphertext.size < MIN_ENCRYPTED_BYTES) {
            throw NyaBackupImportException(NyaBackupImportError.INVALID_FILE)
        }

        var lastError: Throwable? = null
        for (prefix in SNAPSHOT_KEY_PREFIXES) {
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest((prefix + masterPassword).toByteArray(Charsets.UTF_8))
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val nonce = ciphertext.copyOfRange(0, GCM_NONCE_BYTES)
                val payload = ciphertext.copyOfRange(GCM_NONCE_BYTES, ciphertext.size)
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(digest, "AES"),
                    GCMParameterSpec(GCM_TAG_BITS, nonce),
                )
                return cipher.doFinal(payload)
            } catch (error: AEADBadTagException) {
                lastError = error
            } catch (error: Throwable) {
                lastError = error
            }
        }

        throw NyaBackupImportException(NyaBackupImportError.WRONG_PASSWORD, lastError)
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
     * serde_json from SessionsConfig, whose first field is "groups".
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
        var runStart = -1
        for (index in 0..redb.size) {
            val isCandidateByte = index < redb.size && redb[index].isBase64Byte()
            if (isCandidateByte) {
                if (runStart < 0) runStart = index
                continue
            }
            if (runStart < 0) continue

            val length = index - runStart
            if (length in MIN_BASE64_TOKEN_LENGTH..MAX_BASE64_TOKEN_LENGTH && length % 4 == 0) {
                val encoded = String(redb, runStart, length, Charsets.US_ASCII)
                val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
                if (raw != null && raw.size > GCM_NONCE_BYTES + GCM_TAG_BYTES) {
                    for (prefix in MASTER_KEY_PREFIXES) {
                        val wrappingKey = MessageDigest.getInstance("SHA-256")
                            .digest((prefix + masterPassword).toByteArray(Charsets.UTF_8))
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
    }

    private fun parseSavedAccounts(
        passwords: JSONObject,
        masterKey: ByteArray?,
    ): List<NyaImportedAccount> {
        val array = passwords.optJSONArray("passwords") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id").trim()
                if (id.isEmpty()) continue
                val password = item.optString("password")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
                add(
                    NyaImportedAccount(
                        id = id,
                        name = item.optString("name").trim().ifEmpty { item.optString("username").trim() },
                        username = item.optString("username").trim(),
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
                val id = item.optString("id").trim()
                val name = item.optString("name").trim()
                if (id.isEmpty() || name.isEmpty()) continue
                val privateKey = item.optString("key")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
                    ?: continue
                val passphrase = item.optString("passphrase")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
                val certificate = item.optString("cert")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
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
                val id = item.optString("id").trim()
                if (id.isEmpty()) continue
                val secret = item.optString("secret")
                    .takeIf(String::isNotBlank)
                    ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
                    ?: continue
                val type = when (item.optString("otp_type").lowercase()) {
                    "hotp" -> OtpType.HOTP
                    else -> OtpType.TOTP
                }
                val algorithm = when (item.optString("algorithm", "SHA1").uppercase()) {
                    "SHA256" -> OtpAlgorithm.SHA256
                    "SHA512" -> OtpAlgorithm.SHA512
                    else -> OtpAlgorithm.SHA1
                }
                add(
                    NyaImportedOtp(
                        id = id,
                        type = type,
                        issuer = item.optString("issuer").trim(),
                        username = item.optString("username").trim(),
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
            if (connection == null || connection.optString("type") != "ssh") {
                skipped += 1
                continue
            }

            val host = connection.optString("host").trim()
            val name = connection.optString("name").trim()
            val port = connection.optInt("port", DEFAULT_SSH_PORT)
            if (host.isEmpty() || name.isEmpty() || port !in 1..65535) {
                skipped += 1
                continue
            }

            val sourceId = connection.optString("id").trim()
            val icon = connection
                .optString("icon")
                .trim()
                .takeIf(String::isNotEmpty)
                ?.takeIf { !it.startsWith("data:image/", ignoreCase = true) }
                ?.takeIf { it.length <= MAX_PORTABLE_ICON_KEY_LENGTH }
            val hostId = sourceId.ifEmpty { UUID.randomUUID().toString() }
            val auth = connection.optJSONObject("auth")
            val rawAccountId = auth
                ?.optString("account_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?: auth
                    ?.optString("password_id")
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
            val accountId = rawAccountId?.takeIf(accountsById::containsKey)
            val authMode = when (auth?.optString("mode", "password")) {
                "none" -> SshAuthMode.NONE
                "key" -> SshAuthMode.PUBLIC_KEY
                "agent" -> SshAuthMode.AGENT
                else -> SshAuthMode.PASSWORD
            }
            val inlineCiphertext = auth
                ?.optString("password")
                ?.takeIf(String::isNotBlank)
            val inlinePassword = inlineCiphertext
                ?.let { encrypted -> masterKey?.let { decryptSecret(encrypted, it) } }
            if (inlinePassword != null) passwordsByHostId[hostId] = inlinePassword
            val passwordSource = when {
                inlineCiphertext != null -> PasswordSource.CONNECTION
                auth?.optString("password_source") == "connection" -> PasswordSource.PROMPT
                accountId != null -> PasswordSource.ACCOUNT
                else -> PasswordSource.PROMPT
            }
            val keyId = auth
                ?.optString("key_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(sshKeyIds::contains)
            val otpId = auth
                ?.optString("otp_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(otpIds::contains)

            hosts += HostProfile(
                id = hostId,
                name = name,
                hostname = host,
                port = port,
                username = connection.optString("username", DEFAULT_SSH_USER).trim(),
                category = connection.optString("group_id")
                    .trim()
                    .takeIf(String::isNotEmpty)
                    ?.let { resolveGroupPath(it, groupsById) },
                icon = icon,
                iconAutoDetect = connection.optBoolean("icon_auto_detect", icon == null),
                auth = SshAuthConfig(
                    mode = authMode,
                    accountId = accountId,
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

    private fun decryptSecret(encoded: String, masterKey: ByteArray): String? {
        val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull() ?: return null
        return decryptAesGcm(raw, masterKey)
            ?.let { runCatching { String(it, Charsets.UTF_8) }.getOrNull() }
    }

    private fun decryptAesGcm(payload: ByteArray, key: ByteArray): ByteArray? {
        if (payload.size <= GCM_NONCE_BYTES + GCM_TAG_BYTES || key.size != MASTER_KEY_BYTES) {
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
            val id = group.optString("id").trim()
            val name = group.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            add(
                ImportedGroup(
                    id = id,
                    name = name,
                    parentId = group.optString("parent_id")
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
        const val MIN_ENCRYPTED_BYTES = GCM_NONCE_BYTES + 16
        const val MIN_BASE64_TOKEN_LENGTH = 40
        const val MAX_BASE64_TOKEN_LENGTH = 4096
        const val MAX_PORTABLE_ICON_KEY_LENGTH = 128
        const val DEFAULT_SSH_PORT = 22
        const val DEFAULT_SSH_USER = "root"
        const val CATEGORY_PATH_SEPARATOR = " / "
        const val MAX_PAYLOAD_BYTES = 64 * 1024 * 1024

        val SNAPSHOT_KEY_PREFIXES = listOf(
            "nyaterm-cloud-snapshot-v1:",
            "dragonfly-cloud-snapshot-v1:",
        )
        val MASTER_KEY_PREFIXES = listOf(
            "nyaterm-key-wrap-v1:",
            "dragonfly-key-wrap-v1:",
        )
        val SESSION_ROOT_PREFIXES = listOf(
            """{"groups":""".toByteArray(Charsets.UTF_8),
            """{"connections":""".toByteArray(Charsets.UTF_8),
        )
        val PASSWORDS_ROOT_PREFIX = """{"passwords":""".toByteArray(Charsets.UTF_8)
        val KEYS_ROOT_PREFIX = """{"keys":""".toByteArray(Charsets.UTF_8)
        val OTP_ROOT_PREFIX = """{"entries":""".toByteArray(Charsets.UTF_8)
    }
}
