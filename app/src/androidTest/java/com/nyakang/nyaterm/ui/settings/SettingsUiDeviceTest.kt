package com.nyakang.nyaterm.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.commands.QuickCommand
import com.nyakang.nyaterm.core.commands.QuickCommandLibrary
import com.nyakang.nyaterm.core.update.AppRelease
import com.nyakang.nyaterm.core.update.UpdateHistory
import com.nyakang.nyaterm.core.update.UpdateUiState
import com.nyakang.nyaterm.ui.NyaTermApp
import com.nyakang.nyaterm.ui.commands.QuickCommandsScreen
import com.nyakang.nyaterm.core.files.RemoteFileCapabilities
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.core.files.RemotePath
import com.nyakang.nyaterm.ui.components.*
import com.nyakang.nyaterm.core.files.DirectorySort
import com.nyakang.nyaterm.ui.files.FilesEntryActionDialog
import com.nyakang.nyaterm.ui.files.FilesPathBar
import com.nyakang.nyaterm.ui.files.FilesSortMenu
import com.nyakang.nyaterm.ui.hosts.HostsHeader
import com.nyakang.nyaterm.ui.hosts.HostsQuickActionsFab
import com.nyakang.nyaterm.ui.terminal.DEFAULT_TERMINAL_TEXT_SIZE
import com.nyakang.nyaterm.ui.terminal.TerminalPreferencesScreen
import com.nyakang.nyaterm.ui.terminal.TerminalSettingsState
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.AppearanceSettingsState
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.NyaTermThemeMode
import com.nyakang.nyaterm.ui.theme.SyncSystemBars
import com.nyakang.nyaterm.ui.theme.UiStyle
import com.nyakang.nyaterm.ui.workspace.NyaTermWorkspaceViewModel
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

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
        startWithUpdates(UpdateHistory(automatic = false))
    }

    private fun startWithUpdates(history: UpdateHistory) {
        if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() }
        app.getSharedPreferences("nyaterm_update", Context.MODE_PRIVATE).edit()
            .putString("history", Json.encodeToString(history)).commit()
        activity = instrumentation.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        compose.waitForIdle()
    }

    @After fun cleanup() {
        if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() }
    }

    @Test fun updateBadgeClearsOnlyOnDetailAndKeepsVersionInSettings() {
        val notes = """
            Manage SSH tunnels across hosts from one screen.

            ### Added
            - Start, stop, retry and edit saved SSH forwards.
            - Tap Properties in the file actions dialog to copy the full remote path.
        """.trimIndent()
        val release = AppRelease("1.2.3", notes, 18000000)
        val now = System.currentTimeMillis()
        startWithUpdates(UpdateHistory(lastAttempt = now, lastSuccess = now, available = release))
        val available = app.getString(R.string.update_available, release.version)
        val dot = hasStateDescription(available)
        compose.waitUntil(5000) { compose.onAllNodes(dot, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(dot, useUnmergedTree = true).onFirst().assertIsDisplayed()
        click(R.string.nav_settings)
        compose.onNodeWithText(available).performScrollTo().assertIsDisplayed()
        compose.onAllNodes(dot, useUnmergedTree = true).onFirst().assertIsDisplayed()
        capture("update-settings")
        compose.onNodeWithText(available).performClick()
        compose.onNodeWithText(app.getString(R.string.update_page)).assertIsDisplayed()
        capture("update-detail")
        compose.onNodeWithContentDescription(app.getString(R.string.update_expand)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(app.getString(R.string.update_collapse)).assertExists()
        back()
        compose.onAllNodes(dot, useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText(available).assertExists()
    }

    @Test fun updateDownloadsUseTheMatchingApkOrReleasePageAndOfferCopyOnFailure() {
        val release = AppRelease("1.2.3", apkBytes = 18000000)
        var state by mutableStateOf(UpdateUiState(UpdateHistory(available = release)))
        var opened: String? = null
        instrumentation.runOnMainSync {
            activity.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MATERIAL, themeMode = NyaTermThemeMode.DARK)) {
                    AppUpdateScreen(PaddingValues(), state, {}, {}, {}, openLink = { _, link ->
                        opened = link
                        false
                    })
                }
            }
        }
        val size = android.text.format.Formatter.formatShortFileSize(app, release.apkBytes!!)
        compose.onNodeWithText(app.getString(R.string.update_download, size)).performClick()
        compose.onNodeWithText(app.getString(R.string.update_copy)).assertExists()
        compose.runOnIdle {
            assertEquals(release.apkUrl, opened)
            state = UpdateUiState(UpdateHistory(available = release.copy(apkBytes = null)))
        }
        compose.onNodeWithText(app.getString(R.string.update_page)).performClick()
        compose.runOnIdle {
            assertEquals(release.pageUrl, opened)
            state = UpdateUiState(UpdateHistory(lastSuccess = 1000))
        }
        compose.onNodeWithText(app.getString(R.string.update_latest)).assertIsDisplayed()
        compose.runOnIdle { state = UpdateUiState(failed = true) }
        compose.onNodeWithText(app.getString(R.string.update_failed)).performScrollTo().assertIsDisplayed()
    }

    @Test fun narrowFileBarSupportsSortingAndPathEditingInBothStyles() {
        for (style in UiStyle.entries) {
            var sort by mutableStateOf(DirectorySort.NAME)
            var path by mutableStateOf("/example/very-long-directory-name/another-folder")
            instrumentation.runOnMainSync {
                activity.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                        Box(Modifier.width(320.dp).statusBarsPadding()) {
                            FilesPathBar(path, true, {}, { path = it }) {
                                FilesSortMenu(sort) { sort = it }
                            }
                        }
                    }
                }
            }
            compose.onNodeWithContentDescription(app.getString(R.string.files_sort_by), substring = true)
                .assertIsDisplayed().performClick()
            compose.onNodeWithText(app.getString(R.string.files_sort_size)).performClick()
            compose.runOnIdle { assertEquals(DirectorySort.SIZE, sort) }
            compose.onNodeWithText(path).performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("/var/log")
            compose.onNodeWithContentDescription(app.getString(R.string.files_go_to)).performClick()
            compose.onNodeWithText("/var/log").assertIsDisplayed()
        }
    }

    @Test fun propertiesCopyTheFullEntryPathInBothThemes() {
        for (style in UiStyle.entries) {
            val path = RemotePath("/var/log/远程 目录/link.log")
            val entry = RemoteFileEntry(path.name, path, false, true, 1024, 0, 420)
            var copied: String? = null
            instrumentation.runOnMainSync {
                activity.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                        NyaTermAppShell("", emptyList(), 0, {}, showTopBar = false, showBottomBar = false) {
                            FilesEntryActionDialog(
                                entry, {}, "", {}, true, RemoteFileCapabilities(), { _, _ -> },
                                {}, {}, {}, {}, onCopyPath = { copied = it },
                            )
                        }
                    }
                }
            }
            val properties = hasText(app.getString(R.string.files_properties)) and hasClickAction()
            compose.waitUntil(5000) { compose.onAllNodes(properties).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(properties).performClick()
            compose.runOnIdle { assertEquals(path.value, copied) }
        }
    }

    @Test fun tunnelsFromEmptySessionsAndHostMenuSurviveResizing() {
        var width by mutableIntStateOf(390)
        instrumentation.runOnMainSync {
            activity.setContent {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = constraints.maxWidth.toFloat() / width
                    CompositionLocalProvider(LocalDensity provides Density(density)) {
                        NyaTermApp()
                    }
                }
            }
        }
        val tunnels = app.getString(R.string.nav_tunnels)
        val newTunnel = app.getString(R.string.tunnel_new)
        val more = app.getString(R.string.hosts_more_actions)
        compose.onNodeWithText(tunnels).assertDoesNotExist()
        compose.onNodeWithContentDescription(more).performClick()
        click(R.string.nav_tunnels)
        compose.onNodeWithContentDescription(newTunnel).assertIsDisplayed()
        back()
        compose.onNodeWithContentDescription(more).assertIsDisplayed()

        click(R.string.nav_sessions)
        compose.onNodeWithText(app.getString(R.string.no_sessions)).assertIsDisplayed()
        compose.onNode(hasStateDescription(app.getString(R.string.tunnel_running_count, 0))).assertHasClickAction()
        capture("sessions-tunnels")
        click(R.string.nav_tunnels)
        compose.runOnIdle { width = 700 }
        compose.onNodeWithContentDescription(tunnels).assertIsDisplayed()
        compose.onNodeWithContentDescription(newTunnel).assertIsDisplayed()
        compose.onNodeWithContentDescription(app.getString(R.string.back)).assertDoesNotExist()
        capture("tunnels-rail")
        compose.runOnIdle { width = 390 }
        compose.onNodeWithContentDescription(newTunnel).assertIsDisplayed()
        back()
        compose.onNodeWithText(app.getString(R.string.no_sessions)).assertIsDisplayed()
        click(R.string.nav_tunnels)
        instrumentation.runOnMainSync { activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(app.getString(R.string.no_sessions)).assertIsDisplayed()
    }

    @Test fun settingsNavigationAndHeightPersistence() {
        click(R.string.nav_sessions)
        click(R.string.nav_tunnels)
        compose.onNodeWithContentDescription(app.getString(R.string.tunnel_new)).assertExists()
        capture("tunnels-miuix")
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
        click(R.string.terminal_extra_keys)
        click(R.string.terminal_key_height)
        compose.onNodeWithText(app.getString(R.string.terminal_key_height_comfortable)).assertDoesNotExist()
        click(R.string.terminal_extra_keys)
        back()
        click(R.string.settings_terminal)
        capture("settings-terminal-miuix")
        click(R.string.terminal_font_size)
        compose.onNodeWithText("8").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.close)).assertDoesNotExist()
        capture("settings-font-size-menu-miuix")
        dismissMenuWithBack()
        compose.onNodeWithText("8").assertDoesNotExist()
        back()
        click(R.string.security_auth)
        capture("security-miuix")
        assertStatusAreaMatchesPage()
        back()
        click(R.string.nav_agent)
        compose.onNodeWithContentDescription(app.getString(R.string.agent_settings_title)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.agent_protocol)).performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.agent_protocol_legacy)).assertIsDisplayed()
        capture("settings-agent-protocol-menu-miuix")
        dismissMenuWithBack()
        back()
        click(R.string.nav_agent)
        compose.onNodeWithText(app.getString(R.string.agent_no_session_summary)).assertDoesNotExist()
        capture("agent-miuix")
        click(R.string.nav_settings)
        click(R.string.settings_appearance)
        capture("settings-appearance-miuix")
        click(R.string.theme)
        compose.onNodeWithText(app.getString(R.string.theme_dark)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.close)).assertDoesNotExist()
        capture("settings-theme-menu-light")
        dismissMenuWithBack()
        compose.onNodeWithText(app.getString(R.string.theme_dark)).assertDoesNotExist()
        click(R.string.theme)
        // Touch the left margin, outside the menu, to dismiss without changing the theme.
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(8f, height / 2f)) }
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.theme_dark)).assertDoesNotExist()
        click(R.string.theme)
        click(R.string.theme_dark)
        compose.onNodeWithText(app.getString(R.string.theme_light)).assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.theme_dark)).assertExists()
        click(R.string.theme)
        capture("settings-theme-menu-dark")
        click(R.string.theme_light)
        compose.onNodeWithText(app.getString(R.string.theme_dark)).assertDoesNotExist()
        click(R.string.interface_style)
        capture("settings-interface-style-menu-miuix")
        click(R.string.interface_style_material)
        capture("settings-appearance-material")
        click(R.string.theme)
        compose.onNodeWithText(app.getString(R.string.close)).assertIsDisplayed()
        click(R.string.close)
        back()
        capture("settings-home-material")
        click(R.string.settings_input)
        compose.onNodeWithText(app.getString(R.string.terminal_key_height_standard)).assertExists()
        back()
        click(R.string.security_auth)
        capture("security-material")
        assertStatusAreaMatchesPage()
        back()
        click(R.string.nav_sessions)
        click(R.string.nav_tunnels)
        compose.onNodeWithContentDescription(app.getString(R.string.tunnel_new)).assertExists()
        capture("tunnels-material")
        click(R.string.nav_agent)
        compose.onNodeWithContentDescription(app.getString(R.string.agent_history_storage)).assertHasClickAction().performClick()
        compose.onNodeWithText(app.getString(R.string.agent_history_hint)).assertExists()
        click(R.string.close)
        compose.onNodeWithText(app.getString(R.string.agent_no_session_summary)).assertDoesNotExist()
        capture("agent-material")
    }

    @Test fun longChoiceMenusFitSmallViewports() {
        data class Scenario(val width: Int, val height: Int, val fontScale: Float, val name: String)
        for (scenario in listOf(
            Scenario(320, 540, 1.5f, "narrow-large-text"),
            Scenario(640, 320, 1f, "short-viewport"),
        )) {
            instrumentation.runOnMainSync {
                val settings = TerminalSettingsState(app.getSharedPreferences("nyaterm_terminal", Context.MODE_PRIVATE))
                settings.setTextSize(DEFAULT_TERMINAL_TEXT_SIZE)
                activity.setContent {
                    NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX, themeMode = NyaTermThemeMode.LIGHT)) {
                        val density = LocalDensity.current
                        val windowInfo = LocalWindowInfo.current
                        val windowSize = with(density) {
                            IntSize(
                                minOf(scenario.width.dp.roundToPx(), windowInfo.containerSize.width),
                                minOf(scenario.height.dp.roundToPx(), windowInfo.containerSize.height),
                            )
                        }
                        // Popup placement uses window bounds, so simulate a smaller window
                        // as well as constraining the page's layout.
                        val smallWindow = remember(windowInfo, windowSize) {
                            object : WindowInfo by windowInfo {
                                override val containerSize = windowSize
                            }
                        }
                        CompositionLocalProvider(
                            LocalDensity provides Density(density.density, scenario.fontScale),
                            LocalWindowInfo provides smallWindow,
                        ) {
                            Box(Modifier.widthIn(max = scenario.width.dp).heightIn(max = scenario.height.dp).testTag("viewport")) {
                                TerminalPreferencesScreen(PaddingValues(0.dp), settings) {}
                            }
                        }
                    }
                }
            }
            compose.onNodeWithText(app.getString(R.string.terminal_font_size)).performScrollTo().performClick()
            compose.onNodeWithText("32").performScrollTo().assertIsDisplayed()
            val viewport = compose.onNodeWithTag("viewport").fetchSemanticsNode().boundsInRoot
            val lastOption = compose.onNodeWithText("32").fetchSemanticsNode().boundsInRoot
            assertTrue("Menu option must fit inside the viewport", viewport.contains(lastOption.topLeft) && viewport.contains(lastOption.bottomRight))
            capture("settings-font-size-menu-${scenario.name}")
            compose.onNodeWithText("32").performClick()
            compose.onNodeWithText("30").assertDoesNotExist()
            // The larger preview can push the setting below a short viewport.
            compose.onNodeWithText("32").performScrollTo().assertIsDisplayed()
        }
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
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("no-matches")
            compose.onNodeWithText(app.getString(R.string.qc_no_matches)).assertExists()
            compose.onNodeWithContentDescription(app.getString(R.string.qc_new)).assertIsDisplayed()
            compose.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("")
            compose.onNodeWithText("Directory tree").assertExists()
            capture("commands-${style.name.lowercase()}-${scenario.name}")
        }
    }

    @Test fun appearanceRetainsExplicitBlurChoice() {
        val prefs = app.getSharedPreferences("nyaterm_appearance", Context.MODE_PRIVATE)
        val settings = AppearanceSettingsState(prefs)
        assertTrue(settings.value.enableBlur)
        settings.setEnableBlur(false)
        assertFalse(AppearanceSettingsState(prefs).value.enableBlur)
    }

    @Test fun searchAndNavigationAdaptToWidthInBothStyles() {
        var style by mutableStateOf(UiStyle.MIUIX)
        var width by mutableIntStateOf(390)
        var selected by mutableIntStateOf(0)
        var floating by mutableStateOf(false)
        val badge = hasStateDescription("Update available")
        var query by mutableStateOf("")
        instrumentation.runOnMainSync {
            activity.setContent {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val density = constraints.maxWidth.toFloat() / width
                    NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                        CompositionLocalProvider(LocalDensity provides Density(density)) {
                            NyaTermAppShell(
                                title = "NyaTerm",
                                navigationItems = List(6) {
                                    NyaTermNavigationItem("Tab $it", Icons.Outlined.Folder, if (it == 5) "Update available" else null)
                                },
                                floatingBottomBar = floating,
                                selectedIndex = selected,
                                onSelectedIndexChange = { selected = it },
                                showTopBar = false,
                                enableBlur = true,
                            ) { padding ->
                                Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                                    NyaTermSearchField(query, { query = it }, "Search", Modifier.fillMaxWidth())
                                    NyaTermText("Page $selected")
                                }
                            }
                        }
                    }
                }
            }
        }
        for (family in UiStyle.entries) {
            compose.runOnIdle { style = family; width = 390; selected = 0 }
            compose.onNode(hasSetTextAction()).performTextInput("nyaterm")
            compose.waitUntil(5000) { query == "nyaterm" }
            compose.onNodeWithContentDescription(app.getString(R.string.search_clear_query)).performClick()
            compose.waitUntil(5000) { query.isEmpty() }
            compose.runOnIdle { query = "external" }
            compose.onNodeWithText("external").assertExists()
            compose.runOnIdle { query = "" }
            compose.onNode(hasText("Tab 2") or hasContentDescription("Tab 2")).performClick()
            compose.onNodeWithText("Page 2").assertExists()
            capture("shell-$family-phone")
            compose.onAllNodes(badge, useUnmergedTree = true).onFirst().assertIsDisplayed()
            compose.runOnIdle { floating = true }
            compose.onAllNodes(badge, useUnmergedTree = true).onFirst().assertIsDisplayed()
            compose.runOnIdle { floating = false; width = 700 }
            compose.onAllNodes(badge, useUnmergedTree = true).onFirst().assertIsDisplayed()
            compose.onNodeWithContentDescription(app.getString(R.string.nav_expand)).assertDoesNotExist()
            compose.onNode(hasText("Tab 1") or hasContentDescription("Tab 1")).performClick()
            compose.waitForIdle()
            capture("shell-$family-compact")
            compose.runOnIdle { width = 900 }
            compose.onNodeWithContentDescription(app.getString(R.string.nav_expand)).performClick()
            compose.onNodeWithText("Page 1").assertExists()
            compose.onNodeWithContentDescription(app.getString(R.string.nav_collapse)).assertExists()
            compose.onAllNodes(badge, useUnmergedTree = true).onFirst().assertIsDisplayed()
            capture("shell-$family-wide")
        }
    }

    @Test fun hostMenusCoverListAndDismissInDarkMode() {
        var action = ""
        instrumentation.runOnMainSync {
            activity.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = UiStyle.MIUIX, themeMode = NyaTermThemeMode.DARK)) {
                    MenuHost {
                        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding()) {
                            HostsHeader("", {}, false, {}, {}, { action = "export" }, true, {}, {})
                            repeat(24) { NyaTermText("Sample host $it     example.com     test connection", Modifier.padding(12.dp)) }
                        }
                        Box(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp), contentAlignment = Alignment.BottomEnd) {
                            HostsQuickActionsFab({ action = "connect" }, {}, {})
                        }
                    }
                }
            }
        }
        fun open(id: Int) = compose.onNodeWithContentDescription(app.getString(id)).performClick()
        open(R.string.hosts_more_actions)
        capture("hosts-overflow")
        click(R.string.backup_export)
        compose.runOnIdle { assertEquals("export", action) }
        open(R.string.hosts_add)
        capture("hosts-quick")
        dismissMenuWithBack()
        compose.onNodeWithText(app.getString(R.string.quick_connect)).assertDoesNotExist()
        open(R.string.hosts_add)
        click(R.string.quick_connect)
        compose.runOnIdle { assertEquals("connect", action) }
    }

    @Test fun numericEditsAndScrollableMenusInBothStyles() {
        var style by mutableStateOf(UiStyle.MIUIX)
        var number by mutableStateOf("22")
        var expanded by mutableStateOf(false)
        var selected = -1
        instrumentation.runOnMainSync {
            activity.setContent {
                NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                    Column(Modifier.fillMaxSize().systemBarsPadding()) {
                        NyaTermTextField(number, { number = it }, "Port", numeric = true)
                        Box {
                            NyaTermTextButton("Open", { expanded = true })
                            NyaTermDropdownMenu(expanded, { expanded = false }, Modifier.width(200.dp).heightIn(max = 160.dp)) {
                                repeat(6) { index ->
                                    NyaTermListItem("Action $index", onClick = {
                                        selected = index
                                        expanded = false
                                    })
                                }
                            }
                        }
                    }
                }
            }
        }
        for (family in UiStyle.entries) {
            compose.runOnIdle { style = family; number = "22"; selected = -1 }
            val field = compose.onNode(hasSetTextAction())
            field.performTextReplacement("22abc")
            field.assertTextContains("22")
            compose.runOnIdle { assertEquals("22", number) }
            field.performTextReplacement("9-0a")
            field.assertTextContains("90")
            compose.waitUntil(5000) { number == "90" }
            compose.onNodeWithText("Open").performClick()
            compose.onNodeWithText("Action 5").performScrollTo().performClick()
            compose.runOnIdle { assertEquals(5, selected) }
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

    private fun dismissMenuWithBack() {
        instrumentation.runOnMainSync { activity.onBackPressedDispatcher.onBackPressed() }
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
