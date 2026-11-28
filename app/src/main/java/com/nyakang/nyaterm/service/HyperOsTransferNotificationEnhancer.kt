package com.nyakang.nyaterm.service

import com.nyakang.nyaterm.core.diagnostics.*

import android.app.Notification
import android.content.Context
import android.os.SystemClock
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import com.nyakang.nyaterm.core.files.FileTransferDirection
import org.json.JSONObject

/**
 * Optional Xiaomi HyperOS enhancement for long-running transfer notifications.
 *
 * The regular Android notification remains the source of truth. HyperOS-specific
 * metadata is attached only when the device reports a supported focus protocol
 * and the user has granted focus-notification permission.
 *
 * OS3 Super Island templates are scenario-reviewed by Xiaomi. Keep the island
 * payload provider nullable until NyaTerm has an approved transfer template;
 * falling back to the standard notification is intentional.
 */
internal class HyperOsTransferNotificationEnhancer(
    private val context: Context,
    private val islandPayloadProvider: HyperOsIslandPayloadProvider? = null,
) {
    private var capabilityCheckedAt: Long? = null
    private var cachedProtocol = PROTOCOL_UNSUPPORTED
    private var cachedPermission = false

    fun enhance(notification: Notification, content: TransferNotificationContent): Notification {
        attachBridgeMetadata(notification, content)

        val now = SystemClock.elapsedRealtime()
        if (capabilityCheckedAt?.let { now - it >= 60_000L } != false) {
            val oldProtocol = cachedProtocol
            val oldPermission = cachedPermission
            cachedProtocol = focusProtocolVersion()
            cachedPermission = cachedProtocol >= PROTOCOL_OS2 && hasFocusPermission()
            if (capabilityCheckedAt == null || oldProtocol != cachedProtocol || oldPermission != cachedPermission) {
                Diagnostics.record(DiagnosticEvent.HYPEROS_CAPABILITY, fields = mapOf(
                    DiagnosticField.PROTOCOL to cachedProtocol.toLong(),
                    DiagnosticField.PERMISSION to if (cachedPermission) 1L else 0L,
                ))
            }
            capabilityCheckedAt = now
        }
        val protocol = cachedProtocol
        if (protocol < PROTOCOL_OS2 || !cachedPermission) return notification

        val payload = when {
            protocol >= PROTOCOL_OS3 -> islandPayloadProvider?.build(content)
            else -> buildOs2FocusPayload(content)
        } ?: return notification

        notification.extras.putString(EXTRA_FOCUS_PARAM, payload)
        return notification
    }

    /**
     * Stable, vendor-neutral metadata contract for optional privileged adapters.
     *
     * A Root/LSPosed module can observe NyaTerm's normal notification and map
     * these extras to the HyperOS SystemUI presentation without giving the app
     * itself root access or coupling file-transfer code to SystemUI internals.
     */
    private fun attachBridgeMetadata(
        notification: Notification,
        content: TransferNotificationContent,
    ) {
        notification.extras.apply {
            putInt(EXTRA_BRIDGE_VERSION, BRIDGE_VERSION)
            putString(EXTRA_TRANSFER_KIND, TRANSFER_KIND_FILE)
            putString(EXTRA_TRANSFER_TITLE, content.title)
            putString(EXTRA_TRANSFER_PRESENTATION_ID, content.presentationId)
            putString(EXTRA_TRANSFER_FILE_NAME, content.fileName)
            putString(EXTRA_TRANSFER_DIRECTION, content.direction?.toBridgeValue() ?: DIRECTION_MIXED)
            putLong(EXTRA_TRANSFER_BYTES, content.transferredBytes)
            putInt(EXTRA_TRANSFER_ACTIVE_COUNT, content.activeTaskCount)
            content.totalBytes?.let { putLong(EXTRA_TRANSFER_TOTAL_BYTES, it) }
            content.progressPercent?.let { putInt(EXTRA_TRANSFER_PROGRESS, it) }
        }
    }

    private fun focusProtocolVersion(): Int = runCatching {
        Settings.System.getInt(
            context.contentResolver,
            SETTING_FOCUS_PROTOCOL,
            PROTOCOL_UNSUPPORTED,
        )
    }.onFailure { Diagnostics.record(DiagnosticEvent.HYPEROS_QUERY_FAILED, error = it) }
        .getOrDefault(PROTOCOL_UNSUPPORTED)

    private fun hasFocusPermission(): Boolean = runCatching {
        val extras = Bundle().apply {
            putString(KEY_PACKAGE, context.packageName)
        }
        context.contentResolver.call(
            Uri.parse(FOCUS_PERMISSION_URI),
            METHOD_CAN_SHOW_FOCUS,
            null,
            extras,
        )?.getBoolean(METHOD_CAN_SHOW_FOCUS, false) == true
    }.onFailure { Diagnostics.record(DiagnosticEvent.HYPEROS_QUERY_FAILED, error = it) }
        .getOrDefault(false)

    private fun buildOs2FocusPayload(content: TransferNotificationContent): String {
        val param = JSONObject()
            .put(KEY_TICKER, content.compactText)
        return JSONObject()
            .put(KEY_PARAM_V2, param)
            .toString()
    }

    private companion object {
        const val PROTOCOL_UNSUPPORTED = 0
        const val PROTOCOL_OS2 = 2
        const val PROTOCOL_OS3 = 3

        const val SETTING_FOCUS_PROTOCOL = "notification_focus_protocol"
        const val FOCUS_PERMISSION_URI = "content://miui.statusbar.notification.public"
        const val METHOD_CAN_SHOW_FOCUS = "canShowFocus"
        const val KEY_PACKAGE = "package"
        const val EXTRA_FOCUS_PARAM = "miui.focus.param"
        const val KEY_PARAM_V2 = "param_v2"
        const val KEY_TICKER = "ticker"

        const val BRIDGE_VERSION = 1
        const val TRANSFER_KIND_FILE = "file_transfer"
        const val EXTRA_BRIDGE_VERSION = "com.nyakang.nyaterm.extra.BRIDGE_VERSION"
        const val EXTRA_TRANSFER_KIND = "com.nyakang.nyaterm.extra.TRANSFER_KIND"
        const val EXTRA_TRANSFER_TITLE = "com.nyakang.nyaterm.extra.TRANSFER_TITLE"
        const val EXTRA_TRANSFER_PRESENTATION_ID = "com.nyakang.nyaterm.extra.TRANSFER_PRESENTATION_ID"
        const val EXTRA_TRANSFER_FILE_NAME = "com.nyakang.nyaterm.extra.TRANSFER_FILE_NAME"
        const val EXTRA_TRANSFER_DIRECTION = "com.nyakang.nyaterm.extra.TRANSFER_DIRECTION"
        const val EXTRA_TRANSFER_BYTES = "com.nyakang.nyaterm.extra.TRANSFER_BYTES"
        const val EXTRA_TRANSFER_TOTAL_BYTES = "com.nyakang.nyaterm.extra.TRANSFER_TOTAL_BYTES"
        const val EXTRA_TRANSFER_PROGRESS = "com.nyakang.nyaterm.extra.TRANSFER_PROGRESS"
        const val EXTRA_TRANSFER_ACTIVE_COUNT = "com.nyakang.nyaterm.extra.TRANSFER_ACTIVE_COUNT"
        const val DIRECTION_MIXED = "mixed"
    }
}

internal fun interface HyperOsIslandPayloadProvider {
    fun build(content: TransferNotificationContent): String?
}

internal data class TransferNotificationContent(
    val title: String,
    val compactText: String,
    val presentationId: String,
    val fileName: String,
    val direction: FileTransferDirection?,
    val transferredBytes: Long,
    val totalBytes: Long?,
    val activeTaskCount: Int,
) {
    val progressPercent: Int?
        get() = totalBytes
            ?.takeIf { it > 0L }
            ?.let { (transferredBytes.toDouble() / it * 100.0).coerceIn(0.0, 100.0).toInt() }
}

private fun FileTransferDirection.toBridgeValue(): String = when (this) {
    FileTransferDirection.UPLOAD -> "upload"
    FileTransferDirection.DOWNLOAD -> "download"
}
