package com.localhf.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.files.IncomingShare
import com.localhf.chat.data.local.AppSettings
import com.localhf.chat.ui.navigation.PocketHfAppUi
import com.localhf.chat.ui.theme.PocketHfTheme

class MainActivity : ComponentActivity() {

    private val launchJarvisSignal = mutableStateOf(false)

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* No-op */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        if (intent?.getBooleanExtra(EXTRA_LAUNCH_JARVIS, false) == true) {
            launchJarvisSignal.value = true
        }
        IncomingShare.offerFromIntent(this, intent)

        val settingsStore = (application as PocketHfApp).settingsDataStore

        setContent {
            val settings by settingsStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> systemDark
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            PocketHfTheme(
                themeMode = settings.themeMode,
                lightThemeId = settings.lightThemeId,
                darkThemeId = settings.darkThemeId
            ) {
                PocketHfAppUi(
                    launchJarvisRequested = launchJarvisSignal.value,
                    onConsumeLaunchJarvis = { launchJarvisSignal.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_LAUNCH_JARVIS, false)) {
            launchJarvisSignal.value = true
        }
        IncomingShare.offerFromIntent(this, intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        const val EXTRA_LAUNCH_JARVIS = "com.localhf.chat.LAUNCH_JARVIS"
    }
}
