package com.nyakang.nyaterm.core.auth

/**
 * Keep both secrets if metadata persistence fails: SharedPreferences can expose the new reference
 * in memory even when commit() reports a disk failure. An unreferenced encrypted secret is
 * preferable to a dangling credential.
 */
internal fun replaceSecret(
    previous: String?,
    create: () -> String?,
    commitReference: (String?) -> Unit,
    delete: (String) -> Unit,
): String? {
    val replacement = create()
    commitReference(replacement)
    if (previous != null && previous != replacement) runCatching { delete(previous) }
    return replacement
}
