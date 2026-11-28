package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

@Composable
internal fun SettingsPage(
    padding: PaddingValues,
    title: String,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    NyaTermSettingsPageFrame(padding, header = { NyaTermPageHeader(title, onBack = onBack) }) { contentPadding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                start = 16.dp, end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
internal fun NyaTermSettingsPageFrame(
    padding: PaddingValues,
    header: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    // Detail routes need their own popup host. Keep this transparent container in both
    // styles so switching styles preserves the page's composition and scroll position.
    MiuixScaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        // NyaTermPageFrame owns the background and caller's system-bar padding.
        NyaTermPageFrame(padding, header = header, content = content)
    }
}

@Composable
internal fun SettingsSectionLabel(title: String) {
    NyaTermText(title, Modifier.padding(start = 4.dp, top = 4.dp), role = NyaTermTextRole.SECTION, tone = NyaTermTextTone.SECONDARY)
}
