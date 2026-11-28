package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.KnownHostRepository
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.backup.NyaBackupAuthInstaller
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.host.HostRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

internal class WorkspaceBackup(
    private val _state: MutableStateFlow<WorkspaceState>,
    private val authRepository: AuthRepository,
    private val secretStore: SecretStore,
    private val hostRepository: HostRepository,
    private val knownHostRepository: KnownHostRepository,
) {
    private val backupAuthInstaller = NyaBackupAuthInstaller(authRepository, secretStore)

    suspend fun applyBackup(
        imported: NyaBackupImportResult,
        mode: com.nyakang.nyaterm.core.backup.BackupMergeMode,
    ) {
        val current = _state.value
        val prepared =
            com.nyakang.nyaterm.core.backup.prepareBackupImport(
                imported,
                current.hosts,
                mode,
                current.savedAccounts,
            )
        val merge = mode != com.nyakang.nyaterm.core.backup.BackupMergeMode.REPLACE_ALL
        val installed =
            withContext(Dispatchers.IO) {
                val categories =
                    ((if (merge) current.categories else emptyList()) + imported.categories)
                        .distinct()
                val result =
                    backupAuthInstaller.install(prepared, merge) { hosts ->
                        try {
                            hostRepository.saveImportedSnapshot(
                                (if (merge) current.hosts else emptyList()) + hosts,
                                categories,
                            )
                        } catch (error: Exception) {
                            hostRepository.saveImportedSnapshot(current.hosts, current.categories)
                            throw error
                        }
                    }
                if (!merge) {
                    val obsoleteSecrets =
                        current.hosts.mapNotNull { it.auth.connectionPasswordSecretId } +
                            current.savedAccounts.mapNotNull { it.passwordSecretId } +
                            current.sshKeys.flatMap {
                                listOfNotNull(
                                    it.privateKeySecretId,
                                    it.passphraseSecretId,
                                    it.certificateSecretId,
                                )
                            } +
                            current.otpAccounts.map { it.secretId }
                    obsoleteSecrets.distinct().forEach { runCatching { secretStore.delete(it) } }
                }
                WorkspaceState(
                    hosts = (if (merge) current.hosts else emptyList()) + result.hosts,
                    categories = categories,
                    savedAccounts = authRepository.loadAccounts(),
                    sshKeys = authRepository.loadKeys(),
                    otpAccounts = authRepository.loadOtpAccounts(),
                    knownHosts = knownHostRepository.list(),
                    hostsReady = true,
                    quickCommands = current.quickCommands,
                )
            }
        _state.value = installed
    }
}
