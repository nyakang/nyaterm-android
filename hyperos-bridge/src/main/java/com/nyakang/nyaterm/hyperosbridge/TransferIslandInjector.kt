package com.nyakang.nyaterm.hyperosbridge

import android.content.Context
import android.service.notification.StatusBarNotification
import android.text.format.Formatter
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
        val icon = notification.smallIcon ?: return
        val progress = snapshot.progressPercent()?.coerceIn(0, 100)
        val content = buildFocusContent(context, snapshot, progress)
        val builder = HyperIslandNotification.Builder(
            context,
            TEMPLATE_ID,
            snapshot.title().ifBlank { "NyaTerm" },
        )

        builder.addPicture(HyperPicture(ICON_KEY, icon))
        builder.setChatInfo(
            title = snapshot.title().ifBlank { "NyaTerm" },
            content = content,
            pictureKey = ICON_KEY,
            appPkg = TransferNotificationContract.SOURCE_PACKAGE,
            titleColor = "#000000",
            titleColorDark = "#FFFFFF",
            contentColor = "#666666",
            contentColorDark = "#B3B3B3",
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
        extras.putString(
            EXTRA_FOCUS_PARAM,
            markUpdatable(builder.buildJsonParam()),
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
