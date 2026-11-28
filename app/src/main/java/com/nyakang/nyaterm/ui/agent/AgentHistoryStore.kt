package com.nyakang.nyaterm.ui.agent

import android.content.Context
import android.util.AtomicFile
import com.nyakang.nyaterm.core.agent.AgentCommandStatus
import com.nyakang.nyaterm.core.auth.AppMasterKeyManager
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
@kotlinx.serialization.SerialName("com.nyakang.nyaterm.ui.AgentArchive")
internal data class AgentArchive(
    val conversations: Map<String, AgentConversationSnapshot> = emptyMap(),
    val labels: Map<String, String> = emptyMap(),
    val selectedId: String? = null,
)

internal fun AgentArchive.forRestore(now: Long = System.currentTimeMillis()): AgentArchive {
    val restored =
        conversations
            .filterValues { now - it.updatedAt <= 30L * 24 * 60 * 60 * 1000 }
            .mapValues { (_, conversation) ->
                conversation.copy(
                    messages =
                        conversation.messages
                            .filterNot { it.isStreaming }
                            .map { message ->
                                message.copy(
                                    command =
                                        message.command?.let { command ->
                                            if (
                                                command.status == AgentCommandStatus.PENDING ||
                                                    command.status == AgentCommandStatus.RUNNING
                                            )
                                                command.copy(status = AgentCommandStatus.REJECTED)
                                            else command
                                        }
                                )
                            }
                )
            }
    return copy(
        conversations = restored,
        labels = labels.filterKeys { it in restored },
        selectedId = selectedId?.takeIf { it in restored },
    )
}

internal class AgentHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("agent_history_options", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.noBackupFilesDir, "agent-history.enc"))
    private val keys = AppMasterKeyManager(context)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        @Synchronized
        set(value) {
            check(prefs.edit().putBoolean("enabled", value).commit())
            if (!value) file.delete()
        }

    @Synchronized
    fun load(): AgentArchive {
        if (!enabled || !file.baseFile.exists()) return AgentArchive()
        require(file.baseFile.length() <= 8 * 1024 * 1024)
        val payload = file.readFully()
        require(payload.size >= 28)
        val key = keys.getOrCreateMasterKey()
        val plain =
            try {
                Cipher.getInstance("AES/GCM/NoPadding").run {
                    init(
                        Cipher.DECRYPT_MODE,
                        SecretKeySpec(key, "AES"),
                        GCMParameterSpec(128, payload, 0, 12),
                    )
                    updateAAD("nyaterm-agent-history-v1".toByteArray())
                    doFinal(payload, 12, payload.size - 12)
                }
            } finally {
                key.fill(0)
            }
        return try {
            json.decodeFromString<AgentArchive>(plain.toString(Charsets.UTF_8)).forRestore()
        } finally {
            plain.fill(0)
        }
    }

    @Synchronized
    fun save(archive: AgentArchive) {
        if (!enabled) return
        val limited =
            archive.conversations
                .filterValues {
                    System.currentTimeMillis() - it.updatedAt <= 30L * 24 * 60 * 60 * 1000
                }
                .entries
                .sortedByDescending { it.value.updatedAt }
                .take(50)
                .associate { (id, conversation) ->
                    id to
                        conversation.copy(
                            input = conversation.input.take(16000),
                            messages =
                                conversation.messages
                                    .filterNot { it.isStreaming }
                                    .takeLast(100)
                                    .map {
                                        it.copy(
                                            text = it.text.take(16000),
                                            command =
                                                it.command?.copy(
                                                    command = it.command.command.take(16000),
                                                    reason = it.command.reason.take(16000),
                                                    output = it.command.output?.take(16000),
                                                ),
                                        )
                                    },
                        )
                }
                .toMutableMap()
        var plain =
            json
                .encodeToString(
                    archive.copy(
                        conversations = limited,
                        labels = archive.labels.filterKeys { it in limited },
                    )
                )
                .toByteArray()
        while (plain.size > 6 * 1024 * 1024 && limited.size > 1) {
            plain.fill(0)
            limited.remove(limited.keys.last())
            plain =
                json
                    .encodeToString(
                        archive.copy(
                            conversations = limited,
                            labels = archive.labels.filterKeys { it in limited },
                        )
                    )
                    .toByteArray()
        }
        val key = keys.getOrCreateMasterKey()
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val output = file.startWrite()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(128, nonce),
            )
            cipher.updateAAD("nyaterm-agent-history-v1".toByteArray())
            output.write(nonce)
            output.write(cipher.doFinal(plain))
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        } finally {
            key.fill(0)
            plain.fill(0)
        }
    }
}
