package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.*
import com.nyakang.nyaterm.ui.components.*
import kotlinx.coroutines.*

@Composable
internal fun PermissionDialog(workspace: RemoteFilesWorkspace, entry: RemoteFileEntry, close: () -> Unit) {
    var target by remember { mutableStateOf<RemoteFileAttributes?>(null) }
    var mode by remember { mutableStateOf("") }
    var files by remember { mutableStateOf("644") }
    var recursive by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<ModeProgress?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val fs = remember { workspace.permissionConnection() } ?: return
    LaunchedEffect(entry) {
        try {
            val attrs = fs.stat(fs.resolve(entry.path))
            require(!attrs.isSymbolicLink)
            target = attrs
            mode = (attrs.permissions and 511).toString(8).padStart(3, '0')
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        }
    }
    val running = job != null
    val status = progress
    NyaTermDialog(true, stringResource(if (entry.isSymbolicLink) R.string.mode_link else R.string.mode_title),
        stringResource(if (status != null) R.string.close else if (confirm) R.string.mode_confirm else R.string.save),
        stringResource(if (running) R.string.mode_cancel else R.string.close),
        onConfirm = {
            when {
                status != null -> close()
                recursive && !confirm -> confirm = true
                else -> {
                    val item = requireNotNull(target)
                    job = scope.launch(start = CoroutineStart.LAZY) {
                        try {
                            progress = ModeProgress()
                            check(fs === workspace.permissionConnection() && fs.resolve(entry.path) == item.path)
                            fs.changeModes(item, mode.toInt(8), if (recursive) files.toInt(8) else null) { progress = it }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: e.javaClass.simpleName
                        } finally {
                            job = null
                            if (fs === workspace.permissionConnection()) workspace.refresh()
                        }
                    }.also { it.start() }
                }
            }
        },
        onDismiss = { if (running) job?.cancel() else close() },
        confirmEnabled = !running && target != null && mode.length == 3 && (!recursive || files.length == 3),
        useWindowDialog = true,
    ) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            target?.let { item ->
                NyaTermText(item.path.value)
                NyaTermText("UID ${item.uid} · GID ${item.gid} · ${(item.permissions and 4095).toString(8).padStart(4, '0')}")
                if (status != null) {
                    NyaTermText(stringResource(R.string.mode_status, status.changed, status.failed, status.skipped))
                    status.error?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
                } else if (confirm) {
                    NyaTermText(stringResource(R.string.mode_recursive))
                    NyaTermText("$mode / ${stringResource(R.string.mode_files)} $files")
                } else {
                    ModeFields(mode, R.string.mode_octal) { mode = it }
                    if (item.isDirectory) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(recursive, { recursive = it })
                            NyaTermText(stringResource(R.string.mode_recursive))
                        }
                        if (recursive) ModeFields(files, R.string.mode_files) { files = it }
                    }
                }
            }
            error?.let { NyaTermText(it, tone = NyaTermTextTone.ERROR) }
        }
    }
}

@Composable
private fun ModeFields(text: String, label: Int, change: (String) -> Unit) {
    NyaTermTextField(text, { if (it.length <= 3 && it.all { c -> c in '0'..'7' }) change(it) },
        stringResource(label), Modifier.fillMaxWidth())
    val mode = text.toIntOrNull(8) ?: 0
    Row {
        Spacer(Modifier.weight(1f))
        for (letter in "rwx") Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) { NyaTermText(letter.toString()) }
    }
    listOf(R.string.mode_owner, R.string.mode_group, R.string.mode_other).forEachIndexed { row, name ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            NyaTermText(stringResource(name), Modifier.weight(1f))
            repeat(3) { col ->
                val mask = 1 shl (8 - row * 3 - col)
                Checkbox(mode and mask != 0, { change((mode xor mask).toString(8).padStart(3, '0')) }, Modifier.width(48.dp))
            }
        }
    }
}
