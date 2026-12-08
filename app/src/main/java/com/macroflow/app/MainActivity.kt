package com.macroflow.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.macroflow.app.ui.navigation.MacroFlowAppShell
import com.macroflow.app.ui.theme.MacroFlowTheme
import com.macroflow.core.model.AppCustomizationSettings

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* DashboardViewModel refreshes snapshot on lifecycle resume */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val container = (application as MacroFlowApplication).container
        val animatorScale = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)

        setContent {
            val appSettings by container.uiPreferencesRepository.appSettings
                .collectAsStateWithLifecycle(initialValue = AppCustomizationSettings())

            MacroFlowTheme(
                settings = appSettings,
                systemAnimationScaleNonZero = animatorScale > 0f
            ) {
                MacroFlowAppShell(
                    appContainer = container,
                    appSettings = appSettings,
                    onRequestNotificationPermission = ::requestPostNotificationsIfNeeded
                )
            }
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        startActivity((application as MacroFlowApplication).container.systemInspector.openAppNotificationSettingsIntent())
    }
}
