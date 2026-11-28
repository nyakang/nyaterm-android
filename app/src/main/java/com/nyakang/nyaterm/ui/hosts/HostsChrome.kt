package com.nyakang.nyaterm.ui.hosts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.host.HostProfile
import com.nyakang.nyaterm.ui.components.NyaTermCard
import com.nyakang.nyaterm.ui.components.NyaTermHorizontalDivider
import com.nyakang.nyaterm.ui.components.NyaTermIcon
import com.nyakang.nyaterm.ui.components.NyaTermListItem
import com.nyakang.nyaterm.ui.components.NyaTermPageHeader
import com.nyakang.nyaterm.ui.components.NyaTermSearchField
import com.nyakang.nyaterm.ui.components.NyaTermText
import com.nyakang.nyaterm.ui.components.NyaTermTextRole
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import kotlin.math.roundToInt

@Composable
internal fun HostsQuickActionsFab(
    onQuickConnect: () -> Unit,
    onAddHost: () -> Unit,
    onOpenSecurity: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val menuOffset = with(LocalDensity.current) { 68.dp.roundToPx() }

    Box {
        Box(
            modifier = Modifier
                .size(58.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .clickable { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = stringResource(R.string.hosts_add),
                modifier = Modifier.size(30.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.BottomEnd,
                offset = IntOffset(0, -menuOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(220.dp)) {
                    NyaTermListItem(title = stringResource(R.string.quick_connect), onClick = {
                        expanded = false
                        onQuickConnect()
                    })
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_add),
                        icon = Icons.Outlined.Add,
                        onClick = {
                            expanded = false
                            onAddHost()
                        },
                    )
                    NyaTermListItem(
                        title = stringResource(R.string.security_auth),
                        icon = Icons.Outlined.Security,
                        onClick = {
                            expanded = false
                            onOpenSecurity()
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun HostsHeader(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    compact: Boolean,
    onSearchFromCompactHeader: () -> Unit,
    onImportNya: () -> Unit,
    onExport: () -> Unit,
    hasHosts: Boolean,
    onClearHosts: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        NyaTermPageHeader(title = stringResource(R.string.app_name)) {
            AnimatedVisibility(
                visible = compact,
                enter = fadeIn() + scaleIn(initialScale = 0f),
                exit = fadeOut() + scaleOut(targetScale = 0f),
            ) {
                HeaderIconButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = stringResource(R.string.hosts_search_hint),
                    onClick = onSearchFromCompactHeader,
                )
            }

            HostsOverflowMenu(
                onImportNya = onImportNya,
                onExport = onExport,
                hasHosts = hasHosts,
                onClearHosts = onClearHosts,
            )
        }

        AnimatedVisibility(visible = !compact || searchQuery.isNotBlank()) {
            NyaTermSearchField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = stringResource(R.string.hosts_search_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp),
            )
        }
    }
}

@Composable
internal fun HostCategoryTabs(
    hosts: List<HostProfile>,
    categories: List<String>,
    selected: String?,
    onSelected: (String?) -> Unit,
    onManageCategories: (String?) -> Unit,
) {
    val categoryCounts = remember(hosts) {
        hosts.groupingBy(HostProfile::category).eachCount()
    }
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val railBaseColor = if (isLightTheme) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val containerColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.012f else 0.065f)
        .compositeOver(railBaseColor)
    val selectedColor = MaterialTheme.colorScheme.primary
        .copy(alpha = if (isLightTheme) 0.105f else 0.16f)
        .compositeOver(containerColor)
    val railBorderColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = if (isLightTheme) 0.055f else 0f,
    )
    val unselectedCountColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
    val selectedCountColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
    val selectedCountTextColor = MaterialTheme.colorScheme.onPrimary
    val unselectedCountTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
    val railShape = RoundedCornerShape(21.dp)
    val itemShape = RoundedCornerShape(17.dp)
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val tabBounds = remember(categories) {
        mutableStateMapOf<String?, Pair<Int, Int>>()
    }
    val selectedBounds = tabBounds[selected]
    val indicatorX by animateFloatAsState(
        targetValue = selectedBounds?.first?.toFloat() ?: 0f,
        animationSpec = tween(durationMillis = 220),
        label = "hostCategoryIndicatorX",
    )
    val indicatorWidthPx by animateFloatAsState(
        targetValue = selectedBounds?.second?.toFloat() ?: 0f,
        animationSpec = tween(durationMillis = 220),
        label = "hostCategoryIndicatorWidth",
    )
    val indicatorWidth = with(density) { indicatorWidthPx.toDp() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .shadow(if (isLightTheme) 1.dp else 2.dp, railShape, clip = false)
            .clip(railShape)
            .background(containerColor, railShape)
            .border(1.dp, railBorderColor, railShape),
    ) {
        Box(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(4.dp),
        ) {
            if (selectedBounds != null && indicatorWidthPx > 0f) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = indicatorX
                        }
                        .width(indicatorWidth)
                        .height(34.dp)
                        .background(selectedColor, itemShape),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                (listOf<String?>(null) + categories).forEach { category ->
                    val count = if (category == null) hosts.size else categoryCounts[category] ?: 0
                    val isSelected = category == selected
                    val label = category ?: stringResource(R.string.hosts_filter_all)
                    val interactionSource = remember(category) { MutableInteractionSource() }
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        },
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryLabel",
                    )
                    val countBackgroundColor by animateColorAsState(
                        targetValue = if (isSelected) selectedCountColor else unselectedCountColor,
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryCountBackground",
                    )
                    val countTextColor by animateColorAsState(
                        targetValue = if (isSelected) selectedCountTextColor else unselectedCountTextColor,
                        animationSpec = tween(durationMillis = 180),
                        label = "hostCategoryCountText",
                    )

                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .onGloballyPositioned { coordinates ->
                                tabBounds[category] = Pair(
                                    coordinates.positionInParent().x.roundToInt(),
                                    coordinates.size.width,
                                )
                            }
                            .clip(itemShape)
                            .combinedClickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelected(category) },
                                onLongClick = { onManageCategories(category) },
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        NyaTermText(
                            text = label,
                            role = NyaTermTextRole.BODY_SMALL,
                            tone = NyaTermTextTone.SECONDARY,
                            color = labelColor,
                            maxLines = 1,
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        countBackgroundColor,
                                        CircleShape,
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                NyaTermText(
                                    text = count.toString(),
                                    role = NyaTermTextRole.CAPTION,
                                    tone = NyaTermTextTone.SECONDARY,
                                    color = countTextColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        NyaTermIcon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
private fun HostsOverflowMenu(
    onImportNya: () -> Unit,
    onExport: () -> Unit,
    hasHosts: Boolean,
    onClearHosts: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val yOffset = with(LocalDensity.current) { 48.dp.roundToPx() }

    Box {
        HeaderIconButton(
            icon = Icons.Outlined.MoreVert,
            contentDescription = stringResource(R.string.hosts_more_actions),
            onClick = { expanded = true },
        )
        if (expanded) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, yOffset),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                NyaTermCard(modifier = Modifier.width(220.dp)) {
                    NyaTermListItem(title = stringResource(R.string.backup_export), onClick = { expanded = false; onExport() })
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_import_nya),
                        icon = Icons.Outlined.FileOpen,
                        onClick = {
                            expanded = false
                            onImportNya()
                        },
                    )
                    NyaTermHorizontalDivider()
                    NyaTermListItem(
                        title = stringResource(R.string.hosts_clear),
                        icon = Icons.Outlined.DeleteOutline,
                        enabled = hasHosts,
                        onClick = {
                            expanded = false
                            onClearHosts()
                        },
                    )
                }
            }
        }
    }
}
