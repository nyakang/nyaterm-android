package com.nyakang.nyaterm.core.files

/** Linear, bounded preview; avoids quadratic diff work on large remote files. */
internal fun lineDiffPreview(remote: String, local: String, limit: Int = 120): String {
    val a = remote.split('\n')
    val b = local.split('\n')
    val lines = mutableListOf<String>()
    for (i in 0 until maxOf(a.size, b.size)) {
        if (a.getOrNull(i) == b.getOrNull(i)) continue
        a.getOrNull(i)?.let { lines += "− ${i + 1}: ${it.take(500)}" }
        b.getOrNull(i)?.let { lines += "+ ${i + 1}: ${it.take(500)}" }
        if (lines.size >= limit) { lines += "…"; break }
    }
    return lines.joinToString("\n")
}
