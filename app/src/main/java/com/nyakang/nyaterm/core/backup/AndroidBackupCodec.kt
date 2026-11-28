package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.host.HostProfile
import java.util.UUID
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/** Android portable format inside the existing authenticated Argon2id/AES-GCM envelope. */
internal object AndroidBackupCodec {
    private val marker = "NYAANDROID1\n".toByteArray()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun isNative(bytes: ByteArray) =
        bytes.size >= marker.size && marker.indices.all { bytes[it] == marker[it] }

    fun encode(result: NyaBackupImportResult): ByteArray {
        validate(result)
        return marker + json.encodeToString(result).toByteArray()
    }

    fun decode(bytes: ByteArray): NyaBackupImportResult {
        require(isNative(bytes))
        val result =
            json.decodeFromString<NyaBackupImportResult>(
                String(bytes, marker.size, bytes.size - marker.size, Charsets.UTF_8)
            )
        validate(result)
        return result
    }

    fun decodeCommands(bytes: ByteArray): com.nyakang.nyaterm.core.commands.QuickCommandLibrary? {
        require(isNative(bytes))
        val root = json.parseToJsonElement(String(bytes, marker.size, bytes.size - marker.size, Charsets.UTF_8)).jsonObject
        val commands = root["quickCommands"]?.takeUnless { it == JsonNull } ?: return null
        return json.decodeFromJsonElement<com.nyakang.nyaterm.core.commands.QuickCommandLibrary>(commands).validate()
    }

    private fun validate(result: NyaBackupImportResult) {
        result.quickCommands?.validate()
        require(result.hosts.map { it.id }.distinct().size == result.hosts.size)
        require(result.accounts.map { it.id }.distinct().size == result.accounts.size)
        require(result.sshKeys.map { it.id }.distinct().size == result.sshKeys.size)
        require(result.otpAccounts.map { it.id }.distinct().size == result.otpAccounts.size)
        require(result.passwordsByHostId.keys.all { id -> result.hosts.any { it.id == id } })
        result.otpAccounts.forEach {
            require(it.digits in 6..8 && it.periodSeconds > 0 && it.counter >= 0)
        }
        result.hosts.forEach { host ->
            require(host.jumpHostId == null || result.hosts.any { it.id == host.jumpHostId })
            require(
                host.auth.mode != com.nyakang.nyaterm.core.auth.SshAuthMode.PASSWORD ||
                    host.auth.passwordSource !=
                        com.nyakang.nyaterm.core.auth.PasswordSource.CONNECTION ||
                    result.passwordsByHostId.containsKey(host.id)
            )
            require(
                host.auth.accountId == null || result.accounts.any { it.id == host.auth.accountId }
            )
            require(host.auth.keyId == null || result.sshKeys.any { it.id == host.auth.keyId })
            require(host.auth.otpId == null || result.otpAccounts.any { it.id == host.auth.otpId })
        }
    }
}

enum class BackupMergeMode {
    KEEP_BOTH,
    SKIP_EXISTING,
    REPLACE_ALL,
}

/** New IDs prevent imported credentials from changing authentication of existing hosts. */
internal fun backupEndpoint(
    host: HostProfile,
    accountUsername: String?,
): Triple<String, Int, String> =
    Triple(
        host.hostname.lowercase(java.util.Locale.ROOT),
        host.port,
        accountUsername?.takeIf { host.auth.useAccountUsername }?.trim()?.takeIf(String::isNotEmpty)
            ?: host.username.trim().ifEmpty { "root" },
    )

internal fun prepareBackupImport(
    result: NyaBackupImportResult,
    existing: List<HostProfile>,
    mode: BackupMergeMode,
    existingAccounts: List<com.nyakang.nyaterm.core.auth.SavedAccount> = emptyList(),
): NyaBackupImportResult {
    fun importedEndpoint(host: HostProfile) =
        backupEndpoint(host, result.accounts.firstOrNull { it.id == host.auth.accountId }?.username)
    fun existingEndpoint(host: HostProfile) =
        backupEndpoint(
            host,
            existingAccounts.firstOrNull { it.id == host.auth.accountId }?.username,
        )
    val known = existing.map(::existingEndpoint).toSet()
    val hosts =
        if (mode == BackupMergeMode.SKIP_EXISTING)
            result.hosts.filter { importedEndpoint(it) !in known }
        else result.hosts
    val hostIds = hosts.associate { it.id to UUID.randomUUID().toString() }
    val accountIds = result.accounts.associate { it.id to UUID.randomUUID().toString() }
    val keyIds = result.sshKeys.associate { it.id to UUID.randomUUID().toString() }
    val otpIds = result.otpAccounts.associate { it.id to UUID.randomUUID().toString() }
    return result.copy(
        hosts =
            hosts.map { host ->
                host.copy(
                    id = hostIds.getValue(host.id),
                    jumpHostId =
                        host.jumpHostId?.let {
                            hostIds[it]
                                ?: existing
                                    .firstOrNull { saved ->
                                        result.hosts
                                            .firstOrNull { imported -> imported.id == it }
                                            ?.let(::importedEndpoint) == existingEndpoint(saved)
                                    }
                                    ?.id
                        },
                    auth =
                        host.auth.copy(
                            connectionPasswordSecretId = null,
                            accountId = accountIds[host.auth.accountId],
                            keyId = keyIds[host.auth.keyId],
                            otpId = otpIds[host.auth.otpId],
                        ),
                )
            },
        passwordsByHostId =
            result.passwordsByHostId
                .mapNotNull { (id, password) -> hostIds[id]?.let { it to password } }
                .toMap(),
        accounts = result.accounts.map { it.copy(id = accountIds.getValue(it.id)) },
        sshKeys = result.sshKeys.map { it.copy(id = keyIds.getValue(it.id)) },
        otpAccounts = result.otpAccounts.map { it.copy(id = otpIds.getValue(it.id)) },
        skippedConnections = result.skippedConnections + result.hosts.size - hosts.size,
    )
}
