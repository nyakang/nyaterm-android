package com.nyakang.nyaterm.ui

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.backup.NyaBackupImportError
import com.nyakang.nyaterm.core.backup.NyaBackupImportException
import com.nyakang.nyaterm.core.backup.NyaBackupImportResult
import com.nyakang.nyaterm.core.auth.OtpAccount
import com.nyakang.nyaterm.core.auth.PasswordSource
import com.nyakang.nyaterm.core.auth.ResolvedSshAuth
import com.nyakang.nyaterm.core.auth.ResolvedSshIdentity
import com.nyakang.nyaterm.core.auth.SavedAccount
import com.nyakang.nyaterm.core.auth.SshAuthConfig
import com.nyakang.nyaterm.core.auth.SshAuthMode
import com.nyakang.nyaterm.core.auth.SshKey
import com.nyakang.nyaterm.core.host.HostProfile
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    onReplaceHosts: (List<HostProfile>) -> Unit,
    onImportBackup: suspend (Uri, String) -> NyaBackupImportResult,
    onReplaceCategories: (List<String>) -> Unit,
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
                    onImportBackup(uri, importPassword)
                }.onSuccess { result ->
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
