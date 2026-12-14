package com.nyakang.nyaterm.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.ui.commands.QuickCommandsSheet
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.sessions.sessionStartupText
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel

@Composable
internal fun TerminalScreen(
    padding: PaddingValues,
    session: TerminalSessionSnapshot,
    sessions: List<TerminalSessionSnapshot>,
    controller: TerminalSession,
    hostName: String?,
    onBack: () -> Unit,
    onSwitchSession: (String) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenAgent: () -> Unit,
    onExplainSelection: (String) -> Unit = {},
    onReconnect: () -> Unit,
    canReconnect: Boolean,
    terminalSettings: TerminalSettings,
    onTerminalTextSizeChange: (Int) -> Unit,
    onClose: () -> Unit,
    onDisconnect: (String) -> Unit,
    onRemove: (String) -> Unit,
    commandLibrary: com.nyakang.nyaterm.core.commands.QuickCommandLibrary = com.nyakang.nyaterm.core.commands.QuickCommandLibrary(),
    workspace: NyaTermWorkspaceViewModel? = null,
    onManageCommands: () -> Unit = {},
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
    var showCommands by remember(controller) { mutableStateOf(false) }
    if (showCommands && workspace != null) QuickCommandsSheet(commandLibrary, workspace, controller, session.id,
        listOfNotNull(hostName, "${session.launchSpec.destination}:${session.launchSpec.port}").joinToString(" · "),
        session.status == TerminalSessionStatus.RUNNING, onManageCommands, { showCommands = false }, terminalSettings.commandOpacity / 100f)
    var showTools by remember { mutableStateOf(false) }
    TerminalToolsDialog(showTools, controller, session.status == TerminalSessionStatus.RUNNING, { showTools = false })
    TerminalPasteDialog(controller, session.status == TerminalSessionStatus.RUNNING)
    var showErrorDetails by rememberSaveable(session.id) { mutableStateOf(false) }

    NyaTermDialog(
        show = showErrorDetails,
        title = stringResource(R.string.session_error_details),
        confirmLabel = stringResource(R.string.close),
        dismissLabel = stringResource(R.string.close),
        onConfirm = { showErrorDetails = false },
        onDismiss = { showErrorDetails = false },
        showDismissButton = false,
        useWindowDialog = true,
    ) {
        SelectionContainer {
            NyaTermText(
                session.errorMessage.orEmpty(),
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
            )
        }
    }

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
            hostName = hostName,
            terminalActive = terminalActive,
            palette = terminalPalette,
            onBack = onBack,
            onSwitchSession = onSwitchSession,
            onOpenFiles = onOpenFiles,
            onOpenAgent = onOpenAgent,
            onOpenTools = { showTools = true },
            onOpenCommands = { showCommands = true },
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
                onExplainSelection = onExplainSelection,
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

            if (session.status != TerminalSessionStatus.RUNNING || session.errorMessage != null) {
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
                            maxLines = 3,
                        )
                    }
                    if (!terminalActive) {
                        NyaTermText(
                            text = stringResource(
                                if (canReconnect) R.string.session_reconnect_summary else R.string.session_reconnect_host_missing,
                            ),
                            role = NyaTermTextRole.BODY_SMALL,
                            color = terminalPalette.foreground,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (canReconnect) NyaTermTextButton(stringResource(R.string.session_reconnect), onReconnect)
                            if (session.errorMessage != null) {
                                NyaTermTextButton(stringResource(R.string.session_error_details), { showErrorDetails = true })
                            }
                        }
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
                settings = terminalSettings,
                keyHeight = terminalSettings.extraKeyHeight,
                ctrlLocked = ctrlLocked,
                altLocked = altLocked,
                onCtrlClick = {
                    ctrlActive = !ctrlActive
                    if (!ctrlActive) ctrlLocked = false
                },
                onCtrlLongClick = {
                    ctrlLocked = !ctrlLocked
                    ctrlActive = ctrlLocked
                },
                onAltClick = {
                    altActive = !altActive
                    if (!altActive) altLocked = false
                },
                onAltLongClick = {
                    altLocked = !altLocked
                    altActive = altLocked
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
