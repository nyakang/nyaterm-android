package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshKey
import kotlinx.coroutines.launch

private enum class SecurityAuthTab(val labelRes: Int) {
    ACCOUNTS(R.string.security_tab_accounts),
    KEYS(R.string.security_tab_keys),
    OTP(R.string.security_tab_otp),
    KNOWN_HOSTS(R.string.security_tab_known_hosts),
}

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
    onSaveOtp: suspend (OtpAccount?, OtpType, String, String, String, OtpAlgorithm, Int, Long, Long) -> Boolean,
    onDeleteOtp: suspend (OtpAccount) -> Unit,
    onDeleteKnownHost: suspend (KnownHostRecord) -> Unit,
    onClearKnownHosts: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var selectedTabName by rememberSaveable { mutableStateOf(SecurityAuthTab.ACCOUNTS.name) }
    val selectedTab = runCatching {
        SecurityAuthTab.valueOf(selectedTabName)
    }.getOrDefault(SecurityAuthTab.ACCOUNTS)

    var editingAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var accountName by remember { mutableStateOf("") }
    var accountUsername by remember { mutableStateOf("") }
    var accountPassword by remember { mutableStateOf("") }

    var showKeyDialog by remember { mutableStateOf(false) }
    var keyName by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf("") }
    var keyPassphrase by remember { mutableStateOf("") }
    var keyInvalid by remember { mutableStateOf(false) }

    var editingOtp by remember { mutableStateOf<OtpAccount?>(null) }
    var showOtpDialog by remember { mutableStateOf(false) }
    var otpIssuer by remember { mutableStateOf("") }
    var otpUsername by remember { mutableStateOf("") }
    var otpSecret by remember { mutableStateOf("") }
    var otpTypeName by remember { mutableStateOf(OtpType.TOTP.name) }
    var otpAlgorithmName by remember { mutableStateOf(OtpAlgorithm.SHA1.name) }
    var otpDigits by remember { mutableStateOf("6") }
    var otpPeriod by remember { mutableStateOf("30") }
    var otpCounter by remember { mutableStateOf("0") }
    var otpInvalid by remember { mutableStateOf(false) }
    var showOtpTypeDialog by remember { mutableStateOf(false) }
    var showOtpAlgorithmDialog by remember { mutableStateOf(false) }

    var deletingAccount by remember { mutableStateOf<SavedAccount?>(null) }
    var deletingKey by remember { mutableStateOf<SshKey?>(null) }
    var deletingOtp by remember { mutableStateOf<OtpAccount?>(null) }
    var deletingKnownHost by remember { mutableStateOf<KnownHostRecord?>(null) }
    var confirmClearKnownHosts by remember { mutableStateOf(false) }

    fun openAccount(account: SavedAccount?) {
        editingAccount = account
        accountName = account?.name.orEmpty()
        accountUsername = account?.username.orEmpty()
        accountPassword = ""
        showAccountDialog = true
    }

    fun openOtp(otp: OtpAccount?) {
        editingOtp = otp
        otpIssuer = otp?.issuer.orEmpty()
        otpUsername = otp?.username.orEmpty()
        otpSecret = ""
        otpTypeName = otp?.type?.name ?: OtpType.TOTP.name
        otpAlgorithmName = otp?.algorithm?.name ?: OtpAlgorithm.SHA1.name
        otpDigits = (otp?.digits ?: 6).toString()
        otpPeriod = (otp?.periodSeconds ?: 30L).toString()
        otpCounter = (otp?.counter ?: 0L).toString()
        otpInvalid = false
        showOtpDialog = true
    }

    NyaTermDialog(
        show = showAccountDialog,
        title = stringResource(
            if (editingAccount == null) R.string.security_account_add
            else R.string.security_account_edit
        ),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = accountName.isNotBlank() && accountUsername.isNotBlank(),
        onDismiss = {
            showAccountDialog = false
            editingAccount = null
            accountPassword = ""
        },
        onConfirm = {
            val existing = editingAccount
            val name = accountName.trim()
            val username = accountUsername.trim()
            val password = accountPassword
            scope.launch {
                onSaveAccount(existing, name, username, password)
                showAccountDialog = false
                editingAccount = null
                accountPassword = ""
            }
        },
    ) {
        NyaTermTextField(
            value = accountName,
            onValueChange = { accountName = it },
            label = stringResource(R.string.security_account_name),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = accountUsername,
            onValueChange = { accountUsername = it },
            label = stringResource(R.string.hosts_username),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = accountPassword,
            onValueChange = { accountPassword = it },
            label = if (editingAccount?.passwordSecretId != null) {
                stringResource(R.string.security_password_keep_hint)
            } else {
                stringResource(R.string.hosts_connect_password)
            },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
    }

    NyaTermDialog(
        show = showKeyDialog,
        title = stringResource(R.string.security_key_add),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = keyName.isNotBlank() && privateKey.isNotBlank(),
        onDismiss = {
            showKeyDialog = false
            keyName = ""
            privateKey = ""
            keyPassphrase = ""
            keyInvalid = false
        },
        onConfirm = {
            scope.launch {
                val saved = onAddKey(keyName.trim(), privateKey, keyPassphrase)
                if (saved) {
                    showKeyDialog = false
                    keyName = ""
                    privateKey = ""
                    keyPassphrase = ""
                    keyInvalid = false
                } else {
                    keyInvalid = true
                }
            }
        },
    ) {
        NyaTermTextField(
            value = keyName,
            onValueChange = {
                keyName = it
                keyInvalid = false
            },
            label = stringResource(R.string.security_key_name),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = privateKey,
            onValueChange = {
                privateKey = it
                keyInvalid = false
            },
            label = stringResource(R.string.security_private_key),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp),
            singleLine = false,
        )
        NyaTermTextField(
            value = keyPassphrase,
            onValueChange = {
                keyPassphrase = it
                keyInvalid = false
            },
            label = stringResource(R.string.security_key_passphrase),
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
        if (keyInvalid) {
            NyaTermText(
                text = stringResource(R.string.security_key_invalid),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }

    val otpType = runCatching { OtpType.valueOf(otpTypeName) }.getOrDefault(OtpType.TOTP)
    val otpAlgorithm = runCatching {
        OtpAlgorithm.valueOf(otpAlgorithmName)
    }.getOrDefault(OtpAlgorithm.SHA1)
    NyaTermSingleChoiceDialog(
        show = showOtpTypeDialog,
        title = stringResource(R.string.security_otp_type),
        items = OtpType.entries.map { it.name },
        selectedIndex = OtpType.entries.indexOf(otpType),
        onSelected = { index ->
            otpTypeName = OtpType.entries[index].name
            showOtpTypeDialog = false
        },
        onDismiss = { showOtpTypeDialog = false },
        dismissLabel = stringResource(R.string.close),
    )
    NyaTermSingleChoiceDialog(
        show = showOtpAlgorithmDialog,
        title = stringResource(R.string.security_otp_algorithm),
        items = OtpAlgorithm.entries.map { it.name },
        selectedIndex = OtpAlgorithm.entries.indexOf(otpAlgorithm),
        onSelected = { index ->
            otpAlgorithmName = OtpAlgorithm.entries[index].name
            showOtpAlgorithmDialog = false
        },
        onDismiss = { showOtpAlgorithmDialog = false },
        dismissLabel = stringResource(R.string.close),
    )
    NyaTermDialog(
        show = showOtpDialog,
        title = stringResource(
            if (editingOtp == null) R.string.security_otp_add else R.string.security_otp_edit
        ),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = otpIssuer.isNotBlank() &&
            (editingOtp != null || otpSecret.isNotBlank()) &&
            otpDigits.toIntOrNull() in 6..8 &&
            (otpType != OtpType.TOTP || (otpPeriod.toLongOrNull() ?: 0L) > 0L) &&
            (otpType != OtpType.HOTP || (otpCounter.toLongOrNull() ?: -1L) >= 0L),
        onDismiss = {
            showOtpDialog = false
            editingOtp = null
            otpSecret = ""
            otpInvalid = false
        },
        onConfirm = {
            val existing = editingOtp
            scope.launch {
                val saved = onSaveOtp(
                    existing,
                    otpType,
                    otpIssuer.trim(),
                    otpUsername.trim(),
                    otpSecret.trim(),
                    otpAlgorithm,
                    otpDigits.toIntOrNull() ?: 6,
                    otpPeriod.toLongOrNull() ?: 30L,
                    otpCounter.toLongOrNull() ?: 0L,
                )
                if (saved) {
                    showOtpDialog = false
                    editingOtp = null
                    otpSecret = ""
                    otpInvalid = false
                } else {
                    otpInvalid = true
                }
            }
        },
    ) {
        NyaTermTextField(
            value = otpIssuer,
            onValueChange = { otpIssuer = it; otpInvalid = false },
            label = stringResource(R.string.security_otp_issuer),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = otpUsername,
            onValueChange = { otpUsername = it; otpInvalid = false },
            label = stringResource(R.string.hosts_username),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = otpSecret,
            onValueChange = { otpSecret = it; otpInvalid = false },
            label = if (editingOtp == null) {
                stringResource(R.string.security_otp_secret)
            } else {
                stringResource(R.string.security_otp_secret_keep)
            },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
        NyaTermListItem(
            title = stringResource(R.string.security_otp_type),
            trailingText = otpType.name,
            onClick = { showOtpTypeDialog = true },
        )
        NyaTermListItem(
            title = stringResource(R.string.security_otp_algorithm),
            trailingText = otpAlgorithm.name,
            onClick = { showOtpAlgorithmDialog = true },
        )
        NyaTermTextField(
            value = otpDigits,
            onValueChange = { otpDigits = it.filter(Char::isDigit) },
            label = stringResource(R.string.security_otp_digits),
            modifier = Modifier.fillMaxWidth(),
        )
        if (otpType == OtpType.TOTP) {
            NyaTermTextField(
                value = otpPeriod,
                onValueChange = { otpPeriod = it.filter(Char::isDigit) },
                label = stringResource(R.string.security_otp_period),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            NyaTermTextField(
                value = otpCounter,
                onValueChange = { otpCounter = it.filter(Char::isDigit) },
                label = stringResource(R.string.security_otp_counter),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (otpInvalid) {
            NyaTermText(
                text = stringResource(R.string.security_otp_invalid),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }

    deletingAccount?.let { account ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.security_delete_account_title),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.close),
            onDismiss = { deletingAccount = null },
            onConfirm = {
                scope.launch {
                    onDeleteAccount(account)
                    deletingAccount = null
                }
            },
        ) {
            NyaTermText(
                text = stringResource(R.string.security_delete_account_summary, account.name),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
    }

    deletingKey?.let { key ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.security_delete_key_title),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.close),
            onDismiss = { deletingKey = null },
            onConfirm = {
                scope.launch {
                    onDeleteKey(key)
                    deletingKey = null
                }
            },
        ) {
            NyaTermText(
                text = stringResource(R.string.security_delete_key_summary, key.name),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
    }

    deletingOtp?.let { otp ->
        val label = otp.issuer.ifBlank { otp.username }.ifBlank { otp.id }
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.security_delete_otp_title),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.close),
            onDismiss = { deletingOtp = null },
            onConfirm = {
                scope.launch {
                    onDeleteOtp(otp)
                    deletingOtp = null
                }
            },
        ) {
            NyaTermText(
                text = stringResource(R.string.security_delete_otp_summary, label),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
    }

    deletingKnownHost?.let { knownHost ->
        NyaTermDialog(
            show = true,
            title = stringResource(R.string.security_delete_known_host_title),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.close),
            onDismiss = { deletingKnownHost = null },
            onConfirm = {
                scope.launch {
                    onDeleteKnownHost(knownHost)
                    deletingKnownHost = null
                }
            },
        ) {
            NyaTermText(
                text = knownHost.hostIdentifier,
                role = NyaTermTextRole.BODY,
            )
            NyaTermText(
                text = knownHost.fingerprintSha256,
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
    }

    NyaTermDialog(
        show = confirmClearKnownHosts,
        title = stringResource(R.string.security_clear_known_hosts),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = { confirmClearKnownHosts = false },
        onConfirm = {
            scope.launch {
                onClearKnownHosts()
                confirmClearKnownHosts = false
            }
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.security_clear_known_hosts_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }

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
                NyaTermText(
                    text = count.toString(),
                    role = NyaTermTextRole.CAPTION,
                    tone = NyaTermTextTone.SECONDARY,
                )
                },
            )
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 62.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (selectedTab) {
                    SecurityAuthTab.ACCOUNTS -> {
                        if (accounts.isEmpty()) {
                            item(key = "accounts-empty") {
                                NyaTermEmptyState(
                                    title = stringResource(R.string.security_accounts_empty),
                                    summary = stringResource(R.string.security_account_add_summary),
                                    icon = Icons.Rounded.Person,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            items(accounts, key = { it.id }) { account ->
                                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NyaTermListItem(
                                            title = account.name,
                                            summary = account.username,
                                            icon = Icons.Rounded.Person,
                                            trailingText = if (account.passwordSecretId != null) {
                                                stringResource(R.string.security_password_saved)
                                            } else {
                                                stringResource(R.string.security_password_none)
                                            },
                                            modifier = Modifier.weight(1f),
                                            onClick = { openAccount(account) },
                                        )
                                        SecurityDeleteButton {
                                            deletingAccount = account
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SecurityAuthTab.KEYS -> {
                        if (sshKeys.isEmpty()) {
                            item(key = "keys-empty") {
                                NyaTermEmptyState(
                                    title = stringResource(R.string.security_keys_empty),
                                    summary = stringResource(R.string.security_key_add_summary),
                                    icon = Icons.Rounded.Key,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            items(sshKeys, key = { it.id }) { key ->
                                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NyaTermListItem(
                                            title = key.name,
                                            summary = key.fingerprintSha256
                                                ?: stringResource(R.string.security_private_key_saved),
                                            icon = Icons.Rounded.Key,
                                            modifier = Modifier.weight(1f),
                                        )
                                        SecurityDeleteButton {
                                            deletingKey = key
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SecurityAuthTab.OTP -> {
                        if (otpAccounts.isEmpty()) {
                            item(key = "otp-empty") {
                                NyaTermEmptyState(
                                    title = stringResource(R.string.security_otp_empty),
                                    summary = stringResource(R.string.security_otp_add_summary),
                                    icon = Icons.Rounded.Pin,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            items(otpAccounts, key = { it.id }) { otp ->
                                val label = otp.issuer.ifBlank { otp.username }.ifBlank { otp.id }
                                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NyaTermListItem(
                                            title = label,
                                            summary = listOf(
                                                otp.type.name,
                                                otp.algorithm.name,
                                                stringResource(
                                                    R.string.security_otp_digits_value,
                                                    otp.digits,
                                                ),
                                            ).joinToString(" · "),
                                            trailingText = otp.username.takeIf(String::isNotBlank),
                                            icon = Icons.Rounded.Pin,
                                            modifier = Modifier.weight(1f),
                                            onClick = { openOtp(otp) },
                                        )
                                        SecurityDeleteButton {
                                            deletingOtp = otp
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SecurityAuthTab.KNOWN_HOSTS -> {
                        if (knownHosts.isEmpty()) {
                            item(key = "known-hosts-empty") {
                                NyaTermEmptyState(
                                    title = stringResource(R.string.security_known_hosts_empty),
                                    summary = stringResource(
                                        R.string.security_known_hosts_empty_summary
                                    ),
                                    icon = Icons.Rounded.VerifiedUser,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else {
                            items(knownHosts, key = { it.hostIdentifier }) { knownHost ->
                                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NyaTermListItem(
                                            title = knownHost.hostIdentifier,
                                            summary = knownHost.fingerprintSha256,
                                            trailingText = knownHost.keyType,
                                            icon = Icons.Rounded.VerifiedUser,
                                            modifier = Modifier.weight(1f),
                                        )
                                        SecurityDeleteButton {
                                            deletingKnownHost = knownHost
                                        }
                                    }
                                }
                            }
                            item(key = "known-hosts-clear") {
                                NyaTermSecondaryButton(
                                    text = stringResource(R.string.security_clear_known_hosts),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { confirmClearKnownHosts = true },
                                )
                            }
                        }
                    }
                }
            }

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

            when (selectedTab) {
                SecurityAuthTab.ACCOUNTS -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_account_add),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 20.dp,
                            bottom = contentPadding.calculateBottomPadding() + 20.dp,
                        ),
                    onClick = { openAccount(null) },
                )
                SecurityAuthTab.KEYS -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_key_add),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 20.dp,
                            bottom = contentPadding.calculateBottomPadding() + 20.dp,
                        ),
                    onClick = { showKeyDialog = true },
                )
                SecurityAuthTab.OTP -> SecurityAddFab(
                    contentDescription = stringResource(R.string.security_otp_add),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 20.dp,
                            bottom = contentPadding.calculateBottomPadding() + 20.dp,
                        ),
                    onClick = { openOtp(null) },
                )
                SecurityAuthTab.KNOWN_HOSTS -> Unit
            }
        }
    }
}

@Composable
private fun SecurityAuthTabs(
    selected: SecurityAuthTab,
    onSelected: (SecurityAuthTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val railBaseColor = if (isLightTheme) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val containerColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.012f else 0.065f)
        .compositeOver(railBaseColor)
    val selectedColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.105f else 0.16f)
        .compositeOver(containerColor)
    val railBorderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (isLightTheme) 0.055f else 0f,
    )
    val railShape = RoundedCornerShape(21.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .shadow(if (isLightTheme) 1.dp else 2.dp, railShape, clip = false)
            .background(containerColor, railShape)
            .border(1.dp, railBorderColor, railShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecurityAuthTab.entries.forEach { tab ->
            val isSelected = selected == tab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (isSelected) selectedColor else Color.Transparent)
                    .clickable { onSelected(tab) },
                contentAlignment = Alignment.Center,
            ) {
                NyaTermText(
                    text = stringResource(tab.labelRes),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = if (isSelected) {
                        NyaTermTextTone.ACCENT
                    } else {
                        NyaTermTextTone.SECONDARY
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SecurityDeleteButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermIcon(
            imageVector = Icons.Rounded.Delete,
            contentDescription = stringResource(R.string.delete),
            modifier = Modifier.size(22.dp),
            tone = NyaTermTextTone.ERROR,
        )
    }
}

@Composable
private fun SecurityAddFab(
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(56.dp)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = contentDescription,
            modifier = Modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
}
