package com.nyakang.nyaterm

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import com.nyakang.nyaterm.core.files.RemoteFilesWorkspace
import com.nyakang.nyaterm.core.files.FileTransferManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

class NyaTermApplication : Application() {
    internal val fileTransferManager by lazy { FileTransferManager() }
    internal val filesWorkspace by lazy { RemoteFilesWorkspace(this) }

    override fun onCreate() {
        super.onCreate()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val enablePredictiveBack = getSharedPreferences(
                "nyaterm_appearance",
                Context.MODE_PRIVATE,
            ).getBoolean("enable_predictive_back", false)

            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/content/pm/ApplicationInfo;->setEnableOnBackInvokedCallback",
            )
            setEnableOnBackInvokedCallback(applicationInfo, enablePredictiveBack)
        }
    }

    companion object {
        fun setEnableOnBackInvokedCallback(
            appInfo: ApplicationInfo,
            enable: Boolean,
        ) {
            runCatching {
                val method = ApplicationInfo::class.java.getDeclaredMethod(
                    "setEnableOnBackInvokedCallback",
                    Boolean::class.javaPrimitiveType,
                )
                method.isAccessible = true
                method.invoke(appInfo, enable)
            }
        }
    }
}
