package com.nyakang.nyaterm.ui

import android.app.Activity
import android.view.WindowInsetsController
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus

@Composable
internal fun TerminalScreen(
    padding: PaddingValues,
    session: TerminalSessionSnapshot,
    controller: TerminalSession,
    onBack: () -> Unit,
    terminalSettings: TerminalSettings,
    onTerminalTextSizeChange: (Int) -> Unit,
    onClose: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val terminalActive = session.status == TerminalSessionStatus.STARTING ||
        session.status == TerminalSessionStatus.RUNNING
    var ctrlActive by rememberSaveable(session.id) { mutableStateOf(false) }
    var ctrlLocked by rememberSaveable(session.id) { mutableStateOf(false) }
    var altActive by rememberSaveable(session.id) { mutableStateOf(false) }
    var altLocked by rememberSaveable(session.id) { mutableStateOf(false) }
    var scrolledAwayFromBottom by remember(session.id) { mutableStateOf(false) }
    var scrollToBottomRequest by rememberSaveable(session.id) { mutableStateOf(0) }

    TerminalSystemBars()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = padding.calculateTopPadding())
            .navigationBarsPadding()
            .imePadding(),
    ) {
        TerminalToolbar(
            session = session,
            terminalActive = terminalActive,
            onBack = onBack,
            onClose = { onClose(session.id) },
            onRemove = { onRemove(session.id) },
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            NyaTermTerminalView(
                controller = controller,
                textSize = terminalSettings.textSize,
                onTextSizeChange = onTerminalTextSizeChange,
                onScrolledAwayFromBottomChanged = { scrolledAwayFromBottom = it },
                scrollToBottomRequest = scrollToBottomRequest,
                ctrlModifierActive = ctrlActive,
                altModifierActive = altActive,
                onSoftModifierConsumed = {
                    if (!ctrlLocked) ctrlActive = false
                    if (!altLocked) altActive = false
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (session.status == TerminalSessionStatus.STARTING || session.errorMessage != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (session.status == TerminalSessionStatus.STARTING) {
                        NyaTermText(
                            text = sessionStartupText(session.startupPhase),
                            role = NyaTermTextRole.BODY_SMALL,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                    session.errorMessage?.let { error ->
                        NyaTermText(
                            text = error,
                            role = NyaTermTextRole.BODY_SMALL,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (scrolledAwayFromBottom) {
                TerminalScrollToBottomButton(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                    onClick = { scrollToBottomRequest++ },
                )
            }
        }

        if (terminalActive && terminalSettings.showExtraKeys) {
            TerminalExtraKeysBar(
                controller = controller,
                ctrlActive = ctrlActive,
                altActive = altActive,
                onCtrlClick = {
                    ctrlActive = !ctrlActive
                    if (!ctrlActive) ctrlLocked = false
                },
                onCtrlLongClick = {
                    if (ctrlActive) {
                        ctrlActive = false
                        ctrlLocked = false
                    } else {
                        ctrlActive = true
                        ctrlLocked = true
                    }
                },
                onAltClick = {
                    altActive = !altActive
                    if (!altActive) altLocked = false
                },
                onAltLongClick = {
                    if (altActive) {
                        altActive = false
                        altLocked = false
                    } else {
                        altActive = true
                        altLocked = true
                    }
                },
                onModifierConsumed = {
                    if (!ctrlLocked) ctrlActive = false
                    if (!altLocked) altActive = false
                },
                onTerminalInput = {
                    if (scrolledAwayFromBottom) scrollToBottomRequest++
                },
            )
        }
    }
}

@Composable
private fun TerminalSystemBars() {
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
private fun TerminalToolbar(
    session: TerminalSessionSnapshot,
    terminalActive: Boolean,
    onBack: () -> Unit,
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
private fun TerminalScrollToBottomButton(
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

@Composable
private fun TerminalExtraKeysBar(
    controller: TerminalSession,
    ctrlActive: Boolean,
    altActive: Boolean,
    onCtrlClick: () -> Unit,
    onCtrlLongClick: () -> Unit,
    onAltClick: () -> Unit,
    onAltLongClick: () -> Unit,
    onModifierConsumed: () -> Unit,
    onTerminalInput: () -> Unit,
) {
    val modifierCode = when {
        ctrlActive && altActive -> 7
        ctrlActive -> 5
        altActive -> 3
        else -> null
    }
    val sendRaw: (String) -> Unit = { text ->
        onTerminalInput()
        controller.write(text)
        onModifierConsumed()
    }
    val sendLiteral: (String) -> Unit = { text ->
        var output = text
        if (ctrlActive && text.isNotEmpty()) {
            val codePoint = text.codePointAt(0)
            val controlCodePoint = when (codePoint) {
                '/'.code, '_'.code -> 0x1f
                '?'.code -> 0x7f
                in 'a'.code..'z'.code -> (codePoint - 'a'.code + 'A'.code) xor 0x40
                in '@'.code..'_'.code -> codePoint xor 0x40
                else -> null
            }
            if (controlCodePoint != null) {
                output = controlCodePoint.toChar().toString()
            }
        }
        if (altActive) output = "\u001b$output"
        sendRaw(output)
    }
    val sendCursorKey: (String) -> Unit = { suffix ->
        val sequence = if (modifierCode != null) {
            "\u001b[1;${modifierCode}$suffix"
        } else {
            val prefix = if (controller.emulator.isCursorKeysApplicationMode) "\u001bO" else "\u001b["
            prefix + suffix
        }
        sendRaw(sequence)
    }
    val sendHomeEnd: (String) -> Unit = { suffix ->
        val sequence = if (modifierCode != null) {
            "\u001b[1;${modifierCode}$suffix"
        } else {
            "\u001b[$suffix"
        }
        sendRaw(sequence)
    }
    val sendPage: (Int) -> Unit = { pageCode ->
        val sequence = if (modifierCode != null) {
            "\u001b[$pageCode;${modifierCode}~"
        } else {
            "\u001b[$pageCode~"
        }
        sendRaw(sequence)
    }

    // Match Termux's default extra-keys matrix:
    // [['ESC','/',{key:'-',popup:'|'},'HOME','UP','END','PGUP'],
    //  ['TAB','CTRL','ALT','LEFT','DOWN','RIGHT','PGDN']]
    val separatorColor = Color.White.copy(alpha = 0.055f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(separatorColor),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey("ESC", Modifier.weight(1f)) { sendRaw("\u001b") }
            TerminalExtraKey("/", Modifier.weight(1f)) { sendLiteral("/") }
            TerminalExtraKey(
                label = "―",
                modifier = Modifier.weight(1f),
                onClick = { sendLiteral("-") },
                onLongClick = { sendLiteral("|") },
            )
            TerminalExtraKey("HOME", Modifier.weight(1f)) { sendHomeEnd("H") }
            TerminalExtraKey("↑", Modifier.weight(1f)) { sendCursorKey("A") }
            TerminalExtraKey("END", Modifier.weight(1f)) { sendHomeEnd("F") }
            TerminalExtraKey("PGUP", Modifier.weight(1f)) { sendPage(5) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            TerminalExtraKey("↹", Modifier.weight(1f)) { sendLiteral("\t") }
            TerminalExtraKey(
                label = "CTRL",
                modifier = Modifier.weight(1f),
                selected = ctrlActive,
                onClick = onCtrlClick,
                onLongClick = onCtrlLongClick,
            )
            TerminalExtraKey(
                label = "ALT",
                modifier = Modifier.weight(1f),
                selected = altActive,
                onClick = onAltClick,
                onLongClick = onAltLongClick,
            )
            TerminalExtraKey("←", Modifier.weight(1f)) { sendCursorKey("D") }
            TerminalExtraKey("↓", Modifier.weight(1f)) { sendCursorKey("B") }
            TerminalExtraKey("→", Modifier.weight(1f)) { sendCursorKey("C") }
            TerminalExtraKey("PGDN", Modifier.weight(1f)) { sendPage(6) }
        }
    }
}

@Composable
private fun TerminalExtraKey(
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val background = when {
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f).compositeOver(Color.Black)
        pressed -> Color.White.copy(alpha = 0.10f).compositeOver(Color.Black)
        else -> Color.Black
    }
    Box(
        modifier = modifier
            .height(33.dp)
            .background(background)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermText(
            text = label,
            role = NyaTermTextRole.BODY_SMALL,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                else -> Color.White.copy(alpha = if (pressed) 1f else 0.92f)
            },
            maxLines = 1,
        )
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
