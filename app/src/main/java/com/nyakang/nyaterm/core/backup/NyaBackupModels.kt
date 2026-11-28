package com.nyakang.nyaterm.core.backup

import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.host.HostProfile

enum class NyaBackupImportError {
    INVALID_FILE,
    WRONG_PASSWORD,
    SNAPSHOT_MISSING,
    NO_SSH_HOSTS,
    FILE_TOO_LARGE,
    READ_FAILED,
    CREDENTIALS_FAILED,
    COMMANDS_MISSING,
    AMBIGUOUS_COMMANDS,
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
    val quickCommands: com.nyakang.nyaterm.core.commands.QuickCommandLibrary? = null,
    @kotlinx.serialization.Transient
    val commandMergeMode: com.nyakang.nyaterm.core.commands.QuickCommandMergeMode = com.nyakang.nyaterm.core.commands.QuickCommandMergeMode.SKIP_EXISTING,
)
