package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.host.HostProfile
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

internal fun parseSavedAccounts(
    passwords: JSONObject,
    masterKey: ByteArray?,
): List<NyaImportedAccount> {
    val array = passwords.optJSONArray("passwords") ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.stringValue("id").trim()
            if (id.isEmpty()) continue
            val password =
                item.stringValue("password").takeIf(String::isNotBlank)?.let { encrypted ->
                    decryptSecret(encrypted, masterKey)
                }
            add(
                NyaImportedAccount(
                    id = id,
                    name =
                        item.stringValue("name").trim().ifEmpty {
                            item.stringValue("username").trim()
                        },
                    username = item.stringValue("username").trim(),
                    password = password,
                )
            )
        }
    }
}

internal fun parseSshKeys(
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
            val privateKey =
                item.stringValue("key").takeIf(String::isNotBlank)?.let { encrypted ->
                    decryptSecret(encrypted, masterKey)
                } ?: continue
            val passphrase =
                item.stringValue("passphrase").takeIf(String::isNotBlank)?.let { encrypted ->
                    decryptSecret(encrypted, masterKey)
                }
            val certificate =
                item.stringValue("cert").takeIf(String::isNotBlank)?.let { encrypted ->
                    decryptSecret(encrypted, masterKey)
                }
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

internal fun parseOtpAccounts(
    otp: JSONObject,
    masterKey: ByteArray?,
): List<NyaImportedOtp> {
    val array = otp.optJSONArray("entries") ?: return emptyList()
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.stringValue("id").trim()
            if (id.isEmpty()) continue
            val secret =
                item.stringValue("secret").takeIf(String::isNotBlank)?.let { encrypted ->
                    decryptSecret(encrypted, masterKey)
                } ?: continue
            val type =
                when (item.stringValue("otp_type").lowercase()) {
                    "hotp" -> OtpType.HOTP
                    else -> OtpType.TOTP
                }
            val algorithm =
                when (item.stringValue("algorithm", "SHA1").uppercase()) {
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

internal fun parseHosts(
    sessions: JSONObject,
    masterKey: ByteArray?,
    accounts: List<NyaImportedAccount>,
    sshKeys: List<NyaImportedSshKey>,
    otpAccounts: List<NyaImportedOtp>,
): NyaBackupImportResult {
    val connections = sessions.optJSONArray("connections") ?: JSONArray()
    val groups = parseGroups(sessions.optJSONArray("groups") ?: JSONArray())
    val groupsById = groups.associateBy(ImportedGroup::id)
    val categories = groups.mapNotNull { resolveGroupPath(it.id, groupsById) }.distinct()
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
        val icon =
            connection
                .stringValue("icon")
                .trim()
                .takeIf(String::isNotEmpty)
                ?.takeIf { !it.startsWith("data:image/", ignoreCase = true) }
                ?.takeIf { it.length <= MAX_PORTABLE_ICON_KEY_LENGTH }
        val hostId = sourceId.ifEmpty { UUID.randomUUID().toString() }
        val auth = connection.optJSONObject("auth")
        val rawAccountId =
            auth?.stringValue("account_id")?.trim()?.takeIf(String::isNotEmpty)
                ?: auth?.stringValue("password_id")?.trim()?.takeIf(String::isNotEmpty)
        val accountId = rawAccountId?.takeIf(accountsById::containsKey)
        val authMode =
            when (auth?.stringValue("mode", "password")) {
                "none" -> SshAuthMode.NONE
                "key" -> SshAuthMode.PUBLIC_KEY
                "agent" -> SshAuthMode.AGENT
                else -> SshAuthMode.PASSWORD
            }
        val inlineCiphertext = auth?.stringValue("password")?.takeIf(String::isNotEmpty)
        val inlinePassword = inlineCiphertext?.let { value ->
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
        val passwordSource =
            when {
                auth?.stringValue("password_source") == "account" ->
                    if (accountId != null) PasswordSource.ACCOUNT else PasswordSource.PROMPT
                inlineCiphertext != null -> PasswordSource.CONNECTION
                auth?.stringValue("password_source") == "connection" -> PasswordSource.PROMPT
                accountId != null -> PasswordSource.ACCOUNT
                else -> PasswordSource.PROMPT
            }
        val keyId =
            auth
                ?.stringValue("key_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(sshKeyIds::contains)
        val otpId =
            auth
                ?.stringValue("otp_id")
                ?.trim()
                ?.takeIf(String::isNotEmpty)
                ?.takeIf(otpIds::contains)

        hosts +=
            HostProfile(
                id = hostId,
                name = name,
                hostname = host,
                port = port,
                username = connection.stringValue("username", DEFAULT_SSH_USER).trim(),
                category =
                    connection.stringValue("group_id").trim().takeIf(String::isNotEmpty)?.let {
                        resolveGroupPath(it, groupsById)
                    },
                icon = icon,
                iconAutoDetect = connection.optBoolean("icon_auto_detect", icon == null),
                auth =
                    SshAuthConfig(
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
internal fun JSONObject.stringValue(name: String, fallback: String = ""): String =
    opt(name) as? String ?: fallback

internal fun decryptSecret(encoded: String, masterKey: ByteArray?): String {
    return decryptSecretOrNull(encoded, masterKey)
        ?: throw NyaBackupImportException(NyaBackupImportError.CREDENTIALS_FAILED)
}

internal fun decryptSecretOrNull(encoded: String, masterKey: ByteArray?): String? {
    val plaintext =
        masterKey?.let { key ->
            val raw = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull()
            raw?.let { decryptAesGcm(it, key) }
        } ?: return null
    return try {
        String(plaintext, Charsets.UTF_8)
    } finally {
        plaintext.fill(0)
    }
}

internal fun decryptAesGcm(payload: ByteArray, key: ByteArray): ByteArray? {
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
    }
        .getOrNull()
}

internal fun parseGroups(groups: JSONArray): List<ImportedGroup> = buildList {
    for (index in 0 until groups.length()) {
        val group = groups.optJSONObject(index) ?: continue
        val id = group.stringValue("id").trim()
        val name = group.stringValue("name").trim()
        if (id.isEmpty() || name.isEmpty()) continue
        add(
            ImportedGroup(
                id = id,
                name = name,
                parentId = group.stringValue("parent_id").trim().takeIf(String::isNotEmpty),
            )
        )
    }
}

internal fun resolveGroupPath(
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

internal data class ImportedGroup(
    val id: String,
    val name: String,
    val parentId: String?,
)
