package com.nyakang.nyaterm.core.files

import com.nyakang.nyaterm.core.diagnostics.*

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
    val editVersion: Long = 0,
    val persistedVersion: Long = -1,
    val failedSaveAsPath: String? = null,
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
    private var snapshotJob: Job? = null
    private var snapshotOwner: Any? = null
    private var snapshotId: String? = null
    private var snapshotReader: (() -> EditorContentSnapshot)? = null
    private var snapshotPending = false
    private val _state = MutableStateFlow(RemoteEditorState())
    val state = _state.asStateFlow()
    private val _drafts = MutableStateFlow<List<EditorDraftSummary>>(emptyList())
    val drafts = _drafts.asStateFlow()
    private val indexReady = scope.launch {
        try { disk { _drafts.value = store.summaries() } } catch (e: Exception) { fail(e) }
    }

    private suspend fun <T> disk(block: () -> T): T = withContext(ioDispatcher) { diskMutex.withLock { block() } }
    private fun fail(error: Throwable) {
        if (error !is CancellationException) Diagnostics.record(DiagnosticEvent.EDITOR_FAILED, error = error)
        _state.value = _state.value.copy(loading = false, saving = false, error = error.message ?: error.javaClass.simpleName) }

    fun open(target: EditorTarget): String {
        check(!_state.value.saving && !_state.value.loading)
        val id = _drafts.value.firstOrNull { it.target == target }?.id ?: UUID.randomUUID().toString()
        _state.value = RemoteEditorState(id = id, target = target, loading = true)
        scope.launch {
            try {
                indexReady.join()
                val restored = disk { store.summaries().firstOrNull { it.target == target }?.let { store.read(it.id) } }
                if (restored != null) {
                    _state.value = _state.value.copy(document = restored.copy(id = id), dirty = true, persistedVersion = 0)
                    if (restored.id != id) disk { store.write(restored.copy(id = id)); store.delete(restored.id); _drafts.value = store.summaries() }
                } else {
                    val fs = workspace.editorConnection(target)
                    val snapshot = fs.readEditorSnapshot(RemotePath(target.path))
                    check(workspace.isEditorConnectionCurrent(target, fs)) { "Connection changed while opening file" }
                    val decoded = EditorTextCodec.decode(snapshot.bytes)
                    _state.value = _state.value.copy(
                        document = EditorDraft(
                            id,
                            target,
                            decoded.text,
                            decoded.bom,
                            snapshot.baseline,
                            sanitizedReadOnly = decoded.sanitized,
                        ),
                    )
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
                val draft = disk { store.read(id) }
                if (draft != null) {
                    _state.value = RemoteEditorState(id = id, target = draft.target, document = draft, dirty = true, revision = 1, persistedVersion = 0)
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

    fun restore(summary: EditorDraftSummary): String {
        check(!_state.value.saving && !_state.value.loading)
        // A previously closed document with the same ID must still reload its disk draft.
        _state.value = RemoteEditorState()
        recoverRoute(summary.id)
        return summary.id
    }

    fun attachSnapshot(id: String, owner: Any, read: () -> EditorContentSnapshot) {
        if (snapshotOwner === owner && snapshotId == id) return
        if (snapshotPending) {
            fail(IllegalStateException("Previous editor snapshot is unavailable; reload or discard before continuing"))
            return
        }
        snapshotOwner = owner
        snapshotId = id
        snapshotReader = read
    }

    fun detachSnapshot(owner: Any) {
        if (snapshotOwner !== owner) return
        captureSnapshot()
        snapshotOwner = null
        snapshotId = null
        snapshotReader = null
        snapshotJob?.cancel()
    }

    fun contentChanged(owner: Any) {
        val state = _state.value
        if (snapshotOwner !== owner || snapshotId != state.id || state.loading || state.saving) return
        if (state.document == null || state.document.baseline.symbolicLink || state.document.sanitizedReadOnly) return
        snapshotPending = true
        _state.value = state.copy(dirty = true, editVersion = state.editVersion + 1, error = null)
        snapshotJob?.cancel()
        snapshotJob = scope.launch { delay(150); captureSnapshot() }
        scheduleDraft()
    }

    private fun captureSnapshot(): Boolean {
        snapshotJob?.cancel()
        if (!snapshotPending) return true
        return try {
            check(snapshotId == _state.value.id) { "Editor snapshot is unavailable" }
            val snapshot = checkNotNull(snapshotReader) { "Editor snapshot is unavailable" }.invoke()
            val state = _state.value
            val document = checkNotNull(state.document)
            _state.value = state.copy(document = document.copy(text = snapshot.text,
                selection = snapshot.selection, scrollX = snapshot.scrollX, scrollY = snapshot.scrollY))
            snapshotPending = false
            true
        } catch (e: Exception) { fail(e); false }
    }

    fun edit(text: String, selection: Int, scrollX: Int, scrollY: Int) {
        val state = _state.value
        val document = state.document ?: return
        if (state.saving || state.loading || document.baseline.symbolicLink || document.sanitizedReadOnly) return
        _state.value = state.copy(document = document.copy(text = text, selection = selection, scrollX = scrollX, scrollY = scrollY),
            dirty = state.dirty || text != document.text, editVersion = state.editVersion + 1, error = null)
        scheduleDraft()
    }

    fun position(selection: Int, x: Int, y: Int, owner: Any? = null) {
        if (owner != null && (snapshotOwner !== owner || snapshotId != _state.value.id)) return
        val document = _state.value.document ?: return
        _state.value = _state.value.copy(document = document.copy(selection = selection, scrollX = x, scrollY = y))
    }

    private fun scheduleDraft() {
        draftJob?.cancel()
        draftJob = scope.launch { delay(500); persist() }
    }

    private suspend fun persist() {
        if (!captureSnapshot()) return
        val state = _state.value
        val document = state.document ?: return
        if (!state.dirty || state.saving || state.loading) return
        try {
            val written = disk {
                val latest = _state.value
                if (latest.id != state.id || latest.revision != state.revision ||
                    latest.editVersion != state.editVersion || !latest.dirty || latest.saving || latest.loading) false
                else {
                    store.write(document)
                    _drafts.value = store.summaries()
                    true
                }
            }
            if (written && _state.value.id == state.id && _state.value.revision == state.revision)
                _state.value = _state.value.copy(persistedVersion = state.editVersion)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            Diagnostics.record(DiagnosticEvent.EDITOR_FAILED, error = e)
            _state.value = _state.value.copy(error = "Draft: ${e.message}")
        }
    }

    fun flush() {
        if (!captureSnapshot()) return
        draftJob?.cancel()
        scope.launch { persist() }
    }
    fun requestClose() {
        if (!captureSnapshot()) return
        if (_state.value.saving || _state.value.loading) return
        if (_state.value.dirty) _state.value = _state.value.copy(closeRequested = true)
        else _state.value = _state.value.copy(exitReady = true)
    }
    fun cancelDialog() { _state.value = _state.value.copy(closeRequested = false, conflict = null, needsDirectOverwrite = false) }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun close(keepDraft: Boolean) {
        if (keepDraft && !captureSnapshot()) return
        if (_state.value.saving || _state.value.loading) return
        if (!keepDraft) { snapshotPending = false; snapshotJob?.cancel() }
        _state.value = _state.value.copy(saving = true)
        draftJob?.cancel()
        scope.launch {
            try {
                if (keepDraft) {
                    val doc = _state.value.document
                    if (doc != null && _state.value.dirty) disk { store.write(doc); _drafts.value = store.summaries() }
                } else {
                    _state.value.document?.let { doc -> disk { store.delete(doc.id); _drafts.value = store.summaries() } }
                }
                _state.value = _state.value.copy(closeRequested = false, saving = false, dirty = false, exitReady = true)
            } catch (e: Exception) { fail(e) }
        }
    }

    fun reload() {
        if (_state.value.saving || _state.value.loading) return
        val target = _state.value.target ?: return
        val document = _state.value.document
        // Reload is an explicit discard. It must also recover a document whose View snapshot failed.
        snapshotJob?.cancel()
        _state.value = _state.value.copy(loading = true, conflict = null, error = null)
        scope.launch {
            try {
                val fs = workspace.editorConnection(target)
                val snapshot = fs.readEditorSnapshot(RemotePath(target.path))
                check(workspace.isEditorConnectionCurrent(target, fs)) { "Connection changed while loading" }
                val text = EditorTextCodec.decode(snapshot.bytes)
                draftJob?.cancel()
                if (document != null) disk { store.delete(document.id); _drafts.value = store.summaries() }
                snapshotPending = false
                _state.value = _state.value.copy(document = EditorDraft(
                    document?.id ?: _state.value.id,
                    target,
                    text.text,
                    text.bom,
                    snapshot.baseline,
                    sanitizedReadOnly = text.sanitized,
                ),
                    dirty = false, loading = false, failedSaveAsPath = null, revision = _state.value.revision + 1)
            } catch (e: Exception) { fail(e) }
        }
    }

    fun save(direct: Boolean = false, overwriteConflict: Boolean = false, exitAfter: Boolean = false, newName: String? = null) {
        if (!captureSnapshot()) return
        val state = _state.value
        val doc = state.document ?: return
        if (state.saving || state.loading || doc.baseline.symbolicLink || (doc.sanitizedReadOnly && newName == null)) return
        val expected = if (overwriteConflict) state.conflict?.baseline ?: return else doc.baseline
        // Confirmation applies to the exact version presented, not to future changes.
        if (overwriteConflict) _state.value = state.copy(document = doc.copy(baseline = expected))
        _state.value = _state.value.copy(saving = true, error = null, failedSaveAsPath = null, conflict = null, needsDirectOverwrite = false, closeRequested = false)
        draftJob?.cancel()
        scope.launch {
            var attemptedTarget = doc.target
            var writeIssued = false
            try {
                // Persist before any remote write, including writes with an uncertain outcome.
                disk { store.write(doc.copy(baseline = expected)); _drafts.value = store.summaries() }
                _state.value = _state.value.copy(persistedVersion = state.editVersion)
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
                        disk { store.delete(doc.id); _drafts.value = store.summaries() }
                        _state.value = _state.value.copy(document = doc.copy(
                            target = savedTarget,
                            baseline = result.snapshot.baseline,
                            uncertain = false,
                            sanitizedReadOnly = false,
                        ),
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
                        Diagnostics.record(DiagnosticEvent.EDITOR_FAILED, error = result.cause)
                        val uncertain = doc.copy(uncertain = true)
                        disk { store.write(uncertain); _drafts.value = store.summaries() }
                        _state.value = _state.value.copy(document = uncertain, saving = false, dirty = true, error = result.cause.message)
                    }
                }
            } catch (e: Exception) {
                if (writeIssued && newName == null) {
                    val uncertain = doc.copy(uncertain = true)
                    _state.value = _state.value.copy(document = uncertain, dirty = true)
                    runCatching { disk { store.write(uncertain); _drafts.value = store.summaries() } }
                } else _state.value = _state.value.copy(dirty = true)
                fail(e)
                if (newName != null && writeIssued)
                    _state.value = _state.value.copy(failedSaveAsPath = attemptedTarget.path)
            }
        }
    }

    internal fun dispose() {
        snapshotReader = null
        snapshotOwner = null
        scope.cancel()
    }
}

internal data class EditorContentSnapshot(val text: String, val selection: Int, val scrollX: Int, val scrollY: Int)
