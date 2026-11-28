package com.nyakang.nyaterm.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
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
import androidx.compose.ui.text.input.TextFieldValue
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
) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var input by remember(path) { mutableStateOf(TextFieldValue(path)) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun finishEditing(navigate: Boolean) {
        val target = input.text.trim()
        if (navigate && target.isNotEmpty()) {
            onNavigatePath(target)
        }
        isEditing = false
        keyboardController?.hide()
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            input =
                TextFieldValue(
                    text = path,
                    selection = TextRange(0, path.length),
                )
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
                .height(48.dp)
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.74f),
                    RoundedCornerShape(18.dp),
                )
                .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesHeaderButton(
            icon = Icons.Outlined.ArrowUpward,
            contentDescription = stringResource(R.string.files_up),
            enabled = canNavigateUp,
            onClick = onNavigateUp,
        )
        if (isEditing) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                singleLine = true,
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
                keyboardActions =
                    KeyboardActions(
                        onGo = { finishEditing(navigate = true) },
                        onDone = { finishEditing(navigate = true) },
                    ),
            )
        } else {
            NyaTermText(
                text = path,
                modifier =
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()).clickable {
                        isEditing = true
                    },
                role = NyaTermTextRole.BODY_SMALL,
                maxLines = 1,
            )
        }
    }
}
