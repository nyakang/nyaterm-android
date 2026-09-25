package com.nyakang.nyaterm.ui

import android.app.Activity
import android.net.Uri
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.backup.NyaBackupAuthInstaller
import com.nyakang.nyaterm.core.backup.NyaBackupImportError
import com.nyakang.nyaterm.core.backup.NyaBackupImportException
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.backup.NyaBackupImporter
import com.nyakang.nyaterm.core.auth.AuthRepository
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.KnownHostRepository
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.OtpAlgorithm
import com.nyakang.nyaterm.core.auth.OtpGenerator
import com.nyakang.nyaterm.core.auth.OtpType
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SecretStore
import com.nyakang.nyaterm.core.auth.SecretType
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshAuthResolver
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.core.host.HostRepository
import com.nyakang.nyaterm.core.terminal.HostKeyVerificationRequest
import com.nyakang.nyaterm.core.terminal.TerminalLaunchSpec
import com.nyakang.nyaterm.core.terminal.TerminalSession
import com.nyakang.nyaterm.core.terminal.TerminalSessionSnapshot
import com.nyakang.nyaterm.core.terminal.TerminalSessionStatus
import com.nyakang.nyaterm.core.terminal.TerminalStartupPhase
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius

@Serializable
private sealed interface NyaTermRoute : NavKey {
    @Serializable data object Main : NyaTermRoute
    @Serializable data object Theme : NyaTermRoute
    @Serializable data object Security : NyaTermRoute
    @Serializable data class Terminal(val sessionId: String) : NyaTermRoute
}

private enum class MainSection(
    val labelRes: Int,
    val icon: ImageVector,
) {
    HOSTS(R.string.nav_hosts, Icons.Outlined.Computer),
    SESSIONS(R.string.nav_sessions, Icons.Outlined.History),
    FILES(R.string.nav_files, Icons.Outlined.Folder),
    AGENT(R.string.nav_agent, Icons.Outlined.AutoAwesome),
    SETTINGS(R.string.nav_settings, Icons.Outlined.Settings),
}

@Composable
fun NyaTermApp(
    sessionViewModel: TerminalSessionViewModel = viewModel(),
    onFirstCompositionReady: () -> Unit = {},
) {
    val sessions by sessionViewModel.sessions.collectAsStateWithLifecycle()
    val hostKeyVerificationRequests by
        sessionViewModel.hostKeyVerificationRequests.collectAsStateWithLifecycle()
    val appearanceState = rememberAppearanceSettingsState()
    val terminalSettingsState = rememberTerminalSettingsState()
    val context = LocalContext.current
    val hostRepository = remember { HostRepository(context.applicationContext) }
    val authRepository = remember { AuthRepository(context.applicationContext) }
    val secretStore = remember { SecretStore(context.applicationContext) }
    val authResolver = remember { SshAuthResolver(authRepository, secretStore, authRepository) }
    val backupAuthInstaller = remember { NyaBackupAuthInstaller(authRepository, secretStore) }
    val knownHostRepository = remember { KnownHostRepository(context.applicationContext) }
    val backupImporter = remember { NyaBackupImporter(context.applicationContext) }
    val repositoryScope = rememberCoroutineScope()
    var hosts by remember { mutableStateOf<List<HostProfile>>(emptyList()) }
    var categories by remember { mutableStateOf<List<String>>(emptyList()) }
    var savedAccounts by remember { mutableStateOf<List<SavedAccount>>(emptyList()) }
    var sshKeys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
    var otpAccounts by remember { mutableStateOf<List<OtpAccount>>(emptyList()) }
    var knownHosts by remember { mutableStateOf<List<KnownHostRecord>>(emptyList()) }
    var hostsReady by remember { mutableStateOf(false) }
    var selectedSectionName by rememberSaveable { mutableStateOf(MainSection.HOSTS.name) }

    LaunchedEffect(hostRepository) {
        withFrameNanos { }
        val loaded = withContext(Dispatchers.IO) {
            Triple(
                hostRepository.loadSnapshot(),
                authRepository.loadAccounts(),
                authRepository.loadKeys(),
            )
        }
        hosts = loaded.first.hosts
        categories = loaded.first.categories
        savedAccounts = loaded.second
        sshKeys = loaded.third
        otpAccounts = withContext(Dispatchers.IO) { authRepository.loadOtpAccounts() }
        knownHosts = withContext(Dispatchers.IO) { knownHostRepository.list() }
        hostsReady = true
    }

    NyaTermTheme(settings = appearanceState.value) {
        val systemDensity = LocalDensity.current
        val pageScale = appearanceState.value.pageScale
        val scaledDensity = remember(systemDensity, pageScale) {
            Density(
                density = systemDensity.density * pageScale,
                fontScale = systemDensity.fontScale,
            )
        }
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            SideEffect(onFirstCompositionReady)
            val hostKeyRequest = hostKeyVerificationRequests.firstOrNull()
            NyaTermScaffold(
                sessions = sessions,
                hostKeyVerificationRequest = hostKeyRequest,
                onRespondHostKeyVerification = sessionViewModel::respondHostKeyVerification,
                onCreateSession = sessionViewModel::createSession,
                onCloseSession = sessionViewModel::closeSession,
                onRemoveSession = sessionViewModel::removeSession,
                getSessionController = sessionViewModel::controller,
                appearanceState = appearanceState,
                terminalSettingsState = terminalSettingsState,
                hosts = hosts,
                categories = categories,
                savedAccounts = savedAccounts,
                sshKeys = sshKeys,
                otpAccounts = otpAccounts,
                knownHosts = knownHosts,
                hostsReady = hostsReady,
                onSaveHost = { host ->
                    val updatedHosts = hosts.filterNot { it.id == host.id } + host
                    hosts = updatedHosts
                    repositoryScope.launch(Dispatchers.IO) {
                        hostRepository.save(updatedHosts)
                    }
                },
                backupImporter = backupImporter,
                onReplaceHosts = { importedHosts ->
                    hosts = importedHosts
                    hostsReady = true
                    repositoryScope.launch(Dispatchers.IO) {
                        hostRepository.save(importedHosts)
                    }
                },
                onReplaceCategories = { updatedCategories ->
                    categories = updatedCategories
                    repositoryScope.launch(Dispatchers.IO) {
                        hostRepository.saveCategories(updatedCategories)
                    }
                },
                onInstallImportedBackup = { result ->
                    val installed = withContext(Dispatchers.IO) {
                        backupAuthInstaller.install(result)
                    }
                    savedAccounts = withContext(Dispatchers.IO) { authRepository.loadAccounts() }
                    sshKeys = withContext(Dispatchers.IO) { authRepository.loadKeys() }
                    otpAccounts = withContext(Dispatchers.IO) { authRepository.loadOtpAccounts() }
                    installed.hosts
                },
                onResolveHostIdentity = { host ->
                    withContext(Dispatchers.IO) {
                        authResolver.resolve(host)
                    }
                },
                onSaveAccount = { existing, name, username, password ->
                    val updated = withContext(Dispatchers.IO) {
                        val current = authRepository.loadAccounts()
                        var passwordSecretId = existing?.passwordSecretId
                        if (password.isNotEmpty()) {
                            existing?.passwordSecretId?.let(secretStore::delete)
                            passwordSecretId = secretStore.put(
                                SecretType.ACCOUNT_PASSWORD,
                                password.toByteArray(Charsets.UTF_8),
                            )
                        }
                        val account = SavedAccount(
                            id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                            name = name,
                            username = username,
                            passwordSecretId = passwordSecretId,
                        )
                        (current.filterNot { it.id == account.id } + account).also {
                            authRepository.replaceAccounts(it)
                        }
                    }
                    savedAccounts = updated
                },
                onDeleteAccount = { account ->
                    val updatedHosts = hosts.map { host ->
                        if (host.auth.accountId == account.id) {
                            host.copy(
                                auth = host.auth.copy(
                                    accountId = null,
                                    passwordSource = PasswordSource.PROMPT,
                                )
                            )
                        } else {
                            host
                        }
                    }
                    val updatedAccounts = withContext(Dispatchers.IO) {
                        account.passwordSecretId?.let(secretStore::delete)
                        val next = authRepository.loadAccounts().filterNot { it.id == account.id }
                        authRepository.replaceAccounts(next)
                        hostRepository.save(updatedHosts)
                        next
                    }
                    hosts = updatedHosts
                    savedAccounts = updatedAccounts
                },
                onAddKey = { name, privateKeyText, passphraseText ->
                    val saved = withContext(Dispatchers.IO) {
                        val privateKeyBytes = privateKeyText.toByteArray(Charsets.UTF_8)
                        val passphraseBytes = passphraseText
                            .takeIf(String::isNotEmpty)
                            ?.toByteArray(Charsets.UTF_8)
                        try {
                            JSch().addIdentity(
                                "nyaterm-validation",
                                privateKeyBytes,
                                null,
                                passphraseBytes,
                            )
                            val privateKeySecretId = secretStore.put(
                                SecretType.PRIVATE_KEY,
                                privateKeyBytes,
                            )
                            val passphraseSecretId = passphraseBytes?.let {
                                secretStore.put(SecretType.KEY_PASSPHRASE, it)
                            }
                            val key = SshKey(
                                id = java.util.UUID.randomUUID().toString(),
                                name = name,
                                privateKeySecretId = privateKeySecretId,
                                passphraseSecretId = passphraseSecretId,
                            )
                            authRepository.replaceKeys(authRepository.loadKeys() + key)
                            true
                        } catch (_: Throwable) {
                            false
                        } finally {
                            privateKeyBytes.fill(0)
                            passphraseBytes?.fill(0)
                        }
                    }
                    if (saved) {
                        sshKeys = withContext(Dispatchers.IO) { authRepository.loadKeys() }
                    }
                    saved
                },
                onDeleteKey = { key ->
                    val updatedHosts = hosts.map { host ->
                        if (host.auth.keyId == key.id) {
                            host.copy(
                                auth = SshAuthConfig(
                                    mode = SshAuthMode.PASSWORD,
                                    passwordSource = PasswordSource.PROMPT,
                                )
                            )
                        } else {
                            host
                        }
                    }
                    val updatedKeys = withContext(Dispatchers.IO) {
                        secretStore.delete(key.privateKeySecretId)
                        key.passphraseSecretId?.let(secretStore::delete)
                        key.certificateSecretId?.let(secretStore::delete)
                        val next = authRepository.loadKeys().filterNot { it.id == key.id }
                        authRepository.replaceKeys(next)
                        hostRepository.save(updatedHosts)
                        next
                    }
                    hosts = updatedHosts
                    sshKeys = updatedKeys
                },
                onSaveOtp = { existing, type, issuer, username, secret, algorithm, digits, period, counter ->
                    val saved = withContext(Dispatchers.IO) {
                        if (secret.isNotEmpty() && !OtpGenerator.isValidBase32(secret)) {
                            false
                        } else {
                            val current = authRepository.loadOtpAccounts()
                            var secretId = existing?.secretId
                            if (secret.isNotEmpty()) {
                                existing?.secretId?.let(secretStore::delete)
                                secretId = secretStore.put(
                                    SecretType.OTP_SECRET,
                                    secret.toByteArray(Charsets.US_ASCII),
                                )
                            }
                            if (secretId == null) {
                                false
                            } else {
                                val entry = OtpAccount(
                                    id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                                    type = type,
                                    issuer = issuer,
                                    username = username,
                                    secretId = secretId,
                                    algorithm = algorithm,
                                    digits = digits.coerceIn(6, 8),
                                    periodSeconds = period.coerceAtLeast(1L),
                                    counter = counter.coerceAtLeast(0L),
                                )
                                authRepository.replaceOtpAccounts(
                                    current.filterNot { it.id == entry.id } + entry
                                )
                                true
                            }
                        }
                    }
                    if (saved) {
                        otpAccounts = withContext(Dispatchers.IO) {
                            authRepository.loadOtpAccounts()
                        }
                    }
                    saved
                },
                onDeleteOtp = { otp ->
                    val updatedHosts = hosts.map { host ->
                        if (host.auth.otpId == otp.id) {
                            host.copy(
                                auth = host.auth.copy(
                                    otpId = null,
                                    autoFillOtp = false,
                                )
                            )
                        } else {
                            host
                        }
                    }
                    val updatedOtp = withContext(Dispatchers.IO) {
                        secretStore.delete(otp.secretId)
                        val next = authRepository.loadOtpAccounts().filterNot { it.id == otp.id }
                        authRepository.replaceOtpAccounts(next)
                        hostRepository.save(updatedHosts)
                        next
                    }
                    hosts = updatedHosts
                    otpAccounts = updatedOtp
                },
                onDeleteKnownHost = { knownHost ->
                    knownHosts = withContext(Dispatchers.IO) {
                        knownHostRepository.remove(knownHost.hostIdentifier)
                        knownHostRepository.list()
                    }
                },
                onClearKnownHosts = {
                    knownHosts = withContext(Dispatchers.IO) {
                        knownHostRepository.clear()
                        emptyList()
                    }
                },
                selectedSectionName = selectedSectionName,
                onSelectedSectionNameChange = { selectedSectionName = it },
            )
        }
    }
}

@Composable
private fun NyaTermScaffold(
    sessions: List<TerminalSessionSnapshot>,
    hostKeyVerificationRequest: HostKeyVerificationRequest?,
    onRespondHostKeyVerification: (String, Boolean) -> Unit,
    onCreateSession: suspend (TerminalLaunchSpec, ResolvedSshIdentity) -> String,
    onCloseSession: (String) -> Unit,
    onRemoveSession: (String) -> Unit,
    getSessionController: (String) -> TerminalSession?,
    appearanceState: AppearanceSettingsState,
    terminalSettingsState: TerminalSettingsState,
    hosts: List<HostProfile>,
    categories: List<String>,
    savedAccounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    knownHosts: List<KnownHostRecord>,
    hostsReady: Boolean,
    onSaveHost: (HostProfile) -> Unit,
    backupImporter: NyaBackupImporter,
    onReplaceHosts: (List<HostProfile>) -> Unit,
    onReplaceCategories: (List<String>) -> Unit,
    onInstallImportedBackup: suspend (NyaBackupImportResult) -> List<HostProfile>,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onSaveAccount: suspend (SavedAccount?, String, String, String) -> Unit,
    onDeleteAccount: suspend (SavedAccount) -> Unit,
    onAddKey: suspend (String, String, String) -> Boolean,
    onDeleteKey: suspend (SshKey) -> Unit,
    onSaveOtp: suspend (OtpAccount?, OtpType, String, String, String, OtpAlgorithm, Int, Long, Long) -> Boolean,
    onDeleteOtp: suspend (OtpAccount) -> Unit,
    onDeleteKnownHost: suspend (KnownHostRecord) -> Unit,
    onClearKnownHosts: suspend () -> Unit,
    selectedSectionName: String,
    onSelectedSectionNameChange: (String) -> Unit,
) {
    val initialPage = MainSection.entries
        .indexOfFirst { it.name == selectedSectionName }
        .coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { MainSection.entries.size },
    )
    val mainPagerState = rememberMainPagerState(pagerState)
    val navBackStack = rememberNavBackStack<NyaTermRoute>(NyaTermRoute.Main)
    val detailPadding = WindowInsets.systemBars.asPaddingValues()

    fun push(route: NyaTermRoute) {
        if (navBackStack.lastOrNull() != route) {
            navBackStack.add(route)
        }
    }

    fun pop() {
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
        onSelectedSectionNameChange(section.name)
    }

    suspend fun createSession(spec: TerminalLaunchSpec, identity: ResolvedSshIdentity) {
        val sessionId = onCreateSession(spec, identity)
        mainPagerState.animateToPage(MainSection.SESSIONS.ordinal)
        push(NyaTermRoute.Terminal(sessionId))
    }

    @Composable
    fun MainContent(section: MainSection, innerPadding: PaddingValues) {
        when (section) {
            MainSection.HOSTS -> HostsScreen(
                padding = innerPadding,
                hosts = hosts,
                categories = categories,
                savedAccounts = savedAccounts,
                sshKeys = sshKeys,
                otpAccounts = otpAccounts,
                hostsReady = hostsReady,
                onOpenHost = { host, identity -> createSession(host.launchSpec(), identity) },
                onSaveHost = onSaveHost,
                backupImporter = backupImporter,
                onReplaceHosts = onReplaceHosts,
                onReplaceCategories = onReplaceCategories,
                onInstallImportedBackup = onInstallImportedBackup,
                onResolveHostIdentity = onResolveHostIdentity,
                onOpenSecurity = { push(NyaTermRoute.Security) },
            )

            MainSection.SESSIONS -> SessionsScreen(
                padding = innerPadding,
                sessions = sessions,
                onOpen = { push(NyaTermRoute.Terminal(it)) },
                onCloseSession = onCloseSession,
                onRemoveSession = onRemoveSession,
            )

            MainSection.FILES -> FilesScreen(innerPadding)
            MainSection.AGENT -> AgentScreen(innerPadding)
            MainSection.SETTINGS -> NyaTermSettingsScreen(
                padding = innerPadding,
                appearanceState = appearanceState,
                terminalSettingsState = terminalSettingsState,
                onOpenTheme = { push(NyaTermRoute.Theme) },
                onOpenSecurity = { push(NyaTermRoute.Security) },
            )
        }
    }

    val navigationItems = MainSection.entries.map { section ->
        NyaTermNavigationItem(
            label = stringResource(section.labelRes),
            icon = section.icon,
        )
    }

    val mainBackEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = mainBackEventState,
        isBackEnabled = navBackStack.size == 1 &&
            mainPagerState.selectedPage != MainSection.HOSTS.ordinal,
        onBackCompleted = {
            mainPagerState.animateToPage(MainSection.HOSTS.ordinal)
        },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        NavDisplay(
            backStack = navBackStack,
            effects = NavDisplayEffects(
                cornerClipRadius = rememberNavSystemCornerRadius(),
            ),
            onBack = ::pop,
        ) {
            entry<NyaTermRoute.Main> {
                NyaTermAppShell(
                    title = stringResource(R.string.app_name),
                    navigationItems = navigationItems,
                    selectedIndex = mainPagerState.selectedPage,
                    // Root pages own compact headers so pager geometry never changes mid-transition.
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
                    accounts = savedAccounts,
                    sshKeys = sshKeys,
                    otpAccounts = otpAccounts,
                    knownHosts = knownHosts,
                    onBack = ::pop,
                    onSaveAccount = onSaveAccount,
                    onDeleteAccount = onDeleteAccount,
                    onAddKey = onAddKey,
                    onDeleteKey = onDeleteKey,
                    onSaveOtp = onSaveOtp,
                    onDeleteOtp = onDeleteOtp,
                    onDeleteKnownHost = onDeleteKnownHost,
                    onClearKnownHosts = onClearKnownHosts,
                )
            }

            entry<NyaTermRoute.Theme> {
                NyaTermThemeSettingsScreen(
                    appearanceState = appearanceState,
                    onBack = ::pop,
                )
            }

            entry<NyaTermRoute.Terminal> { route ->
                val session = sessions.firstOrNull { it.id == route.sessionId }
                val controller = session?.let { getSessionController(it.id) }
                if (session != null && controller != null) {
                    TerminalScreen(
                        padding = detailPadding,
                        session = session,
                        controller = controller,
                        onBack = ::pop,
                        terminalSettings = terminalSettingsState.value,
                        onTerminalTextSizeChange = terminalSettingsState::setTextSize,
                        onClose = onCloseSession,
                        onRemove = {
                            onRemoveSession(it)
                            pop()
                        },
                    )
                } else {
                    LaunchedEffect(route.sessionId) {
                        pop()
                    }
                }
            }
        }

        hostKeyVerificationRequest?.let { request ->
            AlertDialog(
                onDismissRequest = {
                    onRespondHostKeyVerification(request.requestId, false)
                },
                title = {
                    Text(stringResource(R.string.host_key_verify_title))
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.host_key_verify_summary))
                        Text(request.hostIdentifier)
                        Text(request.keyType)
                        Text(request.fingerprintSha256)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onRespondHostKeyVerification(request.requestId, true)
                        },
                    ) {
                        Text(stringResource(R.string.host_key_trust_connect))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onRespondHostKeyVerification(request.requestId, false)
                        },
                    ) {
                        Text(stringResource(R.string.close))
                    }
                },
            )
        }
    }
}

@Composable
private fun HostsScreen(
    padding: PaddingValues,
    hosts: List<HostProfile>,
    categories: List<String>,
    savedAccounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    hostsReady: Boolean,
    onOpenHost: suspend (HostProfile, ResolvedSshIdentity) -> Unit,
    onSaveHost: (HostProfile) -> Unit,
    backupImporter: NyaBackupImporter,
    onReplaceHosts: (List<HostProfile>) -> Unit,
    onReplaceCategories: (List<String>) -> Unit,
    onInstallImportedBackup: suspend (NyaBackupImportResult) -> List<HostProfile>,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onOpenSecurity: () -> Unit,
) {
    var showAddHost by rememberSaveable { mutableStateOf(false) }
    var hostName by rememberSaveable { mutableStateOf("") }
    var hostname by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var portText by rememberSaveable { mutableStateOf("22") }
    var addHostAuthModeName by rememberSaveable { mutableStateOf(SshAuthMode.PASSWORD.name) }
    var selectedAccountId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedKeyId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedOtpId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAuthModeDialog by remember { mutableStateOf(false) }
    var showAuthSourceDialog by remember { mutableStateOf(false) }
    var showOtpDialog by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var editingCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var categoryDraft by rememberSaveable { mutableStateOf("") }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var importInProgress by remember { mutableStateOf(false) }
    var importErrorRes by remember { mutableStateOf<Int?>(null) }
    var pendingConnectionHost by remember { mutableStateOf<HostProfile?>(null) }
    var showClearHostsDialog by rememberSaveable { mutableStateOf(false) }
    var connectionPassword by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var addFabVisible by remember { mutableStateOf(true) }
    var hostsHeaderCompact by rememberSaveable { mutableStateOf(false) }
    val headerCollapseThresholdPx = with(LocalDensity.current) { 16.dp.toPx() }
    val hostsHeaderScrollConnection = remember(listState, headerCollapseThresholdPx) {
        object : NestedScrollConnection {
            private var upwardDragDistance = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || searchQuery.isNotBlank()) {
                    upwardDragDistance = 0f
                    return Offset.Zero
                }

                when {
                    available.y < 0f && !hostsHeaderCompact && listState.canScrollForward -> {
                        upwardDragDistance += -available.y
                        if (upwardDragDistance >= headerCollapseThresholdPx) {
                            hostsHeaderCompact = true
                            upwardDragDistance = 0f
                        }
                    }

                    available.y > 0f -> {
                        upwardDragDistance = 0f
                        if (hostsHeaderCompact && !listState.canScrollBackward) {
                            hostsHeaderCompact = false
                        }
                    }

                    else -> upwardDragDistance = 0f
                }

                return Offset.Zero
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            importPassword = ""
            importErrorRes = null
        }
    }

    fun importErrorResource(error: Throwable): Int {
        val reason = (error as? NyaBackupImportException)?.reason
        return when (reason) {
            NyaBackupImportError.WRONG_PASSWORD -> R.string.hosts_import_error_password
            NyaBackupImportError.NO_SSH_HOSTS -> R.string.hosts_import_error_no_ssh
            NyaBackupImportError.FILE_TOO_LARGE -> R.string.hosts_import_error_too_large
            NyaBackupImportError.READ_FAILED -> R.string.hosts_import_error_read
            NyaBackupImportError.INVALID_FILE,
            NyaBackupImportError.SNAPSHOT_MISSING,
            null,
            -> R.string.hosts_import_error_invalid
        }
    }

    val addHostAuthModes = listOf(
        SshAuthMode.PASSWORD,
        SshAuthMode.PUBLIC_KEY,
        SshAuthMode.NONE,
    )
    val addHostAuthMode = runCatching {
        SshAuthMode.valueOf(addHostAuthModeName)
    }.getOrDefault(SshAuthMode.PASSWORD)
    val addHostAuthLabels = listOf(
        stringResource(R.string.hosts_auth_password),
        stringResource(R.string.hosts_auth_key),
        stringResource(R.string.hosts_auth_none),
    )
    NyaTermSingleChoiceDialog(
        show = showAuthModeDialog,
        title = stringResource(R.string.hosts_auth_method),
        items = addHostAuthLabels,
        selectedIndex = addHostAuthModes.indexOf(addHostAuthMode).coerceAtLeast(0),
        onSelected = { index ->
            val mode = addHostAuthModes[index]
            addHostAuthModeName = mode.name
            if (mode != SshAuthMode.PASSWORD) selectedAccountId = null
            if (mode != SshAuthMode.PUBLIC_KEY) selectedKeyId = null
            showAuthModeDialog = false
        },
        onDismiss = { showAuthModeDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    val authSourceItems = when (addHostAuthMode) {
        SshAuthMode.PASSWORD -> listOf(stringResource(R.string.hosts_auth_prompt)) +
            savedAccounts.map { it.name }
        SshAuthMode.PUBLIC_KEY -> sshKeys.map { it.name }
        else -> emptyList()
    }
    val authSourceSelectedIndex = when (addHostAuthMode) {
        SshAuthMode.PASSWORD -> selectedAccountId
            ?.let { id -> savedAccounts.indexOfFirst { it.id == id } + 1 }
            ?.takeIf { it > 0 }
            ?: 0
        SshAuthMode.PUBLIC_KEY -> selectedKeyId
            ?.let { id -> sshKeys.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?: 0
        else -> 0
    }
    NyaTermSingleChoiceDialog(
        show = showAuthSourceDialog && authSourceItems.isNotEmpty(),
        title = stringResource(
            if (addHostAuthMode == SshAuthMode.PUBLIC_KEY) {
                R.string.hosts_auth_key_select
            } else {
                R.string.hosts_auth_account
            }
        ),
        items = authSourceItems,
        selectedIndex = authSourceSelectedIndex,
        onSelected = { index ->
            when (addHostAuthMode) {
                SshAuthMode.PASSWORD -> selectedAccountId =
                    if (index == 0) null else savedAccounts[index - 1].id
                SshAuthMode.PUBLIC_KEY -> selectedKeyId = sshKeys[index].id
                else -> Unit
            }
            showAuthSourceDialog = false
        },
        onDismiss = { showAuthSourceDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    val otpItems = listOf(stringResource(R.string.hosts_auth_otp_none)) +
        otpAccounts.map { otp ->
            listOf(otp.issuer, otp.username)
                .filter(String::isNotBlank)
                .joinToString(" · ")
                .ifBlank { otp.id }
        }
    NyaTermSingleChoiceDialog(
        show = showOtpDialog,
        title = stringResource(R.string.hosts_auth_otp),
        items = otpItems,
        selectedIndex = selectedOtpId
            ?.let { id -> otpAccounts.indexOfFirst { it.id == id } + 1 }
            ?.takeIf { it > 0 }
            ?: 0,
        onSelected = { index ->
            selectedOtpId = if (index == 0) null else otpAccounts[index - 1].id
            showOtpDialog = false
        },
        onDismiss = { showOtpDialog = false },
        dismissLabel = stringResource(R.string.close),
    )

    NyaTermDialog(
        show = pendingConnectionHost != null,
        title = pendingConnectionHost?.let {
            stringResource(R.string.hosts_connect_title, it.name)
        } ?: "",
        confirmLabel = stringResource(R.string.hosts_connect_action),
        dismissLabel = stringResource(R.string.close),
        onDismiss = {
            pendingConnectionHost = null
            connectionPassword = ""
        },
        onConfirm = {
            val host = pendingConnectionHost ?: return@NyaTermDialog
            scope.launch {
                val resolved = runCatching {
                    onResolveHostIdentity(host)
                }.getOrElse {
                    ResolvedSshIdentity(
                        username = host.username.ifBlank { "root" },
                        auth = ResolvedSshAuth.Password(
                            secret = null,
                            allowRuntimePrompt = true,
                        ),
                    )
                }
                onOpenHost(
                    host,
                    resolved.copy(
                        auth = ResolvedSshAuth.Password(
                            secret = connectionPassword.toByteArray(Charsets.UTF_8),
                            allowRuntimePrompt = false,
                        ),
                    ),
                )
                connectionPassword = ""
                pendingConnectionHost = null
            }
        },
    ) {
        pendingConnectionHost?.let { host ->
            NyaTermText(
                text = buildString {
                    if (host.username.isNotBlank()) append(host.username).append('@')
                    append(host.hostname).append(':').append(host.port)
                },
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        }
        NyaTermTextField(
            value = connectionPassword,
            onValueChange = { connectionPassword = it },
            label = stringResource(R.string.hosts_connect_password),
            modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
        )
    }

    NyaTermDialog(
        show = pendingImportUri != null,
        title = stringResource(R.string.hosts_import_nya_title),
        confirmLabel = if (importInProgress) {
            stringResource(R.string.hosts_importing)
        } else {
            stringResource(R.string.hosts_import_action)
        },
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = importPassword.isNotBlank() && !importInProgress,
        onDismiss = {
            if (!importInProgress) {
                pendingImportUri = null
                importPassword = ""
                importErrorRes = null
            }
        },
        onConfirm = {
            val uri = pendingImportUri ?: return@NyaTermDialog
            importInProgress = true
            importErrorRes = null
            scope.launch {
                runCatching {
                    backupImporter.importHosts(uri, importPassword)
                }.onSuccess { result ->
                    val securedHosts = onInstallImportedBackup(result)
                    onReplaceHosts(securedHosts)
                    onReplaceCategories(result.categories)
                    pendingImportUri = null
                    importPassword = ""
                    Toast.makeText(
                        context,
                        resources.getString(
                            R.string.hosts_import_success,
                            result.hosts.size,
                            result.skippedConnections,
                            result.passwordsByHostId.size +
                                result.accounts.size +
                                result.sshKeys.size,
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                }.onFailure { error ->
                    importErrorRes = importErrorResource(error)
                }
                importInProgress = false
            }
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_import_nya_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        NyaTermTextField(
            value = importPassword,
            onValueChange = {
                importPassword = it
                importErrorRes = null
            },
            label = stringResource(R.string.hosts_import_master_password),
            modifier = Modifier.fillMaxWidth(),
            enabled = !importInProgress,
            visualTransformation = PasswordVisualTransformation(),
        )
        importErrorRes?.let { errorRes ->
            NyaTermText(
                text = stringResource(errorRes),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.ERROR,
            )
        }
    }

    NyaTermDialog(
        show = showClearHostsDialog,
        title = stringResource(R.string.hosts_clear_title),
        confirmLabel = stringResource(R.string.hosts_clear_action),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = hosts.isNotEmpty(),
        onDismiss = { showClearHostsDialog = false },
        onConfirm = {
            onReplaceHosts(emptyList())
            showAddHost = false
            selectedCategory = null
            searchQuery = ""
            showClearHostsDialog = false
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_clear_summary),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
    }

    val normalizedCategoryDraft = categoryDraft.trim()
    val categoryDraftValid = normalizedCategoryDraft.isNotEmpty() &&
        (
            editingCategory?.equals(normalizedCategoryDraft, ignoreCase = true) == true ||
                categories.none { it.equals(normalizedCategoryDraft, ignoreCase = true) }
            )
    NyaTermDialog(
        show = showCategoryManager,
        title = stringResource(R.string.hosts_categories_manage),
        confirmLabel = stringResource(
            if (editingCategory == null) {
                R.string.hosts_category_add
            } else {
                R.string.hosts_category_save
            }
        ),
        dismissLabel = stringResource(R.string.close),
        confirmEnabled = categoryDraftValid,
        onDismiss = {
            showCategoryManager = false
            editingCategory = null
            categoryDraft = ""
        },
        onConfirm = {
            val newName = categoryDraft.trim()
            val oldName = editingCategory
            if (newName.isNotEmpty()) {
                if (oldName == null) {
                    if (categories.none { it.equals(newName, ignoreCase = true) }) {
                        onReplaceCategories(categories + newName)
                    }
                } else if (newName != oldName) {
                    onReplaceHosts(
                        hosts.map { host ->
                            if (host.category == oldName) host.copy(category = newName) else host
                        }
                    )
                    onReplaceCategories(
                        categories
                            .map { if (it == oldName) newName else it }
                            .distinct()
                    )
                    if (selectedCategory == oldName) {
                        selectedCategory = newName
                    }
                }
            }
            showCategoryManager = false
            editingCategory = null
            categoryDraft = ""
        },
    ) {
        NyaTermText(
            text = stringResource(R.string.hosts_categories_hint),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
        )
        NyaTermTextField(
            value = categoryDraft,
            onValueChange = { categoryDraft = it },
            label = stringResource(R.string.hosts_category_name),
            modifier = Modifier.fillMaxWidth(),
        )
        if (categories.isEmpty()) {
            NyaTermText(
                text = stringResource(R.string.hosts_categories_empty),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                categories.forEach { category ->
                    NyaTermListItem(
                        title = category,
                        trailingText = hosts.count { it.category == category }.toString(),
                        onClick = {
                            editingCategory = category
                            categoryDraft = category
                        },
                    )
                }
            }
        }
        editingCategory?.let { category ->
            NyaTermSecondaryButton(
                text = stringResource(R.string.hosts_category_delete),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onReplaceHosts(
                        hosts.map { host ->
                            if (host.category == category) host.copy(category = null) else host
                        }
                    )
                    onReplaceCategories(categories.filterNot { it == category })
                    if (selectedCategory == category) selectedCategory = null
                    editingCategory = null
                    categoryDraft = ""
                },
            )
        }
    }

    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            val movingUp = index > previousIndex ||
                (index == previousIndex && offset > previousOffset)
            val movingDown = index < previousIndex ||
                (index == previousIndex && offset < previousOffset)

            when {
                index == 0 && offset <= 8 -> addFabVisible = true
                movingUp && (index > 0 || offset > 24) -> addFabVisible = false
                movingDown -> addFabVisible = true
            }

            previousIndex = index
            previousOffset = offset
        }
    }
    LaunchedEffect(categories, selectedCategory) {
        if (selectedCategory != null && selectedCategory !in categories) {
            selectedCategory = null
        }
    }
    val filteredHosts = remember(hosts, searchQuery, selectedCategory) {
        val query = searchQuery.trim()
        hosts.filter { host ->
            val categoryMatches = selectedCategory == null || host.category == selectedCategory
            val queryMatches = query.isBlank() ||
                host.name.contains(query, ignoreCase = true) ||
                host.hostname.contains(query, ignoreCase = true) ||
                host.username.contains(query, ignoreCase = true) ||
                host.category?.contains(query, ignoreCase = true) == true
            categoryMatches && queryMatches
        }
    }
    val hostsHeaderHeight = if (hostsHeaderCompact) 64.dp else 126.dp


    NyaTermPageFrame(
        padding = padding,
        headerHeight = hostsHeaderHeight,
        header = {
    HostsHeader(
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        compact = hostsHeaderCompact,
        onSearchFromCompactHeader = {
            hostsHeaderCompact = false
            scope.launch {
                listState.animateScrollToItem(0)
            }
        },
        onImportNya = {
            importLauncher.launch(arrayOf("*/*"))
        },
        hasHosts = hosts.isNotEmpty(),
        onClearHosts = { showClearHostsDialog = true },
    )
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(hostsHeaderScrollConnection),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = contentPadding.calculateTopPadding() + 12.dp,
                        end = 16.dp,
                        bottom = contentPadding.calculateBottomPadding() + 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Reserve room for the floating category rail at rest.
                    // This spacer scrolls away with the list, so after the user
                    // scrolls the host cards can pass underneath the pinned rail.
                    item(key = "category-rail-spacer") {
                        Spacer(modifier = Modifier.height(40.dp))
                    }

            if (showAddHost) {
                item(key = "add-host") {
                    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NyaTermText(
                                text = stringResource(R.string.hosts_add_title),
                                role = NyaTermTextRole.TITLE,
                            )
                            NyaTermTextField(
                                value = hostName,
                                onValueChange = { hostName = it },
                                label = stringResource(R.string.hosts_name),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            NyaTermTextField(
                                value = hostname,
                                onValueChange = { hostname = it },
                                label = stringResource(R.string.hosts_hostname),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            NyaTermTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = stringResource(R.string.hosts_username),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            NyaTermTextField(
                                value = portText,
                                onValueChange = { portText = it.filter(Char::isDigit) },
                                label = stringResource(R.string.hosts_port),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            NyaTermListItem(
                                title = stringResource(R.string.hosts_auth_method),
                                trailingText = addHostAuthLabels[
                                    addHostAuthModes.indexOf(addHostAuthMode).coerceAtLeast(0)
                                ],
                                onClick = { showAuthModeDialog = true },
                            )
                            when (addHostAuthMode) {
                                SshAuthMode.PASSWORD -> NyaTermListItem(
                                    title = stringResource(R.string.hosts_auth_account),
                                    trailingText = savedAccounts
                                        .firstOrNull { it.id == selectedAccountId }
                                        ?.name
                                        ?: stringResource(R.string.hosts_auth_prompt),
                                    onClick = { showAuthSourceDialog = true },
                                )
                                SshAuthMode.PUBLIC_KEY -> NyaTermListItem(
                                    title = stringResource(R.string.hosts_auth_key_select),
                                    trailingText = sshKeys
                                        .firstOrNull { it.id == selectedKeyId }
                                        ?.name
                                        ?: stringResource(R.string.hosts_auth_key_missing),
                                    onClick = {
                                        if (sshKeys.isNotEmpty()) showAuthSourceDialog = true
                                    },
                                )
                                else -> Unit
                            }
                            NyaTermListItem(
                                title = stringResource(R.string.hosts_auth_otp),
                                trailingText = otpAccounts
                                    .firstOrNull { it.id == selectedOtpId }
                                    ?.let { otp ->
                                        otp.issuer.ifBlank { otp.username }.ifBlank { otp.id }
                                    }
                                    ?: stringResource(R.string.hosts_auth_otp_none),
                                onClick = { showOtpDialog = true },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                NyaTermPrimaryButton(
                                    text = stringResource(R.string.hosts_save),
                                    modifier = Modifier.weight(1f),
                                    enabled = hostName.isNotBlank() &&
                                        hostname.isNotBlank() &&
                                        (portText.toIntOrNull() in 1..65535) &&
                                        (addHostAuthMode != SshAuthMode.PUBLIC_KEY || selectedKeyId != null),
                                    onClick = {
                                        onSaveHost(
                                            HostProfile(
                                                id = java.util.UUID.randomUUID().toString(),
                                                name = hostName.trim(),
                                                hostname = hostname.trim(),
                                                port = portText.toInt(),
                                                username = username.trim(),
                                                category = selectedCategory,
                                                auth = when (addHostAuthMode) {
                                                    SshAuthMode.PASSWORD -> SshAuthConfig(
                                                        mode = SshAuthMode.PASSWORD,
                                                        accountId = selectedAccountId,
                                                        otpId = selectedOtpId,
                                                        autoFillOtp = selectedOtpId != null,
                                                        passwordSource = if (selectedAccountId == null) {
                                                            PasswordSource.PROMPT
                                                        } else {
                                                            PasswordSource.ACCOUNT
                                                        },
                                                    )
                                                    SshAuthMode.PUBLIC_KEY -> SshAuthConfig(
                                                        mode = SshAuthMode.PUBLIC_KEY,
                                                        keyId = selectedKeyId,
                                                        otpId = selectedOtpId,
                                                        autoFillOtp = selectedOtpId != null,
                                                    )
                                                    SshAuthMode.NONE -> SshAuthConfig(
                                                        mode = SshAuthMode.NONE,
                                                        otpId = selectedOtpId,
                                                        autoFillOtp = selectedOtpId != null,
                                                    )
                                                    SshAuthMode.AGENT -> SshAuthConfig(
                                                        mode = SshAuthMode.AGENT,
                                                        otpId = selectedOtpId,
                                                        autoFillOtp = selectedOtpId != null,
                                                    )
                                                },
                                            ),
                                        )
                                        hostName = ""
                                        hostname = ""
                                        username = ""
                                        portText = "22"
                                        addHostAuthModeName = SshAuthMode.PASSWORD.name
                                        selectedAccountId = null
                                        selectedKeyId = null
                                        selectedOtpId = null
                                        showAddHost = false
                                    },
                                )
                                NyaTermSecondaryButton(
                                    text = stringResource(R.string.close),
                                    onClick = { showAddHost = false },
                                )
                            }
                        }
                    }
                }
            }

            if (hostsReady && filteredHosts.isEmpty()) {
                item(key = "empty") {
                    NyaTermEmptyState(
                        title = if (hosts.isEmpty()) {
                            stringResource(R.string.hosts_empty_title)
                        } else {
                            stringResource(R.string.hosts_no_matches_title)
                        },
                        summary = if (hosts.isEmpty()) {
                            stringResource(R.string.hosts_empty_summary)
                        } else {
                            stringResource(R.string.hosts_no_matches_summary)
                        },
                        icon = Icons.Outlined.Computer,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                items(
                    items = filteredHosts,
                    key = { it.id },
                    contentType = { "ssh-host" },
                ) { host ->
                    NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                        NyaTermListItem(
                            title = host.name,
                            summary = buildString {
                                if (host.username.isNotBlank()) append(host.username).append('@')
                                append(host.hostname).append(':').append(host.port)
                            },
                            icon = Icons.Outlined.Computer,
                            trailingText = host.protocol.name,
                            onClick = {
                                scope.launch {
                                    val identity = runCatching {
                                        onResolveHostIdentity(host)
                                    }.getOrNull()
                                    val passwordAuth = identity?.auth as? ResolvedSshAuth.Password
                                    if (host.auth.mode == SshAuthMode.PASSWORD &&
                                        (identity == null ||
                                            (passwordAuth != null && passwordAuth.secret == null))
                                    ) {
                                        pendingConnectionHost = host
                                        connectionPassword = ""
                                    } else if (identity != null) {
                                        onOpenHost(host, identity)
                                    } else {
                                        Toast.makeText(
                                            context,
                                            resources.getString(R.string.hosts_auth_unavailable),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        )
                    }
                }
            }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            start = 20.dp,
                            top = contentPadding.calculateTopPadding() + 4.dp,
                            end = 20.dp,
                        ),
                ) {
                    HostCategoryTabs(
                        hosts = hosts,
                        categories = categories,
                        selected = selectedCategory,
                        onSelected = { selectedCategory = it },
                        onManageCategories = { category ->
                            editingCategory = category
                            categoryDraft = category.orEmpty()
                            showCategoryManager = true
                        },
                    )
                }

            AnimatedVisibility(
            visible = addFabVisible && !showAddHost,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 20.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp,
                ),
            enter = fadeIn() +
                scaleIn(initialScale = 0.82f) +
                slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() +
                scaleOut(targetScale = 0.82f) +
                slideOutVertically(targetOffsetY = { it / 2 }),
        ) {
            HostsQuickActionsFab(
                onAddHost = {
                    showAddHost = true
                    scope.launch { listState.animateScrollToItem(0) }
                },
                onOpenSecurity = onOpenSecurity,
            )
            }
        }
    }
}

@Composable
private fun HostsQuickActionsFab(
    onAddHost: () -> Unit,
    onOpenSecurity: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val menuOffset = with(LocalDensity.current) { 68.dp.roundToPx() }

    Box {
        Box(
            modifier = Modifier
                .size(58.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.hosts_add),
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.BottomEnd,
                offset = IntOffset(0, -menuOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(220.dp)) {
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_add),
                        icon = Icons.Outlined.Add,
                        onClick = {
                            expanded = false
                            onAddHost()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.security_auth),
                        icon = Icons.Outlined.Security,
                        onClick = {
                            expanded = false
                            onOpenSecurity()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HostsHeader(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    compact: Boolean,
    onSearchFromCompactHeader: () -> Unit,
    onImportNya: () -> Unit,
    hasHosts: Boolean,
    onClearHosts: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        NyaTermPageHeader(title = stringResource(R.string.app_name)) {
            AnimatedVisibility(
                visible = compact,
                enter = fadeIn() + scaleIn(initialScale = 0f),
                exit = fadeOut() + scaleOut(targetScale = 0f),
            ) {
                HeaderIconButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.hosts_search_hint),
                    onClick = onSearchFromCompactHeader,
                )
            }

            HostsOverflowMenu(
                onImportNya = onImportNya,
                hasHosts = hasHosts,
                onClearHosts = onClearHosts,
            )
        }

        AnimatedVisibility(visible = !compact || searchQuery.isNotBlank()) {
            NyaTermSearchField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = stringResource(R.string.hosts_search_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
            )
        }
    }
}

@Composable
private fun HostCategoryTabs(
    hosts: List<HostProfile>,
    categories: List<String>,
    selected: String?,
    onSelected: (String?) -> Unit,
    onManageCategories: (String?) -> Unit,
) {
    val categoryCounts = remember(hosts) {
        hosts.groupingBy(HostProfile::category).eachCount()
    }
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val railBaseColor = if (isLightTheme) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val containerColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.012f else 0.065f)
        .compositeOver(railBaseColor)
    val selectedColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.105f else 0.16f)
        .compositeOver(containerColor)
    val railBorderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (isLightTheme) 0.055f else 0f,
    )
    val unselectedCountColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val selectedCountColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    val selectedCountTextColor = MaterialTheme.colorScheme.onPrimary
    val unselectedCountTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val railShape = RoundedCornerShape(21.dp)
    val itemShape = RoundedCornerShape(17.dp)
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val tabBounds = remember(categories) {
        mutableStateMapOf<String?, Pair<Int, Int>>()
    }
    val selectedBounds = tabBounds[selected]
    val indicatorX by animateFloatAsState(
        targetValue = selectedBounds?.first?.toFloat() ?: 0f,
        animationSpec = tween(durationMillis = 220),
        label = "hostCategoryIndicatorX",
    )
    val indicatorWidthPx by animateFloatAsState(
        targetValue = selectedBounds?.second?.toFloat() ?: 0f,
        animationSpec = tween(durationMillis = 220),
        label = "hostCategoryIndicatorWidth",
    )
    val indicatorWidth = with(density) { indicatorWidthPx.toDp() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .shadow(if (isLightTheme) 1.dp else 2.dp, railShape, clip = false)
            .clip(railShape)
            .background(containerColor, railShape)
            .border(1.dp, railBorderColor, railShape),
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(4.dp),
        ) {
            if (selectedBounds != null && indicatorWidthPx > 0f) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = indicatorX
                        }
                        .width(indicatorWidth)
                        .height(34.dp)
                        .background(selectedColor, itemShape),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                (listOf<String?>(null) + categories).forEach { category ->
                    val count = if (category == null) hosts.size else categoryCounts[category] ?: 0
                    val isSelected = category == selected
                    val label = category ?: stringResource(R.string.hosts_filter_all)
                    val interactionSource = remember(category) { MutableInteractionSource() }
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryLabel",
                    )
                    val countBackgroundColor by animateColorAsState(
                        targetValue = if (isSelected) selectedCountColor else unselectedCountColor,
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryCountBackground",
                    )
                    val countTextColor by animateColorAsState(
                        targetValue = if (isSelected) selectedCountTextColor else unselectedCountTextColor,
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryCountText",
                    )

                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .onGloballyPositioned { coordinates ->
                                tabBounds[category] = Pair(
                                    coordinates.positionInParent().x.roundToInt(),
                                    coordinates.size.width,
                                )
                            }
                            .clip(itemShape)
                            .combinedClickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelected(category) },
                                onLongClick = { onManageCategories(category) },
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        NyaTermText(
                            text = label,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                            color = labelColor,
                            maxLines = 1,
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        countBackgroundColor,
                                        CircleShape,
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                NyaTermText(
                                    text = count.toString(),
                                    role = NyaTermTextRole.CAPTION,
                                    tone = NyaTermTextTone.SECONDARY,
                                    color = countTextColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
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
        NyaTermIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
private fun HostsOverflowMenu(
    onImportNya: () -> Unit,
    hasHosts: Boolean,
    onClearHosts: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val yOffset = with(LocalDensity.current) { 48.dp.roundToPx() }

    Box {
        HeaderIconButton(
            icon = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.hosts_more_actions),
            onClick = { expanded = true },
        )
        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, yOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(220.dp)) {
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_import_nya),
                        icon = Icons.Outlined.FileOpen,
                        onClick = {
                            expanded = false
                            onImportNya()
                        },
                    )
                    NyaTermHorizontalDivider()
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_clear),
                        icon = Icons.Outlined.DeleteOutline,
                        enabled = hasHosts,
                        onClick = {
                            expanded = false
                            onClearHosts()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionsScreen(
    padding: PaddingValues,
    sessions: List<TerminalSessionSnapshot>,
    onOpen: (String) -> Unit,
    onCloseSession: (String) -> Unit,
    onRemoveSession: (String) -> Unit,
) {
    if (sessions.isEmpty()) {
        EmptyPage(
            padding = padding,
            pageTitle = stringResource(R.string.sessions_title),
            title = stringResource(R.string.no_sessions),
            summary = stringResource(R.string.no_sessions_summary),
            icon = Icons.Outlined.History,
        )
        return
    }

    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = stringResource(R.string.sessions_title))
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = contentPadding.calculateTopPadding() + 16.dp,
                end = 16.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(sessions, key = { it.id }) { session ->
                NyaTermCard(modifier = Modifier.fillMaxWidth()) {
                    NyaTermListItem(
                        title = session.title,
                        summary = buildString {
                            append(session.launchSpec.displayCommand)
                            append(" · ")
                            append(sessionStatusText(session))
                        },
                        icon = Icons.Outlined.Terminal,
                    )
                    NyaTermHorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NyaTermPrimaryButton(
                            text = stringResource(R.string.session_open),
                            onClick = { onOpen(session.id) },
                        )
                        if (session.status == TerminalSessionStatus.EXITED ||
                            session.status == TerminalSessionStatus.FAILED ||
                            session.status == TerminalSessionStatus.CLOSED
                        ) {
                            NyaTermSecondaryButton(
                                text = stringResource(R.string.session_remove),
                                onClick = { onRemoveSession(session.id) },
                            )
                        } else {
                            NyaTermSecondaryButton(
                                text = stringResource(R.string.session_close),
                                onClick = { onCloseSession(session.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalScreen(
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

@Composable
private fun sessionStatusText(session: TerminalSessionSnapshot): String {
    return when (session.status) {
        TerminalSessionStatus.STARTING -> sessionStartupStatusText(session.startupPhase)
        TerminalSessionStatus.RUNNING -> stringResource(R.string.session_status_running)
        TerminalSessionStatus.EXITED -> session.exitCode?.let {
            stringResource(R.string.session_status_exited_code, it)
        } ?: stringResource(R.string.session_status_exited)

        TerminalSessionStatus.FAILED -> stringResource(R.string.session_status_failed)
        TerminalSessionStatus.CLOSED -> stringResource(R.string.session_status_closed)
    }
}

@Composable
private fun sessionStartupText(phase: TerminalStartupPhase): String = when (phase) {
    TerminalStartupPhase.CONNECTING -> stringResource(R.string.session_starting_connecting)
    TerminalStartupPhase.VERIFYING_HOST_KEY -> stringResource(R.string.session_starting_verifying_host_key)
    TerminalStartupPhase.STARTING_TERMINAL -> stringResource(R.string.session_starting_terminal)
}

@Composable
private fun sessionStartupStatusText(phase: TerminalStartupPhase): String = when (phase) {
    TerminalStartupPhase.CONNECTING -> stringResource(R.string.session_status_connecting)
    TerminalStartupPhase.VERIFYING_HOST_KEY -> stringResource(R.string.session_status_verifying_host_key)
    TerminalStartupPhase.STARTING_TERMINAL -> stringResource(R.string.session_status_starting_terminal)
}

@Composable
private fun FilesScreen(padding: PaddingValues) {
    EmptyPage(
        padding = padding,
        pageTitle = stringResource(R.string.files_title),
        title = stringResource(R.string.files_empty_title),
        summary = stringResource(R.string.files_empty_summary),
        icon = Icons.Outlined.Folder,
    )
}

@Composable
private fun AgentScreen(padding: PaddingValues) {
    EmptyPage(
        padding = padding,
        pageTitle = stringResource(R.string.agent_title),
        title = stringResource(R.string.agent_empty_title),
        summary = stringResource(R.string.agent_empty_summary),
        icon = Icons.Outlined.AutoAwesome,
    )
}

@Composable
private fun EmptyPage(
    padding: PaddingValues,
    pageTitle: String,
    title: String,
    summary: String,
    icon: ImageVector? = null,
) {
    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = pageTitle)
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = contentPadding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
            contentAlignment = Alignment.Center,
        ) {
            NyaTermEmptyState(
                title = title,
                summary = summary,
                icon = icon,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
