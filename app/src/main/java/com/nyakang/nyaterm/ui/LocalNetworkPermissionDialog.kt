package com.nyakang.nyaterm.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nyakang.nyaterm.R
import com.nyakang.nyaterm.core.ssh.LocalNetworkRequests
import com.nyakang.nyaterm.ui.components.NyaTermDialog
import com.nyakang.nyaterm.ui.components.NyaTermText

@Composable
internal fun LocalNetworkPermissionDialog() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return
    val context = LocalContext.current
    val request by LocalNetworkRequests.request.collectAsStateWithLifecycle()
    var launched by rememberSaveable { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        launched = false
        denied = LocalNetworkRequests.request.value?.complete(granted) == true && !granted
    }
    LaunchedEffect(request) {
        if (request?.isActive == true && !launched) {
            launched = true
            launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    NyaTermDialog(
        show = denied,
        title = stringResource(R.string.local_network_required),
        confirmLabel = stringResource(R.string.local_network_settings),
        dismissLabel = stringResource(R.string.close),
        onConfirm = {
            denied = false
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            )
        },
        onDismiss = { denied = false },
    ) {
        NyaTermText(stringResource(R.string.local_network_explanation))
    }
}
