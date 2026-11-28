package com.nyakang.nyaterm.core.workspace

import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile

data class WorkspaceState(
    val hosts: List<HostProfile> = emptyList(),
    val categories: List<String> = emptyList(),
    val savedAccounts: List<SavedAccount> = emptyList(),
    val sshKeys: List<SshKey> = emptyList(),
    val otpAccounts: List<OtpAccount> = emptyList(),
    val knownHosts: List<KnownHostRecord> = emptyList(),
    val hostsReady: Boolean = false,
    val errorMessage: String? = null,
    val quickCommands: com.nyakang.nyaterm.core.commands.QuickCommandLibrary = com.nyakang.nyaterm.core.commands.QuickCommandLibrary(),
)
