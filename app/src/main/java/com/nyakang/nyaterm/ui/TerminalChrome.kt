package com.nyakang.nyaterm.ui

import android.app.Activity
import android.view.WindowInsetsController
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus

@Composable
internal fun TerminalSystemBars() {
    val context = LocalContext.current
    val restoreLightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f

    DisposableEffect(context, restoreLightBars) {
        val controller = (context as? Activity)?.window?.insetsController
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        controller?.setSystemBarsAppearance(0, mask)
        onDispose {
            controller?.setSystemBarsAppearance(if (restoreLightBars) mask else 0, mask)
        }
    }
}

@Composable
internal fun TerminalToolbar(
    session: TerminalSessionSnapshot,
    terminalActive: Boolean,
    onBack: () -> Unit,
    onOpenFiles: () -> Unit,
    onClose: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(Color.Black),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TerminalIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.session_back),
            onClick = onBack,
        )
        NyaTermText(
            text = session.launchSpec.destination,
            modifier = Modifier.weight(1f),
            role = NyaTermTextRole.TITLE,
            color = Color.White,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(terminalStatusColor(session.status), CircleShape),
        )
        Spacer(modifier = Modifier.width(6.dp))
        NyaTermText(
            text = sessionStatusText(session),
            role = NyaTermTextRole.CAPTION,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
        )
        TerminalOverflowMenu(
            terminalActive = terminalActive,
            onOpenFiles = onOpenFiles,
            onClose = onClose,
            onRemove = onRemove,
        )
    }
}

@Composable
private fun TerminalIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun TerminalScrollToBottomButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(42.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(Color(0xE6222222))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.terminal_scroll_to_bottom),
            tint = Color.White,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun TerminalOverflowMenu(
    terminalActive: Boolean,
    onOpenFiles: () -> Unit,
    onClose: () -> Unit,
    onRemove: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val yOffset = with(LocalDensity.current) { 48.dp.roundToPx() }

    Box {
        TerminalIconButton(
            icon = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.terminal_more_actions),
            onClick = { expanded = true },
        )
        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, yOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(190.dp)) {
                    NyaTermListItem(
                        title = stringResource(R.string.files_open_for_session),
                        icon = Icons.Outlined.Folder,
                        onClick = {
                            expanded = false
                            onOpenFiles()
                        },
                    )
                    if (terminalActive) {
                        NyaTermListItem(
                            title = stringResource(R.string.session_close),
                            onClick = {
                                expanded = false
                                onClose()
                            },
                        )
                    } else {
                        NyaTermListItem(
                            title = stringResource(R.string.session_remove),
                            icon = Icons.Outlined.DeleteOutline,
                            onClick = {
                                expanded = false
                                onRemove()
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun terminalStatusColor(status: TerminalSessionStatus): Color = when (status) {
    TerminalSessionStatus.RUNNING -> Color(0xFF64D681)
    TerminalSessionStatus.STARTING -> Color(0xFFFFC857)
    TerminalSessionStatus.FAILED -> Color(0xFFFF6B6B)
    TerminalSessionStatus.EXITED,
    TerminalSessionStatus.CLOSED,
    -> Color.White.copy(alpha = 0.38f)
}
