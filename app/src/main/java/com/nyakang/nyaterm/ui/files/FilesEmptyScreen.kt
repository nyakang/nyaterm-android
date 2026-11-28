package com.nyakang.nyaterm.ui.files

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.EmptyPage

@Composable
internal fun FilesScreen(padding: PaddingValues) {
    EmptyPage(
        padding = padding,
        pageTitle = stringResource(R.string.files_title),
        title = stringResource(R.string.files_empty_title),
        summary = stringResource(R.string.files_empty_summary),
        icon = Icons.Outlined.Folder,
    )
}
