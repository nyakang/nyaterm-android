package com.nyakang.nyaterm.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermInlineEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone

internal enum class SecurityAuthTab(val labelRes: Int) {
    ACCOUNTS(R.string.security_tab_accounts),
    KEYS(R.string.security_tab_keys),
    OTP(R.string.security_tab_otp),
    KNOWN_HOSTS(R.string.security_tab_known_hosts),
}

@Composable
internal fun SecurityAuthList(
    selectedTab: SecurityAuthTab,
    accounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    knownHosts: List<KnownHostRecord>,
    contentPadding: PaddingValues,
    onEditAccount: (SavedAccount) -> Unit,
    onDeleteAccount: (SavedAccount) -> Unit,
    onDeleteKey: (SshKey) -> Unit,
    onEditOtp: (OtpAccount) -> Unit,
    onDeleteOtp: (OtpAccount) -> Unit,
    onDeleteKnownHost: (KnownHostRecord) -> Unit,
    onClearKnownHosts: () -> Unit,
) {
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
                        NyaTermInlineEmptyState(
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
                                    onClick = { onEditAccount(account) },
                                )
                                SecurityDeleteButton {
                                    onDeleteAccount(account)
                                }
                            }
                        }
                    }
                }
            }

            SecurityAuthTab.KEYS -> {
                if (sshKeys.isEmpty()) {
                    item(key = "keys-empty") {
                        NyaTermInlineEmptyState(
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
                                    onDeleteKey(key)
                                }
                            }
                        }
                    }
                }
            }

            SecurityAuthTab.OTP -> {
                if (otpAccounts.isEmpty()) {
                    item(key = "otp-empty") {
                        NyaTermInlineEmptyState(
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
                                    onClick = { onEditOtp(otp) },
                                )
                                SecurityDeleteButton {
                                    onDeleteOtp(otp)
                                }
                            }
                        }
                    }
                }
            }

            SecurityAuthTab.KNOWN_HOSTS -> {
                if (knownHosts.isEmpty()) {
                    item(key = "known-hosts-empty") {
                        NyaTermInlineEmptyState(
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
                                    onDeleteKnownHost(knownHost)
                                }
                            }
                        }
                    }
                    item(key = "known-hosts-clear") {
                        NyaTermSecondaryButton(
                            text = stringResource(R.string.security_clear_known_hosts),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onClearKnownHosts,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SecurityAuthTabs(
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
internal fun SecurityDeleteButton(onClick: () -> Unit) {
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
internal fun SecurityAddFab(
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
