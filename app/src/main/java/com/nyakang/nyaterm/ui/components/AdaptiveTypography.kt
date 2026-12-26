package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card as MaterialCard
import androidx.compose.material3.CardDefaults as MaterialCardDefaults
import androidx.compose.material3.HorizontalDivider as MaterialHorizontalDivider
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.glass.GlassCard as MiuixCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun NyaTermCard(
    modifier: Modifier = Modifier,
    tone: NyaTermCardTone = NyaTermCardTone.DEFAULT,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixCard(
            modifier = modifier,
            content = content,
        )
    } else {
        val containerColor =
            when (tone) {
                NyaTermCardTone.DEFAULT -> MaterialTheme.colorScheme.surfaceContainer
                NyaTermCardTone.LOWEST -> MaterialTheme.colorScheme.surfaceContainerLowest
            }
        MaterialCard(
            modifier = modifier,
            colors = MaterialCardDefaults.cardColors(containerColor = containerColor),
            content = content,
        )
    }
}

@Composable
fun NyaTermHorizontalDivider(modifier: Modifier = Modifier) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixHorizontalDivider(modifier = modifier)
    } else {
        MaterialHorizontalDivider(modifier = modifier)
    }
}

@Composable
fun NyaTermText(
    text: String,
    modifier: Modifier = Modifier,
    role: NyaTermTextRole = NyaTermTextRole.BODY,
    tone: NyaTermTextTone = NyaTermTextTone.PRIMARY,
    color: Color? = null,
    fontFamily: FontFamily? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textStyle: TextStyle? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val style = nyaTermTextStyle(role).merge(textStyle ?: TextStyle.Default)
    val resolvedColor = color ?: nyaTermTextColor(tone)

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(
            text = text,
            modifier = modifier,
            color = resolvedColor,
            style = style,
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
        )
    } else {
        MaterialText(
            text = text,
            modifier = modifier,
            color = resolvedColor,
            style = style,
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
}

@Composable
internal fun nyaTermTextStyle(role: NyaTermTextRole): TextStyle {
    return if (LocalUiStyle.current == UiStyle.MIUIX) {
        when (role) {
            NyaTermTextRole.BODY -> MiuixTheme.textStyles.body1
            NyaTermTextRole.BODY_SMALL -> MiuixTheme.textStyles.body2
            NyaTermTextRole.TITLE -> MiuixTheme.textStyles.title3
            NyaTermTextRole.SECTION -> MiuixTheme.textStyles.subtitle
            NyaTermTextRole.CAPTION -> MiuixTheme.textStyles.footnote1
        }
    } else {
        when (role) {
            NyaTermTextRole.BODY -> MaterialTheme.typography.bodyMedium
            NyaTermTextRole.BODY_SMALL -> MaterialTheme.typography.bodySmall
            NyaTermTextRole.TITLE -> MaterialTheme.typography.titleMedium
            NyaTermTextRole.SECTION -> MaterialTheme.typography.titleSmall
            NyaTermTextRole.CAPTION -> MaterialTheme.typography.labelMedium
        }
    }
}

@Composable
internal fun nyaTermTextColor(tone: NyaTermTextTone): Color {
    return if (LocalUiStyle.current == UiStyle.MIUIX) {
        when (tone) {
            NyaTermTextTone.PRIMARY -> MiuixTheme.colorScheme.onBackground
            NyaTermTextTone.SECONDARY -> MiuixTheme.colorScheme.onSurfaceVariantSummary
            NyaTermTextTone.ACCENT -> MiuixTheme.colorScheme.primary
            NyaTermTextTone.ERROR -> MiuixTheme.colorScheme.error
        }
    } else {
        when (tone) {
            NyaTermTextTone.PRIMARY -> MaterialTheme.colorScheme.onSurface
            NyaTermTextTone.SECONDARY -> MaterialTheme.colorScheme.onSurfaceVariant
            NyaTermTextTone.ACCENT -> MaterialTheme.colorScheme.primary
            NyaTermTextTone.ERROR -> MaterialTheme.colorScheme.error
        }
    }
}

@Composable
fun NyaTermIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tone: NyaTermTextTone = NyaTermTextTone.PRIMARY,
    tint: Color? = null,
) {
    val resolvedTint = tint ?: nyaTermTextColor(tone)
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val symbol = remember(imageVector) {
            when (imageVector) {
                Icons.Outlined.Add -> MiuixIcons.Symbol.Add.toImageVector()
                Icons.Outlined.Search -> MiuixIcons.Symbol.Search.toImageVector()
                Icons.Outlined.Settings -> MiuixIcons.Symbol.AppSettings.toImageVector()
                Icons.Outlined.DeleteOutline -> MiuixIcons.Symbol.Delete.toImageVector()
                Icons.Outlined.MoreVert -> MiuixIcons.Symbol.More.toImageVector()
                Icons.Outlined.Edit -> MiuixIcons.Symbol.Edit.toImageVector()
                else -> imageVector
            }
        }
        MiuixIcon(
            imageVector = symbol,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = resolvedTint,
        )
    } else {
        MaterialIcon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = resolvedTint,
        )
    }
}
