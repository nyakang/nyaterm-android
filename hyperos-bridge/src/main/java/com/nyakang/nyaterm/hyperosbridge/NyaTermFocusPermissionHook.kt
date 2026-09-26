package com.nyakang.nyaterm.hyperosbridge

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import io.github.libxposed.api.XposedModule
import java.util.Collections
import java.util.WeakHashMap

/**
 * Narrow HyperOS focus-notification permission bypass for NyaTerm only.
 *
 * HyperIsland documents that generic notification -> island conversion can still
 * be rejected by HyperOS' focus whitelist/signature checks. HyperIsland's own
 * optional hook unlocks those checks globally; this bridge deliberately returns
 * true only when the checked request can be identified as NyaTerm.
 */
internal object NyaTermFocusPermissionHook {
    private const val TAG = "NyaTermBridge"
    private const val SETTINGS_MANAGER =
        "miui.systemui.notification.NotificationSettingsManager"
    private const val SIGNATURE_CHECKER =
        "miui.systemui.notification.focus.SignatureChecker"
    private const val PLUGIN_FACTORY =
        "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"

    private val hookedLoaders = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<ClassLoader, Boolean>()),
    )
    private var pluginFactoryHookInstalled = false

    fun install(module: XposedModule, classLoader: ClassLoader) {
        if (!hookFocusChecks(module, classLoader)) {
            hookPluginClassLoader(module, classLoader)
        }
    }

    private fun hookPluginClassLoader(module: XposedModule, classLoader: ClassLoader) {
        synchronized(this) {
            if (pluginFactoryHookInstalled) return
            pluginFactoryHookInstalled = true
        }

        try {
            val factoryClass = classLoader.loadClass(PLUGIN_FACTORY)
            val methods = factoryClass.declaredMethods.filter { it.name == "createPluginContext" }
            if (methods.isEmpty()) {
                module.log(Log.WARN, TAG, "focus plugin factory method not found")
                return
            }
            methods.forEach { method ->
                module.hook(method).intercept { chain ->
                    val result = chain.proceed()
                    (result as? Context)?.classLoader?.let { pluginLoader ->
                        hookFocusChecks(module, pluginLoader)
                    }
                    result
                }
            }
            module.log(Log.INFO, TAG, "waiting for HyperOS focus plugin class loader")
        } catch (error: Throwable) {
            module.log(
                Log.WARN,
                TAG,
                "focus plugin loader hook unavailable: ${error.message}",
            )
        }
    }

    private fun hookFocusChecks(module: XposedModule, classLoader: ClassLoader): Boolean {
        if (hookedLoaders.contains(classLoader)) return true

        var hooked = false
        try {
            val clazz = classLoader.loadClass(SETTINGS_MANAGER)
            clazz.declaredMethods
                .filter {
                    (it.name == "canShowFocus" || it.name == "canCustomFocus") &&
                        it.returnType == Boolean::class.javaPrimitiveType
                }
                .forEach { method ->
                    module.hook(method).intercept { chain ->
                        if (isNyaTermRequest(chain.args)) true else chain.proceed()
                    }
                    hooked = true
                    module.log(
                        Log.INFO,
                        TAG,
                        "hooked ${clazz.name}.${method.name}" +
                            "(${method.parameterTypes.joinToString { it.simpleName }})",
                    )
                }
        } catch (error: Throwable) {
            if (error !is ClassNotFoundException) {
                module.log(
                    Log.WARN,
                    TAG,
                    "focus settings hook failed: ${error.message}",
                )
            }
        }

        try {
            val clazz = classLoader.loadClass(SIGNATURE_CHECKER)
            clazz.declaredMethods
                .filter {
                    it.name == "checkSignatures" &&
                        it.returnType == Boolean::class.javaPrimitiveType
                }
                .forEach { method ->
                    module.hook(method).intercept { chain ->
                        if (isNyaTermRequest(chain.args)) true else chain.proceed()
                    }
                    hooked = true
                    module.log(
                        Log.INFO,
                        TAG,
                        "hooked ${clazz.name}.${method.name}" +
                            "(${method.parameterTypes.joinToString { it.simpleName }})",
                    )
                }
        } catch (error: Throwable) {
            if (error !is ClassNotFoundException) {
                module.log(
                    Log.WARN,
                    TAG,
                    "focus signature hook failed: ${error.message}",
                )
            }
        }

        if (hooked) hookedLoaders.add(classLoader)
        return hooked
    }

    private fun isNyaTermRequest(args: List<Any?>): Boolean =
        args.any(::containsNyaTermIdentity)

    private fun containsNyaTermIdentity(value: Any?): Boolean = when (value) {
        is String -> value == TransferNotificationContract.SOURCE_PACKAGE
        is StatusBarNotification ->
            value.packageName == TransferNotificationContract.SOURCE_PACKAGE
        is ApplicationInfo ->
            value.packageName == TransferNotificationContract.SOURCE_PACKAGE
        is PackageInfo ->
            value.packageName == TransferNotificationContract.SOURCE_PACKAGE
        is Bundle -> listOf("package", "pkg", "packageName", "targetPackage")
            .any { key -> value.getString(key) == TransferNotificationContract.SOURCE_PACKAGE }
        else -> false
    }
}
