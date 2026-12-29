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
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        requestNotificationPermissionIfNeeded()

        val appContainer = (application as YtmApplication).container
        appContainer.playerConnection.connect()

        dispatchIncomingIntent(intent)

        setContent {
            val userSettings by appContainer.appPreferences.settings.collectAsStateWithLifecycle()
            val pendingEvent by pendingIntentEvent.collectAsStateWithLifecycle()
            YtmClientTheme(
                appearanceMode = userSettings.appearanceMode,
                themeMode = userSettings.themeMode,
                amoledBlackEnabled = userSettings.amoledBlackEnabled,
                accentColorArgb = userSettings.accentColorArgb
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

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        enableHighRefreshRate()
    }

    override fun onResume() {
        super.onResume()
        enableHighRefreshRate()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableHighRefreshRate()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    /**
     * Matches the window's active display mode to the device display's highest supported refresh
     * rate at its native physical resolution (e.g. 90Hz / 120Hz / 144Hz / 165Hz), falling back
     * to a 120Hz preferred refresh-rate hint when OEM governors report a single mode.
     * Setting both `preferredDisplayModeId` and `preferredRefreshRate` ensures Samsung One UI,
     * Xiaomi HyperOS, OnePlus, and Pixel LTPO governors keep the UI running at full native Hz.
     */
    private fun enableHighRefreshRate() {
        runCatching {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = currentDisplay.mode
            val supportedModes = currentDisplay.supportedModes
            val sameResolutionModes = supportedModes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            val bestMode = (if (sameResolutionModes.isNotEmpty()) sameResolutionModes else supportedModes.toList())
                .maxByOrNull { it.refreshRate }

            val targetRefreshRate = bestMode?.refreshRate?.takeIf { it > 60.5f } ?: 120f
            val targetModeId = bestMode?.modeId ?: 0

            val currentAttrs = window.attributes
            if (currentAttrs.preferredDisplayModeId == targetModeId &&
                kotlin.math.abs(currentAttrs.preferredRefreshRate - targetRefreshRate) < 0.5f
            ) {
                return
            }

            val lp = WindowManager.LayoutParams().apply {
                copyFrom(currentAttrs)
                if (targetModeId != 0) {
                    preferredDisplayModeId = targetModeId
                }
                preferredRefreshRate = targetRefreshRate
            }
            window.attributes = lp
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
