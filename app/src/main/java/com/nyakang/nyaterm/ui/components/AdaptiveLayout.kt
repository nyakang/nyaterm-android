package com.nyakang.nyaterm.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.floating.FloatingBottomBar
import com.nyakang.nyaterm.ui.floating.FloatingBottomBarItem
import com.nyakang.nyaterm.ui.theme.LocalUiStyle
import com.nyakang.nyaterm.ui.theme.UiStyle
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class NyaTermNavigationItem(
    val label: String,
    val icon: ImageVector,
    val badgeDescription: String? = null,
)

@Composable
private fun NavigationDot(description: String, modifier: Modifier = Modifier) {
    Box(
        modifier.size(6.dp)
            .background(nyaTermTextColor(NyaTermTextTone.ACCENT).copy(alpha = 0.76f), CircleShape)
            .semantics { stateDescription = description },
    )
}

@Composable
internal fun NavigationIcon(item: NyaTermNavigationItem, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Box(modifier) {
        icon()
        item.badgeDescription?.let { NavigationDot(it, Modifier.align(Alignment.TopEnd)) }
    }
}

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
    enableBlur: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = with(LocalDensity.current) { constraints.maxWidth.toDp() }
        val mode = if (showBottomBar) navigationMode(width) else NavigationMode.Bottom
        Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            if (mode != NavigationMode.Bottom) {
                NyaTermRail(mode, navigationItems, selectedIndex, onSelectedIndexChange)
            }
            ShellContent(
                title, navigationItems, selectedIndex, onSelectedIndexChange, showTopBar,
                showBottomBar && mode == NavigationMode.Bottom,
                floatingBottomBar && mode == NavigationMode.Bottom,
                enableFloatingBottomBarBlur, enableBlur, content,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShellContent(
    title: String,
    navigationItems: List<NyaTermNavigationItem>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    showTopBar: Boolean,
    showBottomBar: Boolean,
    floatingBottomBar: Boolean,
    enableFloatingBottomBarBlur: Boolean,
    enableBlur: Boolean,
    content: @Composable (PaddingValues) -> Unit,
) {
    val barMargin = if (navigationItems.size > 5) 10.dp else 28.dp
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        val scrollBehavior = MiuixScrollBehavior()
        val blurBackdrop = rememberNyaTermBlurBackdrop(enableBlur)
        val enableLiquidGlass =
            floatingBottomBar &&
                enableFloatingBottomBarBlur &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                isRuntimeShaderSupported()
        val activeBackdrop = if (enableLiquidGlass && blurBackdrop == null) {
            rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
        } else {
            blurBackdrop
        }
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
                    GlassTopAppBar(
                        title = title,
                        backdrop = blurBackdrop,
                        progressiveBlur = blurBackdrop != null,
                        scrollBehavior = scrollBehavior,
                    )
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
                                        start = barMargin,
                                        end = barMargin,
                                        bottom = bottomPadding,
                                    ),
                            selectedIndex = selectedIndex,
                            onSelected = onSelectedIndexChange,
                            backdrop = activeBackdrop ?: rememberLayerBackdrop(),
                            tabsCount = navigationItems.size,
                            isBlurEnabled = enableLiquidGlass,
                        ) { activateTab ->
                            navigationItems.forEachIndexed { index, item ->
                                FloatingBottomBarItem(
                                    selected = selectedIndex == index,
                                    onClick = { activateTab(index) },
                                ) {
                                    NavigationIcon(item) {
                                        MiuixIcon(imageVector = item.icon, contentDescription = item.label)
                                    }
                                    MiuixText(
                                        text = item.label,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = if (navigationItems.size > 5) 8.dp else 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassNavigationBar(
                                modifier = Modifier.widthIn(max = 400.dp),
                                items = navigationItems.map { item ->
                                    GlassNavigationItem(
                                        icon = item.icon,
                                        label = item.label,
                                        badge = item.badgeDescription?.let { description ->
                                            @Composable { NavigationDot(description) }
                                        },
                                    )
                                },
                                selectedIndex = selectedIndex,
                                onSelect = onSelectedIndexChange,
                                backdrop = blurBackdrop,
                            )
                        }
                    }
                }
            },
            content = { padding ->
                CompositionLocalProvider(
                    LocalNyaTermBlurEnabled provides (blurBackdrop != null),
                    LocalGlassBackdrop provides blurBackdrop,
                ) {
                    MenuHost {
                        Box(
                            Modifier.fillMaxSize().then(
                                if (activeBackdrop != null) Modifier.layerBackdrop(activeBackdrop) else Modifier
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
                            Modifier.padding(start = barMargin, end = barMargin, bottom = 12.dp)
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
                                    NavigationIcon(item) {
                                        MaterialIcon(imageVector = item.icon, contentDescription = item.label)
                                    }
                                },
                                label = {
                                    MaterialText(
                                        item.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp,
                                    )
                                },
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
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let {
            NyaTermIconButton(onClick = it, modifier = Modifier.padding(end = 8.dp)) {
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
            overflow = TextOverflow.Ellipsis,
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
    val density = LocalDensity.current
    // Keep scrollable content behind the app bar, but outside the system navigation buttons.
    val systemBottom = minOf(
        padding.calculateBottomPadding(),
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    var measuredHeight by remember(headerHeight, density) { mutableStateOf(headerHeight) }
    val headerModifier =
        Modifier.fillMaxWidth()
            .onSizeChanged { measuredHeight = with(density) { it.height.toDp() } }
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
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(top = padding.calculateTopPadding(), bottom = systemBottom)
                .consumeWindowInsets(PaddingValues(bottom = systemBottom))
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
                    top = measuredHeight,
                    bottom = padding.calculateBottomPadding() - systemBottom,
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
