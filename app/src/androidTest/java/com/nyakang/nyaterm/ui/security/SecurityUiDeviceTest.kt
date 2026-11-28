package com.nyakang.nyaterm.ui.security

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.theme.NyaTermThemeMode
import com.nyakang.nyaterm.ui.theme.UiStyle
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Uses the disposable audit application so real credentials and preferences are untouched. */
@RunWith(Parameterized::class)
class SecurityUiDeviceTest(private val style: UiStyle) {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext
    private lateinit var activity: MainActivity

    @Before
    fun setup() {
        assumeTrue(app.packageName.endsWith(".transferaudit"))
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(
                app.packageName,
                android.Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        app.getSharedPreferences("nyaterm_appearance", Context.MODE_PRIVATE).edit()
            .clear()
            .putString("ui_style", style.persistedValue)
            .putInt("theme_mode", NyaTermThemeMode.DARK.persistedValue)
            .commit()
        activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as MainActivity
        compose.waitForIdle()
    }

    @After
    fun cleanup() {
        if (::activity.isInitialized) instrumentation.runOnMainSync { activity.finish() }
    }

    @Test
    fun emptyKeysTab_addButtonOpensEditableDialogAndCanReopen() {
        tapText(R.string.nav_settings)
        tapText(R.string.security_auth)
        tapText(R.string.security_tab_keys)
        compose.onNodeWithText(app.getString(R.string.security_keys_empty)).assertIsDisplayed()

        repeat(2) { attempt ->
            compose.onNodeWithContentDescription(app.getString(R.string.security_key_add))
                .performTouchInput { click() }
            compose.onNodeWithText(app.getString(R.string.security_private_key)).assertIsDisplayed()
            compose.onNodeWithText(app.getString(R.string.security_key_passphrase)).assertIsDisplayed()
            compose.onNodeWithText("Issue 1 regression").assertDoesNotExist()
            compose.onAllNodes(hasSetTextAction()).onFirst()
                .performTextReplacement("Issue 1 regression")
            compose.onNodeWithText("Issue 1 regression").assertIsDisplayed()
            if (attempt == 0) capture("security-key-add-${style.persistedValue}")
            tapText(R.string.close)
            compose.onNodeWithText(app.getString(R.string.security_private_key)).assertDoesNotExist()
            compose.onNodeWithText(app.getString(R.string.security_keys_empty)).assertIsDisplayed()
        }
    }

    private fun tapText(resource: Int) {
        val text = app.getString(resource)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text).performTouchInput { click() }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        try {
            File(app.getExternalFilesDir(null), "$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun styles(): List<Array<UiStyle>> = UiStyle.entries.map { arrayOf(it) }
    }
}
