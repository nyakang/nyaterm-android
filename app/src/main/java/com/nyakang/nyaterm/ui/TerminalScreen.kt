package com.nyakang.nyaterm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus

@Composable
internal fun TerminalScreen(
    padding: PaddingValues,
    session: TerminalSessionSnapshot,
    sessions: List<TerminalSessionSnapshot>,
    controller: TerminalSession,
    onBack: () -> Unit,
    onSwitchSession: (String) -> Unit,
    onOpenFiles: () -> Unit,
    terminalSettings: TerminalSettings,
    onTerminalTextSizeChange: (Int) -> Unit,
    onClose: () -> Unit,
    onDisconnect: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val terminalPalette = resolveTerminalPalette(terminalSettings.colorMode)
    val terminalActive = session.status == TerminalSessionStatus.STARTING ||
        session.status == TerminalSessionStatus.RUNNING
    var ctrlActive by rememberSaveable(session.id) { mutableStateOf(false) }
    var ctrlLocked by rememberSaveable(session.id) { mutableStateOf(false) }
    var altActive by rememberSaveable(session.id) { mutableStateOf(false) }
    var altLocked by rememberSaveable(session.id) { mutableStateOf(false) }
    var scrolledAwayFromBottom by remember(session.id) { mutableStateOf(false) }
    var scrollToBottomRequest by rememberSaveable(session.id) { mutableStateOf(0) }

    TerminalSystemBars(terminalPalette)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(terminalPalette.background)
            .padding(top = padding.calculateTopPadding())
            .navigationBarsPadding()
            .imePadding(),
    ) {
        TerminalToolbar(
            session = session,
            sessions = sessions,
            terminalActive = terminalActive,
            palette = terminalPalette,
            onBack = onBack,
            onSwitchSession = onSwitchSession,
            onOpenFiles = onOpenFiles,
            onClose = onClose,
            onDisconnect = { onDisconnect(session.id) },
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
                fontFamily = terminalSettings.fontFamily,
                palette = terminalPalette,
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
                        .background(terminalPalette.background.copy(alpha = 0.88f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (session.status == TerminalSessionStatus.STARTING) {
                        NyaTermText(
                            text = sessionStartupText(session.startupPhase),
                            role = NyaTermTextRole.BODY_SMALL,
                            color = terminalPalette.foreground.copy(alpha = 0.72f),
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
                    palette = terminalPalette,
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
                palette = terminalPalette,
                ctrlActive = ctrlActive,
                altActive = altActive,
                hapticFeedback = terminalSettings.hapticFeedback,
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
