package com.nyakang.nyaterm.core.update

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val DAY_MS = 24 * 60 * 60 * 1000L

@Serializable
internal data class UpdateHistory(
    val automatic: Boolean = true,
    val lastAttempt: Long? = null,
    val lastSuccess: Long? = null,
    val available: AppRelease? = null,
    val viewedVersion: String? = null,
) {
    val unread get() = available != null && available.version != viewedVersion
}

internal data class UpdateUiState(
    val history: UpdateHistory = UpdateHistory(),
    val checking: Boolean = false,
    val failed: Boolean = false,
)

/** Calls are serialized on the UI dispatcher. Only the network request suspends. */
internal class UpdateRepository(
    private val installed: String,
    initial: UpdateHistory,
    private val save: (UpdateHistory) -> Unit,
    private val fetch: suspend () -> AppRelease = GitHubReleases::latest,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutableState = MutableStateFlow(UpdateUiState(initial))
    val state = mutableState.asStateFlow()
    private val history get() = state.value.history
    private var manualRequested = false

    init {
        if (initial.available?.isNewerThan(installed) == false) {
            persist(initial.copy(available = null, viewedVersion = null))
        }
    }

    private fun persist(value: UpdateHistory) {
        mutableState.value = state.value.copy(history = value)
        save(value)
    }

    fun setAutomatic(enabled: Boolean) {
        persist(history.copy(automatic = enabled))
    }

    fun markViewed(version: String) {
        if (history.available?.version == version && history.unread) {
            persist(history.copy(viewedVersion = version))
        }
    }

    suspend fun check(manual: Boolean) {
        if (state.value.checking) {
            if (manual) manualRequested = true
            return
        }
        val start = now()
        if (!manual) {
            if (!history.automatic) return
            if (history.lastAttempt?.let { start - it in 0 until DAY_MS } == true) return
            // Record before starting so a failed request or process restart cannot cause a retry loop.
            persist(history.copy(lastAttempt = start))
        }
        manualRequested = manual
        mutableState.value = UpdateUiState(history, checking = true)
        try {
            val release = fetch()
            val completed = now()
            persist(
                history.copy(
                    lastAttempt = completed,
                    lastSuccess = completed,
                    available = release.takeIf { it.isNewerThan(installed) },
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            mutableState.value = state.value.copy(failed = manualRequested)
        } finally {
            mutableState.value = state.value.copy(checking = false)
        }
    }

    companion object {
        fun open(context: Context, installed: String): UpdateRepository {
            val prefs = context.getSharedPreferences("nyaterm_update", Context.MODE_PRIVATE)
            val history = prefs.getString("history", null)?.let {
                runCatching { Json.decodeFromString<UpdateHistory>(it) }.getOrNull()
            }
            return UpdateRepository(installed, history ?: UpdateHistory(), save = { value ->
                prefs.edit { putString("history", Json.encodeToString(value)) }
            })
        }
    }
}
