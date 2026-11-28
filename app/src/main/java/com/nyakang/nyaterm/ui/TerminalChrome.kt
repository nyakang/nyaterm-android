package com.nyakang.nyaterm.ui

import android.app.Activity
import android.view.WindowInsetsController
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.compositeOver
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
internal fun TerminalSystemBars(palette: NyaTerminalPalette) {
    val context = LocalContext.current
    val restoreLightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f

    DisposableEffect(context, restoreLightBars, palette.isDark) {
        val controller = (context as? Activity)?.window?.insetsController
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        controller?.setSystemBarsAppearance(if (palette.isDark) 0 else mask, mask)
        onDispose {
            controller?.setSystemBarsAppearance(if (restoreLightBars) mask else 0, mask)
        }
    }
}

@Composable
internal fun TerminalToolbar(
    session: TerminalSessionSnapshot,
    sessions: List<TerminalSessionSnapshot>,
    hostName: String?,
    terminalActive: Boolean,
    palette: NyaTerminalPalette,
    onBack: () -> Unit,
    onSwitchSession: (String) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenAgent: () -> Unit,
    onOpenTools: () -> Unit,
    onClose: () -> Unit,
    onDisconnect: () -> Unit,
    onRemove: () -> Unit,
    onOpenCommands: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(palette.background),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TerminalIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.session_back),
            tint = palette.foreground,
            onClick = onBack,
        )
        TerminalSessionSwitcher(
            session = session,
            sessions = sessions,
            hostName = hostName,
            palette = palette,
            onSwitchSession = onSwitchSession,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(terminalStatusColor(session.status, palette), CircleShape),
        )
        Spacer(modifier = Modifier.width(6.dp))
        TerminalIconButton(
            icon = Icons.Outlined.AutoAwesome,
            contentDescription = stringResource(R.string.terminal_open_agent),
            tint = palette.foreground,
            onClick = onOpenAgent,
        )
        TerminalIconButton(
            icon = Icons.Outlined.Terminal,
            contentDescription = stringResource(R.string.qc_title),
            tint = palette.foreground,
            onClick = onOpenCommands,
        )
        TerminalOverflowMenu(
            terminalActive = terminalActive,
            onOpenTools = onOpenTools,
            canOpenFiles = session.status == TerminalSessionStatus.RUNNING,
            palette = palette,
            onOpenFiles = onOpenFiles,
            onClose = onClose,
            onDisconnect = onDisconnect,
            onRemove = onRemove,
        )
    }
}

@Composable
private fun TerminalSessionSwitcher(
    session: TerminalSessionSnapshot,
    sessions: List<TerminalSessionSnapshot>,
    hostName: String?,
    palette: NyaTerminalPalette,
    onSwitchSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val canSwitch = sessions.size > 1
    val yOffset = with(LocalDensity.current) { 48.dp.roundToPx() }
    val switchLabel = stringResource(R.string.terminal_switch_session)

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(56.dp)
                .clip(CircleShape)
                .then(
                    if (canSwitch) {
                        Modifier.clickable(onClickLabel = switchLabel) { expanded = true }
                    } else {
                        Modifier
                    },
                )
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                NyaTermText(
                    text = hostName ?: session.launchSpec.destination,
                    role = NyaTermTextRole.TITLE,
                    color = palette.foreground,
                    maxLines = 1,
                )
                NyaTermText(
                    text = "${session.launchSpec.destination}:${session.launchSpec.port} · ${sessionStatusText(session)}",
                    role = NyaTermTextRole.CAPTION,
                    color = palette.foreground.copy(alpha = 0.72f),
                    maxLines = 1,
                )
            }
            if (canSwitch) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    tint = palette.foreground.copy(alpha = 0.72f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        if (expanded) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, yOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(
                    modifier = Modifier
                        .width(280.dp)
                        .heightIn(max = 360.dp),
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        sessions.forEach { candidate ->
                            val isCurrent = candidate.id == session.id
                            NyaTermListItem(
                                title = candidate.title,
                                summary = buildString {
                                    append(candidate.launchSpec.destination)
                                    append(" · ")
                                    append(sessionStatusText(candidate))
                                },
                                icon = if (isCurrent) Icons.Rounded.Check else Icons.Outlined.Terminal,
                                onClick = {
                                    expanded = false
                                    if (!isCurrent) onSwitchSession(candidate.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalIconButton(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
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
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun TerminalScrollToBottomButton(
    modifier: Modifier = Modifier,
    palette: NyaTerminalPalette,
    onClick: () -> Unit,
) {
    val background = palette.foreground.copy(alpha = 0.14f).compositeOver(palette.background)
    Box(
        modifier = modifier
            .size(42.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = stringResource(R.string.terminal_scroll_to_bottom),
            tint = palette.foreground,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun TerminalOverflowMenu(
    onOpenTools: () -> Unit,
    terminalActive: Boolean,
    canOpenFiles: Boolean,
    palette: NyaTerminalPalette,
    onOpenFiles: () -> Unit,
    onClose: () -> Unit,
    onDisconnect: () -> Unit,
    onRemove: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val yOffset = with(LocalDensity.current) { 48.dp.roundToPx() }

    Box {
        TerminalIconButton(
            icon = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.terminal_more_actions),
            tint = palette.foreground,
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
                    NyaTermListItem(title = stringResource(R.string.terminal_tools), onClick = { expanded = false; onOpenTools() })
                    NyaTermListItem(
                        title = stringResource(R.string.files_open_for_session),
                        icon = Icons.Outlined.Folder,
                        enabled = canOpenFiles,
                        onClick = {
                            expanded = false
                            onOpenFiles()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.session_close),
                        onClick = {
                            expanded = false
                            onClose()
                        },
                    )
                    if (terminalActive) {
                        NyaTermListItem(
                            title = stringResource(R.string.session_disconnect),
                            onClick = {
                                expanded = false
                                onDisconnect()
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

private fun terminalStatusColor(status: TerminalSessionStatus, palette: NyaTerminalPalette): Color = when (status) {
    TerminalSessionStatus.RUNNING -> Color(0xFF64D681)
    TerminalSessionStatus.STARTING -> Color(0xFFFFC857)
    TerminalSessionStatus.FAILED -> Color(0xFFFF6B6B)
    TerminalSessionStatus.EXITED,
    TerminalSessionStatus.CLOSED,
    -> palette.foreground.copy(alpha = 0.38f)
}
