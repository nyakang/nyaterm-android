package com.nyakang.nyaterm.core.files

enum class DirectorySort { NAME, MODIFIED, SIZE }

internal fun filterDirectory(entries: List<RemoteFileEntry>, query: String, sort: DirectorySort): List<RemoteFileEntry> {
    val order = when (sort) {
        DirectorySort.NAME -> compareBy<RemoteFileEntry> { it.name.lowercase(java.util.Locale.ROOT) }
        DirectorySort.MODIFIED -> compareByDescending { it.modifiedTimeSeconds }
        DirectorySort.SIZE -> compareByDescending { it.sizeBytes }
    }
    return entries.filter { it.name.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<RemoteFileEntry> { it.isDirectory }.then(order).thenBy { it.name })
}
