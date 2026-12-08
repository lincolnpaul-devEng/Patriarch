package com.campus.network

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.core.ui.theme.CampusNetworkTheme
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.notifications.CampusNotificationPollManager
import com.campus.network.ui.MainAppScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        CampusSystemNotificationCenter.ensureChannelsCreated(this)
        CampusThemeController.initialize(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        CampusSystemNotificationCenter.emitDeepLinkFromIntent(intent)

        val app = application as CampusApplication

        setContent {
            val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
            CampusNetworkTheme(darkTheme = isDarkMode) {
                MainAppScreen(
                    container = app.container,
                    streamChatEngine = app.streamChatEngine
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        CampusNotificationPollManager.resumeForegroundPolling(this)
        val container = (application as CampusApplication).container
        container.liveStreamRealtimeCoordinator.resumeIfStarted()
        container.mapRealtimeCoordinator.resumeIfStarted()
    }

    override fun onStop() {
        super.onStop()
        CampusNotificationPollManager.pauseForegroundPolling()
        val container = (application as CampusApplication).container
        container.liveStreamRealtimeCoordinator.pause()
        container.mapRealtimeCoordinator.pause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        CampusSystemNotificationCenter.emitDeepLinkFromIntent(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            CampusNotificationPollManager.triggerNextPolledNotification(this)
        }
    }
}
