package com.nyakang.nyaterm.hyperosbridge

import android.service.notification.StatusBarNotification
import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Minimal HyperOS 3 adapter for NyaTerm transfer notifications.
 *
 * The hook point follows HyperIsland's verified notification path: island
 * metadata must be attached before MiuiBaseNotifUtil snapshots notification
 * extras into its InnerNotifBean. Every failure is fail-open so an unsupported
 * SystemUI build keeps handling the original Android notification normally.
 */
class NyaTermHyperOsModule : XposedModule() {
    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.packageName != SYSTEM_UI_PACKAGE) return

        NyaTermFocusPermissionHook.install(this, param.defaultClassLoader)

        try {
            val clazz = param.defaultClassLoader.loadClass(MIUI_NOTIF_UTIL)
            TransferIslandInjector.installContextProvider {
                resolveSystemUiContext(param.defaultClassLoader)
            }
            val method = clazz.getDeclaredMethod(
                GENERATE_INNER_NOTIF_BEAN,
                StatusBarNotification::class.java,
            )
            hook(method).intercept { chain ->
                try {
                    val sbn = chain.args.firstOrNull() as? StatusBarNotification
                    if (sbn != null) TransferIslandInjector.inject(sbn)
                } catch (error: Throwable) {
                    log(Log.ERROR, TAG, "notification injection failed", error)
                }
                chain.proceed()
            }
            log(Log.INFO, TAG, "hooked $MIUI_NOTIF_UTIL.$GENERATE_INNER_NOTIF_BEAN")
        } catch (error: Throwable) {
            log(Log.WARN, TAG, "unsupported SystemUI hook surface", error)
        }
    }

    private fun resolveSystemUiContext(classLoader: ClassLoader): android.content.Context? {
        return runCatching {
            val activityThread = classLoader.loadClass("android.app.ActivityThread")
            activityThread.getMethod("currentApplication").invoke(null) as? android.content.Context
        }.getOrNull() ?: runCatching {
            val activityThread = classLoader.loadClass("android.app.ActivityThread")
            (activityThread.getMethod("getSystemContext").invoke(null) as? android.content.Context)
                ?.applicationContext
        }.getOrNull()
    }

    private companion object {
        const val TAG = "NyaTermBridge"
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val MIUI_NOTIF_UTIL = "com.miui.systemui.notification.MiuiBaseNotifUtil"
        const val GENERATE_INNER_NOTIF_BEAN = "generateInnerNotifBean"
    }
}
