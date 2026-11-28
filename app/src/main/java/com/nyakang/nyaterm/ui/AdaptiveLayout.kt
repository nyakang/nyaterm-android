package com.nyakang.nyaterm.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.LargeTopAppBar as MaterialLargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar as MaterialNavigationBar
import androidx.compose.material3.NavigationBarItem as MaterialNavigationBarItem
import androidx.compose.material3.Scaffold as MaterialScaffold
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TopAppBarDefaults as MaterialTopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.floating.FloatingBottomBar
import com.nyakang.nyaterm.ui.floating.FloatingBottomBarItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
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
        val enableLiquidGlass =
            floatingBottomBar &&
                enableFloatingBottomBarBlur &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                isRuntimeShaderSupported()
        val glassSurfaceColor = MiuixTheme.colorScheme.surface
        val glassBackdrop = rememberLayerBackdrop {
            drawRect(glassSurfaceColor)
            drawContent()
        }
        val barColor =
            if (blurBackdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface
        val scaffoldModifier =
            if (showTopBar) {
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
                        val bottomPadding =
                            WindowInsets.navigationBars
                                .asPaddingValues()
                                .calculateBottomPadding()
                                .let { inset -> if (inset != 0.dp) inset + 8.dp else 28.dp }
                        FloatingBottomBar(
                            modifier =
                                Modifier.pointerInput(Unit) {
                                        detectTapGestures {}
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
                                    modifier =
                                        Modifier.defaultMinSize(
                                            minWidth =
                                                if (navigationItems.size >= 5) 64.dp else 76.dp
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
                            MiuixNavigationBar(color = barColor) {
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
                        modifier =
                            Modifier.fillMaxSize()
                                .then(
                                    if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop)
                                    else Modifier
                                )
                    ) {
                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .then(
                                        if (enableLiquidGlass) Modifier.layerBackdrop(glassBackdrop)
                                        else Modifier
                                    )
                        ) {
                            content(padding)
                        }
                    }
                }
            },
        )
    } else {
        val scrollBehavior = MaterialTopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val scaffoldModifier =
            if (showTopBar) {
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
                    val modifier =
                        if (floatingBottomBar) {
                            Modifier.padding(start = 28.dp, end = 28.dp, bottom = 12.dp)
                                .shadow(8.dp, RoundedCornerShape(32.dp))
                                .clip(RoundedCornerShape(32.dp))
                        } else {
                            Modifier
                        }
                    MaterialNavigationBar(
                        modifier = modifier,
                        containerColor =
                            if (floatingBottomBar) {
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
        modifier = modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let {
            Box(
                modifier =
                    Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(onClick = it),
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
    val blurBackdrop =
        if (LocalUiStyle.current == UiStyle.MIUIX) {
            rememberNyaTermBlurBackdrop(LocalNyaTermBlurEnabled.current)
        } else {
            null
        }
    val backgroundColor =
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> MiuixTheme.colorScheme.surface
            UiStyle.MATERIAL -> MaterialTheme.colorScheme.surface
        }
    val headerModifier =
        Modifier.fillMaxWidth()
            .then(
                if (blurBackdrop == null) {
                    Modifier.background(backgroundColor)
                } else {
                    Modifier
                }
            )

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(backgroundColor)
                .padding(top = padding.calculateTopPadding())
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .then(
                        if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier
                    )
        ) {
            content(
                PaddingValues(
                    top = headerHeight,
                    bottom = padding.calculateBottomPadding(),
                )
            )
        }
        NyaTermBlurredBar(
            backdrop = blurBackdrop,
            modifier = headerModifier,
            content = header,
        )
    }
}
