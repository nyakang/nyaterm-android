package com.nyakang.nyaterm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.nyakang.nyaterm.ui.NyaTermApp

class MainActivity : ComponentActivity() {
    private var firstCompositionReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition {
            !firstCompositionReady
        }

        enableEdgeToEdge()
        setContent {
            NyaTermApp(
                onFirstCompositionReady = { firstCompositionReady = true },
            )
        }
    }
}
