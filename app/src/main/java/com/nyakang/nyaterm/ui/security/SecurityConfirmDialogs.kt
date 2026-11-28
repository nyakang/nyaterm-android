package com.nyakang.nyaterm.ui.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlinx.coroutines.launch

@Composable
internal fun DeleteAccountDialog(
    account: SavedAccount?,
    onDismiss: () -> Unit,
    onDelete: suspend (SavedAccount) -> Unit,
) {
    val scope = rememberCoroutineScope()
    account ?: return

    NyaTermDialog(
        show = true,
        title = stringResource(R.string.security_delete_account_title),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                onDelete(account)
                onDismiss()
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

@Composable
internal fun DeleteKeyDialog(
    key: SshKey?,
    onDismiss: () -> Unit,
    onDelete: suspend (SshKey) -> Unit,
) {
    val scope = rememberCoroutineScope()
    key ?: return

    NyaTermDialog(
        show = true,
        title = stringResource(R.string.security_delete_key_title),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                onDelete(key)
                onDismiss()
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

@Composable
internal fun DeleteOtpDialog(
    otp: OtpAccount?,
    onDismiss: () -> Unit,
    onDelete: suspend (OtpAccount) -> Unit,
) {
    val scope = rememberCoroutineScope()
    otp ?: return
    val label = otp.issuer.ifBlank { otp.username }.ifBlank { otp.id }

    NyaTermDialog(
        show = true,
        title = stringResource(R.string.security_delete_otp_title),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                onDelete(otp)
                onDismiss()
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

@Composable
internal fun DeleteKnownHostDialog(
    knownHost: KnownHostRecord?,
    onDismiss: () -> Unit,
    onDelete: suspend (KnownHostRecord) -> Unit,
) {
    val scope = rememberCoroutineScope()
    knownHost ?: return

    NyaTermDialog(
        show = true,
        title = stringResource(R.string.security_delete_known_host_title),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                onDelete(knownHost)
                onDismiss()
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

@Composable
internal fun ClearKnownHostsDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onClear: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()

    NyaTermDialog(
        show = show,
        title = stringResource(R.string.security_clear_known_hosts),
        confirmLabel = stringResource(R.string.delete),
        dismissLabel = stringResource(R.string.close),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                onClear()
                onDismiss()
            }
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.security_clear_known_hosts_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }
}
