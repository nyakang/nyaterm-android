package com.nyakang.nyaterm.ui.files.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.RemoteEditorController
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermDropdownMenu
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermIconButton
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermSecondaryButton
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.nyaTermTextColor
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun RemoteEditorScreen(
    id: String,
    controller: RemoteEditorController,
    onExit: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ready by remember { mutableStateOf(false) }
    var initializationError by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<CodeEditor?>(null) }
    var searchVisible by rememberSaveable(id) { mutableStateOf(false) }
    var query by rememberSaveable(id) { mutableStateOf("") }
    var replacement by rememberSaveable(id) { mutableStateOf("") }
    var wrap by rememberSaveable(id) { mutableStateOf(false) }
    var saveAs by rememberSaveable(id) { mutableStateOf(false) }
    var newName by rememberSaveable(id) { mutableStateOf("") }
    var confirmReload by rememberSaveable(id) { mutableStateOf(false) }
    var exitAfterSave by rememberSaveable(id) { mutableStateOf(false) }
    val doc = state.document
    val editable = doc != null && !doc.baseline.symbolicLink && !doc.sanitizedReadOnly &&
        !state.saving && !state.loading
    val canSaveAs = doc != null && !doc.baseline.symbolicLink && !state.saving && !state.loading
    val background =
        if (LocalUiStyle.current == UiStyle.MIUIX) MiuixTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surface
    val foreground = nyaTermTextColor(NyaTermTextTone.PRIMARY)
    val accent = nyaTermTextColor(NyaTermTextTone.ACCENT)

    LaunchedEffect(id) { controller.recoverRoute(id) }
    LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.IO) { EditorLanguages.prepare(context) }
            ready = true
        } catch (e: Exception) {
            initializationError = e.message
        }
    }
    LaunchedEffect(state.exitReady) { if (state.exitReady) onExit() }
    LaunchedEffect(query, searchVisible, view, state.revision) {
        view?.searcher?.let { searcher ->
            if (searchVisible && query.isNotEmpty())
                searcher.search(query, EditorSearcher.SearchOptions(false, false))
            else searcher.stopSearch()
        }
    }
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) controller.flush()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.flush()
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NyaTermIconButton(
                onClick = controller::requestClose,
                enabled = !state.saving && !state.loading,
            ) {
                NyaTermIcon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    stringResource(R.string.editor_back),
                )
            }
            Column(Modifier.weight(1f)) {
                NyaTermText(
                    (state.target?.path?.substringAfterLast('/')
                        ?: stringResource(R.string.editor_title)) + if (state.dirty) " *" else "",
                    role = NyaTermTextRole.TITLE,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NyaTermText(
                    state.target?.label.orEmpty(),
                    role = NyaTermTextRole.CAPTION,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NyaTermTextButton(
                stringResource(if (state.saving) R.string.editor_saving else R.string.editor_save),
                {
                    exitAfterSave = false
                    controller.save()
                },
                enabled = editable && state.dirty,
            )
        }
        NyaTermText(
            state.target?.path.orEmpty(),
            overflow = TextOverflow.StartEllipsis,
            tone = NyaTermTextTone.SECONDARY,
            modifier = Modifier.padding(horizontal = 16.dp),
            role = NyaTermTextRole.CAPTION,
            maxLines = 1,
        )
        if (doc != null)
            NyaTermText(
                stringResource(
                    when {
                        !state.dirty -> R.string.editor_remote_saved
                        state.persistedVersion == state.editVersion ->
                            R.string.editor_local_saved
                        else -> R.string.editor_local_pending
                    }
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
                tone = if (state.dirty) NyaTermTextTone.ACCENT else NyaTermTextTone.SECONDARY,
                role = NyaTermTextRole.CAPTION,
            )
        if (doc?.baseline?.symbolicLink == true)
            NyaTermText(
                stringResource(R.string.editor_link_readonly),
                modifier = Modifier.padding(8.dp),
            )
        if (doc?.sanitizedReadOnly == true)
            NyaTermText(
                stringResource(R.string.editor_sanitized_readonly),
                modifier = Modifier.padding(8.dp),
                tone = NyaTermTextTone.ERROR,
            )
        state.failedSaveAsPath?.let { path ->
            NyaTermText(stringResource(R.string.editor_save_as_failed, path),
                modifier = Modifier.padding(8.dp), tone = NyaTermTextTone.ERROR)
        }
        if (doc?.uncertain == true)
            NyaTermText(
                stringResource(R.string.editor_uncertain),
                modifier = Modifier.padding(8.dp),
                tone = NyaTermTextTone.ERROR,
            )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NyaTermIconButton(onClick = { view?.undo() }, enabled = editable, embedded = true) {
                NyaTermIcon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.editor_undo))
            }
            NyaTermIconButton(onClick = { view?.redo() }, enabled = editable, embedded = true) {
                NyaTermIcon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.editor_redo))
            }
            NyaTermIconButton(onClick = { view?.indentOrCommitTab() }, enabled = editable, embedded = true) {
                NyaTermIcon(Icons.AutoMirrored.Outlined.FormatIndentIncrease, stringResource(R.string.editor_indent))
            }
            NyaTermIconButton(onClick = { wrap = !wrap }, embedded = true) {
                NyaTermIcon(
                    Icons.AutoMirrored.Outlined.WrapText,
                    stringResource(if (wrap) R.string.editor_unwrap else R.string.editor_wrap),
                    tone = if (wrap) NyaTermTextTone.ACCENT else NyaTermTextTone.PRIMARY,
                )
            }
            NyaTermIconButton(onClick = { searchVisible = !searchVisible }, enabled = doc != null, embedded = true) {
                NyaTermIcon(
                    Icons.Outlined.Search,
                    stringResource(R.string.editor_find),
                    tone = if (searchVisible) NyaTermTextTone.ACCENT else NyaTermTextTone.PRIMARY,
                )
            }
            Box {
                var expanded by remember { mutableStateOf(false) }
                NyaTermIconButton(onClick = { expanded = true }, embedded = true) {
                    NyaTermIcon(Icons.Outlined.MoreVert, stringResource(R.string.hosts_more_actions))
                }
                NyaTermDropdownMenu(expanded, { expanded = false }, Modifier.width(220.dp)) {
                    NyaTermListItem(
                        stringResource(R.string.editor_save_as),
                        icon = Icons.Outlined.SaveAs,
                        enabled = canSaveAs,
                        onClick = {
                            expanded = false
                            newName = ""
                            saveAs = true
                        },
                    )
                    NyaTermListItem(
                        stringResource(R.string.editor_reload),
                        icon = Icons.Outlined.Refresh,
                        enabled = !state.loading && !state.saving && state.target != null,
                        onClick = {
                            expanded = false
                            confirmReload = true
                        },
                    )
                }
            }
        }
        if (searchVisible) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NyaTermTextField(
                    query,
                    { query = it },
                    stringResource(R.string.editor_find),
                    Modifier.weight(1f),
                )
                NyaTermTextButton(
                    stringResource(R.string.editor_next),
                    { view?.searcher?.gotoNext() },
                    enabled = query.isNotEmpty(),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NyaTermTextField(
                    replacement,
                    { replacement = it },
                    stringResource(R.string.editor_replace),
                    Modifier.weight(1f),
                )
                NyaTermTextButton(
                    stringResource(R.string.editor_replace),
                    { view?.searcher?.replaceCurrentMatch(replacement) },
                    enabled = editable && query.isNotEmpty(),
                )
                NyaTermTextButton(
                    stringResource(R.string.editor_replace_all),
                    { view?.searcher?.replaceAll(replacement) },
                    enabled = editable && query.isNotEmpty(),
                )
            }
        }
        if (state.loading)
            NyaTermText(stringResource(R.string.editor_loading), modifier = Modifier.padding(16.dp))
        if (ready && doc != null)
            RemoteEditorView(
                state,
                controller,
                background.luminance() < 0.5f,
                background.toArgb(),
                foreground.toArgb(),
                accent.toArgb(),
                wrap,
                { view = it },
                Modifier.weight(1f).fillMaxWidth(),
            )
        if (initializationError != null)
            NyaTermText(
                stringResource(R.string.editor_init_failed) + "\n" + initializationError,
                modifier = Modifier.padding(16.dp),
            )
    }

    NyaTermDialog(
        state.closeRequested,
        stringResource(R.string.editor_unsaved),
        stringResource(R.string.editor_save_exit),
        stringResource(R.string.editor_cancel),
        onConfirm = {
            exitAfterSave = true
            controller.save(exitAfter = true)
        },
        onDismiss = controller::cancelDialog,
        confirmEnabled = editable,
    ) {
        NyaTermText(stringResource(R.string.editor_unsaved_message))
        NyaTermSecondaryButton(
            stringResource(R.string.editor_keep_exit),
            { controller.close(true) },
        )
        NyaTermTextButton(stringResource(R.string.editor_discard), { controller.close(false) })
    }
    NyaTermDialog(
        state.needsDirectOverwrite,
        stringResource(R.string.editor_direct_title),
        stringResource(R.string.editor_overwrite),
        stringResource(R.string.editor_cancel),
        onConfirm = { controller.save(direct = true, exitAfter = exitAfterSave) },
        onDismiss = controller::cancelDialog,
    ) {
        NyaTermText(stringResource(R.string.editor_direct_message))
        NyaTermTextButton(
            stringResource(R.string.editor_save_as),
            {
                controller.cancelDialog()
                saveAs = true
            },
        )
    }
    NyaTermDialog(
        state.conflict != null,
        stringResource(R.string.editor_conflict),
        stringResource(R.string.editor_overwrite),
        stringResource(R.string.editor_cancel),
        onConfirm = { controller.save(overwriteConflict = true, exitAfter = exitAfterSave) },
        onDismiss = controller::cancelDialog,
    ) {
        NyaTermText(stringResource(R.string.editor_conflict_message))
        val diff =
            remember(state.conflict, doc?.text) {
                state.conflict
                    ?.let { remote ->
                        runCatching {
                                com.nyakang.nyaterm.core.files.lineDiffPreview(
                                    com.nyakang.nyaterm.core.files.EditorTextCodec.decode(
                                            remote.bytes
                                        )
                                        .text,
                                    doc?.text.orEmpty(),
                                )
                            }
                            .getOrDefault("")
                    }
                    .orEmpty()
            }
        NyaTermText(stringResource(R.string.editor_diff_hint), role = NyaTermTextRole.CAPTION)
        SelectionContainer {
            NyaTermText(
                diff,
                modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                role = NyaTermTextRole.BODY_SMALL,
            )
        }
        NyaTermSecondaryButton(
            stringResource(R.string.editor_reload),
            {
                controller.cancelDialog()
                confirmReload = true
            },
        )
        NyaTermTextButton(
            stringResource(R.string.editor_save_as),
            {
                controller.cancelDialog()
                saveAs = true
            },
        )
    }
    NyaTermDialog(
        confirmReload,
        stringResource(R.string.editor_reload),
        stringResource(R.string.editor_reload),
        stringResource(R.string.editor_cancel),
        onConfirm = {
            confirmReload = false
            controller.reload()
        },
        onDismiss = { confirmReload = false },
    ) {
        NyaTermText(stringResource(R.string.editor_reload_message))
    }
    NyaTermDialog(
        saveAs,
        stringResource(R.string.editor_save_as),
        stringResource(R.string.editor_save),
        stringResource(R.string.editor_cancel),
        onConfirm = {
            saveAs = false
            controller.save(newName = newName, exitAfter = exitAfterSave)
        },
        onDismiss = { saveAs = false },
        confirmEnabled = newName.isNotBlank(),
    ) {
        NyaTermTextField(
            newName,
            { newName = it },
            stringResource(R.string.files_name),
            Modifier.fillMaxWidth(),
        )
    }
    NyaTermDialog(
        state.error != null,
        stringResource(R.string.editor_error),
        stringResource(R.string.close),
        stringResource(R.string.close),
        onConfirm = controller::clearError,
        onDismiss = controller::clearError,
        showDismissButton = false,
    ) {
        NyaTermText(state.error.orEmpty())
    }
}
