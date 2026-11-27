package com.nyakang.nyaterm.core.files

import android.app.Application
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class RemoteEditorState(
    val id: String = "",
    val target: EditorTarget? = null,
    val document: EditorDraft? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val dirty: Boolean = false,
    val revision: Int = 0,
    val error: String? = null,
    val conflict: EditorSnapshot? = null,
    val needsDirectOverwrite: Boolean = false,
    val closeRequested: Boolean = false,
    val exitReady: Boolean = false,
)

internal interface EditorConnectionAccess {
    fun editorConnection(target: EditorTarget): RemoteFileSystem
    fun isEditorConnectionCurrent(target: EditorTarget, fs: RemoteFileSystem): Boolean
    fun refresh()
}

/** Application lifetime; views can be recreated without replacing the in-memory document. */
internal class RemoteEditorController(
    private val workspace: EditorConnectionAccess,
    directory: File,
    dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(application: Application, workspace: RemoteFilesWorkspace) :
        this(workspace, File(application.noBackupFilesDir, "editor-drafts"))
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val store = EditorDraftStore(directory)
    private val diskMutex = Mutex()
    private var draftJob: Job? = null
    private val _state = MutableStateFlow(RemoteEditorState())
    val state = _state.asStateFlow()
    private val _drafts = MutableStateFlow<List<EditorDraft>>(emptyList())
    val drafts = _drafts.asStateFlow()
    init { scope.launch { disk { _drafts.value = store.list() } } }

    private suspend fun <T> disk(block: () -> T): T = withContext(ioDispatcher) { diskMutex.withLock { block() } }
    private fun fail(error: Throwable) { _state.value = _state.value.copy(loading = false, saving = false, error = error.message ?: error.javaClass.simpleName) }

    fun open(target: EditorTarget): String {
        check(!_state.value.saving && !_state.value.loading)
        val id = _drafts.value.firstOrNull { it.target == target }?.id ?: UUID.randomUUID().toString()
        _state.value = RemoteEditorState(id = id, target = target, loading = true)
        scope.launch {
            try {
                val restored = disk { store.list().firstOrNull { it.target == target } }
                if (restored != null) {
                    _state.value = _state.value.copy(document = restored.copy(id = id), dirty = true)
                    if (restored.id != id) disk { store.write(restored.copy(id = id)); store.delete(restored.id); _drafts.value = store.list() }
                } else {
                    val fs = workspace.editorConnection(target)
                    val snapshot = fs.readEditorSnapshot(RemotePath(target.path))
                    check(workspace.isEditorConnectionCurrent(target, fs)) { "Connection changed while opening file" }
                    val decoded = EditorTextCodec.decode(snapshot.bytes)
                    _state.value = _state.value.copy(document = EditorDraft(id, target, decoded.text, decoded.bom, snapshot.baseline))
                }
                _state.value = _state.value.copy(loading = false, revision = 1)
            } catch (e: Exception) { fail(e) }
        }
        return id
    }

    fun recoverRoute(id: String) {
        if (_state.value.id == id) return
        _state.value = RemoteEditorState(id = id, loading = true)
        scope.launch {
            try {
                val draft = disk { store.list().firstOrNull { it.id == id } }
                if (draft != null) {
                    _state.value = RemoteEditorState(id = id, target = draft.target, document = draft, dirty = true, revision = 1)
                }
                else _state.value = RemoteEditorState(id = id, error = "Reopen the file from the file browser")
            } catch (e: Exception) { fail(e) }
        }
    }

    fun restore(draft: EditorDraft): String {
        check(!_state.value.saving && !_state.value.loading)
        _state.value = RemoteEditorState(id = draft.id, target = draft.target, document = draft, dirty = true, revision = 1)
        return draft.id
    }

    fun edit(text: String, selection: Int, scrollX: Int, scrollY: Int) {
        val state = _state.value
        val document = state.document ?: return
        if (state.saving || state.loading || document.baseline.symbolicLink) return
        _state.value = state.copy(document = document.copy(text = text, selection = selection, scrollX = scrollX, scrollY = scrollY),
            dirty = state.dirty || text != document.text, error = null)
        scheduleDraft()
    }

    fun position(selection: Int, x: Int, y: Int) {
        val document = _state.value.document ?: return
        _state.value = _state.value.copy(document = document.copy(selection = selection, scrollX = x, scrollY = y))
    }

    private fun scheduleDraft() {
        draftJob?.cancel()
        draftJob = scope.launch { delay(500); persist() }
    }

    private suspend fun persist() {
        val state = _state.value
        val document = state.document ?: return
        try {
            if (state.dirty && !state.saving && !state.loading) disk {
                val latest = _state.value
                if (latest.id == state.id && latest.dirty && !latest.saving && !latest.loading) {
                    latest.document?.let(store::write)
                    _drafts.value = store.list()
                }
            }
        } catch (e: Exception) { _state.value = _state.value.copy(error = "Draft: ${e.message}") }
    }

    fun flush() { draftJob?.cancel(); scope.launch { persist() } }
    fun requestClose() {
        if (_state.value.saving || _state.value.loading) return
        if (_state.value.dirty) _state.value = _state.value.copy(closeRequested = true)
        else _state.value = _state.value.copy(exitReady = true)
    }
    fun cancelDialog() { _state.value = _state.value.copy(closeRequested = false, conflict = null, needsDirectOverwrite = false) }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun close(keepDraft: Boolean) {
        if (_state.value.saving || _state.value.loading) return
        _state.value = _state.value.copy(saving = true)
        draftJob?.cancel()
        scope.launch {
            try {
                if (keepDraft) {
                    val doc = _state.value.document
                    if (doc != null && _state.value.dirty) disk { store.write(doc); _drafts.value = store.list() }
                } else {
                    _state.value.document?.let { doc -> disk { store.delete(doc.id); _drafts.value = store.list() } }
                }
                _state.value = _state.value.copy(closeRequested = false, saving = false, dirty = false, exitReady = true)
            } catch (e: Exception) { fail(e) }
        }
    }

    fun reload() {
        if (_state.value.saving || _state.value.loading) return
        val target = _state.value.target ?: return
        val document = _state.value.document
        _state.value = _state.value.copy(loading = true, conflict = null, error = null)
        scope.launch {
            try {
                val fs = workspace.editorConnection(target)
                val snapshot = fs.readEditorSnapshot(RemotePath(target.path))
                check(workspace.isEditorConnectionCurrent(target, fs)) { "Connection changed while loading" }
                val text = EditorTextCodec.decode(snapshot.bytes)
                draftJob?.cancel()
                if (document != null) disk { store.delete(document.id); _drafts.value = store.list() }
                _state.value = _state.value.copy(document = EditorDraft(document?.id ?: _state.value.id, target, text.text, text.bom, snapshot.baseline),
                    dirty = false, loading = false, revision = _state.value.revision + 1)
            } catch (e: Exception) { fail(e) }
        }
    }

    fun save(direct: Boolean = false, overwriteConflict: Boolean = false, exitAfter: Boolean = false, newName: String? = null) {
        val state = _state.value
        val doc = state.document ?: return
        if (state.saving || state.loading || doc.baseline.symbolicLink) return
        val expected = if (overwriteConflict) state.conflict?.baseline ?: return else doc.baseline
        // Confirmation applies to the exact version presented, not to future changes.
        if (overwriteConflict) _state.value = state.copy(document = doc.copy(baseline = expected))
        _state.value = _state.value.copy(saving = true, error = null, conflict = null, needsDirectOverwrite = false, closeRequested = false)
        draftJob?.cancel()
        scope.launch {
            var attemptedTarget = doc.target
            var writeIssued = false
            try {
                // Persist before any remote write, including writes with an uncertain outcome.
                disk { store.write(doc.copy(baseline = expected)); _drafts.value = store.list() }
                val bytes = withContext(ioDispatcher) { EditorTextCodec.encode(doc.text, doc.bom) }
                val fs = workspace.editorConnection(doc.target)
                var savedTarget = doc.target
                val result = if (newName != null) {
                    require(newName.isNotBlank() && newName !in listOf(".", "..") && '/' !in newName && '\u0000' !in newName) { "Invalid file name" }
                    val destination = RemotePath(doc.target.path).parentOrNull()!!.child(newName)
                    savedTarget = doc.target.copy(path = destination.value)
                    attemptedTarget = savedTarget
                    writeIssued = true
                    fs.upload(bytes.inputStream(), destination, bytes.size.toLong()) { }
                    EditorSaveResult.Saved(fs.readEditorSnapshot(destination))
                } else {
                    val verified = if (doc.uncertain) fs.readEditorSnapshot(RemotePath(doc.target.path)) else null
                    if (verified != null && !verified.baseline.symbolicLink && verified.baseline.sha256 == editorDigest(bytes)) {
                        EditorSaveResult.Saved(verified)
                    } else {
                        writeIssued = true
                        fs.saveEditorSnapshot(RemotePath(doc.target.path), bytes, expected, direct)
                    }
                }
                check(workspace.isEditorConnectionCurrent(doc.target, fs)) { "Connection changed; verify the saved file after reconnecting" }
                when (result) {
                    is EditorSaveResult.Saved -> {
                        check(result.snapshot.baseline.sha256 == editorDigest(bytes)) { "Saved contents could not be verified" }
                        disk { store.delete(doc.id); _drafts.value = store.list() }
                        _state.value = _state.value.copy(document = doc.copy(target = savedTarget, baseline = result.snapshot.baseline, uncertain = false),
                            target = savedTarget, dirty = false, saving = false, exitReady = exitAfter)
                        workspace.refresh()
                    }
                    is EditorSaveResult.Conflict -> _state.value = _state.value.copy(saving = false, conflict = result.current)
                    EditorSaveResult.NeedsDirectOverwrite -> _state.value = _state.value.copy(saving = false, needsDirectOverwrite = true)
                    is EditorSaveResult.Failed -> {
                        _state.value = _state.value.copy(dirty = true)
                        fail(result.cause)
                    }
                    is EditorSaveResult.Uncertain -> {
                        val uncertain = doc.copy(uncertain = true)
                        disk { store.write(uncertain); _drafts.value = store.list() }
                        _state.value = _state.value.copy(document = uncertain, saving = false, dirty = true, error = result.cause.message)
                    }
                }
            } catch (e: Exception) {
                if (writeIssued) {
                    val uncertain = doc.copy(target = attemptedTarget, uncertain = true)
                    _state.value = _state.value.copy(document = uncertain, target = attemptedTarget, dirty = true)
                    runCatching { disk { store.write(uncertain); _drafts.value = store.list() } }
                } else _state.value = _state.value.copy(dirty = true)
                fail(e)
            }
        }
    }

    internal fun dispose() { scope.cancel() }
}
