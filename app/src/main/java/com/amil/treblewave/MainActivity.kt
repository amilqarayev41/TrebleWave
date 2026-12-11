package com.amil.treblewave

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.amil.treblewave.ui.navigation.YtmNavHost
import com.amil.treblewave.ui.theme.LocalIsDarkTheme
import com.amil.treblewave.ui.theme.YtmClientTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingAppIntentEvent(
    val id: Long = System.nanoTime(),
    val action: IncomingAppAction
)

class MainActivity : ComponentActivity() {

    private val _pendingIntentEvent = MutableStateFlow<PendingAppIntentEvent?>(null)
    private val pendingIntentEvent = _pendingIntentEvent.asStateFlow()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification permission result handled by system */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        enableHighRefreshRate()
        requestNotificationPermissionIfNeeded()

        val appContainer = (application as YtmApplication).container
        appContainer.playerConnection.connect()

        dispatchIncomingIntent(intent)

        setContent {
            val userSettings by appContainer.appPreferences.settings.collectAsStateWithLifecycle()
            val pendingEvent by pendingIntentEvent.collectAsStateWithLifecycle()
            YtmClientTheme(
                appearanceMode = userSettings.appearanceMode,
                themeMode = userSettings.themeMode
            ) {
                val isDark = LocalIsDarkTheme.current
                val bgArgb = MaterialTheme.colorScheme.background.toArgb()
                SideEffect {
                    window.decorView.setBackgroundColor(bgArgb)
                    @Suppress("DEPRECATION")
                    run {
                        window.statusBarColor = Color.TRANSPARENT
                        window.navigationBarColor = Color.TRANSPARENT
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isStatusBarContrastEnforced = false
                        window.isNavigationBarContrastEnforced = false
                    }
                    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                    insetsController.isAppearanceLightStatusBars = !isDark
                    insetsController.isAppearanceLightNavigationBars = !isDark
                }
                YtmNavHost(
                    appContainer = appContainer,
                    pendingIntentEvent = pendingEvent,
                    onConsumeIntentEvent = { consumedId ->
                        if (_pendingIntentEvent.value?.id == consumedId) {
                            _pendingIntentEvent.value = null
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    /**
     * Selects the highest supported refresh rate display mode matching the active physical
     * resolution (e.g. 90Hz / 120Hz / 144Hz) so OEM frame-rate governors never throttle
     * Compose scrolling and animations down to 60Hz.
     */
    private fun enableHighRefreshRate() {
        runCatching {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val activeMode = currentDisplay.mode ?: return
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == activeMode.physicalWidth &&
                        it.physicalHeight == activeMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: currentDisplay.supportedModes.maxByOrNull { it.refreshRate }
                ?: return

            val lp = window.attributes
            if (lp.preferredDisplayModeId != bestMode.modeId || lp.preferredRefreshRate != bestMode.refreshRate) {
                lp.preferredDisplayModeId = bestMode.modeId
                lp.preferredRefreshRate = bestMode.refreshRate
                window.attributes = lp
            }
        }
    }

    private fun dispatchIncomingIntent(intent: Intent?) {
        val action = IncomingIntentParser.parse(intent) ?: return
        _pendingIntentEvent.value = PendingAppIntentEvent(action = action)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.amil.treblewave.extra.OPEN_NOW_PLAYING"
    }
}
