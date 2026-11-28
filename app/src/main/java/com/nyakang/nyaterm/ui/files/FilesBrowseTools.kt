package com.nyakang.nyaterm.ui.files

import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.files.DirectorySort
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermTextButton
import com.nyakang.nyaterm.ui.components.NyaTermTextField

@Composable
internal fun FilesBrowseTools(
    hostKey: String,
    path: String,
    query: String,
    onQuery: (String) -> Unit,
    sort: DirectorySort,
    onSort: (DirectorySort) -> Unit,
    onNavigate: (String) -> Unit,
    selectionCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean,
) {
    val prefs = LocalContext.current.getSharedPreferences("file_bookmarks", Context.MODE_PRIVATE)
    var bookmarks by
        remember(hostKey) {
            mutableStateOf(prefs.getStringSet(hostKey, emptySet()).orEmpty().toSet())
        }
    var showBookmarks by remember { mutableStateOf(false) }
    fun save(value: Set<String>) {
        bookmarks = value
        prefs.edit().putStringSet(hostKey, value).apply()
    }
    NyaTermDialog(
        showBookmarks,
        stringResource(R.string.files_bookmarks),
        stringResource(R.string.close),
        stringResource(R.string.close),
        onConfirm = { showBookmarks = false },
        onDismiss = { showBookmarks = false },
        showDismissButton = false,
    ) {
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
            NyaTermTextButton(
                stringResource(R.string.files_bookmark_current),
                { save(bookmarks + path) },
            )
            bookmarks.sorted().forEach { bookmark ->
                Row {
                    NyaTermTextButton(
                        bookmark,
                        {
                            onNavigate(bookmark)
                            showBookmarks = false
                        },
                        Modifier.weight(1f),
                    )
                    NyaTermTextButton("×", { save(bookmarks - bookmark) })
                }
            }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        NyaTermTextField(
            query,
            onQuery,
            stringResource(R.string.files_filter),
            Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            NyaTermTextButton(
                stringResource(
                    when (sort) {
                        DirectorySort.NAME -> R.string.files_sort_name
                        DirectorySort.MODIFIED -> R.string.files_sort_modified
                        DirectorySort.SIZE -> R.string.files_sort_size
                    }
                ),
                { onSort(DirectorySort.entries[(sort.ordinal + 1) % DirectorySort.entries.size]) },
            )
            NyaTermTextButton(stringResource(R.string.files_bookmarks), { showBookmarks = true })
            NyaTermTextButton(
                stringResource(R.string.files_select_all),
                onSelectAll,
                enabled = enabled,
            )
            if (selectionCount > 0) {
                NyaTermTextButton(
                    stringResource(R.string.files_delete_count, selectionCount),
                    onDelete,
                    enabled = enabled,
                )
                NyaTermTextButton(stringResource(R.string.close), onClear)
            }
        }
    }
}
