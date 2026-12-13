package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.window.WindowDialog as MiuixWindowDialog

@Composable
fun NyaTermDialog(
    show: Boolean,
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    showDismissButton: Boolean = true,
    useWindowDialog: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val dialogContent: @Composable () -> Unit = {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showDismissButton) {
                        NyaTermSecondaryButton(
                            text = dismissLabel,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    NyaTermPrimaryButton(
                        text = confirmLabel,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        enabled = confirmEnabled,
                    )
                }
            }
        }
        if (useWindowDialog) {
            MiuixWindowDialog(
                show = show,
                title = title,
                onDismissRequest = onDismiss,
                content = dialogContent,
            )
        } else {
            GlassDialog(
                backdrop = LocalGlassBackdrop.current,
                show = show,
                title = title,
                onDismissRequest = onDismiss,
                content = dialogContent,
            )
        }
    } else {
        if (!show) return

        MaterialAlertDialog(
            onDismissRequest = onDismiss,
            title = { MaterialText(title) },
            text = {
                Column(
                    modifier = modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            },
            confirmButton = {
                MaterialTextButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                ) {
                    MaterialText(confirmLabel)
                }
            },
            dismissButton =
                if (showDismissButton) {
                    {
                        MaterialTextButton(onClick = onDismiss) {
                            MaterialText(dismissLabel)
                        }
                    }
                } else null,
        )
    }
}
