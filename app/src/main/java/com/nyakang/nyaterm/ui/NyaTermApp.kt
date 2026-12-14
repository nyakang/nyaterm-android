package com.nyakang.nyaterm.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.files.FilesViewModel
import com.nyakang.nyaterm.ui.navigation.NyaTermScaffold
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import com.nyakang.nyaterm.ui.terminal.rememberTerminalSettingsState
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.rememberAppearanceSettingsState
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel

@Composable
fun NyaTermApp(
    sessionViewModel: TerminalSessionViewModel = viewModel(),
    workspaceViewModel: NyaTermWorkspaceViewModel = viewModel(),
    filesViewModel: FilesViewModel = viewModel(),
    onFirstCompositionReady: () -> Unit = {},
) {
    val sessions by sessionViewModel.sessions.collectAsStateWithLifecycle()
    val hostKeyVerificationRequests by
        sessionViewModel.hostKeyVerificationRequests.collectAsStateWithLifecycle()
    val workspaceState by workspaceViewModel.state.collectAsStateWithLifecycle()
    val appearanceState = rememberAppearanceSettingsState()
    val terminalSettingsState = rememberTerminalSettingsState()

    LaunchedEffect(workspaceViewModel) {
        withFrameNanos {}
        runCatching { workspaceViewModel.ensureLoaded() }
    }

    NyaTermTheme(settings = appearanceState.value) {
        val systemDensity = LocalDensity.current
        val pageScale = appearanceState.value.pageScale
        val scaledDensity =
            remember(systemDensity, pageScale) {
                Density(
                    density = systemDensity.density * pageScale,
                    fontScale = systemDensity.fontScale,
                )
            }
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            SideEffect(onFirstCompositionReady)
            LocalNetworkPermissionDialog()
            NyaTermDialog(
                show = workspaceState.errorMessage != null,
                title =
                    androidx.compose.ui.res.stringResource(com.nyakang.nyaterm.R.string.app_name),
                confirmLabel =
                    androidx.compose.ui.res.stringResource(com.nyakang.nyaterm.R.string.close),
                dismissLabel =
                    androidx.compose.ui.res.stringResource(com.nyakang.nyaterm.R.string.close),
                onConfirm = workspaceViewModel::dismissError,
                onDismiss = workspaceViewModel::dismissError,
                showDismissButton = false,
            ) {
                NyaTermText(workspaceState.errorMessage.orEmpty())
            }
            NyaTermScaffold(
                sessions = sessions,
                hostKeyVerificationRequest = hostKeyVerificationRequests.firstOrNull(),
                sessionViewModel = sessionViewModel,
                filesWorkspace = filesViewModel.workspace,
                workspaceState = workspaceState,
                workspaceViewModel = workspaceViewModel,
                appearanceState = appearanceState,
                terminalSettingsState = terminalSettingsState,
            )
        }
    }
}
