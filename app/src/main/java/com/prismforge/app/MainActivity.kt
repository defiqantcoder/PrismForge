package com.prismforge.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.prismforge.app.data.CrashLogStore
import com.prismforge.app.ui.navigation.PrismForgeNavHost
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.PrismForgeTheme

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        CrashLogStore.installUncaughtHandler(applicationContext)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0D0E12")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0D0E12"))
        )

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            PrismForgeTheme {
                Surface(color = ObsidianBg) {
                    PrismForgeNavHost(widthSizeClass = windowSizeClass.widthSizeClass)
                }
            }
        }
    }
}
