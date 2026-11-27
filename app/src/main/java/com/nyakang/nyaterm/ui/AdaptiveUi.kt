package com.nyakang.nyaterm.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog as MaterialAlertDialog
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.Card as MaterialCard
import androidx.compose.material3.CardDefaults as MaterialCardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider as MaterialHorizontalDivider
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LargeTopAppBar as MaterialLargeTopAppBar
import androidx.compose.material3.ListItem as MaterialListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar as MaterialNavigationBar
import androidx.compose.material3.NavigationBarItem as MaterialNavigationBarItem
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.OutlinedTextField as MaterialOutlinedTextField
import androidx.compose.material3.RadioButton as MaterialRadioButton
import androidx.compose.material3.Scaffold as MaterialScaffold
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.TopAppBarDefaults as MaterialTopAppBarDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.floating.FloatingBottomBar
import com.nyakang.nyaterm.ui.floating.FloatingBottomBarItem
import top.yukonga.miuix.kmp.basic.BasicComponent as MiuixBasicComponent
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.window.WindowDialog as MiuixWindowDialog
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class NyaTermNavigationItem(
    val label: String,
    val icon: ImageVector,
)

enum class NyaTermCardTone {
    DEFAULT,
    LOWEST,
}

enum class NyaTermTextRole {
    BODY,
    BODY_SMALL,
    TITLE,
    SECTION,
    CAPTION,
}

enum class NyaTermTextTone {
    PRIMARY,
    SECONDARY,
    ACCENT,
    ERROR,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NyaTermAppShell(
    title: String,
    navigationItems: List<NyaTermNavigationItem>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    showTopBar: Boolean = true,
    showBottomBar: Boolean = true,
    floatingBottomBar: Boolean = false,
    enableFloatingBottomBarBlur: Boolean = false,
    enableBlur: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val scrollBehavior = MiuixScrollBehavior()
        val blurBackdrop = rememberNyaTermBlurBackdrop(enableBlur)
        val enableLiquidGlass = floatingBottomBar &&
            enableFloatingBottomBarBlur &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            isRuntimeShaderSupported()
        val glassSurfaceColor = MiuixTheme.colorScheme.surface
        val glassBackdrop = rememberLayerBackdrop {
            drawRect(glassSurfaceColor)
            drawContent()
        }
        val barColor = if (blurBackdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface
        val scaffoldModifier = if (showTopBar) {
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        } else {
            Modifier
        }
        MiuixScaffold(
            modifier = scaffoldModifier,
            topBar = {
                if (showTopBar) {
                    NyaTermBlurredBar(blurBackdrop) {
                        MiuixTopAppBar(
                            title = title,
                            largeTitle = title,
                            color = barColor,
                            scrollBehavior = scrollBehavior,
                        )
                    }
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    if (floatingBottomBar) {
                        val bottomPadding = WindowInsets.navigationBars
                            .asPaddingValues()
                            .calculateBottomPadding()
                            .let { inset -> if (inset != 0.dp) inset + 8.dp else 28.dp }
                        FloatingBottomBar(
                            modifier = Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures { }
                                }
                                .padding(
                                    start = 28.dp,
                                    end = 28.dp,
                                    bottom = bottomPadding,
                                ),
                            selectedIndex = selectedIndex,
                            onSelected = onSelectedIndexChange,
                            backdrop = glassBackdrop,
                            tabsCount = navigationItems.size,
                            isBlurEnabled = enableLiquidGlass,
                        ) { activateTab ->
                            navigationItems.forEachIndexed { index, item ->
                                FloatingBottomBarItem(
                                    selected = selectedIndex == index,
                                    onClick = { activateTab(index) },
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = if (navigationItems.size >= 5) 64.dp else 76.dp,
                                    ),
                                ) {
                                    MiuixIcon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                    )
                                    MiuixText(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible,
                                    )
                                }
                            }
                        }
                    } else {
                        NyaTermBlurredBar(blurBackdrop) {
                            MiuixNavigationBar(
                                color = barColor,
                            ) {
                                navigationItems.forEachIndexed { index, item ->
                                    MiuixNavigationBarItem(
                                        selected = selectedIndex == index,
                                        onClick = { onSelectedIndexChange(index) },
                                        icon = item.icon,
                                        label = item.label,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            content = { padding ->
                CompositionLocalProvider(LocalNyaTermBlurEnabled provides enableBlur) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (enableLiquidGlass) Modifier.layerBackdrop(glassBackdrop)
                                    else Modifier,
                                ),
                        ) {
                            content(padding)
                        }
                    }
                }
            },
        )
    } else {
        val scrollBehavior = MaterialTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val scaffoldModifier = if (showTopBar) {
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
        } else {
            Modifier
        }
        MaterialScaffold(
            modifier = scaffoldModifier,
            topBar = {
                if (showTopBar) {
                    MaterialLargeTopAppBar(
                        title = { MaterialText(title) },
                        scrollBehavior = scrollBehavior,
                    )
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    val modifier = if (floatingBottomBar) {
                        Modifier
                            .padding(start = 28.dp, end = 28.dp, bottom = 12.dp)
                            .shadow(8.dp, RoundedCornerShape(32.dp))
                            .clip(RoundedCornerShape(32.dp))
                    } else {
                        Modifier
                    }
                    MaterialNavigationBar(
                        modifier = modifier,
                        containerColor = if (floatingBottomBar) {
                            MaterialTheme.colorScheme.surfaceContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ) {
                        navigationItems.forEachIndexed { index, item ->
                            MaterialNavigationBarItem(
                                selected = selectedIndex == index,
                                onClick = { onSelectedIndexChange(index) },
                                icon = {
                                    MaterialIcon(
                                        imageVector = item.icon,
                                        contentDescription = item.label,
                                    )
                                },
                                label = { MaterialText(item.label) },
                            )
                        }
                    }
                }
            },
            content = content,
        )
    }
}

@Composable
fun NyaTermPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = it),
                contentAlignment = Alignment.Center,
            ) {
                NyaTermIcon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        NyaTermText(
            text = title,
            modifier = Modifier.weight(1f),
            role = NyaTermTextRole.TITLE,
            fontSize = 28.sp,
            maxLines = 1,
        )
        actions()
    }
}

@Composable
fun NyaTermPageFrame(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    headerHeight: Dp = 64.dp,
    header: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val blurBackdrop = if (LocalUiStyle.current == UiStyle.MIUIX) {
        rememberNyaTermBlurBackdrop(LocalNyaTermBlurEnabled.current)
    } else {
        null
    }
    val backgroundColor = when (LocalUiStyle.current) {
        UiStyle.MIUIX -> MiuixTheme.colorScheme.surface
        UiStyle.MATERIAL -> MaterialTheme.colorScheme.surface
    }
    val headerModifier = Modifier
        .fillMaxWidth()
        .then(
            if (blurBackdrop == null) {
                Modifier.background(backgroundColor)
            } else {
                Modifier
            },
        )

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding())
            .background(backgroundColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier),
        ) {
            content(
                PaddingValues(
                    top = headerHeight,
                    bottom = padding.calculateBottomPadding(),
                ),
            )
        }
        NyaTermBlurredBar(
            backdrop = blurBackdrop,
            modifier = headerModifier,
            content = header,
        )
    }
}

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
                modifier = Modifier
                    .fillMaxWidth()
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
                        modifier = Modifier
                            .size(24.dp)
                            .clickable { onValueChange("") },
                        tone = NyaTermTextTone.SECONDARY,
                    )
                }
            }
        },
    )
}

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
        val containerColor = when (tone) {
            NyaTermCardTone.DEFAULT -> MaterialTheme.colorScheme.surfaceContainer
            NyaTermCardTone.LOWEST -> MaterialTheme.colorScheme.surfaceContainerLowest
        }
        MaterialCard(
            modifier = modifier,
            colors = MaterialCardDefaults.cardColors(
                containerColor = containerColor,
            ),
            content = content,
        )
    }
}

@Composable
fun NyaTermHorizontalDivider(
    modifier: Modifier = Modifier,
) {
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
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val style = nyaTermTextStyle(role)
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
        )
    }
}

@Composable
private fun nyaTermTextStyle(role: NyaTermTextRole): TextStyle {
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
        MiuixIcon(
            imageVector = imageVector,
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

@Composable
fun NyaTermPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = MiuixButtonDefaults.buttonColorsPrimary(),
        ) {
            MiuixText(text)
        }
    } else {
        MaterialButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        ) {
            MaterialText(text)
        }
    }
}

@Composable
fun NyaTermSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = MiuixButtonDefaults.buttonColors(),
        ) {
            MiuixText(text)
        }
    } else {
        MaterialOutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        ) {
            MaterialText(text)
        }
    }
}

@Composable
fun NyaTermTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        )
    } else {
        MaterialTextButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        ) {
            MaterialText(text)
        }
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

@Composable
fun NyaTermDialog(
    show: Boolean,
    title: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    showDismissButton: Boolean = true,
    useWindowDialog: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val dialogContent: @Composable () -> Unit = {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showDismissButton) {
                        NyaTermSecondaryButton(
                            text = dismissLabel,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    NyaTermPrimaryButton(
                        text = confirmLabel,
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f),
                        enabled = confirmEnabled,
                    )
                }
            }
        }
        if (useWindowDialog) {
            MiuixWindowDialog(show = show, title = title, onDismissRequest = onDismiss, content = dialogContent)
        } else {
            OverlayDialog(show = show, title = title, onDismissRequest = onDismiss, content = dialogContent)
        }
    } else {
        if (!show) return

        MaterialAlertDialog(
            onDismissRequest = onDismiss,
            title = { MaterialText(title) },
            text = {
                Column(
                    modifier = modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            },
            confirmButton = {
                MaterialTextButton(
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                ) {
                    MaterialText(confirmLabel)
                }
            },
            dismissButton = if (showDismissButton) {
                {
                    MaterialTextButton(onClick = onDismiss) {
                        MaterialText(dismissLabel)
                    }
                }
            } else null,
        )
    }
}

@Composable
fun NyaTermListItem(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    trailingText: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val interactionModifier = when {
        onLongClick != null -> Modifier.combinedClickable(
            enabled = enabled,
            onClick = onClick ?: {},
            onLongClick = onLongClick,
        )

        onClick != null -> Modifier.clickable(enabled = enabled, onClick = onClick)
        else -> Modifier
    }
    val componentOnClick = if (onLongClick == null) onClick else null

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixBasicComponent(
            modifier = modifier.then(interactionModifier),
            title = title,
            summary = summary,
            enabled = enabled,
            onClick = componentOnClick,
            startAction = {
                if (leadingContent != null) {
                    leadingContent()
                } else {
                    icon?.let {
                    MiuixIcon(
                        imageVector = it,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
                }
            },
            endActions = {
                if (trailingContent != null) {
                    trailingContent()
                } else {
                    trailingText?.let {
                        MiuixText(
                            text = it,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            },
        )
    } else {
        MaterialListItem(
            modifier = modifier.then(interactionModifier),
            headlineContent = { MaterialText(title) },
            supportingContent = summary?.let { value -> { MaterialText(value) } },
            leadingContent = when {
                leadingContent != null -> leadingContent
                icon != null -> {
                    {
                    MaterialIcon(
                        imageVector = icon,
                        contentDescription = null,
                    )
                    }
                }
                else -> null
            },
            trailingContent = trailingContent ?: trailingText?.let { value -> { MaterialText(value) } },
        )
    }
}

@Composable
fun NyaTermSwitchPreference(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        top.yukonga.miuix.kmp.preference.SwitchPreference(
            title = title,
            summary = summary,
            checked = checked,
            onCheckedChange = onCheckedChange,
            startAction = {
                NyaTermIcon(imageVector = icon, contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp))
            },
        )
    } else {
        NyaTermListItem(
            title = title,
            summary = summary,
            icon = icon,
            modifier = Modifier.toggleable(
                value = checked,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = onCheckedChange,
            ),
            trailingContent = {
                androidx.compose.material3.Switch(checked = checked, onCheckedChange = null)
            },
        )
    }
}

@Composable
fun NyaTermChoicePreference(
    title: String,
    summary: String? = null,
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    dismissLabel: String = "Close",
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        OverlayDropdownPreference(
            modifier = modifier,
            title = title,
            summary = summary,
            items = items,
            selectedIndex = selectedIndex,
            enabled = enabled,
            onSelectedIndexChange = onSelectedIndexChange,
            startAction = {
                icon?.let {
                    MiuixIcon(
                        imageVector = it,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
            },
        )
    } else {
        var showDialog by remember { mutableStateOf(false) }
        NyaTermListItem(
            modifier = modifier,
            title = title,
            summary = summary,
            icon = icon,
            trailingText = items.getOrNull(selectedIndex),
            enabled = enabled,
            onClick = { showDialog = true },
        )
        NyaTermSingleChoiceDialog(
            show = showDialog,
            title = title,
            items = items,
            selectedIndex = selectedIndex,
            onSelected = { index ->
                onSelectedIndexChange(index)
                showDialog = false
            },
            onDismiss = { showDialog = false },
            dismissLabel = dismissLabel,
        )
    }
}

@Composable
fun NyaTermSingleChoiceDialog(
    show: Boolean,
    title: String,
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Close",
    useWindowDialog: Boolean = false,
) {
    if (!show) return

    if (LocalUiStyle.current == UiStyle.MIUIX) {
        if (useWindowDialog) {
            MiuixWindowDialog(
                show = true,
                title = title,
                onDismissRequest = onDismiss,
            ) {
                ChoiceDialogContent(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                    onDismiss = onDismiss,
                    dismissLabel = dismissLabel,
                )
            }
        } else {
            OverlayDialog(
                show = true,
                title = title,
                onDismissRequest = onDismiss,
            ) {
                ChoiceDialogContent(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                    onDismiss = onDismiss,
                    dismissLabel = dismissLabel,
                )
            }
        }
    } else {
        MaterialAlertDialog(
            onDismissRequest = onDismiss,
            title = { MaterialText(title) },
            text = {
                ChoiceDialogItems(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                )
            },
            confirmButton = {
                MaterialTextButton(onClick = onDismiss) {
                    MaterialText(dismissLabel)
                }
            },
        )
    }
}

@Composable
private fun ChoiceDialogContent(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChoiceDialogItems(
            items = items,
            selectedIndex = selectedIndex,
            onSelected = onSelected,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            NyaTermTextButton(
                text = dismissLabel,
                onClick = onDismiss,
            )
        }
    }
}

@Composable
private fun ChoiceDialogItems(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
) {
    Column {
        items.forEachIndexed { index, label ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelected(index) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NyaTermRadioButton(
                    selected = index == selectedIndex,
                    onClick = { onSelected(index) },
                )
                NyaTermText(
                    text = label,
                    modifier = Modifier
                        .weight(1f)
                        .wrapContentWidth(),
                )
            }
        }
    }
}

@Composable
private fun NyaTermRadioButton(
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixRadioButton(
            selected = selected,
            onClick = onClick,
        )
    } else {
        MaterialRadioButton(
            selected = selected,
            onClick = onClick,
        )
    }
}

@Composable
private fun NyaTermEmptyStateContent(
    title: String,
    summary: String,
    icon: ImageVector?,
    centerAligned: Boolean,
    prominent: Boolean,
    modifier: Modifier = Modifier,
) {
    val textModifier = if (centerAligned) Modifier.fillMaxWidth() else Modifier
    val textAlign = if (centerAligned) TextAlign.Center else null

    Column(
        modifier = modifier,
        horizontalAlignment = if (centerAligned) {
            Alignment.CenterHorizontally
        } else {
            Alignment.Start
        },
        verticalArrangement = Arrangement.spacedBy(if (prominent) 12.dp else 8.dp),
    ) {
        icon?.let {
            if (prominent) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            nyaTermTextColor(NyaTermTextTone.ACCENT).copy(alpha = 0.10f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    NyaTermIcon(
                        imageVector = it,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tone = NyaTermTextTone.ACCENT,
                    )
                }
            } else {
                NyaTermIcon(
                    imageVector = it,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tone = NyaTermTextTone.SECONDARY,
                )
            }
        }

        NyaTermText(
            text = title,
            role = NyaTermTextRole.TITLE,
            modifier = textModifier,
            textAlign = textAlign,
        )
        NyaTermText(
            text = summary,
            role = NyaTermTextRole.BODY,
            tone = NyaTermTextTone.SECONDARY,
            modifier = textModifier,
            textAlign = textAlign,
        )
    }
}

@Composable
fun NyaTermPageEmptyState(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NyaTermEmptyStateContent(
            title = title,
            summary = summary,
            icon = icon,
            centerAligned = true,
            prominent = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp)
                .padding(bottom = 16.dp),
        )
        action?.invoke()
        }
    }
}

@Composable
fun NyaTermInlineEmptyState(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    NyaTermCard(
        modifier = modifier,
        tone = NyaTermCardTone.LOWEST,
    ) {
        NyaTermEmptyStateContent(
            title = title,
            summary = summary,
            icon = icon,
            centerAligned = true,
            prominent = false,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
        )
    }
}

@Composable
fun NyaTermEmptyState(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    NyaTermInlineEmptyState(
        title = title,
        summary = summary,
        modifier = modifier,
        icon = icon,
    )
}
