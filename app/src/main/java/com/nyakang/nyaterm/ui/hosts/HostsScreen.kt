package com.nyakang.nyaterm.ui.hosts

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermInlineEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermPageEmptyState
import com.nyakang.nyaterm.ui.components.NyaTermPageFrame
import com.nyakang.nyaterm.ui.components.NyaTermPrimaryButton
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.settings.BackupExportDialog
import com.nyakang.nyaterm.ui.settings.HostsImportDialog
import java.util.UUID
import kotlinx.coroutines.launch

@Composable
internal fun HostsScreen(
    padding: PaddingValues,
    hosts: List<HostProfile>,
    categories: List<String>,
    savedAccounts: List<SavedAccount>,
    sshKeys: List<SshKey>,
    otpAccounts: List<OtpAccount>,
    hostsReady: Boolean,
    onOpenHost: suspend (HostProfile, ResolvedSshIdentity) -> Unit,
    onSaveHost: (HostProfile) -> Unit,
    onAddKey: suspend (String, String, String) -> Boolean,
    onSaveHostFromEditor: (HostProfile, String?) -> Unit,
    onReplaceHosts: (List<HostProfile>) -> Unit,
    onImportBackup: suspend (Uri, String) -> NyaBackupImportResult,
    onApplyBackup: suspend (NyaBackupImportResult, com.nyakang.nyaterm.core.backup.BackupMergeMode) -> Unit,
    onExportBackup: suspend (Uri, String) -> Unit,
    onReplaceCategories: (List<String>) -> Unit,
    onResolveHostIdentity: suspend (HostProfile) -> ResolvedSshIdentity,
    onOpenSecurity: () -> Unit,
    onOpenTunnels: () -> Unit,
) {
    var quickConnect by remember { mutableStateOf(false) }
    var quickInput by remember { mutableStateOf("") }
    var showAddHost by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showCategoryManager by rememberSaveable { mutableStateOf(false) }
    var categoryManagerInitialCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showExport by remember { mutableStateOf(false) }
    BackupExportDialog(showExport, { showExport = false }, onExportBackup)
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var pendingConnectionHost by remember { mutableStateOf<HostProfile?>(null) }
    var showClearHostsDialog by rememberSaveable { mutableStateOf(false) }
    var editingHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var movingHost by remember { mutableStateOf<HostProfile?>(null) }
    var deletingHost by remember { mutableStateOf<HostProfile?>(null) }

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
        }
    }

    fun connectHost(host: HostProfile) {
        scope.launch {
            val identity = runCatching {
                onResolveHostIdentity(host)
            }.getOrNull()
            val passwordAuth = identity?.auth as? ResolvedSshAuth.Password
            if (host.auth.mode == SshAuthMode.PASSWORD &&
                (identity == null || (passwordAuth != null && passwordAuth.secret == null))
            ) {
                pendingConnectionHost = host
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
    }

    fun copyConnectionInfo(host: HostProfile) {
        val target = if (host.username.isBlank()) host.hostname else "${host.username}@${host.hostname}"
        val command = "ssh -p ${host.port} $target"
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
            ClipData.newPlainText(host.name, command),
        )
        Toast.makeText(context, R.string.hosts_connection_copied, Toast.LENGTH_SHORT).show()
    }

    val quickHost = remember(quickInput) { runCatching { com.nyakang.nyaterm.core.host.QuickConnect.parse(quickInput) }.getOrNull() }
    NyaTermDialog(
        show = quickConnect, title = stringResource(R.string.quick_connect),
        confirmLabel = stringResource(R.string.hosts_connect_action), dismissLabel = stringResource(R.string.close),
        confirmEnabled = quickHost != null,
        onConfirm = { quickHost?.let { connectHost(it) }; quickConnect = false },
        onDismiss = { quickConnect = false },
    ) {
        NyaTermTextField(quickInput, { quickInput = it }, "ssh -p 22 user@host", Modifier.fillMaxWidth())
        NyaTermText(stringResource(R.string.quick_connect_hint), role = NyaTermTextRole.BODY_SMALL)
        if (quickInput.isNotBlank() && quickHost == null) NyaTermText(stringResource(R.string.quick_connect_invalid), tone = NyaTermTextTone.ERROR)
    }

    HostConnectionDialog(
        host = pendingConnectionHost,
        onDismiss = { pendingConnectionHost = null },
        onResolveHostIdentity = onResolveHostIdentity,
        onOpenHost = onOpenHost,
    )

    HostsImportDialog(
        uri = pendingImportUri,
        onDismiss = { pendingImportUri = null },
        onImportBackup = onImportBackup,
        onApplyBackup = onApplyBackup,
        existingHosts = hosts,
        existingAccounts = savedAccounts,
    )

    ClearHostsDialog(
        show = showClearHostsDialog,
        hasHosts = hosts.isNotEmpty(),
        onDismiss = { showClearHostsDialog = false },
        onConfirm = {
            onReplaceHosts(emptyList())
            showAddHost = false
            editingHostId = null
            selectedCategory = null
            searchQuery = ""
            showClearHostsDialog = false
        },
    )

    MoveHostCategoryDialog(
        host = movingHost,
        categories = categories,
        onDismiss = { movingHost = null },
        onMove = { host, category ->
            onSaveHost(host.copy(category = category))
            movingHost = null
        },
    )

    DeleteHostDialog(
        host = deletingHost,
        onDismiss = { deletingHost = null },
        onConfirm = { host ->
            onReplaceHosts(hosts.filterNot { it.id == host.id })
            if (editingHostId == host.id) {
                editingHostId = null
            }
            deletingHost = null
        },
    )

    HostCategoryManagerDialog(
        show = showCategoryManager,
        initialCategory = categoryManagerInitialCategory,
        hosts = hosts,
        categories = categories,
        selectedCategory = selectedCategory,
        onSelectedCategoryChange = { selectedCategory = it },
        onReplaceHosts = onReplaceHosts,
        onReplaceCategories = onReplaceCategories,
        onDismiss = { showCategoryManager = false },
    )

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
    LaunchedEffect(hosts, editingHostId) {
        if (editingHostId != null && hosts.none { it.id == editingHostId }) {
            editingHostId = null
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
                onExport = { showExport = true },
                onOpenTunnels = onOpenTunnels,
                hasHosts = hosts.isNotEmpty(),
                onClearHosts = { showClearHostsDialog = true },
            )
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().imePadding()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(hostsHeaderScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = contentPadding.calculateTopPadding() + 12.dp,
                    end = 16.dp,
                    bottom = contentPadding.calculateBottomPadding() + 88.dp,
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
                        HostEditorCard(
                            availableHosts = hosts,
                            selectedCategory = selectedCategory,
                            savedAccounts = savedAccounts,
                            sshKeys = sshKeys,
                            otpAccounts = otpAccounts,
                            onSaveHost = onSaveHostFromEditor,
                            onAddKey = onAddKey,
                            onDismiss = { showAddHost = false },
                        )
                    }
                }

                if (hostsReady && hosts.isNotEmpty() && filteredHosts.isEmpty()) {
                    item(key = "empty") {
                        NyaTermInlineEmptyState(
                            title = stringResource(R.string.hosts_no_matches_title),
                            summary = stringResource(R.string.hosts_no_matches_summary),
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
                        if (editingHostId == host.id) {
                            HostEditorCard(
                                availableHosts = hosts,
                                initialHost = host,
                                selectedCategory = host.category,
                                savedAccounts = savedAccounts,
                                sshKeys = sshKeys,
                                otpAccounts = otpAccounts,
                                onSaveHost = onSaveHostFromEditor,
                            onAddKey = onAddKey,
                                onDismiss = { editingHostId = null },
                            )
                        } else {
                            HostListItem(
                                host = host,
                                onConnect = { connectHost(host) },
                                onEdit = {
                                    showAddHost = false
                                    editingHostId = host.id
                                },
                                onDuplicate = {
                                    onSaveHost(
                                        host.copy(
                                            id = UUID.randomUUID().toString(),
                                            name = resources.getString(
                                                R.string.hosts_duplicate_name,
                                                host.name,
                                            ),
                                        )
                                    )
                                },
                                onMove = { movingHost = host },
                                onCopyConnectionInfo = { copyConnectionInfo(host) },
                                onDelete = { deletingHost = host },
                            )
                        }
                    }
                }
            }

            if (hostsReady && hosts.isEmpty() && !showAddHost) {
                NyaTermPageEmptyState(
                    title = stringResource(R.string.hosts_empty_title),
                    action = {
                        Column(
                            modifier = Modifier.widthIn(max = 208.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NyaTermPrimaryButton(
                                stringResource(R.string.hosts_add),
                                { showAddHost = true },
                                Modifier.fillMaxWidth(),
                            )
                            NyaTermSecondaryButton(
                                stringResource(R.string.quick_connect),
                                { quickConnect = true },
                                Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    summary = stringResource(R.string.hosts_empty_summary),
                    icon = Icons.Outlined.Computer,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = 24.dp,
                            top = contentPadding.calculateTopPadding() + 52.dp,
                            end = 24.dp,
                            bottom = contentPadding.calculateBottomPadding(),
                        ),
                )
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
                        categoryManagerInitialCategory = category
                        showCategoryManager = true
                    },
                )
            }

            AnimatedVisibility(
                visible = addFabVisible && !showAddHost && editingHostId == null,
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
                    onQuickConnect = { quickConnect = true },
                    onAddHost = {
                        editingHostId = null
                        showAddHost = true
                        scope.launch { listState.animateScrollToItem(0) }
                    },
                    onOpenSecurity = onOpenSecurity,
                )
            }
        }
    }
}
