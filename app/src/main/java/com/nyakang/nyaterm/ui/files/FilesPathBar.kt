package com.nyakang.nyaterm.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.nyaTermTextColor

@Composable
internal fun FilesPathBar(
    path: String,
    canNavigateUp: Boolean,
    onNavigateUp: () -> Unit,
    onNavigatePath: (String) -> Unit,
    actions: @Composable () -> Unit,
) {
    var isEditing by rememberSaveable(path) { mutableStateOf(false) }
    val input = remember(path) { TextFieldState(path) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun finishEditing(navigate: Boolean) {
        val target = input.text.toString().trim()
        if (navigate && target.isNotEmpty()) {
            onNavigatePath(target)
        }
        isEditing = false
        keyboardController?.hide()
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            input.edit {
                replace(0, length, path)
                selection = TextRange(0, path.length)
            }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    BackHandler(enabled = isEditing) {
        finishEditing(navigate = false)
    }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(min = 48.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
                    RoundedCornerShape(16.dp),
                )
                .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesHeaderButton(
            icon = if (isEditing) Icons.Outlined.Close else Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(if (isEditing) R.string.close else R.string.files_up),
            enabled = isEditing || canNavigateUp,
            onClick = { if (isEditing) finishEditing(false) else onNavigateUp() },
        )
        if (isEditing) {
            BasicTextField(
                state = input,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle =
                    MaterialTheme.typography.bodySmall.copy(
                        color = nyaTermTextColor(NyaTermTextTone.PRIMARY)
                    ),
                cursorBrush = SolidColor(nyaTermTextColor(NyaTermTextTone.ACCENT)),
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                onKeyboardAction = { finishEditing(navigate = true) },
            )
            FilesHeaderButton(Icons.Outlined.Check, stringResource(R.string.files_go_to)) {
                finishEditing(true)
            }
        } else {
            Box(
                Modifier.weight(1f)
                    .clickable(onClickLabel = stringResource(R.string.files_go_to)) { isEditing = true }
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                NyaTermText(
                    text = path,
                    role = NyaTermTextRole.BODY,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
            }
            actions()
        }
    }
}
