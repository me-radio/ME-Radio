package org.onedroid.radiowave

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import org.onedroid.radiowave.app.App
import org.onedroid.radiowave.app.player.PlayerController
import org.onedroid.radiowave.app.update.AppUpdatePrompt
import org.onedroid.radiowave.app.update.PendingApkInstaller
import org.onedroid.radiowave.app.utils.setActivityProvider

class MainActivity : ComponentActivity() {

    // Denial is fine: playback continues, only the notification controls
    // stay hidden. Nothing here gates starting a station.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setActivityProvider { this }
        installSplashScreen()
        requestNotificationPermissionOnFirstPlayback()

        setContent {
            enableEdgeToEdge(
                SystemBarStyle.dark(MaterialTheme.colorScheme.onSurface.toArgb()),
                SystemBarStyle.dark(MaterialTheme.colorScheme.onSurface.toArgb()),
            )
            App()
            MaterialTheme {
                AppUpdatePrompt()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PendingApkInstaller.resumeAfterPermissionSettings(this)
    }

    /**
     * Android 13+ needs POST_NOTIFICATIONS for the media playback
     * notification. Ask once, when playback first starts (the moment the
     * notification becomes relevant), never on TV/leanback devices where
     * the permission does not apply.
     */
    private fun requestNotificationPermissionOnFirstPlayback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) return

        lifecycleScope.launch {
            val playerController = runCatching {
                GlobalContext.get().get<PlayerController>()
            }.getOrNull() ?: return@launch
            playerController.isPlayingFlow.first { it }
            if (!isFinishing && !isDestroyed) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
