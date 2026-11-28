package com.nyakang.nyaterm.core.diagnostics

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import com.nyakang.nyaterm.BuildConfig
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal class DiagnosticController(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("nyaterm_diagnostics", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val exportMutex = Mutex()
    private val temporaryDirectory = File(appContext.cacheDir, "diagnostic-exports")
    private val engine = DiagnosticEngine(
        File(appContext.noBackupFilesDir, "diagnostics"),
        initiallyEnabled = preferences.getBoolean("enabled", true),
        build = buildJsonObject {
            put("version_name", BuildConfig.VERSION_NAME)
            put("version_code", BuildConfig.VERSION_CODE)
            put("build_type", BuildConfig.BUILD_TYPE)
        },
        persistEnabled = { value -> check(preferences.edit().putBoolean("enabled", value).commit()) },
        advanceExitWatermark = { time ->
            check(preferences.edit().putLong("exit_watermark", time).commit())
        },
        logcat = { level, line ->
            val priority = when (level) {
                DiagnosticLevel.DEBUG -> Log.DEBUG
                DiagnosticLevel.INFO -> Log.INFO
                DiagnosticLevel.WARN -> Log.WARN
                DiagnosticLevel.ERROR -> Log.ERROR
            }
            Log.println(priority, "NyaTermDiagnostics", line)
        },
    )
    val state = engine.state

    init {
        Diagnostics.engine = engine
        Thread.getDefaultUncaughtExceptionHandler()?.let { previous ->
            Thread.setDefaultUncaughtExceptionHandler(DiagnosticCrashHandler(engine::captureCrash, previous))
        }
        Diagnostics.record(DiagnosticEvent.APP_STARTED)
        scope.launch {
            // A process may have died during an earlier export.
            exportMutex.withLock { temporaryDirectory.deleteRecursively() }
            collectPreviousExits()
        }
    }

    suspend fun setEnabled(enabled: Boolean) = withContext(Dispatchers.IO) { engine.setEnabled(enabled) }
    suspend fun setDetailed(enabled: Boolean) = withContext(Dispatchers.IO) { engine.setDetailed(enabled) }
    suspend fun clear() = withContext(Dispatchers.IO) {
        exportMutex.withLock {
            engine.clear()
            temporaryDirectory.deleteRecursively()
        }
    }
    suspend fun readPage(level: DiagnosticLevel?, module: DiagnosticModule?, query: String, page: Int) =
        withContext(Dispatchers.IO) { engine.readPage(level, module, query, page) }
    suspend fun recentIncidents() = withContext(Dispatchers.IO) { engine.recentIncidents() }
    suspend fun latestIncident() = withContext(Dispatchers.IO) { engine.latestIncident() }

    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        exportMutex.withLock {
            val metadata = buildJsonObject {
                put("app_version", BuildConfig.VERSION_NAME)
                put("version_code", BuildConfig.VERSION_CODE)
                put("build_type", BuildConfig.BUILD_TYPE)
                put("android_api", Build.VERSION.SDK_INT)
                put("manufacturer", Build.MANUFACTURER)
                put("model", Build.MODEL)
                put("exported_at", System.currentTimeMillis())
            }
            checkNotNull(appContext.contentResolver.openOutputStream(uri, "wt")).use { output ->
                engine.export(output, metadata, temporaryDirectory)
            }
        }
    }

    private fun collectPreviousExits() {
        try {
            if (!preferences.contains("exit_watermark")) {
                check(preferences.edit().putLong("exit_watermark", System.currentTimeMillis()).commit())
                return
            }
            val manager = appContext.getSystemService(ActivityManager::class.java) ?: return
            manager.getHistoricalProcessExitReasons(appContext.packageName, 0, 10)
                .sortedBy { it.timestamp }.forEach { exit ->
                    engine.importExit(
                        exit.timestamp,
                        fields = mapOf(
                            DiagnosticField.EXIT_TIMESTAMP to exit.timestamp,
                            DiagnosticField.EXIT_REASON to exit.reason.toLong(),
                            DiagnosticField.STATUS to exit.status.toLong(),
                            DiagnosticField.PSS_KB to exit.pss,
                            DiagnosticField.RSS_KB to exit.rss,
                        ),
                        readWatermark = { preferences.getLong("exit_watermark", 0) },
                    )
                }
        } catch (error: Exception) {
            Diagnostics.record(DiagnosticEvent.EXIT_QUERY_FAILED, error = error)
        }
    }
}
