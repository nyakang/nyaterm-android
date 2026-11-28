package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField as MaterialOutlinedTextField
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

@Composable
fun NyaTermSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 52.dp,
) {
    val textColor = nyaTermTextColor(NyaTermTextTone.PRIMARY)
    val placeholderColor = nyaTermTextColor(NyaTermTextTone.SECONDARY)
    val accentColor = nyaTermTextColor(NyaTermTextTone.ACCENT)
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
        cursorBrush = SolidColor(accentColor),
        decorationBox = { innerTextField ->
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(height)
                        .background(containerColor, RoundedCornerShape(height / 2))
                        .padding(horizontal = 16.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NyaTermIcon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tone = NyaTermTextTone.SECONDARY,
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        MaterialText(
                            text = placeholder,
                            color = placeholderColor,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    NyaTermIcon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp).clickable { onValueChange("") },
                        tone = NyaTermTextTone.SECONDARY,
                    )
                }
            }
        },
    )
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
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = label,
            enabled = enabled,
            singleLine = singleLine,
            visualTransformation = visualTransformation,
        )
    } else {
        MaterialOutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            singleLine = singleLine,
            visualTransformation = visualTransformation,
            label = { MaterialText(label) },
        )
    }
}
