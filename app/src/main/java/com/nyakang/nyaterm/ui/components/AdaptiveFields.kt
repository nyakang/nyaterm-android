package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.OutlinedTextField as MaterialOutlinedTextField
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector

// Keep IME composition and selection when the owner echoes an edit. Do not save passwords in a Bundle.
@Composable
internal fun controlledField(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(value) }
    val model by rememberUpdatedState(value)
    val update by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        var previousModel = value
        var previousInput = value
        snapshotFlow { model to state.text.toString() }.collect { (external, input) ->
            if (external != previousModel && external != previousInput && external != input) {
                state.setTextAndPlaceCursorAtEnd(external)
                previousInput = external
            } else if (input != previousInput) {
                previousInput = input
                if (input != external) update(input)
            }
            previousModel = external
        }
    }
    return state
}

@Composable
fun NyaTermSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
) {
    val state = controlledField(value, onValueChange)
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    val leading: @Composable () -> Unit = {
        NyaTermIcon(
            if (miuix) remember { MiuixIcons.Symbol.Search.toImageVector() } else Icons.Outlined.Search,
            null, Modifier.size(22.dp), NyaTermTextTone.SECONDARY,
        )
    }
    val trailing: @Composable () -> Unit = {
        androidx.compose.animation.AnimatedVisibility(state.text.isNotEmpty()) {
            androidx.compose.material3.IconButton(onClick = { state.setTextAndPlaceCursorAtEnd("") }) {
                NyaTermIcon(Icons.Outlined.Close, stringResource(R.string.search_clear_query))
            }
        }
    }
    if (miuix) {
        GlassTextField(
            state = state,
            modifier = modifier.height(height),
            label = placeholder,
            useLabelAsPlaceholder = true,
            insideMargin = DpSize(14.dp, 0.dp),
            cornerRadius = height / 2,
            lineLimits = TextFieldLineLimits.SingleLine,
            leadingIcon = leading,
            trailingIcon = trailing,
        )
    } else {
        androidx.compose.material3.TextField(
            state = state,
            modifier = modifier.height(height),
            lineLimits = TextFieldLineLimits.SingleLine,
            placeholder = { MaterialText(placeholder) },
            shape = RoundedCornerShape(height / 2),
            leadingIcon = leading,
            trailingIcon = trailing,
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun NyaTermTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val miuix = LocalUiStyle.current == UiStyle.MIUIX
    val limits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine()
    if (visualTransformation != VisualTransformation.None) {
        // Keep password masking and password semantics together.
        if (miuix) {
            GlassTextField(
                value = value, onValueChange = onValueChange, modifier = modifier, label = label,
                enabled = enabled, singleLine = singleLine, visualTransformation = visualTransformation,
            )
        } else {
            MaterialOutlinedTextField(
                value = value, onValueChange = onValueChange, modifier = modifier,
                enabled = enabled, singleLine = singleLine, visualTransformation = visualTransformation,
                label = { MaterialText(label) },
            )
        }
        return
    }
    val state = controlledField(value, onValueChange)
    if (miuix) {
        GlassTextField(state = state, modifier = modifier, label = label, enabled = enabled, lineLimits = limits)
    } else {
        MaterialOutlinedTextField(
            state = state, modifier = modifier, enabled = enabled, lineLimits = limits,
            label = { MaterialText(label) },
        )
    }
}
