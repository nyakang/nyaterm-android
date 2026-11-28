package com.nyakang.nyaterm.core.diagnostics

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nyakang.nyaterm.MainActivity
import com.nyakang.nyaterm.NyaTermApplication
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.ui.settings.DiagnosticsScreen
import com.nyakang.nyaterm.ui.theme.AppearanceSettings
import com.nyakang.nyaterm.ui.theme.NyaTermTheme
import com.nyakang.nyaterm.ui.theme.UiStyle
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** All destructive cases are restricted to the disposable audit application. */
@RunWith(AndroidJUnit4::class)
class DiagnosticsDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as NyaTermApplication
    private fun requireAudit() = assumeTrue(app.packageName.endsWith(".transferaudit"))

    @Test fun bothStylesSupportSettingsViewExportAndClear() = runBlocking {
        requireAudit()
        val controller = app.diagnostics
        controller.setEnabled(true)
        controller.clear()
        val activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as MainActivity
        try {
            for (style in listOf(UiStyle.MIUIX, UiStyle.MATERIAL)) {
                Diagnostics.record(DiagnosticEvent.CONNECT_FAILED, "private@host", IOException("private-password-marker"))
                controller.readPage(null, null, "", 0)
                instrumentation.runOnMainSync {
                    activity.setContent {
                        NyaTermTheme(AppearanceSettings(uiStyle = style)) {
                            DiagnosticsScreen(PaddingValues(0.dp)) { }
                        }
                    }
                }
                compose.onNodeWithText(app.getString(R.string.diagnostics_title)).assertExists()
                compose.onNodeWithText(app.getString(R.string.diagnostics_level)).assertDoesNotExist()
                compose.onNodeWithText(app.getString(R.string.diagnostics_privacy)).assertDoesNotExist()
                compose.onNodeWithText(app.getString(R.string.diagnostics_previous)).assertDoesNotExist()
                compose.onNodeWithText(app.getString(R.string.diagnostics_recording)).performClick()
                compose.onNodeWithText(app.getString(R.string.diagnostics_mode_off)).performClick()
                compose.waitUntil(5_000) { !controller.state.value.enabled }
                compose.waitForIdle()
                compose.onNodeWithText(app.getString(R.string.diagnostics_recording)).performClick()
                compose.onNodeWithText(app.getString(R.string.diagnostics_mode_detailed)).performClick()
                compose.waitUntil(5_000) { controller.state.value.detailedSeconds > 0 }
                compose.waitForIdle()
                compose.onNodeWithText(app.getString(R.string.diagnostics_filter)).performClick()
                compose.onNodeWithText(app.getString(R.string.diagnostics_level)).assertExists()
                compose.onNodeWithText(app.getString(R.string.diagnostics_search)).performTextInput("no-matching-diagnostic")
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText(app.getString(R.string.diagnostics_empty)).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText(app.getString(R.string.diagnostics_reset_filters)).performClick()
                compose.onNodeWithText(app.getString(R.string.diagnostics_filter)).performClick()
                compose.onNodeWithText(app.getString(R.string.diagnostics_level)).assertDoesNotExist()
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("CONNECT_FAILED", substring = true).fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodesWithText(app.getString(R.string.diagnostics_loading)).fetchSemanticsNodes().isEmpty()
                }
                capture("diagnostics-${style.name.lowercase()}")
                // View a real recorded event and its safe exception details.
                compose.onNodeWithText(app.getString(R.string.diagnostics_refresh)).performClick()
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("CONNECT_FAILED", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onAllNodesWithText("CONNECT_FAILED", substring = true)[0].performClick()
                compose.waitUntil(5_000) {
                    compose.onAllNodesWithText("java.io.IOException", substring = true).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("java.io.IOException", substring = true).assertExists()
                compose.onNodeWithText("private-password-marker", substring = true).assertDoesNotExist()
                compose.onNodeWithText(app.getString(R.string.close)).performClick()
                val exported = File(app.cacheDir, "diagnostics-test.zip")
                controller.export(Uri.fromFile(exported))
                ZipFile(exported).use { zip ->
                    val text = zip.entries().asSequence().joinToString { zip.getInputStream(it).bufferedReader().use { reader -> reader.readText() } }
                    assertTrue(text.contains("CONNECT_FAILED"))
                    assertTrue(text.contains("app_version"))
                    assertFalse(text.contains("private-password-marker"))
                    assertFalse(text.contains("private@host"))
                }
                exported.delete()
                compose.onNodeWithText(app.getString(R.string.diagnostics_clear)).performClick()
                compose.onAllNodes(hasText(app.getString(R.string.diagnostics_clear)) and hasClickAction()).onLast().performClick()
                compose.waitUntil(5_000) { controller.state.value.bytes == 0L }
                assertTrue(controller.readPage(null, null, "", 0).entries.isEmpty())
                controller.setDetailed(false)
            }
        } finally { instrumentation.runOnMainSync { activity.finish() } }
    }

    @Test fun sshFailureHasCorrelatedEventsWithoutAddressOrUsername() = runBlocking {
        requireAudit()
        app.diagnostics.setEnabled(true)
        app.diagnostics.clear()
        val server = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val peer = Thread {
            try { server.accept().use { } } catch (_: java.net.SocketException) { }
        }
        peer.start()
        try {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.nyakang.nyaterm.core.ssh.SshConnectionFactory(app).connect(
                        host = "127.0.0.1", port = server.localPort,
                        identity = com.nyakang.nyaterm.core.auth.ResolvedSshIdentity(
                            "private-user-marker", com.nyakang.nyaterm.core.auth.ResolvedSshAuth.None,
                        ), connectionId = "private-user-marker@127.0.0.1", onHostKeyVerification = { false },
                    )
                }
                fail("Expected peer disconnect")
            } catch (_: com.jcraft.jsch.JSchException) { }
            val records = app.diagnostics.readPage(null, DiagnosticModule.SSH, "", 0).entries
            val failure = records.single { it["event"]!!.jsonPrimitive.content == "CONNECT_FAILED" }
            assertTrue(records.any { it["event"]!!.jsonPrimitive.content == "CONNECT_STARTED" && it["operation"] == failure["operation"] })
            assertNotNull(failure["exception"])
            assertFalse(records.toString().contains("127.0.0.1"))
            assertFalse(records.toString().contains("private-user-marker"))
        } finally { server.close(); peer.join(5_000) }
    }

    @Test fun prepareRestart() = runBlocking {
        requireAudit()
        assumeTrue(InstrumentationRegistry.getArguments().getString("class").orEmpty().contains("#prepareRestart"))
        app.diagnostics.setEnabled(true)
        app.diagnostics.clear()
        app.diagnostics.setDetailed(true)
        Diagnostics.record(DiagnosticEvent.WRITE_FAILED, error = IOException("restart-secret-marker"))
        assertTrue(app.diagnostics.readPage(null, null, "WRITE_FAILED", 0).entries.isNotEmpty())
    }

    @Test fun verifyRestart() = runBlocking {
        requireAudit()
        assumeTrue(InstrumentationRegistry.getArguments().getString("class").orEmpty().contains("#verifyRestart"))
        assertEquals(0L, app.diagnostics.state.value.detailedSeconds)
        assertTrue(app.diagnostics.readPage(null, null, "WRITE_FAILED", 0).entries.isNotEmpty())
    }

    /** Invoke explicitly; the instrumentation process is expected to terminate. */
    @Test fun crashForRecovery() = runBlocking {
        requireAudit()
        assumeTrue(InstrumentationRegistry.getArguments().getString("allowDiagnosticCrash") == "true")
        app.diagnostics.setEnabled(true)
        app.diagnostics.clear()
        Thread { throw IllegalStateException("diagnostic-crash-private-marker") }.start()
        Thread.sleep(10_000)
        fail("Expected the original Android crash handler to terminate the process")
    }

    @Test fun verifyCrashRecovery() = runBlocking {
        requireAudit()
        assumeTrue(InstrumentationRegistry.getArguments().getString("class").orEmpty().contains("#verifyCrashRecovery"))
        val records = app.diagnostics.recentIncidents().filter { it.toString().contains("UNCAUGHT_EXCEPTION") }
        assertTrue("Run crashForRecovery first", records.isNotEmpty())
        assertFalse(records.toString().contains("diagnostic-crash-private-marker"))
        assertTrue(records.toString().contains("java.lang.IllegalStateException"))
        assertNotNull(app.diagnostics.latestIncident())
        withTimeout(5_000) {
            while (app.diagnostics.readPage(null, null, "PROCESS_EXIT", 0).entries.none {
                it["fields"]?.jsonObject?.get("EXIT_REASON")?.jsonPrimitive?.intOrNull == android.app.ApplicationExitInfo.REASON_CRASH
            }) delay(50)
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        instrumentation.waitForIdleSync()
        Thread.sleep(300) // Let the keyboard dismissal animation settle before capture.
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: error("No screenshot")
        File(app.getExternalFilesDir(null), "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
}
