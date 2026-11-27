package com.nyakang.nyaterm.core.files

internal fun validateRemoteFileName(raw: String): String {
    val name = raw.trim()
    require(name.isNotEmpty()) { "Name must not be empty" }
    require(name != "." && name != "..") { "Invalid file name" }
    require('/' !in name && '\u0000' !in name) { "Name must not contain path separators" }
    return name
}
