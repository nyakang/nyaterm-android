package com.nyakang.nyaterm.ui.files

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.DirectorySort
import com.nyakang.nyaterm.ui.components.*

@Composable
internal fun FilesOverflowMenu(
    canSelect: Boolean,
    onSelectAll: () -> Unit,
    onDrafts: () -> Unit,
    onTransfers: () -> Unit,
    onTerminal: (() -> Unit)?,
    onSwitch: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        FilesHeaderButton(Icons.Outlined.MoreVert, stringResource(R.string.hosts_more_actions)) {
            expanded = true
        }
        NyaTermDropdownMenu(expanded, { expanded = false }, Modifier.width(240.dp)) {
            NyaTermListItem(
                stringResource(R.string.files_select_all),
                icon = Icons.Outlined.SelectAll,
                enabled = canSelect,
                onClick = { choose(onSelectAll) },
            )
            NyaTermListItem(
                stringResource(R.string.files_transfers),
                icon = Icons.Outlined.SwapVert,
                onClick = { choose(onTransfers) },
            )
            NyaTermListItem(
                stringResource(R.string.editor_drafts),
                icon = Icons.Outlined.Description,
                onClick = { choose(onDrafts) },
            )
            NyaTermHorizontalDivider()
            if (onTerminal != null) {
                NyaTermListItem(
                    stringResource(R.string.files_open_linked_session),
                    icon = Icons.Outlined.Terminal,
                    onClick = { choose(onTerminal) },
                )
            }
            NyaTermListItem(
                stringResource(R.string.files_change_host),
                icon = Icons.Outlined.SwapHoriz,
                onClick = { choose(onSwitch) },
            )
        }
    }
}

@Composable
internal fun FilesSortMenu(sort: DirectorySort, onSort: (DirectorySort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    @Composable
    fun label(value: DirectorySort) = stringResource(
        when (value) {
            DirectorySort.NAME -> R.string.files_sort_name
            DirectorySort.MODIFIED -> R.string.files_sort_modified
            DirectorySort.SIZE -> R.string.files_sort_size
        }
    )
    Box {
        FilesHeaderButton(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.files_sort_by) + ", " + label(sort)) {
            expanded = true
        }
        NyaTermDropdownMenu(expanded, { expanded = false }, Modifier.width(208.dp)) {
            DirectorySort.entries.forEach { option ->
                NyaTermListItem(
                    title = label(option),
                    modifier = Modifier.semantics { selected = option == sort },
                    trailingContent = {
                        if (option == sort) NyaTermIcon(Icons.Outlined.Check, null, tone = NyaTermTextTone.ACCENT)
                    },
                    onClick = {
                        expanded = false
                        onSort(option)
                    },
                )
            }
        }
    }
}

@Composable
internal fun FilesBookmarks(hostKey: String, path: String, onNavigate: (String) -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("file_bookmarks", Context.MODE_PRIVATE)
    var bookmarks by remember(hostKey) {
        mutableStateOf(prefs.getStringSet(hostKey, emptySet()).orEmpty().toSet())
    }
    var showBookmarks by remember(hostKey) { mutableStateOf(false) }
    fun save(value: Set<String>) {
        bookmarks = value
        prefs.edit { putStringSet(hostKey, value) }
    }
    FilesHeaderButton(
        if (path in bookmarks) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
        stringResource(R.string.files_bookmarks),
        onClick = { showBookmarks = true },
    )
    NyaTermDialog(
        showBookmarks,
        stringResource(R.string.files_bookmarks),
        stringResource(R.string.close),
        stringResource(R.string.close),
        onConfirm = { showBookmarks = false },
        onDismiss = { showBookmarks = false },
        showDismissButton = false,
    ) {
        Column(
            Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NyaTermSecondaryButton(
                stringResource(R.string.files_bookmark_current),
                { save(bookmarks + path) },
                Modifier.fillMaxWidth(),
                enabled = path.isNotBlank() && path !in bookmarks,
            )
            bookmarks.sorted().forEach { bookmark ->
                NyaTermListItem(
                    title = bookmark,
                    onClick = {
                        onNavigate(bookmark)
                        showBookmarks = false
                    },
                    trailingContent = {
                        FilesHeaderButton(Icons.Outlined.Close, stringResource(R.string.files_bookmark_remove)) {
                            save(bookmarks - bookmark)
                        }
                    },
                )
            }
        }
    }
}
