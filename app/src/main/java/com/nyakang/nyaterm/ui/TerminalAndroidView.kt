package com.nyakang.nyaterm.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.nyakang.nyaterm.core.terminal.TerminalSession

@Composable
internal fun NyaTermTerminalView(
    controller: TerminalSession,
    textSize: Int,
    fontFamily: TerminalFontFamily,
    palette: NyaTerminalPalette,
    onTextSizeChange: (Int) -> Unit = {},
    onScrolledAwayFromBottomChanged: (Boolean) -> Unit = {},
    scrollToBottomRequest: Int = 0,
    modifier: Modifier = Modifier,
    ctrlModifierActive: Boolean = false,
    altModifierActive: Boolean = false,
    onSoftModifierConsumed: () -> Unit = {},
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            NyaRemoteTerminalView(context).apply {
                setOnTextSizeChange(onTextSizeChange)
                setOnScrolledAwayFromBottomChanged(onScrolledAwayFromBottomChanged)
                setTerminalFontFamily(fontFamily)
                attach(controller)
                setTerminalTextSize(textSize)
                setTerminalPalette(palette)
                setSoftModifiers(
                    ctrlActive = ctrlModifierActive,
                    altActive = altModifierActive,
                    onConsumed = onSoftModifierConsumed,
                )
                requestScrollToBottom(scrollToBottomRequest)
            }
        },
        update = { view ->
            view.setOnTextSizeChange(onTextSizeChange)
            view.setOnScrolledAwayFromBottomChanged(onScrolledAwayFromBottomChanged)
            view.setTerminalFontFamily(fontFamily)
            view.attach(controller)
            view.setTerminalTextSize(textSize)
            view.setTerminalPalette(palette)
            view.requestScrollToBottom(scrollToBottomRequest)
            view.setSoftModifiers(
                ctrlActive = ctrlModifierActive,
                altActive = altModifierActive,
                onConsumed = onSoftModifierConsumed,
            )
            controller.refreshView()
        },
    )
}
