package com.nyakang.nyaterm.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun NyaTermEmptyStateContent(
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
        horizontalAlignment =
            if (centerAligned) {
                Alignment.CenterHorizontally
            } else {
                Alignment.Start
            },
        verticalArrangement = Arrangement.spacedBy(if (prominent) 12.dp else 8.dp),
    ) {
        icon?.let {
            if (prominent) {
                Box(
                    modifier =
                        Modifier.size(64.dp)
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
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NyaTermEmptyStateContent(
                title = title,
                summary = summary,
                icon = icon,
                centerAligned = true,
                prominent = true,
                modifier =
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 16.dp),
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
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
