package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
internal fun EmptyPage(
    padding: PaddingValues,
    pageTitle: String,
    title: String,
    summary: String,
    icon: ImageVector? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    NyaTermPageFrame(
        padding = padding,
        header = {
            NyaTermPageHeader(title = pageTitle, actions = actions)
        },
    ) { contentPadding ->
        NyaTermPageEmptyState(
            title = title,
            summary = summary,
            icon = icon,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 24.dp,
                    top = contentPadding.calculateTopPadding(),
                    end = 24.dp,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
        )
    }
}
