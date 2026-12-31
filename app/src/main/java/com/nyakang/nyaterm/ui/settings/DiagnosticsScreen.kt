package com.nyakang.nyaterm.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.diagnostics.*
import com.nyakang.nyaterm.ui.components.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

@Composable
internal fun DiagnosticsScreen(padding: PaddingValues, onBack: () -> Unit) {
    val controller = (LocalContext.current.applicationContext as NyaTermApplication).diagnostics
    val state by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var levelIndex by rememberSaveable { mutableIntStateOf(0) }
    var moduleIndex by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf(emptyList<JsonObject>()) }
    var hasMore by remember { mutableStateOf(false) }
    var incidents by remember { mutableStateOf(emptyList<JsonObject>()) }
    var selected by remember { mutableStateOf<JsonObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<Int?>(null) }

    fun action(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try { block(); revision++ }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = R.string.diagnostics_action_failed }
            finally { busy = false }
        }
    }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) action {
            controller.export(uri)
            message = R.string.diagnostics_exported
        }
    }
    LaunchedEffect(levelIndex, moduleIndex, query, page, revision) {
        loading = true
        try {
            delay(200)
            val result = controller.readPage(
                DiagnosticLevel.entries.getOrNull(levelIndex - 1),
                DiagnosticModule.entries.getOrNull(moduleIndex - 1), query, page,
            )
            entries = result.entries
            hasMore = result.hasMore
            incidents = controller.recentIncidents()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { message = R.string.diagnostics_action_failed }
        finally { loading = false }
    }
    val all = stringResource(R.string.diagnostics_all)
    val levels = listOf(all, "DEBUG", "INFO", "WARN", "ERROR")
    val modules = listOf(all) + listOf(
        R.string.diagnostics_module_app, R.string.diagnostics_module_ssh,
        R.string.diagnostics_module_terminal, R.string.diagnostics_module_files,
        R.string.diagnostics_module_service, R.string.diagnostics_module_ai, R.string.diagnostics_module_storage,
    ).map { stringResource(it) }

    val activeFilters = (if (levelIndex > 0) 1 else 0) + (if (moduleIndex > 0) 1 else 0) +
        (if (query.isNotBlank()) 1 else 0)
    val modes = listOf(
        stringResource(R.string.diagnostics_mode_off),
        stringResource(R.string.diagnostics_mode_basic),
        stringResource(R.string.diagnostics_mode_detailed),
    )

    NyaTermSettingsPageFrame(padding, header = {
        NyaTermPageHeader(stringResource(R.string.diagnostics_title), onBack = onBack) {
            NyaTermIconButton(onClick = { showInfo = true }, embedded = true) {
                NyaTermIcon(Icons.Rounded.Info, stringResource(R.string.diagnostics_about))
            }
        }
    }) { contentPadding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
        ) {
            item {
                NyaTermCard(Modifier.fillMaxWidth()) {
                    NyaTermChoicePreference(
                        title = stringResource(R.string.diagnostics_recording),
                        summary = if (state.detailedSeconds > 0)
                            stringResource(R.string.diagnostics_remaining, state.detailedSeconds / 60, state.detailedSeconds % 60)
                        else null,
                        items = modes,
                        selectedIndex = if (!state.enabled) 0 else if (state.detailedSeconds > 0) 2 else 1,
                        onSelectedIndexChange = { mode -> action {
                            if (state.enabled != (mode != 0)) controller.setEnabled(mode != 0)
                            controller.setDetailed(mode == 2)
                        } },
                        enabled = !busy,
                        icon = Icons.Rounded.Description,
                        dismissLabel = stringResource(R.string.close),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NyaTermPrimaryButton(stringResource(R.string.diagnostics_export), enabled = !busy,
                        modifier = Modifier.weight(1f), onClick = {
                            exporter.launch("nyaterm-diagnostics-${java.time.LocalDate.now()}.zip")
                        })
                    NyaTermSecondaryButton(stringResource(R.string.diagnostics_clear), modifier = Modifier.weight(1f), enabled = !busy && state.bytes > 0,
                        onClick = { showClear = true })
                }
                if (state.storageFailed) NyaTermText(stringResource(R.string.diagnostics_storage_failed), tone = NyaTermTextTone.ERROR)
                if (state.dropped > 0) NyaTermText(stringResource(R.string.diagnostics_dropped, state.dropped), tone = NyaTermTextTone.SECONDARY)
                message?.let { NyaTermText(stringResource(it)) }
            }
            if (incidents.isNotEmpty()) {
                item {
                    NyaTermCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                        incidents.forEach { entry ->
                            NyaTermListItem(
                                title = stringResource(if (entry["event"]?.jsonPrimitive?.content == "UNCAUGHT_EXCEPTION")
                                    R.string.diagnostics_crash else R.string.diagnostics_exit),
                                summary = entry.timestamp(), onClick = { selected = entry },
                            )
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    NyaTermText(stringResource(R.string.diagnostics_events), Modifier.weight(1f), role = NyaTermTextRole.SECTION)
                    NyaTermTextButton(
                        if (activeFilters > 0) stringResource(R.string.diagnostics_filtered, activeFilters)
                        else stringResource(R.string.diagnostics_filter),
                        onClick = {
                            if (showFilters) {
                                focusManager.clearFocus()
                                keyboard?.hide()
                            }
                            showFilters = !showFilters
                        },
                    )
                    NyaTermIconButton(enabled = !busy && !loading, embedded = true, onClick = { page = 0; revision++ }) {
                        NyaTermIcon(Icons.Rounded.Refresh, stringResource(R.string.diagnostics_refresh))
                    }
                }
                if (showFilters) {
                    NyaTermCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        NyaTermChoicePreference(stringResource(R.string.diagnostics_level), items = levels,
                            selectedIndex = levelIndex, onSelectedIndexChange = { levelIndex = it; page = 0 },
                            dismissLabel = stringResource(R.string.close))
                        NyaTermChoicePreference(stringResource(R.string.diagnostics_module), items = modules,
                            selectedIndex = moduleIndex, onSelectedIndexChange = { moduleIndex = it; page = 0 },
                            dismissLabel = stringResource(R.string.close))
                    }
                    NyaTermSearchField(query, { query = it; page = 0 }, stringResource(R.string.diagnostics_search),
                        Modifier.fillMaxWidth().padding(top = 8.dp))
                    if (activeFilters > 0) NyaTermTextButton(stringResource(R.string.diagnostics_reset_filters),
                        onClick = { levelIndex = 0; moduleIndex = 0; query = ""; page = 0 })
                }
                if (loading) NyaTermText(stringResource(R.string.diagnostics_loading), Modifier.padding(vertical = 16.dp))
                else if (entries.isEmpty()) NyaTermText(stringResource(R.string.diagnostics_empty), Modifier.padding(vertical = 16.dp),
                    tone = NyaTermTextTone.SECONDARY)
            }
            itemsIndexed(entries) { index, entry ->
                Column(Modifier.fillMaxWidth().clickable { selected = entry }.padding(vertical = 12.dp, horizontal = 4.dp)) {
                    NyaTermText(entry["event"]?.jsonPrimitive?.content.orEmpty(), role = NyaTermTextRole.BODY_SMALL)
                    NyaTermText("${entry.timestamp()} · ${entry["level"]?.jsonPrimitive?.content.orEmpty()}",
                        role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY)
                }
                if (index < entries.lastIndex) NyaTermHorizontalDivider()
            }
            if (page > 0 || hasMore) item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    NyaTermTextButton(stringResource(R.string.diagnostics_previous), enabled = page > 0 && !loading, onClick = { page-- })
                    NyaTermText(stringResource(R.string.diagnostics_page, page + 1), role = NyaTermTextRole.BODY_SMALL)
                    NyaTermTextButton(stringResource(R.string.diagnostics_next), enabled = hasMore && !loading, onClick = { page++ })
                }
            }
        }
        NyaTermDialog(showInfo, stringResource(R.string.diagnostics_about),
            stringResource(R.string.close), stringResource(R.string.close),
            onConfirm = { showInfo = false }, onDismiss = { showInfo = false }, showDismissButton = false) {
            NyaTermText(stringResource(R.string.diagnostics_privacy))
            NyaTermText(stringResource(R.string.diagnostics_usage, state.bytes / 1024, state.dropped),
                role = NyaTermTextRole.BODY_SMALL, tone = NyaTermTextTone.SECONDARY)
        }
        NyaTermDialog(showClear, stringResource(R.string.diagnostics_clear),
            stringResource(R.string.diagnostics_clear), stringResource(R.string.close),
            onConfirm = {
                showClear = false
                action {
                    controller.clear()
                    entries = emptyList(); incidents = emptyList(); selected = null; page = 0
                }
            }, onDismiss = { showClear = false }) {
            NyaTermText(stringResource(R.string.diagnostics_clear_message))
        }
        NyaTermDialog(selected != null, stringResource(R.string.diagnostics_detail),
            stringResource(R.string.close), stringResource(R.string.close),
            onConfirm = { selected = null }, onDismiss = { selected = null }, showDismissButton = false) {
            SelectionContainer {
                NyaTermText(
                    selected?.let { diagnosticPrettyJson.encodeToString(JsonObject.serializer(), it) }.orEmpty(),
                    Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), role = NyaTermTextRole.BODY_SMALL,
                )
            }
        }
    }
}

private fun JsonObject.timestamp(): String {
    val time = get("time")?.jsonPrimitive?.longOrNull ?: 0
    return DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(time))
}

private val diagnosticPrettyJson = Json { prettyPrint = true }
