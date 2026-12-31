package com.nyakang.nyaterm.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import com.nyakang.nyaterm.BuildConfig
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.update.AppRelease
import com.nyakang.nyaterm.core.update.UpdateUiState
import com.nyakang.nyaterm.ui.components.*

@Composable
internal fun AppUpdateScreen(
    padding: PaddingValues,
    state: UpdateUiState,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onAutomaticChange: (Boolean) -> Unit,
    openLink: (Context, String) -> Boolean = ::openUpdateLink,
) {
    val context = LocalContext.current
    val release = state.history.available
    val lastSuccess = state.history.lastSuccess
    SettingsPage(padding, stringResource(R.string.update_title), onBack) {
        NyaTermCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val icon = remember(context) {
                    context.applicationInfo.loadIcon(context.packageManager).toBitmap(192, 192).asImageBitmap()
                }
                Image(icon, null, Modifier.size(76.dp))
                NyaTermText(stringResource(R.string.app_name), role = NyaTermTextRole.TITLE)
                NyaTermText(
                    stringResource(R.string.update_current, BuildConfig.VERSION_NAME),
                    tone = NyaTermTextTone.SECONDARY,
                )
                if (release != null) {
                    DownloadActions(release, openLink)
                } else if (lastSuccess != null && !state.failed && !state.checking) {
                    NyaTermText(stringResource(R.string.update_latest), tone = NyaTermTextTone.SECONDARY)
                }
            }
        }
        if (release != null && release.notes.isNotBlank()) ReleaseNotes(release)
        NyaTermCard(Modifier.fillMaxWidth()) {
            NyaTermSwitchPreference(
                title = stringResource(R.string.update_automatic),
                summary = stringResource(R.string.update_frequency),
                checked = state.history.automatic,
                onCheckedChange = onAutomaticChange,
                icon = Icons.Rounded.Schedule,
            )
            val summary = lastSuccess?.let {
                val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR
                stringResource(R.string.update_last, DateUtils.formatDateTime(context, it, flags))
            }
            NyaTermListItem(
                title = stringResource(if (state.checking) R.string.update_checking else R.string.update_check),
                summary = summary,
                icon = Icons.Rounded.Refresh,
                enabled = !state.checking,
                onClick = onCheck,
            )
            if (state.failed) {
                NyaTermText(
                    stringResource(R.string.update_failed),
                    Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    role = NyaTermTextRole.BODY_SMALL,
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
        }
        NyaTermText(
            stringResource(R.string.update_source),
            Modifier.fillMaxWidth(),
            role = NyaTermTextRole.BODY_SMALL,
            tone = NyaTermTextTone.SECONDARY,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DownloadActions(release: AppRelease, openLink: (Context, String) -> Boolean) {
    val context = LocalContext.current
    var failedLink by remember(release) { mutableStateOf<String?>(null) }
    var copied by remember(release) { mutableStateOf(false) }
    fun open(url: String) {
        copied = false
        failedLink = if (openLink(context, url)) null else url
    }

    NyaTermText(
        stringResource(R.string.update_available, release.version),
        Modifier.padding(vertical = 8.dp),
        tone = NyaTermTextTone.ACCENT,
    )
    val pageLabel = stringResource(R.string.update_page)
    val size = release.apkBytes
    if (size != null) {
        NyaTermPrimaryButton(
            stringResource(R.string.update_download, Formatter.formatShortFileSize(context, size)),
            onClick = { open(release.apkUrl) },
            leadingIcon = Icons.Rounded.Download,
        )
        NyaTermTextButton(pageLabel, onClick = { open(release.pageUrl) })
    } else {
        NyaTermPrimaryButton(pageLabel, onClick = { open(release.pageUrl) })
    }
    failedLink?.let { url ->
        NyaTermText(stringResource(R.string.update_browser_failed), tone = NyaTermTextTone.SECONDARY)
        NyaTermTextButton(
            stringResource(if (copied) R.string.update_copied else R.string.update_copy),
            onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("NyaTerm", url))
                copied = true
            },
        )
    }
}

private fun openUpdateLink(context: Context, url: String): Boolean {
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

@Composable
private fun ReleaseNotes(release: AppRelease) {
    var expanded by rememberSaveable(release.version) { mutableStateOf(false) }
    val label = stringResource(if (expanded) R.string.update_collapse else R.string.update_expand)
    val text = remember(release.notes) {
        release.notes.lines().joinToString("\n") {
            when {
                it.startsWith('#') -> it.trimStart('#', ' ')
                it.startsWith("- ") || it.startsWith("* ") -> "• " + it.drop(2)
                else -> it
            }
        }
    }
    NyaTermCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(onClickLabel = label) { expanded = !expanded }.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NyaTermText(stringResource(R.string.update_notes), Modifier.weight(1f))
                NyaTermIcon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, label)
            }
            NyaTermText(
                text,
                Modifier.padding(top = 8.dp),
                role = NyaTermTextRole.BODY_SMALL,
                tone = NyaTermTextTone.SECONDARY,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
