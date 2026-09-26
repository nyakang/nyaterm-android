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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus

@Composable
internal fun TerminalScreen(
    padding: PaddingValues,
    session: TerminalSessionSnapshot,
    controller: TerminalSession,
    onBack: () -> Unit,
    onOpenFiles: () -> Unit,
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
            onOpenFiles = onOpenFiles,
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
