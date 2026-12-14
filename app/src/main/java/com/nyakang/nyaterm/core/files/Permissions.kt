package com.nyakang.nyaterm.core.files

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class ModeProgress(
    val changed: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val error: String? = null,
)

/** Visit children first, so removing directory search permission cannot strand the traversal. */
internal suspend fun RemoteFileSystem.changeModes(
    target: RemoteFileAttributes,
    mode: Int,
    files: Int?,
    progress: (ModeProgress) -> Unit,
) {
    require(!target.isSymbolicLink && mode in 0..511 && (files == null || (target.isDirectory && files in 0..511)))
    val stack = ArrayDeque<Pair<RemotePath, Boolean>>()
    stack.add(target.path to false)
    var result = ModeProgress()
    while (stack.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        val (path, visited) = stack.removeLast()
        try {
            val attrs = stat(path)
            if (attrs.isSymbolicLink) {
                result = result.copy(skipped = result.skipped + 1)
            } else if (files != null && attrs.isDirectory && !visited) {
                val entries = list(path)
                stack.add(path to true)
                for (entry in entries) {
                    require(entry.name !in listOf(".", "..") && '/' !in entry.name && entry.path == path.child(entry.name))
                    stack.add(entry.path to false)
                }
                continue
            } else {
                val bits = if (attrs.isDirectory || files == null) mode else files
                chmod(path, (attrs.permissions and 0xe00) or bits)
                result = result.copy(changed = result.changed + 1)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            result = result.copy(failed = result.failed + 1, error = "${path.value} · ${error.message}")
        }
        progress(result)
    }
}
