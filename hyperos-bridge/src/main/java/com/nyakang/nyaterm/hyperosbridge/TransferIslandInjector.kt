package com.nyakang.nyaterm.hyperosbridge

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import io.github.d4viddf.hyperisland_kit.HyperAction
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.CircularProgressInfo
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoRight
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.ProgressTextInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo
import org.json.JSONObject

/**
 * Converts only NyaTerm's versioned file-transfer notifications into the
 * HyperOS focus/island protocol. The original notification remains intact.
 */
internal object TransferIslandInjector {
    private const val EXTRA_FOCUS_PARAM = "miui.focus.param"
    private const val TEMPLATE_ID = "nyaterm_file_transfer"
    private const val ICON_KEY = "nyaterm_transfer_icon"
    private const val ACTION_KEY = "nyaterm_transfer_action"

    fun inject(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val snapshot = TransferNotificationContract.parse(sbn.packageName, notification) ?: return
        val extras = notification.extras ?: return

        // Official Xiaomi payloads always win. This also makes the bridge
        // automatically retire itself if NyaTerm later receives official access.
        if (extras.containsKey(EXTRA_FOCUS_PARAM)) return

        val icon = notification.smallIcon ?: return
        val content = snapshot.contentText().ifBlank { buildContent(snapshot) }
        val builder = HyperIslandNotification.Builder(
            systemUiContext() ?: return,
            TEMPLATE_ID,
            snapshot.title().ifBlank { "NyaTerm" },
        )

        builder.addPicture(HyperPicture(ICON_KEY, icon))
        builder.setIconTextInfo(
            picKey = ICON_KEY,
            title = snapshot.title().ifBlank { "NyaTerm" },
            content = content,
        )
        builder.setIslandFirstFloat(false)
        builder.setEnableFloat(false)
        builder.setShowNotification(true)
        builder.setIslandConfig(timeout = Int.MAX_VALUE, dismissible = false)

        val progress = snapshot.progressPercent()?.coerceIn(0, 100)
        if (progress != null) {
            builder.setSmallIslandCircularProgress(ICON_KEY, progress)
        } else {
            builder.setSmallIsland(ICON_KEY)
        }

        val left = ImageTextInfoLeft(
            type = 1,
            picInfo = PicInfo(type = 1, pic = ICON_KEY),
            textInfo = TextInfo(title = snapshot.fileName()),
        )
        if (progress != null) {
            builder.setBigIslandInfo(
                left = left,
                progressText = ProgressTextInfo(
                    progressInfo = CircularProgressInfo(progress = progress),
                    textInfo = TextInfo(title = buildProgressText(snapshot, progress)),
                ),
            )
        } else {
            builder.setBigIslandInfo(
                left = left,
                right = ImageTextInfoRight(
                    type = 2,
                    textInfo = TextInfo(title = buildContent(snapshot)),
                ),
            )
        }

        snapshot.primaryAction()?.let { action ->
            val pendingIntent = action.actionIntent ?: return@let
            val hyperAction = HyperAction(
                key = ACTION_KEY,
                title = action.title?.toString().orEmpty(),
                pendingIntent = pendingIntent,
                actionIntentType = 2,
            )
            builder.addHiddenAction(hyperAction)
            builder.setTextButtons(hyperAction)
        }

        val resources = builder.buildResourceBundle()
        extras.putAll(resources)
        flattenActionsToExtras(resources, extras)
        extras.putString(
            EXTRA_FOCUS_PARAM,
            markUpdatable(fixTextButtonJson(builder.buildJsonParam())),
        )
    }

    private fun buildContent(snapshot: TransferNotificationContract.TransferSnapshot): String {
        val progress = snapshot.progressPercent()
        return when {
            snapshot.activeTaskCount() > 1 && progress != null ->
                "${snapshot.activeTaskCount()} transfers · $progress%"
            snapshot.activeTaskCount() > 1 ->
                "${snapshot.activeTaskCount()} transfers"
            progress != null -> "$progress%"
            else -> snapshot.title()
        }
    }

    private fun buildProgressText(
        snapshot: TransferNotificationContract.TransferSnapshot,
        progress: Int,
    ): String = if (snapshot.activeTaskCount() > 1) {
        "${snapshot.activeTaskCount()} · $progress%"
    } else {
        "$progress%"
    }

    /**
     * HyperIsland's current renderer applies the same compatibility rewrite:
     * HyperOS 3 expects textButton.action rather than the Kit's actionIntent key.
     */
    private fun fixTextButtonJson(jsonParam: String): String = runCatching {
        val root = JSONObject(jsonParam)
        val buttons = root.optJSONObject("param_v2")?.optJSONArray("textButton")
            ?: return@runCatching root.toString()
        for (index in 0 until buttons.length()) {
            val button = buttons.optJSONObject(index) ?: continue
            val action = button.optString("actionIntent").takeIf { it.isNotEmpty() } ?: continue
            button.put("action", action)
            button.remove("actionIntent")
            button.remove("actionIntentType")
        }
        root.toString()
    }.getOrDefault(jsonParam)

    /**
     * HyperIsland keeps param_v2.updatable=true so progress notifications update
     * the existing island instead of being treated as unrelated one-shot events.
     */
    private fun markUpdatable(jsonParam: String): String = runCatching {
        val root = JSONObject(jsonParam)
        root.optJSONObject("param_v2")?.put("updatable", true)
        root.toString()
    }.getOrDefault(jsonParam)

    /** HyperIsland also exposes nested action resources at extras top level. */
    private fun flattenActionsToExtras(resources: Bundle, extras: Bundle) {
        val actions = resources.getBundle("miui.focus.actions") ?: return
        for (key in actions.keySet()) {
            val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                actions.getParcelable(key, Notification.Action::class.java)
            } else {
                @Suppress("DEPRECATION")
                actions.getParcelable(key) as? Notification.Action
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
