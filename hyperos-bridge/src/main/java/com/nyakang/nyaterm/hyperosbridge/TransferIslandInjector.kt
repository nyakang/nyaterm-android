package com.nyakang.nyaterm.hyperosbridge

import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.text.format.Formatter
import io.github.d4viddf.hyperisland_kit.HyperAction
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoRight
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo
import java.util.LinkedHashSet
import org.json.JSONObject

/**
 * Converts only NyaTerm's versioned file-transfer notifications into the
 * HyperOS focus/island protocol. The original notification remains intact.
 */
internal object TransferIslandInjector {
    private const val EXTRA_FOCUS_PARAM = "miui.focus.param"
    private const val TEMPLATE_ID = "nyaterm_file_transfer"
    private const val ICON_KEY = "nyaterm_transfer_icon"
    private const val CANCEL_ACTION_KEY = "nyaterm_cancel_transfer"
    private const val ACTION_INTENT_TYPE_SERVICE = 3
    private const val MAX_TRACKED_PRESENTATIONS = 32
    private const val PROGRESS_COLOR = "#2196F3"
    private const val PROGRESS_COLOR_END = "#64B5F6"

    private val presentationLock = Any()
    private val floatedPresentations = LinkedHashSet<String>()

    fun inject(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val snapshot = TransferNotificationContract.parse(sbn.packageName, notification) ?: return
        val extras = notification.extras ?: return

        // Official Xiaomi payloads always win. This also makes the bridge
        // automatically retire itself if NyaTerm later receives official access.
        if (extras.containsKey(EXTRA_FOCUS_PARAM)) return

        val context = systemUiContext() ?: return
        val icon = resolveIslandIcon(context, notification) ?: return
        val progress = snapshot.progressPercent()?.coerceIn(0, 100)
        val content = buildFocusContent(context, snapshot, progress)
        val builder = HyperIslandNotification.Builder(
            context,
            TEMPLATE_ID,
            snapshot.title().ifBlank { "NyaTerm" },
        )

        builder.addPicture(HyperPicture(ICON_KEY, icon))
        builder.setIconTextInfo(
            picKey = ICON_KEY,
            title = snapshot.title().ifBlank { "NyaTerm" },
            content = content,
        )
        val shouldFloat = shouldFloatPresentation(snapshot.presentationId())
        builder.setIslandFirstFloat(shouldFloat)
        builder.setEnableFloat(shouldFloat)
        builder.setShowNotification(true)
        builder.setIslandConfig(timeout = Int.MAX_VALUE, dismissible = false)

        if (progress != null) {
            builder.setSmallIslandCircularProgress(ICON_KEY, progress)
            builder.setProgressBar(
                progress = progress,
                color = PROGRESS_COLOR,
                colorEnd = PROGRESS_COLOR_END,
                picForwardKey = "",
                picEndKey = "",
            )
        } else {
            builder.setSmallIsland(ICON_KEY)
        }

        snapshot.primaryAction()?.let { action ->
            builder.addAction(
                HyperAction(
                    key = CANCEL_ACTION_KEY,
                    title = action.title?.toString().orEmpty(),
                    pendingIntent = action.actionIntent,
                    actionIntentType = ACTION_INTENT_TYPE_SERVICE,
                ),
            )
        }

        val islandLabel = if (snapshot.activeTaskCount() > 1) {
            snapshot.title().ifBlank { "NyaTerm" }
        } else {
            withDirection(snapshot.direction(), snapshot.fileName())
        }
        val left = ImageTextInfoLeft(
            type = 1,
            picInfo = PicInfo(type = 1, pic = ICON_KEY),
            textInfo = TextInfo(title = islandLabel),
        )
        builder.setBigIslandInfo(
            left = left,
            right = ImageTextInfoRight(
                type = 2,
                textInfo = TextInfo(
                    title = progress?.let { "$it%" } ?: directionMark(snapshot.direction()),
                ),
            ),
        )

        val resources = builder.buildResourceBundle()
        extras.putAll(resources)
        flattenActionsToExtras(resources, extras)
        extras.putString(
            EXTRA_FOCUS_PARAM,
            builder.buildJsonParam()
                .let(::markUpdatable),
        )
    }

    private fun buildFocusContent(
        context: Context,
        snapshot: TransferNotificationContract.TransferSnapshot,
        progress: Int?,
    ): String {
        if (snapshot.activeTaskCount() > 1) {
            return snapshot.contentText().ifBlank {
                progress?.let { "${snapshot.activeTaskCount()} · $it%" }
                    ?: snapshot.title()
            }
        }

        val prefix = withDirection(snapshot.direction(), snapshot.fileName())
        val total = snapshot.totalBytes()?.takeIf { it > 0L }
        if (total != null) {
            val transferred = snapshot.transferredBytes().coerceIn(0L, total)
            return buildString {
                append(prefix)
                append(" · ")
                append(Formatter.formatShortFileSize(context, transferred))
                append(" / ")
                append(Formatter.formatShortFileSize(context, total))
            }
        }
        return snapshot.contentText().ifBlank { prefix }
    }

    private fun directionMark(
        direction: TransferNotificationContract.TransferDirection,
    ): String = when (direction) {
        TransferNotificationContract.TransferDirection.UPLOAD -> "↑"
        TransferNotificationContract.TransferDirection.DOWNLOAD -> "↓"
        TransferNotificationContract.TransferDirection.MIXED -> "↕"
        TransferNotificationContract.TransferDirection.UNKNOWN -> ""
    }

    private fun withDirection(
        direction: TransferNotificationContract.TransferDirection,
        text: String,
    ): String = directionMark(direction)
        .takeIf { it.isNotEmpty() }
        ?.let { "$it $text" }
        ?: text

    private fun shouldFloatPresentation(presentationId: String?): Boolean {
        if (presentationId.isNullOrBlank()) return false
        synchronized(presentationLock) {
            if (!floatedPresentations.add(presentationId)) return false
            while (floatedPresentations.size > MAX_TRACKED_PRESENTATIONS) {
                val oldest = floatedPresentations.iterator()
                if (!oldest.hasNext()) break
                oldest.next()
                oldest.remove()
            }
            return true
        }
    }

    /**
     * HyperIsland keeps param_v2.updatable=true so progress notifications update
     * the existing island instead of being treated as unrelated one-shot events.
     */
    private fun markUpdatable(jsonParam: String): String = runCatching {
        val root = JSONObject(jsonParam)
        root.optJSONObject("param_v2")?.put("updatable", true)
        root.toString()
    }.getOrDefault(jsonParam)

    /**
     * Notification.smallIcon is intentionally monochrome. HyperOS island
     * content is richer UI, so resolve NyaTerm's real launcher icon instead.
     * The package-scoped Icon lets SystemUI load the adaptive blue app icon
     * directly from the installed NyaTerm package.
     */
    private fun resolveIslandIcon(context: Context, notification: Notification): Icon? {
        val applicationInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    TransferNotificationContract.SOURCE_PACKAGE,
                    PackageManager.ApplicationInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(
                    TransferNotificationContract.SOURCE_PACKAGE,
                    0,
                )
            }
        }.getOrNull()
        val iconRes = applicationInfo?.icon?.takeIf { it != 0 }
        return iconRes?.let {
            Icon.createWithResource(
                TransferNotificationContract.SOURCE_PACKAGE,
                it,
            )
        } ?: notification.smallIcon
    }

    /** HyperOS resolves action keys from the notification extras root. */
    private fun flattenActionsToExtras(resourceBundle: Bundle, extras: Bundle) {
        val nested = resourceBundle.getBundle("miui.focus.actions") ?: return
        for (key in nested.keySet()) {
            val action: Notification.Action? = if (Build.VERSION.SDK_INT >= 33) {
                nested.getParcelable(key, Notification.Action::class.java)
            } else {
                @Suppress("DEPRECATION")
                nested.getParcelable(key)
            }
            if (action != null) extras.putParcelable(key, action)
        }
    }

    /**
     * HyperIsland builds its payload in SystemUI using SystemUI's Context.
     * StatusBarNotification itself does not expose that Context, so the module
     * installs a resolver when the SystemUI package loads.
     */
    private var contextProvider: (() -> android.content.Context?)? = null

    fun installContextProvider(provider: () -> android.content.Context?) {
        contextProvider = provider
    }

    private fun systemUiContext(): android.content.Context? = contextProvider?.invoke()
}
