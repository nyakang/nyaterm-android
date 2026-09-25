package com.nyakang.nyaterm.core.terminal

import android.content.Context
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import com.nyakang.nyaterm.core.auth.KnownHostRecord
import com.nyakang.nyaterm.core.auth.KnownHostRepository
import java.util.concurrent.ConcurrentHashMap

/**
 * Minimal trust-on-first-use host key repository.
 *
 * Unknown host keys are accepted for the current handshake but are only
 * persisted after authentication succeeds. A later key change is reported as
 * CHANGED so JSch rejects the connection when strict checking is enabled.
 */
internal class TofuHostKeyRepository(context: Context) : HostKeyRepository {
    private val repository = KnownHostRepository(context.applicationContext)
    private val pending = ConcurrentHashMap<String, KnownHostRecord>()
    private val approved = ConcurrentHashMap.newKeySet<String>()

    override fun check(host: String, key: ByteArray): Int {
        val normalizedHost = KnownHostRepository.normalize(host)
        val candidate = KnownHostRepository.fromKey(normalizedHost, key)
        val known = repository.find(normalizedHost)

        return when {
            known == null -> {
                pending[normalizedHost] = candidate
                HostKeyRepository.NOT_INCLUDED
            }
            known.publicKeyBase64 == candidate.publicKeyBase64 -> {
                repository.save(
                    known.copy(lastSeenAtMs = candidate.lastSeenAtMs)
                )
                HostKeyRepository.OK
            }
            else -> HostKeyRepository.CHANGED
        }
    }

    fun pendingCandidate(): KnownHostRecord? = pending.values.firstOrNull()

    fun approvePending(record: KnownHostRecord): Boolean {
        val normalized = KnownHostRepository.normalize(record.hostIdentifier)
        val pendingRecord = pending[normalized] ?: return false
        if (pendingRecord.publicKeyBase64 != record.publicKeyBase64) return false
        approved += normalized
        return true
    }

    fun rejectPending(record: KnownHostRecord) {
        val normalized = KnownHostRepository.normalize(record.hostIdentifier)
        pending.remove(normalized)
        approved.remove(normalized)
    }

    fun commitPending() {
        if (pending.isEmpty()) return
        pending.forEach { (host, record) ->
            if (host in approved) repository.save(record)
        }
        pending.clear()
        approved.clear()
    }

    override fun add(hostkey: HostKey, ui: UserInfo?) = Unit

    override fun remove(host: String, type: String?) {
        val normalizedHost = KnownHostRepository.normalize(host)
        pending.remove(normalizedHost)
        approved.remove(normalizedHost)
        repository.remove(normalizedHost)
    }

    override fun remove(host: String, type: String?, key: ByteArray?) {
        val normalizedHost = KnownHostRepository.normalize(host)
        pending.remove(normalizedHost)
        approved.remove(normalizedHost)
        if (key == null) {
            repository.remove(normalizedHost)
            return
        }
        val candidate = KnownHostRepository.fromKey(normalizedHost, key)
        if (repository.find(normalizedHost)?.publicKeyBase64 == candidate.publicKeyBase64) {
            repository.remove(normalizedHost)
        }
    }

    override fun getKnownHostsRepositoryID(): String = "NyaTerm TOFU"

    override fun getHostKey(): Array<HostKey> = emptyArray()

    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}
