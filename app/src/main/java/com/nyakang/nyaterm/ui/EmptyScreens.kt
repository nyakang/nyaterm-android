package com.nyakang.nyaterm.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R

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

@Composable
internal fun AgentScreen(padding: PaddingValues) {
    EmptyPage(
        padding = padding,
        pageTitle = stringResource(R.string.agent_title),
        title = stringResource(R.string.agent_empty_title),
        summary = stringResource(R.string.agent_empty_summary),
        icon = Icons.Outlined.AutoAwesome,
    )
}

@Composable
internal fun EmptyPage(
    padding: PaddingValues,
    pageTitle: String,
    title: String,
    summary: String,
    icon: ImageVector? = null,
) {
    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = pageTitle)
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = contentPadding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
            contentAlignment = Alignment.Center,
        ) {
            NyaTermEmptyState(
                title = title,
                summary = summary,
                icon = icon,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
