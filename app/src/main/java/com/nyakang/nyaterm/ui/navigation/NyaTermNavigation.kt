package com.nyakang.nyaterm.ui.navigation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.SwapHoriz
import com.nyakang.nyaterm.ui.tunnels.TunnelsScreen
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.files.RemoteFilesWorkspace
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.terminal.HostKeyVerificationRequest
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.ui.agent.AgentScreen
import com.nyakang.nyaterm.ui.agent.AgentSettingsScreen
import com.nyakang.nyaterm.ui.agent.AgentViewModel
import com.nyakang.nyaterm.ui.commands.QuickCommandsScreen
import com.nyakang.nyaterm.ui.components.NyaTermAppShell
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermNavigationItem
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.files.RemoteFilesScreen
import com.nyakang.nyaterm.ui.files.editor.RemoteEditorScreen
import com.nyakang.nyaterm.ui.hosts.HostsScreen
import com.nyakang.nyaterm.ui.security.NyaTermSecuritySettingsScreen
import com.nyakang.nyaterm.ui.sessions.SessionReconnectDialog
import com.nyakang.nyaterm.ui.sessions.SessionsScreen
import com.nyakang.nyaterm.ui.settings.DiagnosticsScreen
import com.nyakang.nyaterm.ui.settings.NyaTermSettingsScreen
import com.nyakang.nyaterm.ui.settings.NyaTermThemeSettingsScreen
import com.nyakang.nyaterm.ui.terminal.InputPreferencesScreen
import com.nyakang.nyaterm.ui.terminal.TerminalPaneLayout
import com.nyakang.nyaterm.ui.terminal.TerminalPreferencesScreen
import com.nyakang.nyaterm.ui.terminal.TerminalScreen
import com.nyakang.nyaterm.ui.terminal.TerminalSessionViewModel
import com.nyakang.nyaterm.ui.terminal.TerminalSettingsState
import com.nyakang.nyaterm.ui.terminal.resolveTerminalPalette
import com.nyakang.nyaterm.ui.theme.AppearanceSettingsState
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.SyncSystemBars
import com.nyakang.nyaterm.ui.theme.UiStyle
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceState
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Computer
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.symbol.toImageVector

// Keep the original names so saved navigation state survives package moves.
@Serializable
@SerialName("com.nyakang.nyaterm.ui.NyaTermRoute")
private sealed interface NyaTermRoute : NavKey {
    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Main")
    data object Main : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.TerminalPreferences")
    data object TerminalPreferences : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.InputPreferences")
    data object InputPreferences : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Theme")
    data object Theme : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Security")
    data object Security : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.QuickCommands")
    data object QuickCommands : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.AgentSettings")
    data object AgentSettings : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Diagnostics")
    data object Diagnostics : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Editor")
    data class Editor(val documentId: String) : NyaTermRoute

    @Serializable
    @SerialName("com.nyakang.nyaterm.ui.NyaTermRoute.Terminal")
    data class Terminal(val sessionId: String) : NyaTermRoute
}

private enum class MainSection(
    val labelRes: Int,
    val icon: ImageVector,
    val symbol: ImageVector = icon,
) {
    HOSTS(R.string.nav_hosts, Icons.Outlined.Computer, MiuixIcons.Symbol.Computer.toImageVector()),
    SESSIONS(R.string.nav_sessions, Icons.Outlined.Terminal),
    FILES(R.string.nav_files, Icons.Outlined.Folder, MiuixIcons.Symbol.Folder.toImageVector()),
    TUNNELS(R.string.nav_tunnels, Icons.Outlined.SwapHoriz),
    AGENT(R.string.nav_agent, Icons.Outlined.AutoAwesome, MiuixIcons.Symbol.Ai.toImageVector()),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings, MiuixIcons.Symbol.AppSettings.toImageVector()),
}

@Composable
internal fun NyaTermScaffold(
    sessions: List<TerminalSessionSnapshot>,
    hostKeyVerificationRequest: HostKeyVerificationRequest?,
    sessionViewModel: TerminalSessionViewModel,
    filesWorkspace: RemoteFilesWorkspace,
    workspaceState: NyaTermWorkspaceState,
    workspaceViewModel: NyaTermWorkspaceViewModel,
    appearanceState: AppearanceSettingsState,
    terminalSettingsState: TerminalSettingsState,
) {
    var selectedSectionName by rememberSaveable { mutableStateOf(MainSection.HOSTS.name) }
    val initialPage =
        MainSection.entries.indexOfFirst { it.name == selectedSectionName }.coerceAtLeast(0)
    val pagerState =
        rememberPagerState(
            initialPage = initialPage,
            pageCount = { MainSection.entries.size },
        )
    val mainPagerState = rememberMainPagerState(pagerState)
    val navBackStack = rememberNavBackStack<NyaTermRoute>(NyaTermRoute.Main)
    val coroutineScope = rememberCoroutineScope()
    val detailPadding = WindowInsets.systemBars.asPaddingValues()
    // Only the foreground route owns system bar contrast; outgoing pages may stay
    // composed during navigation and must not restore stale terminal colors.
    val terminalRoute = navBackStack.lastOrNull() as? NyaTermRoute.Terminal
    val terminalVisible = terminalRoute != null &&
        sessions.any { it.id == terminalRoute.sessionId } &&
        sessionViewModel.controller(terminalRoute.sessionId) != null
    val barDark = if (terminalVisible) resolveTerminalPalette(terminalSettingsState.value.colorMode).isDark
        else MaterialTheme.colorScheme.surface.luminance() < 0.5f
    SyncSystemBars(barDark)
    val agentViewModel: AgentViewModel = viewModel()
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    var reconnectSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    val sessionLabels = sessions.associate { session ->
        val name = workspaceState.hosts.firstOrNull { it.id == session.sourceHostId }?.name
        session.id to
            listOfNotNull(name, "${session.launchSpec.destination}:${session.launchSpec.port}")
                .joinToString(" · ")
    }
    val reconnectableSessionIds =
        sessions
            .filter { session ->
                workspaceState.hosts.any { it.id == session.sourceHostId }
            }
            .map { it.id }
            .toSet()

    fun push(route: NyaTermRoute) {
        if (navBackStack.lastOrNull() != route) {
            navBackStack.add(route)
        }
    }

    fun pop() {
        if (navBackStack.lastOrNull() is NyaTermRoute.Editor) {
            filesWorkspace.editor.requestClose()
            return
        }
        if (navBackStack.size > 1) {
            navBackStack.removeLastOrNull()
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        // Do not switch page-dependent scaffold chrome while a gesture is only
        // halfway between pages. Changing the top bar changes the pager's
        // available bounds and can leave a drag visually stranded mid-page.
        mainPagerState.syncPage(pagerState.settledPage)
    }
    LaunchedEffect(mainPagerState.selectedPage) {
        val section = MainSection.entries[mainPagerState.selectedPage]
        selectedSectionName = section.name
    }

    suspend fun createSession(host: HostProfile, identity: ResolvedSshIdentity) {
        val sessionId = sessionViewModel.createHostSession(host, identity)
        mainPagerState.animateToPage(MainSection.SESSIONS.ordinal)
        push(NyaTermRoute.Terminal(sessionId))
    }

    fun openFilesForSession(sessionId: String) {
        coroutineScope.launch {
            if (!sessionViewModel.connectFilesForSession(sessionId, sessionLabels[sessionId]))
                return@launch
            if (navBackStack.lastOrNull() is NyaTermRoute.Terminal) {
                pop()
            }
            mainPagerState.animateToPage(MainSection.FILES.ordinal)
        }
    }

    fun openAgentForSession(sessionId: String) {
        if (!agentViewModel.selectSession(sessionId, sessionLabels[sessionId])) {
            Toast.makeText(context, R.string.agent_busy_other_session, Toast.LENGTH_LONG).show()
            return
        }
        if (navBackStack.lastOrNull() is NyaTermRoute.Terminal) pop()
        mainPagerState.animateToPage(MainSection.AGENT.ordinal)
    }

    @Composable
    fun MainContent(section: MainSection, innerPadding: PaddingValues) {
        when (section) {
            MainSection.HOSTS ->
                HostsScreen(
                    padding = innerPadding,
                    hosts = workspaceState.hosts,
                    categories = workspaceState.categories,
                    savedAccounts = workspaceState.savedAccounts,
                    sshKeys = workspaceState.sshKeys,
                    otpAccounts = workspaceState.otpAccounts,
                    hostsReady = workspaceState.hostsReady,
                    onOpenHost = { host, identity -> createSession(host, identity) },
                    onSaveHost = { host ->
                        workspaceViewModel.saveHost(
                            host,
                            workspaceState.hosts.firstOrNull { it.id == host.id },
                        )
                    },
                    onAddKey = workspaceViewModel::addKey,
                    onSaveHostFromEditor = workspaceViewModel::saveHostFromEditor,
                    onReplaceHosts = { workspaceViewModel.replaceHosts(it, workspaceState.hosts) },
                    onImportBackup = workspaceViewModel::previewBackup,
                    onApplyBackup = workspaceViewModel::applyBackup,
                    onExportBackup = workspaceViewModel::exportBackup,
                    onReplaceCategories = workspaceViewModel::replaceCategories,
                    onResolveHostIdentity = workspaceViewModel::resolveHostIdentity,
                    onOpenSecurity = { push(NyaTermRoute.Security) },
                )

            MainSection.SESSIONS ->
                SessionsScreen(
                    padding = innerPadding,
                    sessions = sessions,
                    onOpen = { push(NyaTermRoute.Terminal(it)) },
                    onOpenFiles = ::openFilesForSession,
                    onCloseSession = sessionViewModel::closeSession,
                    onRemoveSession = sessionViewModel::removeSession,
                    onReconnect = { reconnectSessionId = it },
                    reconnectableSessionIds = reconnectableSessionIds,
                )

            MainSection.FILES ->
                RemoteFilesScreen(
                    padding = innerPadding,
                    hosts = workspaceState.hosts,
                    sessions = sessions,
                    filesWorkspace = filesWorkspace,
                    onResolveHostIdentity = workspaceViewModel::resolveHostIdentity,
                    onConnectSession = ::openFilesForSession,
                    onOpenSession = { push(NyaTermRoute.Terminal(it)) },
                    onOpenEditor = { push(NyaTermRoute.Editor(it)) },
                )
            MainSection.TUNNELS ->
                TunnelsScreen(
                    padding = innerPadding,
                    hosts = workspaceState.hosts,
                    sessions = sessions,
                    sessionLabels = sessionLabels,
                    viewModel = sessionViewModel,
                    onUpdate = workspaceViewModel::updateForward,
                    onResolveIdentity = workspaceViewModel::resolveHostIdentity,
                )
            MainSection.AGENT ->
                AgentScreen(
                    padding = innerPadding,
                    sessions = sessions,
                    sessionViewModel = sessionViewModel,
                    agentViewModel = agentViewModel,
                    onOpenSettings = { push(NyaTermRoute.AgentSettings) },
                    sessionLabels = sessionLabels,
                    onOpenSession = { push(NyaTermRoute.Terminal(it)) },
                    onReconnect = { reconnectSessionId = it },
                    reconnectableSessionIds = reconnectableSessionIds,
                )
            MainSection.SETTINGS ->
                NyaTermSettingsScreen(
                    padding = innerPadding,
                    appearanceState = appearanceState,
                    terminalSettingsState = terminalSettingsState,
                    onOpenTheme = { push(NyaTermRoute.Theme) },
                    onOpenSecurity = { push(NyaTermRoute.Security) },
                    onOpenCommands = { push(NyaTermRoute.QuickCommands) },
                    onOpenTerminal = { push(NyaTermRoute.TerminalPreferences) },
                    onOpenInput = { push(NyaTermRoute.InputPreferences) },
                    onOpenAgent = { push(NyaTermRoute.AgentSettings) },
                    onOpenDiagnostics = { push(NyaTermRoute.Diagnostics) },
                )
        }
    }

    val navigationItems =
        MainSection.entries.map { section ->
            NyaTermNavigationItem(
                label = stringResource(section.labelRes),
                icon = if (LocalUiStyle.current == UiStyle.MIUIX) section.symbol else section.icon,
            )
        }

    val mainBackEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = mainBackEventState,
        isBackEnabled =
            navBackStack.size == 1 && mainPagerState.selectedPage != MainSection.HOSTS.ordinal,
        onBackCompleted = {
            mainPagerState.animateToPage(MainSection.HOSTS.ordinal)
        },
    )

    NyaTermNavigationHost {
        NavDisplay(
            backStack = navBackStack,
            effects = NavDisplayEffects(cornerClipRadius = rememberNavSystemCornerRadius()),
            onBack = ::pop,
        ) {
            entry<NyaTermRoute.Main> {
                NyaTermAppShell(
                    title = stringResource(R.string.app_name),
                    navigationItems = navigationItems,
                    selectedIndex = mainPagerState.selectedPage,
                    // Root pages own compact headers so pager geometry never changes
                    // mid-transition.
                    showTopBar = false,
                    showBottomBar = true,
                    floatingBottomBar = appearanceState.value.enableFloatingBottomBar,
                    enableFloatingBottomBarBlur = appearanceState.value.enableFloatingBottomBarBlur,
                    enableBlur = appearanceState.value.enableBlur,
                    onSelectedIndexChange = mainPagerState::animateToPage,
                ) { innerPadding ->
                    HorizontalPager(
                        modifier = Modifier.fillMaxSize(),
                        state = pagerState,
                        beyondViewportPageCount = 0,
                        overscrollEffect = null,
                    ) { page ->
                        MainContent(
                            section = MainSection.entries[page],
                            innerPadding = innerPadding,
                        )
                    }
                }
            }

            entry<NyaTermRoute.Security> {
                NyaTermSecuritySettingsScreen(
                    padding = detailPadding,
                    accounts = workspaceState.savedAccounts,
                    sshKeys = workspaceState.sshKeys,
                    otpAccounts = workspaceState.otpAccounts,
                    knownHosts = workspaceState.knownHosts,
                    onBack = ::pop,
                    onSaveAccount = workspaceViewModel::saveAccount,
                    onDeleteAccount = workspaceViewModel::deleteAccount,
                    onAddKey = workspaceViewModel::addKey,
                    onDeleteKey = workspaceViewModel::deleteKey,
                    onSaveOtp = workspaceViewModel::saveOtp,
                    onDeleteOtp = workspaceViewModel::deleteOtp,
                    onDeleteKnownHost = workspaceViewModel::deleteKnownHost,
                    onClearKnownHosts = workspaceViewModel::clearKnownHosts,
                )
            }

            entry<NyaTermRoute.QuickCommands> {
                QuickCommandsScreen(detailPadding, workspaceState.quickCommands, workspaceViewModel, ::pop)
            }

            entry<NyaTermRoute.TerminalPreferences> {
                TerminalPreferencesScreen(detailPadding, terminalSettingsState, ::pop)
            }

            entry<NyaTermRoute.InputPreferences> {
                InputPreferencesScreen(detailPadding, terminalSettingsState, ::pop)
            }

            entry<NyaTermRoute.Diagnostics> {
                DiagnosticsScreen(detailPadding, ::pop)
            }

            entry<NyaTermRoute.Theme> {
                NyaTermThemeSettingsScreen(
                    appearanceState = appearanceState,
                    onBack = ::pop,
                )
            }

            entry<NyaTermRoute.AgentSettings> {
                AgentSettingsScreen(
                    padding = detailPadding,
                    onBack = ::pop,
                    agentViewModel = agentViewModel,
                )
            }

            entry<NyaTermRoute.Editor> { route ->
                RemoteEditorScreen(
                    route.documentId,
                    filesWorkspace.editor,
                    onExit = {
                        if (navBackStack.lastOrNull() == route) navBackStack.removeLastOrNull()
                    },
                )
            }

            entry<NyaTermRoute.Terminal> { route ->
                val session = sessions.firstOrNull { it.id == route.sessionId }
                val controller = session?.let { sessionViewModel.controller(it.id) }
                if (session != null && controller != null) {
                    TerminalPaneLayout(
                        master = {
                            SessionsScreen(
                                padding = detailPadding,
                                sessions = sessions,
                                onOpen = { target ->
                                    navBackStack.removeLastOrNull()
                                    push(NyaTermRoute.Terminal(target))
                                },
                                onOpenFiles = ::openFilesForSession,
                                onCloseSession = sessionViewModel::closeSession,
                                onRemoveSession = sessionViewModel::removeSession,
                                onReconnect = { reconnectSessionId = it },
                                reconnectableSessionIds = reconnectableSessionIds,
                            )
                        },
                        detail = {
                            TerminalScreen(
                                padding = detailPadding,
                                session = session,
                                sessions = sessions,
                                controller = controller,
                                commandLibrary = workspaceState.quickCommands,
                                workspace = workspaceViewModel,
                                onManageCommands = { push(NyaTermRoute.QuickCommands) },
                                hostName =
                                    workspaceState.hosts
                                        .firstOrNull { it.id == session.sourceHostId }
                                        ?.name,
                                onBack = ::pop,
                                onSwitchSession = { targetId ->
                                    // Replace rather than push so Back still exits to the main
                                    // screen.
                                    if (navBackStack.lastOrNull() is NyaTermRoute.Terminal) {
                                        navBackStack.removeLastOrNull()
                                    }
                                    push(NyaTermRoute.Terminal(targetId))
                                },
                                onOpenFiles = { openFilesForSession(session.id) },
                                onOpenAgent = { openAgentForSession(session.id) },
                                onExplainSelection = { selection ->
                                    if (
                                        agentViewModel.selectSession(
                                            session.id,
                                            sessionLabels[session.id],
                                        )
                                    ) {
                                        val previous = agentViewModel.state.value.input
                                        agentViewModel.setInput(
                                            listOf(
                                                    previous,
                                                    resources.getString(
                                                        R.string.agent_explain_prompt,
                                                        selection.take(16000),
                                                    ),
                                                )
                                                .filter { it.isNotBlank() }
                                                .joinToString("\n\n")
                                        )
                                        openAgentForSession(session.id)
                                    } else
                                        Toast.makeText(
                                                context,
                                                R.string.agent_busy_other_session,
                                                Toast.LENGTH_LONG,
                                            )
                                            .show()
                                },
                                onReconnect = { reconnectSessionId = session.id },
                                canReconnect = session.id in reconnectableSessionIds,
                                terminalSettings = terminalSettingsState.value,
                                onTerminalTextSizeChange = terminalSettingsState::setTextSize,
                                onClose = ::pop,
                                onDisconnect = sessionViewModel::closeSession,
                                onRemove = {
                                    sessionViewModel.removeSession(it)
                                    pop()
                                },
                            )
                        },
                    )
                } else {
                    LaunchedEffect(route.sessionId) {
                        pop()
                    }
                }
            }
        }

        val reconnectSession = sessions.firstOrNull { it.id == reconnectSessionId }
        val reconnectHost =
            workspaceState.hosts.firstOrNull { it.id == reconnectSession?.sourceHostId }
        if (reconnectSession != null && reconnectHost != null) {
            SessionReconnectDialog(
                host = reconnectHost,
                onResolveIdentity = workspaceViewModel::resolveHostIdentity,
                onConnect = { host, identity ->
                    if (navBackStack.lastOrNull() is NyaTermRoute.Terminal)
                        navBackStack.removeLastOrNull()
                    createSession(host, identity)
                },
                onDismiss = { reconnectSessionId = null },
            )
        }

        hostKeyVerificationRequest?.let { request ->
            NyaTermDialog(
                show = true,
                title = stringResource(R.string.host_key_verify_title),
                confirmLabel = stringResource(R.string.host_key_trust_connect),
                dismissLabel = stringResource(R.string.close),
                onConfirm = {
                    sessionViewModel.respondHostKeyVerification(request.requestId, true)
                },
                onDismiss = {
                    sessionViewModel.respondHostKeyVerification(request.requestId, false)
                },
            ) {
                NyaTermText(stringResource(R.string.host_key_verify_summary))
                NyaTermText(request.hostIdentifier, role = NyaTermTextRole.BODY_SMALL)
                NyaTermText(request.keyType, role = NyaTermTextRole.BODY_SMALL)
                NyaTermText(request.fingerprintSha256, role = NyaTermTextRole.BODY_SMALL)
            }
        }
    }
}

@Composable
private fun NyaTermNavigationHost(content: @Composable () -> Unit) {
    val modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        // Detail routes are siblings of the main page's scaffold. Keep an overlay
        // host above navigation so their dialogs have somewhere to render too.
        MiuixScaffold(modifier = modifier) {
            // Each route already handles its own system bar and content padding.
            Box(modifier = Modifier.fillMaxSize()) { content() }
        }
    } else {
        Box(modifier = modifier) { content() }
    }
}
