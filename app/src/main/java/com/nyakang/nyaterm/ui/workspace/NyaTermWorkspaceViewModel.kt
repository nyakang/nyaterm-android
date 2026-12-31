package com.nyakang.nyaterm.ui.workspace

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.core.auth.*
import com.nyakang.nyaterm.core.backup.BackupMergeMode
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.workspace.SavedForward

typealias NyaTermWorkspaceState = com.nyakang.nyaterm.core.workspace.WorkspaceState

/** UI adapter; persistence and its lifetime are owned by the application repository. */
class NyaTermWorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = (application as NyaTermApplication).workspaceRepository
    val state = repository.state

    suspend fun ensureLoaded() = repository.ensureLoaded()

    fun dismissError() = repository.dismissError()

    suspend fun previewQuickCommands(uri: Uri, password: String) = repository.previewQuickCommands(uri, password)
    suspend fun importQuickCommands(library: com.nyakang.nyaterm.core.commands.QuickCommandLibrary, mode: com.nyakang.nyaterm.core.commands.QuickCommandMergeMode) = repository.importQuickCommands(library, mode)
    suspend fun saveQuickCommand(command: com.nyakang.nyaterm.core.commands.QuickCommand) = repository.saveQuickCommand(command)
    suspend fun deleteQuickCommand(id: String) = repository.deleteQuickCommand(id)
    suspend fun saveCommandCategory(category: com.nyakang.nyaterm.core.commands.QuickCommandCategory) = repository.saveCommandCategory(category)
    suspend fun deleteCommandCategory(id: String) = repository.deleteCommandCategory(id)
    fun recordQuickCommandUse(id: String) = repository.recordQuickCommandUse(id)

    internal suspend fun updateForward(old: SavedForward?, new: SavedForward?) =
        repository.updateForward(old, new)

    fun saveHost(host: HostProfile) = repository.saveHost(host)

    fun saveHost(host: HostProfile, base: HostProfile?) = repository.saveHost(host, base)

    fun saveHostFromEditor(host: HostProfile, connectionPassword: String?) =
        repository.saveHostFromEditor(host, connectionPassword)

    fun applyAutoDetectedHostIcon(hostId: String, iconKey: String) =
        repository.applyAutoDetectedHostIcon(hostId, iconKey)

    fun replaceHosts(hosts: List<HostProfile>) = repository.replaceHosts(hosts)

    fun replaceHosts(hosts: List<HostProfile>, base: List<HostProfile>) =
        repository.replaceHosts(hosts, base)

    fun replaceCategories(categories: List<String>) = repository.replaceCategories(categories)

    suspend fun previewBackup(uri: Uri, masterPassword: String) =
        repository.previewBackup(uri, masterPassword)

    suspend fun exportBackup(uri: Uri, password: String) = repository.exportBackup(uri, password)

    suspend fun applyBackup(imported: NyaBackupImportResult, mode: BackupMergeMode) =
        repository.applyBackup(imported, mode)

    suspend fun resolveHostIdentity(host: HostProfile) = repository.resolveHostIdentity(host)

    suspend fun saveAccount(
        existing: SavedAccount?,
        name: String,
        username: String,
        password: String,
    ) = repository.saveAccount(existing, name, username, password)

    suspend fun deleteAccount(account: SavedAccount) = repository.deleteAccount(account)

    suspend fun addKey(name: String, privateKeyText: String, passphraseText: String) =
        repository.addKey(name, privateKeyText, passphraseText)

    suspend fun deleteKey(key: SshKey) = repository.deleteKey(key)

    suspend fun saveOtp(
        existing: OtpAccount?,
        type: OtpType,
        issuer: String,
        username: String,
        secret: String,
        algorithm: OtpAlgorithm,
        digits: Int,
        period: Long,
        counter: Long,
    ) =
        repository.saveOtp(
            existing,
            type,
            issuer,
            username,
            secret,
            algorithm,
            digits,
            period,
            counter,
        )

    suspend fun deleteOtp(otp: OtpAccount) = repository.deleteOtp(otp)

    suspend fun deleteKnownHost(knownHost: KnownHostRecord) = repository.deleteKnownHost(knownHost)

    suspend fun clearKnownHosts() = repository.clearKnownHosts()
}
