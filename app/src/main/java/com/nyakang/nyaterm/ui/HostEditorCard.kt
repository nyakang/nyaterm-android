package com.nyakang.nyaterm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile
import java.util.UUID

@Composable
internal fun HostEditorCard(
    selectedCategory: String?,
    savedAccounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    onSaveHost: (HostProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    var hostName by rememberSaveable { mutableStateOf("") }
    var hostname by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var portText by rememberSaveable { mutableStateOf("22") }
    var authModeName by rememberSaveable { mutableStateOf(SshAuthMode.PASSWORD.name) }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedKeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedOtpId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAuthModeDialog by rememberSaveable { mutableStateOf(false) }
    var showAuthSourceDialog by rememberSaveable { mutableStateOf(false) }
    var showOtpDialog by rememberSaveable { mutableStateOf(false) }

    val authModes = listOf(
        SshAuthMode.PASSWORD,
        SshAuthMode.PUBLIC_KEY,
        SshAuthMode.NONE,
    )
    val authMode = runCatching {
        SshAuthMode.valueOf(authModeName)
    }.getOrDefault(SshAuthMode.PASSWORD)
    val authModeLabels = listOf(
        stringResource(R.string.hosts_auth_password),
        stringResource(R.string.hosts_auth_key),
        stringResource(R.string.hosts_auth_none),
    )

    NyaTermSingleChoiceDialog(
        show = showAuthModeDialog,
        title = stringResource(R.string.hosts_auth_method),
        items = authModeLabels,
        selectedIndex = authModes.indexOf(authMode).coerceAtLeast(0),
        onSelected = { index ->
            val mode = authModes[index]
            authModeName = mode.name
            if (mode != SshAuthMode.PASSWORD) selectedAccountId = null
            if (mode != SshAuthMode.PUBLIC_KEY) selectedKeyId = null
            showAuthModeDialog = false
        },
        onDismiss = { showAuthModeDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    val authSourceItems = when (authMode) {
        SshAuthMode.PASSWORD -> listOf(stringResource(R.string.hosts_auth_prompt)) +
            savedAccounts.map { it.name }
        SshAuthMode.PUBLIC_KEY -> sshKeys.map { it.name }
        else -> emptyList()
    }
    val authSourceSelectedIndex = when (authMode) {
        SshAuthMode.PASSWORD -> selectedAccountId
            ?.let { id -> savedAccounts.indexOfFirst { it.id == id } + 1 }
            ?.takeIf { it > 0 }
            ?: 0
        SshAuthMode.PUBLIC_KEY -> selectedKeyId
            ?.let { id -> sshKeys.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: 0
        else -> 0
    }
    NyaTermSingleChoiceDialog(
        show = showAuthSourceDialog && authSourceItems.isNotEmpty(),
        title = stringResource(
            if (authMode == SshAuthMode.PUBLIC_KEY) {
                R.string.hosts_auth_key_select
            } else {
                R.string.hosts_auth_account
            }
        ),
        items = authSourceItems,
        selectedIndex = authSourceSelectedIndex,
        onSelected = { index ->
            when (authMode) {
                SshAuthMode.PASSWORD -> selectedAccountId =
                    if (index == 0) null else savedAccounts[index - 1].id
                SshAuthMode.PUBLIC_KEY -> selectedKeyId = sshKeys[index].id
                else -> Unit
            }
            showAuthSourceDialog = false
        },
        onDismiss = { showAuthSourceDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    val otpItems = listOf(stringResource(R.string.hosts_auth_otp_none)) +
        otpAccounts.map { otp ->
            listOf(otp.issuer, otp.username)
                .filter(String::isNotBlank)
                .joinToString(" · ")
                .ifBlank { otp.id }
        }
    NyaTermSingleChoiceDialog(
        show = showOtpDialog,
        title = stringResource(R.string.hosts_auth_otp),
        items = otpItems,
        selectedIndex = selectedOtpId
            ?.let { id -> otpAccounts.indexOfFirst { it.id == id } + 1 }
            ?.takeIf { it > 0 }
            ?: 0,
        onSelected = { index ->
            selectedOtpId = if (index == 0) null else otpAccounts[index - 1].id
            showOtpDialog = false
        },
        onDismiss = { showOtpDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NyaTermText(
                text = stringResource(R.string.hosts_add_title),
                role = NyaTermTextRole.TITLE,
            )
            NyaTermTextField(
                value = hostName,
                onValueChange = { hostName = it },
                label = stringResource(R.string.hosts_name),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = hostname,
                onValueChange = { hostname = it },
                label = stringResource(R.string.hosts_hostname),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = username,
                onValueChange = { username = it },
                label = stringResource(R.string.hosts_username),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = portText,
                onValueChange = { portText = it.filter(Char::isDigit) },
                label = stringResource(R.string.hosts_port),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermListItem(
                title = stringResource(R.string.hosts_auth_method),
                trailingText = authModeLabels[
                    authModes.indexOf(authMode).coerceAtLeast(0)
                ],
                onClick = { showAuthModeDialog = true },
            )
            when (authMode) {
                SshAuthMode.PASSWORD -> NyaTermListItem(
                    title = stringResource(R.string.hosts_auth_account),
                    trailingText = savedAccounts
                        .firstOrNull { it.id == selectedAccountId }
                        ?.name
                        ?: stringResource(R.string.hosts_auth_prompt),
                    onClick = { showAuthSourceDialog = true },
                )

                SshAuthMode.PUBLIC_KEY -> NyaTermListItem(
                    title = stringResource(R.string.hosts_auth_key_select),
                    trailingText = sshKeys
                        .firstOrNull { it.id == selectedKeyId }
                        ?.name
                        ?: stringResource(R.string.hosts_auth_key_missing),
                    onClick = {
                        if (sshKeys.isNotEmpty()) showAuthSourceDialog = true
                    },
                )

                else -> Unit
            }
            NyaTermListItem(
                title = stringResource(R.string.hosts_auth_otp),
                trailingText = otpAccounts
                    .firstOrNull { it.id == selectedOtpId }
                    ?.let { otp ->
                        otp.issuer.ifBlank { otp.username }.ifBlank { otp.id }
                    }
                    ?: stringResource(R.string.hosts_auth_otp_none),
                onClick = { showOtpDialog = true },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NyaTermPrimaryButton(
                    text = stringResource(R.string.hosts_save),
                    modifier = Modifier.weight(1f),
                    enabled = hostName.isNotBlank() &&
                        hostname.isNotBlank() &&
                        (portText.toIntOrNull() in 1..65535) &&
                        (authMode != SshAuthMode.PUBLIC_KEY || selectedKeyId != null),
                    onClick = {
                        onSaveHost(
                            HostProfile(
                                id = UUID.randomUUID().toString(),
                                name = hostName.trim(),
                                hostname = hostname.trim(),
                                port = portText.toInt(),
                                username = username.trim(),
                                category = selectedCategory,
                                auth = when (authMode) {
                                    SshAuthMode.PASSWORD -> SshAuthConfig(
                                        mode = SshAuthMode.PASSWORD,
                                        accountId = selectedAccountId,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                        passwordSource = if (selectedAccountId == null) {
                                            PasswordSource.PROMPT
                                        } else {
                                            PasswordSource.ACCOUNT
                                        },
                                    )

                                    SshAuthMode.PUBLIC_KEY -> SshAuthConfig(
                                        mode = SshAuthMode.PUBLIC_KEY,
                                        keyId = selectedKeyId,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                    )

                                    SshAuthMode.NONE -> SshAuthConfig(
                                        mode = SshAuthMode.NONE,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                    )

                                    SshAuthMode.AGENT -> SshAuthConfig(
                                        mode = SshAuthMode.AGENT,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                    )
                                },
                            ),
                        )
                        onDismiss()
                    },
                )
                NyaTermSecondaryButton(
                    text = stringResource(R.string.close),
                    onClick = onDismiss,
                )
            }
        }
    }
}
