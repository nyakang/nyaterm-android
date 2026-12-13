package com.nyakang.nyaterm.ui.security

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermSingleChoiceDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlinx.coroutines.launch

@Composable
internal fun SecurityAccountEditorDialog(
    show: Boolean,
    account: SavedAccount?,
    onDismiss: () -> Unit,
    onSaveAccount: suspend (SavedAccount?, String, String, String) -> Unit,
) {
    var name by remember(show, account?.id) { mutableStateOf(account?.name.orEmpty()) }
    var username by remember(show, account?.id) { mutableStateOf(account?.username.orEmpty()) }
    var password by remember(show, account?.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    NyaTermDialog(
        show = show,
        title = stringResource(
            if (account == null) R.string.security_account_add
            else R.string.security_account_edit
        ),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = name.isNotBlank() && username.isNotBlank(),
        onDismiss = {
            password = ""
            onDismiss()
        },
        onConfirm = {
            val existing = account
            val trimmedName = name.trim()
            val trimmedUsername = username.trim()
            val newPassword = password
            scope.launch {
                onSaveAccount(existing, trimmedName, trimmedUsername, newPassword)
                password = ""
                onDismiss()
            }
        },
    ) {
        NyaTermTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.security_account_name),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = username,
            onValueChange = { username = it },
            label = stringResource(R.string.hosts_username),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = password,
            onValueChange = { password = it },
            label = if (account?.passwordSecretId != null) {
                stringResource(R.string.security_password_keep_hint)
            } else {
                stringResource(R.string.hosts_connect_password)
            },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
    }
}

@Composable
internal fun SecurityKeyEditorDialog(
    show: Boolean,
    onDismiss: () -> Unit,
    onAddKey: suspend (String, String, String) -> Boolean,
) {
    var name by remember(show) { mutableStateOf("") }
    var privateKey by remember(show) { mutableStateOf("") }
    var passphrase by remember(show) { mutableStateOf("") }
    var invalid by remember(show) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    NyaTermDialog(
        show = show,
        title = stringResource(R.string.security_key_add),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = name.isNotBlank() && privateKey.isNotBlank(),
        onDismiss = onDismiss,
        onConfirm = {
            scope.launch {
                val saved = onAddKey(name.trim(), privateKey, passphrase)
                if (saved) {
                    onDismiss()
                } else {
                    invalid = true
                }
            }
        },
    ) {
        NyaTermTextField(
            value = name,
            onValueChange = {
                name = it
                invalid = false
            },
            label = stringResource(R.string.security_key_name),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = privateKey,
            onValueChange = {
                privateKey = it
                invalid = false
            },
            label = stringResource(R.string.security_private_key),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp),
            singleLine = false,
        )
        NyaTermTextField(
            value = passphrase,
            onValueChange = {
                passphrase = it
                invalid = false
            },
            label = stringResource(R.string.security_key_passphrase),
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
        if (invalid) {
            NyaTermText(
                text = stringResource(R.string.security_key_invalid),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }
}

@Composable
internal fun SecurityOtpEditorDialog(
    show: Boolean,
    otp: OtpAccount?,
    onDismiss: () -> Unit,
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
) {
    var issuer by remember(show, otp?.id) { mutableStateOf(otp?.issuer.orEmpty()) }
    var username by remember(show, otp?.id) { mutableStateOf(otp?.username.orEmpty()) }
    var secret by remember(show, otp?.id) { mutableStateOf("") }
    var typeName by remember(show, otp?.id) {
        mutableStateOf(otp?.type?.name ?: OtpType.TOTP.name)
    }
    var algorithmName by remember(show, otp?.id) {
        mutableStateOf(otp?.algorithm?.name ?: OtpAlgorithm.SHA1.name)
    }
    var digits by remember(show, otp?.id) { mutableStateOf((otp?.digits ?: 6).toString()) }
    var period by remember(show, otp?.id) {
        mutableStateOf((otp?.periodSeconds ?: 30L).toString())
    }
    var counter by remember(show, otp?.id) {
        mutableStateOf((otp?.counter ?: 0L).toString())
    }
    var invalid by remember(show, otp?.id) { mutableStateOf(false) }
    var showTypeDialog by remember(show, otp?.id) { mutableStateOf(false) }
    var showAlgorithmDialog by remember(show, otp?.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val type = runCatching { OtpType.valueOf(typeName) }.getOrDefault(OtpType.TOTP)
    val algorithm = runCatching {
        OtpAlgorithm.valueOf(algorithmName)
    }.getOrDefault(OtpAlgorithm.SHA1)

    NyaTermSingleChoiceDialog(
        show = showTypeDialog,
        title = stringResource(R.string.security_otp_type),
        items = OtpType.entries.map { it.name },
        selectedIndex = OtpType.entries.indexOf(type),
        onSelected = { index ->
            typeName = OtpType.entries[index].name
            showTypeDialog = false
        },
        onDismiss = { showTypeDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    NyaTermSingleChoiceDialog(
        show = showAlgorithmDialog,
        title = stringResource(R.string.security_otp_algorithm),
        items = OtpAlgorithm.entries.map { it.name },
        selectedIndex = OtpAlgorithm.entries.indexOf(algorithm),
        onSelected = { index ->
            algorithmName = OtpAlgorithm.entries[index].name
            showAlgorithmDialog = false
        },
        onDismiss = { showAlgorithmDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    NyaTermDialog(
        show = show,
        title = stringResource(
            if (otp == null) R.string.security_otp_add else R.string.security_otp_edit
        ),
        confirmLabel = stringResource(R.string.save),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = issuer.isNotBlank() &&
            (otp != null || secret.isNotBlank()) &&
            digits.toIntOrNull() in 6..8 &&
            (type != OtpType.TOTP || (period.toLongOrNull() ?: 0L) > 0L) &&
            (type != OtpType.HOTP || (counter.toLongOrNull() ?: -1L) >= 0L),
        onDismiss = {
            secret = ""
            invalid = false
            onDismiss()
        },
        onConfirm = {
            val existing = otp
            scope.launch {
                val saved = onSaveOtp(
                    existing,
                    type,
                    issuer.trim(),
                    username.trim(),
                    secret.trim(),
                    algorithm,
                    digits.toIntOrNull() ?: 6,
                    period.toLongOrNull() ?: 30L,
                    counter.toLongOrNull() ?: 0L,
                )
                if (saved) {
                    secret = ""
                    invalid = false
                    onDismiss()
                } else {
                    invalid = true
                }
            }
        },
    ) {
        NyaTermTextField(
            value = issuer,
            onValueChange = {
                issuer = it
                invalid = false
            },
            label = stringResource(R.string.security_otp_issuer),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = username,
            onValueChange = {
                username = it
                invalid = false
            },
            label = stringResource(R.string.hosts_username),
            modifier = Modifier.fillMaxWidth(),
        )
        NyaTermTextField(
            value = secret,
            onValueChange = {
                secret = it
                invalid = false
            },
            label = if (otp == null) {
                stringResource(R.string.security_otp_secret)
            } else {
                stringResource(R.string.security_otp_secret_keep)
            },
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
        NyaTermListItem(
            title = stringResource(R.string.security_otp_type),
            trailingText = type.name,
            onClick = { showTypeDialog = true },
        )
        NyaTermListItem(
            title = stringResource(R.string.security_otp_algorithm),
            trailingText = algorithm.name,
            onClick = { showAlgorithmDialog = true },
        )
        NyaTermTextField(
            value = digits,
            onValueChange = { digits = it },
            numeric = true,
            label = stringResource(R.string.security_otp_digits),
            modifier = Modifier.fillMaxWidth(),
        )
        if (type == OtpType.TOTP) {
            NyaTermTextField(
                value = period,
                onValueChange = { period = it },
                numeric = true,
                label = stringResource(R.string.security_otp_period),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            NyaTermTextField(
                value = counter,
                onValueChange = { counter = it },
                numeric = true,
                label = stringResource(R.string.security_otp_counter),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (invalid) {
            NyaTermText(
                text = stringResource(R.string.security_otp_invalid),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }
}
