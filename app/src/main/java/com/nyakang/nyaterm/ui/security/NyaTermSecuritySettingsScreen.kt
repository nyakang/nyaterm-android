package com.nyakang.nyaterm.ui.security

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.ui.components.NyaTermPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone

@Composable
fun NyaTermSecuritySettingsScreen(
    padding: PaddingValues,
    accounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    knownHosts: List<KnownHostRecord>,
    onBack: () -> Unit,
    onSaveAccount: suspend (SavedAccount?, String, String, String) -> Unit,
    onDeleteAccount: suspend (SavedAccount) -> Unit,
    onAddKey: suspend (String, String, String) -> Boolean,
    onDeleteKey: suspend (SshKey) -> Unit,
    onSaveOtp: suspend (
        OtpAccount?,
        OtpType,
        String,
        String,
        String,
        OtpAlgorithm,
        Int,
        Long,
        Long,
    ) -> Boolean,
    onDeleteOtp: suspend (OtpAccount) -> Unit,
    onDeleteKnownHost: suspend (KnownHostRecord) -> Unit,
    onClearKnownHosts: suspend () -> Unit,
) {
    var selectedTabName by rememberSaveable { mutableStateOf(SecurityAuthTab.ACCOUNTS.name) }
    val selectedTab = runCatching {
        SecurityAuthTab.valueOf(selectedTabName)
    }.getOrDefault(SecurityAuthTab.ACCOUNTS)

    var editingAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var editingOtp by remember { mutableStateOf<OtpAccount?>(null) }
    var showOtpDialog by remember { mutableStateOf(false) }

    var deletingAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var deletingKey by remember { mutableStateOf<SshKey?>(null) }
    var deletingOtp by remember { mutableStateOf<OtpAccount?>(null) }
    var deletingKnownHost by remember { mutableStateOf<KnownHostRecord?>(null) }
    var confirmClearKnownHosts by remember { mutableStateOf(false) }

    SecurityAccountEditorDialog(
        show = showAccountDialog,
        account = editingAccount,
        onDismiss = {
            showAccountDialog = false
            editingAccount = null
        },
        onSaveAccount = onSaveAccount,
    )

    SecurityKeyEditorDialog(
        show = showKeyDialog,
        onDismiss = { showKeyDialog = false },
        onAddKey = onAddKey,
    )

    SecurityOtpEditorDialog(
        show = showOtpDialog,
        otp = editingOtp,
        onDismiss = {
            showOtpDialog = false
            editingOtp = null
        },
        onSaveOtp = onSaveOtp,
    )

    DeleteAccountDialog(
        account = deletingAccount,
        onDismiss = { deletingAccount = null },
        onDelete = onDeleteAccount,
    )
    DeleteKeyDialog(
        key = deletingKey,
        onDismiss = { deletingKey = null },
        onDelete = onDeleteKey,
    )
    DeleteOtpDialog(
        otp = deletingOtp,
        onDismiss = { deletingOtp = null },
        onDelete = onDeleteOtp,
    )
    DeleteKnownHostDialog(
        knownHost = deletingKnownHost,
        onDismiss = { deletingKnownHost = null },
        onDelete = onDeleteKnownHost,
    )
    ClearKnownHostsDialog(
        show = confirmClearKnownHosts,
        onDismiss = { confirmClearKnownHosts = false },
        onClear = onClearKnownHosts,
    )

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(
                title = stringResource(R.string.security_auth),
                onBack = onBack,
                actions = {
                    val count = when (selectedTab) {
                        SecurityAuthTab.ACCOUNTS -> accounts.size
                        SecurityAuthTab.KEYS -> sshKeys.size
                        SecurityAuthTab.OTP -> otpAccounts.size
                        SecurityAuthTab.KNOWN_HOSTS -> knownHosts.size
                    }
                    if (count > 0) NyaTermText(
                        text = count.toString(),
                        role = NyaTermTextRole.CAPTION,
                        tone = NyaTermTextTone.SECONDARY,
                    )
                },
            )
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            SecurityAuthList(
                selectedTab = selectedTab,
                accounts = accounts,
                sshKeys = sshKeys,
                otpAccounts = otpAccounts,
                knownHosts = knownHosts,
                contentPadding = contentPadding,
                onEditAccount = { account ->
                    editingAccount = account
                    showAccountDialog = true
                },
                onDeleteAccount = { deletingAccount = it },
                onDeleteKey = { deletingKey = it },
                onEditOtp = { otp ->
                    editingOtp = otp
                    showOtpDialog = true
                },
                onDeleteOtp = { deletingOtp = it },
                onDeleteKnownHost = { deletingKnownHost = it },
                onClearKnownHosts = { confirmClearKnownHosts = true },
            )

            SecurityAuthTabs(
                selected = selectedTab,
                onSelected = { selectedTabName = it.name },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        start = 16.dp,
                        top = contentPadding.calculateTopPadding() + 4.dp,
                        end = 16.dp,
                    ),
            )

            val fabModifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp,
                )

            when (selectedTab) {
                SecurityAuthTab.ACCOUNTS -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_account_add),
                    modifier = fabModifier,
                    onClick = {
                        editingAccount = null
                        showAccountDialog = true
                    },
                )

                SecurityAuthTab.KEYS -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_key_add),
                    modifier = fabModifier,
                    onClick = { showKeyDialog = true },
                )

                SecurityAuthTab.OTP -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_otp_add),
                    modifier = fabModifier,
                    onClick = {
                        editingOtp = null
                        showOtpDialog = true
                    },
                )

                SecurityAuthTab.KNOWN_HOSTS -> Unit
            }
        }
    }
}
