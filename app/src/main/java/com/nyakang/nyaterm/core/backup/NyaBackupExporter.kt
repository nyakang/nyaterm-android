package com.nyakang.nyaterm.core.backup

import android.content.Context
import android.net.Uri
import com.nyakang.nyaterm.core.auth.*
import com.nyakang.nyaterm.core.host.HostRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class NyaBackupExporter(private val context: Context) {
    suspend fun export(uri: Uri, password: String) =
        withContext(Dispatchers.IO) {
            val auth = AuthRepository(context)
            val secrets = SecretStore(context)
            fun read(id: String?, type: SecretType): String? {
                if (id == null) return null
                val bytes =
                    checkNotNull(secrets.read(id, type)) {
                        "Credential unavailable; backup was not exported"
                    }
                return try {
                    bytes.toString(Charsets.UTF_8)
                } finally {
                    bytes.fill(0)
                }
            }
            val snapshot = HostRepository(context).loadSnapshot()
            val result =
                NyaBackupImportResult(
                    hosts =
                        snapshot.hosts.map {
                            it.copy(auth = it.auth.copy(connectionPasswordSecretId = null))
                        },
                    categories = snapshot.categories,
                    passwordsByHostId =
                        snapshot.hosts
                            .mapNotNull { host ->
                                read(
                                        host.auth.connectionPasswordSecretId,
                                        SecretType.CONNECTION_PASSWORD,
                                    )
                                    ?.let { host.id to it }
                            }
                            .toMap(),
                    accounts =
                        auth.loadAccounts().map {
                            NyaImportedAccount(
                                it.id,
                                it.name,
                                it.username,
                                read(it.passwordSecretId, SecretType.ACCOUNT_PASSWORD),
                            )
                        },
                    sshKeys =
                        auth.loadKeys().map {
                            NyaImportedSshKey(
                                it.id,
                                it.name,
                                read(it.privateKeySecretId, SecretType.PRIVATE_KEY)!!,
                                read(it.passphraseSecretId, SecretType.KEY_PASSPHRASE),
                                read(it.certificateSecretId, SecretType.SSH_CERTIFICATE),
                            )
                        },
                    otpAccounts =
                        auth.loadOtpAccounts().map {
                            NyaImportedOtp(
                                it.id,
                                it.type,
                                it.issuer,
                                it.username,
                                read(it.secretId, SecretType.OTP_SECRET)!!,
                                it.algorithm,
                                it.digits,
                                it.periodSeconds,
                                it.counter,
                            )
                        },
                    skippedConnections = 0,
                    quickCommands = com.nyakang.nyaterm.core.commands.QuickCommandRepository(context).load(),
                )
            val plain = AndroidBackupCodec.encode(result)
            try {
                val encrypted = NyaBackupEncryption.encrypt(plain, password)
                check(encrypted.size <= 64 * 1024 * 1024) { "Backup exceeds 64 MiB" }
                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                    it.write(encrypted)
                    it.flush()
                }
            } finally {
                plain.fill(0)
            }
        }
}
