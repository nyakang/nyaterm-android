package com.nyakang.nyaterm.ui.hosts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.security.SecurityKeyEditorDialog
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import java.util.UUID
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun HostEditorCard(
    initialHost: HostProfile? = null,
    availableHosts: List<HostProfile> = emptyList(),
    selectedCategory: String?,
    savedAccounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    onSaveHost: (HostProfile, String?) -> Unit,
    onAddKey: suspend (String, String, String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var showKeyImport by remember { mutableStateOf(false) }
    SecurityKeyEditorDialog(showKeyImport, { showKeyImport = false }, onAddKey)
    var jumpHostId by remember(initialHost?.id) { mutableStateOf(initialHost?.jumpHostId) }
    var auto by rememberSaveable(initialHost?.id) { mutableStateOf(initialHost?.startup?.enabled ?: false) }
    var script by rememberSaveable(initialHost?.id) { mutableStateOf(initialHost?.startup?.text.orEmpty()) }
    var seconds by rememberSaveable(initialHost?.id) { mutableStateOf((initialHost?.startup?.delaySeconds ?: 0).toString()) }
    var repeatScript by rememberSaveable(initialHost?.id) {
        mutableStateOf(initialHost?.startup?.onReconnect ?: com.nyakang.nyaterm.core.host.StartupScript().onReconnect)
    }
    var separate by rememberSaveable(initialHost?.id) { mutableStateOf(initialHost?.startup?.separate ?: false) }
    var tmuxSession by rememberSaveable(initialHost?.id) { mutableStateOf(initialHost?.tmuxSession.orEmpty()) }
    var showJumpHosts by remember { mutableStateOf(false) }
    val jumpHosts = availableHosts.filter { it.id != initialHost?.id }
    NyaTermSingleChoiceDialog(show = showJumpHosts, title = stringResource(R.string.ssh_jump_host),
        items = listOf(stringResource(R.string.ssh_direct)) + jumpHosts.map { it.name },
        selectedIndex = jumpHosts.indexOfFirst { it.id == jumpHostId } + 1,
        onSelected = { jumpHostId = jumpHosts.getOrNull(it - 1)?.id; showJumpHosts = false },
        onDismiss = { showJumpHosts = false }, dismissLabel = stringResource(R.string.close))
    val editorKey = initialHost?.id ?: "new"
    val initialPasswordSource = initialHost?.auth?.let { auth ->
        if (auth.passwordSource == PasswordSource.CONNECTION &&
            auth.connectionPasswordSecretId == null
        ) {
            PasswordSource.PROMPT
        } else {
            auth.passwordSource
        }
    } ?: PasswordSource.CONNECTION
    var hostName by rememberSaveable(editorKey) { mutableStateOf(initialHost?.name.orEmpty()) }
    var nameEdited by rememberSaveable(editorKey) { mutableStateOf(initialHost != null) }
    var addressEdited by rememberSaveable(editorKey) { mutableStateOf(initialHost != null) }
    var hostname by rememberSaveable(editorKey) { mutableStateOf(initialHost?.hostname.orEmpty()) }
    var username by rememberSaveable(editorKey) { mutableStateOf(initialHost?.username.orEmpty()) }
    var portText by rememberSaveable(editorKey) {
        mutableStateOf(initialHost?.port?.toString() ?: "22")
    }
    var authModeName by rememberSaveable(editorKey) {
        mutableStateOf(initialHost?.auth?.mode?.name ?: SshAuthMode.PASSWORD.name)
    }
    var selectedPasswordSourceName by rememberSaveable(editorKey) {
        mutableStateOf(initialPasswordSource.name)
    }
    var selectedAccountId by rememberSaveable(editorKey) {
        mutableStateOf(initialHost?.auth?.accountId)
    }
    var selectedKeyId by rememberSaveable(editorKey) { mutableStateOf(initialHost?.auth?.keyId) }
    var selectedOtpId by rememberSaveable(editorKey) { mutableStateOf(initialHost?.auth?.otpId) }
    var connectionPassword by remember(editorKey) { mutableStateOf("") }
    var selectedIconKey by rememberSaveable(editorKey) { mutableStateOf(initialHost?.icon) }
    var iconAutoDetect by rememberSaveable(editorKey) {
        mutableStateOf(initialHost?.iconAutoDetect ?: true)
    }
    var showIconDialog by rememberSaveable(editorKey) { mutableStateOf(false) }
    var showAuthModeDialog by rememberSaveable(editorKey) { mutableStateOf(false) }
    var showAuthSourceDialog by rememberSaveable(editorKey) { mutableStateOf(false) }
    var showOtpDialog by rememberSaveable(editorKey) { mutableStateOf(false) }
    var showPortForwardDialog by rememberSaveable(editorKey) { mutableStateOf(false) }
    var portForwards by remember(editorKey, initialHost?.portForwards) { mutableStateOf(initialHost?.portForwards.orEmpty()) }

    val authModes = buildList {
        add(SshAuthMode.PASSWORD)
        add(SshAuthMode.PUBLIC_KEY)
        add(SshAuthMode.NONE)
        if (initialHost?.auth?.mode == SshAuthMode.AGENT) {
            add(SshAuthMode.AGENT)
        }
    }
    val authMode = runCatching {
        SshAuthMode.valueOf(authModeName)
    }.getOrDefault(SshAuthMode.PASSWORD)
    val selectedPasswordSource = runCatching {
        PasswordSource.valueOf(selectedPasswordSourceName)
    }.getOrDefault(PasswordSource.PROMPT)
    val authModeLabels = authModes.map { mode ->
        when (mode) {
            SshAuthMode.PASSWORD -> stringResource(R.string.hosts_auth_password)
            SshAuthMode.PUBLIC_KEY -> stringResource(R.string.hosts_auth_key)
            SshAuthMode.NONE -> stringResource(R.string.hosts_auth_none)
            SshAuthMode.AGENT -> stringResource(R.string.hosts_auth_agent)
        }
    }
    val authModeLabel = when (authMode) {
        SshAuthMode.PASSWORD -> stringResource(R.string.hosts_auth_password)
        SshAuthMode.PUBLIC_KEY -> stringResource(R.string.hosts_auth_key)
        SshAuthMode.NONE -> stringResource(R.string.hosts_auth_none)
        SshAuthMode.AGENT -> stringResource(R.string.hosts_auth_agent)
    }

    NyaTermSingleChoiceDialog(
        show = showAuthModeDialog,
        title = stringResource(R.string.hosts_auth_method),
        items = authModeLabels,
        selectedIndex = authModes.indexOf(authMode).coerceAtLeast(0),
        onSelected = { index ->
            val mode = authModes[index]
            authModeName = mode.name
            if (mode != SshAuthMode.PASSWORD) {
                selectedAccountId = null
                selectedPasswordSourceName = PasswordSource.PROMPT.name
            }
            if (mode != SshAuthMode.PUBLIC_KEY) selectedKeyId = null
            showAuthModeDialog = false
        },
        onDismiss = { showAuthModeDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    val hasStoredConnectionPassword = initialHost?.auth?.let { auth ->
        auth.mode == SshAuthMode.PASSWORD &&
            auth.passwordSource == PasswordSource.CONNECTION &&
            auth.connectionPasswordSecretId != null
    } == true
    val authSourceItems = when (authMode) {
        SshAuthMode.PASSWORD -> buildList {
            add(stringResource(R.string.hosts_auth_prompt))
            add(stringResource(R.string.hosts_auth_connection_password))
            addAll(savedAccounts.map { it.name })
        }
        SshAuthMode.PUBLIC_KEY -> sshKeys.map { it.name }
        else -> emptyList()
    }
    val authSourceSelectedIndex = when (authMode) {
        SshAuthMode.PASSWORD -> when (selectedPasswordSource) {
            PasswordSource.PROMPT -> 0
            PasswordSource.CONNECTION -> 1
            PasswordSource.ACCOUNT -> {
                selectedAccountId
                    ?.let { id -> savedAccounts.indexOfFirst { it.id == id } }
                    ?.takeIf { it >= 0 }
                    ?.plus(2)
                    ?: 0
            }
        }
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
                SshAuthMode.PASSWORD -> {
                    when {
                        index == 0 -> {
                            selectedPasswordSourceName = PasswordSource.PROMPT.name
                            selectedAccountId = null
                        }

                        index == 1 -> {
                            selectedPasswordSourceName = PasswordSource.CONNECTION.name
                            selectedAccountId = null
                        }

                        else -> {
                            selectedPasswordSourceName = PasswordSource.ACCOUNT.name
                            selectedAccountId = savedAccounts[index - 2].id
                        }
                    }
                }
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

    HostIconPickerDialog(
        show = showIconDialog,
        selectedIconKey = selectedIconKey,
        title = stringResource(R.string.hosts_icon_picker),
        closeLabel = stringResource(R.string.close),
        defaultLabel = stringResource(R.string.hosts_icon_default),
        onSelected = { iconKey ->
            selectedIconKey = iconKey
            iconAutoDetect = iconKey == null
            showIconDialog = false
        },
        onDismiss = { showIconDialog = false },
    )

    PortForwardEditorDialog(
        show = showPortForwardDialog,
        rules = portForwards,
        onRulesChanged = { portForwards = it },
        onDismiss = { showPortForwardDialog = false },
    )

    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NyaTermText(
                text = stringResource(
                    if (initialHost == null) {
                        R.string.hosts_add_title
                    } else {
                        R.string.hosts_edit_title
                    }
                ),
                role = NyaTermTextRole.TITLE,
            )
            NyaTermText(stringResource(R.string.host_connection_group), role = NyaTermTextRole.SECTION)
            NyaTermTextField(
                value = hostName,
                onValueChange = { hostName = it; nameEdited = true },
                label = stringResource(R.string.hosts_name),
                modifier = Modifier.fillMaxWidth(),
            )
            if (nameEdited && hostName.isBlank()) {
                NyaTermText(stringResource(R.string.host_required_name), tone = NyaTermTextTone.ERROR, role = NyaTermTextRole.CAPTION)
            }
            NyaTermTextField(
                value = hostname,
                onValueChange = { hostname = it; addressEdited = true },
                label = stringResource(R.string.hosts_hostname),
                modifier = Modifier.fillMaxWidth(),
            )
            if (addressEdited && (hostname.isBlank() || hostname.any { it.isWhitespace() })) {
                NyaTermText(stringResource(R.string.host_invalid_address), tone = NyaTermTextTone.ERROR, role = NyaTermTextRole.CAPTION)
            }
            NyaTermTextField(
                value = username,
                onValueChange = { username = it },
                label = stringResource(R.string.hosts_username),
                modifier = Modifier.fillMaxWidth(),
            )
            NyaTermTextField(
                value = portText,
                onValueChange = { portText = it },
                numeric = true,
                label = stringResource(R.string.hosts_port),
                modifier = Modifier.fillMaxWidth(),
            )
            if (portText.toIntOrNull() !in 1..65535) NyaTermText(stringResource(R.string.host_invalid_port), tone = NyaTermTextTone.ERROR, role = NyaTermTextRole.CAPTION)
            NyaTermListItem(
                title = stringResource(R.string.hosts_icon),
                trailingText = when {
                    selectedIconKey != null -> HostIconRegistry.label(selectedIconKey)
                    iconAutoDetect -> stringResource(R.string.hosts_icon_default)
                    else -> HostIconRegistry.label("server")
                },
                leadingContent = {
                    HostIcon(selectedIconKey, modifier = Modifier.size(24.dp))
                },
                onClick = { showIconDialog = true },
            )
            NyaTermListItem(
                title = stringResource(R.string.hosts_auth_method),
                trailingText = authModeLabel,
                onClick = { showAuthModeDialog = true },
            )
            when (authMode) {
                SshAuthMode.PASSWORD -> NyaTermListItem(
                    title = stringResource(R.string.hosts_auth_account),
                    trailingText = when (selectedPasswordSource) {
                        PasswordSource.CONNECTION -> stringResource(
                            R.string.hosts_auth_connection_password
                        )
                        PasswordSource.ACCOUNT -> savedAccounts
                            .firstOrNull { it.id == selectedAccountId }
                            ?.name
                            ?: stringResource(R.string.hosts_auth_prompt)
                        PasswordSource.PROMPT -> stringResource(R.string.hosts_auth_prompt)
                    },
                    onClick = { showAuthSourceDialog = true },
                )

                SshAuthMode.PUBLIC_KEY -> NyaTermListItem(
                    title = stringResource(R.string.hosts_auth_key_select),
                    trailingText = sshKeys
                        .firstOrNull { it.id == selectedKeyId }
                        ?.name
                        ?: stringResource(R.string.hosts_auth_key_missing),
                    onClick = {
                        if (sshKeys.isNotEmpty()) showAuthSourceDialog = true else showKeyImport = true
                    },
                )

                else -> Unit
            }
            if (authMode == SshAuthMode.PUBLIC_KEY) {
                NyaTermTextButton(stringResource(R.string.security_key_add), { showKeyImport = true })
            }
            if (authMode == SshAuthMode.PASSWORD &&
                selectedPasswordSource == PasswordSource.CONNECTION
            ) {
                NyaTermTextField(
                    value = connectionPassword,
                    onValueChange = { connectionPassword = it },
                    label = stringResource(
                        if (hasStoredConnectionPassword) {
                            R.string.security_password_keep_hint
                        } else {
                            R.string.hosts_connect_password
                        }
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                )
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
            NyaTermText(stringResource(R.string.ssh_advanced), role = NyaTermTextRole.SECTION)
            NyaTermListItem(title = stringResource(R.string.ssh_jump_host), summary = stringResource(R.string.ssh_jump_hint),
                trailingText = jumpHosts.firstOrNull { it.id == jumpHostId }?.name ?: stringResource(R.string.ssh_direct), onClick = { showJumpHosts = true })
            NyaTermListItem(
                title = stringResource(R.string.host_forward_saved_title),
                summary = stringResource(R.string.host_forward_saved_summary, portForwards.size),
                onClick = { showPortForwardDialog = true },
            )
            StartupToggle(R.string.startup_enable, auto) { auto = it }
            if (auto) {
                NyaTermTextField(script, { script = it }, stringResource(R.string.startup_script), Modifier.fillMaxWidth(), singleLine = false)
                NyaTermTextField(seconds, { seconds = it }, stringResource(R.string.startup_delay), Modifier.fillMaxWidth())
                StartupToggle(R.string.startup_retry, repeatScript) { repeatScript = it }
            }
            NyaTermTextField(tmuxSession, { tmuxSession = it }, stringResource(R.string.ssh_tmux), Modifier.fillMaxWidth())
            NyaTermText(stringResource(R.string.ssh_tmux_hint), role = NyaTermTextRole.BODY_SMALL)
            if (tmuxSession.isNotEmpty() && !tmuxSession.matches(Regex("[A-Za-z0-9_-]{1,64}"))) NyaTermText(stringResource(R.string.ssh_tmux_invalid), tone = NyaTermTextTone.ERROR)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NyaTermSecondaryButton(
                    text = stringResource(R.string.close),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                NyaTermPrimaryButton(
                    text = stringResource(R.string.hosts_save),
                    modifier = Modifier.weight(1f),
                    enabled = (!auto || (script.isNotBlank() && seconds.toIntOrNull() in 0..60)) &&
                        (tmuxSession.isEmpty() || tmuxSession.matches(Regex("[A-Za-z0-9_-]{1,64}"))) && hostName.isNotBlank() &&
                        hostname.isNotBlank() && hostname.none { it.isWhitespace() } &&
                        (portText.toIntOrNull() in 1..65535) &&
                        (authMode != SshAuthMode.PUBLIC_KEY || selectedKeyId != null) &&
                        (
                            authMode != SshAuthMode.PASSWORD ||
                                selectedPasswordSource != PasswordSource.CONNECTION ||
                                hasStoredConnectionPassword ||
                                connectionPassword.isNotEmpty()
                            ),
                    onClick = {
                        val existingAuth = initialHost?.auth
                        onSaveHost(
                            HostProfile(
                                id = initialHost?.id ?: UUID.randomUUID().toString(),
                                name = hostName.trim(),
                                hostname = hostname.trim(),
                                port = portText.toInt(),
                                username = username.trim(),
                                category = initialHost?.category ?: selectedCategory,
                                icon = selectedIconKey,
                                iconAutoDetect = iconAutoDetect,
                                jumpHostId = jumpHostId,
                                startup = com.nyakang.nyaterm.core.host.StartupScript(auto, script,
                                    seconds.toIntOrNull()?.takeIf { it in 0..60 } ?: 0, repeatScript, separate),
                                portForwards = portForwards,
                                tmuxSession = tmuxSession.takeIf { it.isNotEmpty() },
                                auth = when (authMode) {
                                    SshAuthMode.PASSWORD -> SshAuthConfig(
                                        mode = SshAuthMode.PASSWORD,
                                        useAccountUsername = existingAuth?.useAccountUsername ?: true,
                                        accountId = selectedAccountId,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                        passwordSource = selectedPasswordSource,
                                        connectionPasswordSecretId = existingAuth
                                            ?.connectionPasswordSecretId
                                            ?.takeIf {
                                                selectedPasswordSource == PasswordSource.CONNECTION
                                            },
                                        allowRuntimePrompt = existingAuth?.allowRuntimePrompt ?: true,
                                    )

                                    SshAuthMode.PUBLIC_KEY -> SshAuthConfig(
                                        mode = SshAuthMode.PUBLIC_KEY,
                                        accountId = existingAuth?.accountId,
                                        useAccountUsername = existingAuth?.useAccountUsername ?: true,
                                        keyId = selectedKeyId,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                        allowRuntimePrompt = existingAuth?.allowRuntimePrompt ?: true,
                                    )

                                    SshAuthMode.NONE -> SshAuthConfig(
                                        mode = SshAuthMode.NONE,
                                        accountId = existingAuth?.accountId,
                                        useAccountUsername = existingAuth?.useAccountUsername ?: true,
                                        otpId = selectedOtpId,
                                        autoFillOtp = selectedOtpId != null,
                                        allowRuntimePrompt = existingAuth?.allowRuntimePrompt ?: true,
                                    )

                                    SshAuthMode.AGENT -> existingAuth
                                        ?.takeIf { it.mode == SshAuthMode.AGENT }
                                        ?.copy(
                                            otpId = selectedOtpId,
                                            autoFillOtp = selectedOtpId != null,
                                        )
                                        ?: SshAuthConfig(
                                            mode = SshAuthMode.AGENT,
                                            otpId = selectedOtpId,
                                            autoFillOtp = selectedOtpId != null,
                                        )
                                },
                            ),
                            connectionPassword
                                .takeIf {
                                    selectedPasswordSource == PasswordSource.CONNECTION &&
                                        it.isNotEmpty()
                                },
                        )
                        connectionPassword = ""
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun StartupToggle(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        SwitchPreference(
            title = stringResource(label),
            checked = checked,
            onCheckedChange = change,
        )
    } else {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            NyaTermText(stringResource(label), Modifier.weight(1f))
            androidx.compose.material3.Switch(checked, change)
        }
    }
}
