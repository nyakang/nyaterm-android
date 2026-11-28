package com.nyakang.nyaterm.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.QuickCommand
import com.nyakang.nyaterm.core.commands.QuickCommandLibrary
import org.junit.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File

/** Run only in the disposable .transferaudit package. */
@RunWith(AndroidJUnit4::class)
class SettingsUiDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private lateinit var activity: MainActivity

    @Before fun setup() {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        app.getSharedPreferences("nyaterm_appearance", Context.MODE_PRIVATE).edit().clear().putInt("theme_mode", 1).commit()
        app.getSharedPreferences("nyaterm_terminal", Context.MODE_PRIVATE).edit().clear().commit()
        activity = instrumentation.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        compose.waitForIdle()
    }

    @After fun cleanup() {
        if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() }
    }

    @Test fun settingsNavigationAndHeightPersistence() {
        click(R.string.nav_settings)
        capture("settings-home-miuix")
        click(R.string.settings_input)
        compose.onNodeWithText(app.getString(R.string.terminal_key_height_standard)).assertExists()
        click(R.string.terminal_key_height)
        click(R.string.terminal_key_height_comfortable)
        back()
        click(R.string.settings_input)
        compose.onNodeWithText(app.getString(R.string.terminal_key_height_comfortable)).assertExists()
        capture("settings-input-miuix")
        click(R.string.terminal_key_height)
        click(R.string.terminal_key_height_standard)
        back()
        click(R.string.settings_terminal)
        capture("settings-terminal-miuix")
        back()
        click(R.string.security_auth)
        capture("security-miuix")
        assertStatusAreaMatchesPage()
        back()
        click(R.string.nav_agent)
        compose.onNodeWithText(app.getString(R.string.agent_no_session_summary)).assertDoesNotExist()
        capture("agent-miuix")
        click(R.string.nav_settings)
        click(R.string.settings_appearance)
        capture("settings-appearance-miuix")
        click(R.string.interface_style)
        click(R.string.interface_style_material)
        capture("settings-appearance-material")
        back()
        capture("settings-home-material")
        click(R.string.settings_input)
        compose.onNodeWithText(app.getString(R.string.terminal_key_height_standard)).assertExists()
        back()
        click(R.string.security_auth)
        capture("security-material")
        assertStatusAreaMatchesPage()
        back()
        click(R.string.nav_agent)
        compose.onNodeWithContentDescription(app.getString(R.string.agent_history_storage)).assertHasClickAction().performClick()
        compose.onNodeWithText(app.getString(R.string.agent_history_hint)).assertExists()
        click(R.string.close)
        compose.onNodeWithText(app.getString(R.string.agent_no_session_summary)).assertDoesNotExist()
        capture("agent-material")
    }

    @Test fun commandRowsFilterInBothStylesAndThemes() {
        val library = QuickCommandLibrary(listOf(
            QuickCommand.create("Kafka consumer groups", "kafka-consumer-groups --list"),
            QuickCommand.create("Directory tree", "find . -maxdepth 2"),
            QuickCommand.create("A very long command title that must not displace the pin or overflow the screen", "pwd"),
        ))
        data class Scenario(val mode: NyaTermThemeMode, val width: Int, val height: Int, val fontScale: Float, val name: String)
        val scenarios = listOf(
            Scenario(NyaTermThemeMode.LIGHT, 1000, 2000, 1f, "light"),
            Scenario(NyaTermThemeMode.DARK, 1000, 2000, 1f, "dark"),
            Scenario(NyaTermThemeMode.AMOLED, 1000, 2000, 1f, "amoled"),
            Scenario(NyaTermThemeMode.LIGHT, 320, 540, 1.5f, "narrow-large-text"),
            Scenario(NyaTermThemeMode.LIGHT, 640, 320, 1f, "short-viewport"),
        )
        for (style in UiStyle.entries) for (scenario in scenarios) {
            instrumentation.runOnMainSync {
                val workspace = ViewModelProvider(activity)[NyaTermWorkspaceViewModel::class.java]
                activity.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = style, themeMode = scenario.mode)) {
                        SyncSystemBars(scenario.mode != NyaTermThemeMode.LIGHT)
                        val density = LocalDensity.current
                        CompositionLocalProvider(LocalDensity provides Density(density.density, scenario.fontScale)) {
                            // These constrained viewports sit above the real keyboard; do not
                            // subtract its full-screen inset a second time.
                            val viewport = if (scenario.width < 1000) Modifier.consumeWindowInsets(WindowInsets.ime) else Modifier
                            Box(viewport.widthIn(max = scenario.width.dp).heightIn(max = scenario.height.dp)) {
                                QuickCommandsScreen(WindowInsets.systemBars.asPaddingValues(), library, workspace) {}
                            }
                        }
                    }
                }
            }
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("Kafka")
            capture("commands-${style.name.lowercase()}-${scenario.name}-filtered")
            compose.onNodeWithText("Kafka consumer groups").assertIsDisplayed()
            compose.onNodeWithText("Directory tree").assertDoesNotExist()
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("")
            compose.onNodeWithText("Directory tree").assertExists()
            capture("commands-${style.name.lowercase()}-${scenario.name}")
        }
    }

    private fun click(id: Int) {
        val matcher = hasText(app.getString(id))
        try {
            compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: Throwable) {
            capture("settings-failure")
            File(app.getExternalFilesDir(null), "settings-failure.txt").writeText(compose.onRoot().printToString())
            throw error
        }
        compose.onAllNodes(matcher).onLast().performTouchInput { click() }
        compose.waitForIdle()
    }

    private fun back() {
        compose.onNodeWithContentDescription(app.getString(R.string.back)).performClick()
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        Thread.sleep(500)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        File(app.getExternalFilesDir(null), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun assertStatusAreaMatchesPage() {
        Thread.sleep(500)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        // Compare empty left margin in the status bar and the body, outside all text/icons.
        val top = bitmap.getPixel(bitmap.width / 2, 5)
        val body = bitmap.getPixel(2, bitmap.height / 2)
        bitmap.recycle()
        for (shift in listOf(0, 8, 16)) assertTrue("Status area must have the page background", kotlin.math.abs(((top shr shift) and 255) - ((body shr shift) and 255)) < 12)
    }
}
