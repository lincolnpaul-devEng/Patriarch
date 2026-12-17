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
import androidx.lifecycle.lifecycleScope
import com.campus.network.call.IncomingCallService
import com.campus.network.core.data.UserPresenceRepository
import com.campus.network.core.model.stableUserId
import com.campus.network.core.ui.notifications.CampusPushType
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.core.ui.theme.CampusNetworkTheme
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.notifications.CampusNotificationPollManager
import com.campus.network.ui.MainAppScreen
import com.campus.network.update.AppUpdateManager
import com.campus.network.update.RemoteAppVersion
import com.campus.network.update.UpdateRequiredScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val requiredAppUpdate = MutableStateFlow<RemoteAppVersion?>(null)
    private val isOpeningIncomingCall = MutableStateFlow(false)
    private var lastUpdateCheckAtMs: Long = 0L
    private var presenceHeartbeatJob: Job? = null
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

        handleIncomingCallIntentCleanup(intent)
        CampusSystemNotificationCenter.emitDeepLinkFromIntent(intent)
        checkForCloudAppUpdate(force = true)

        val app = application as CampusApplication

        setContent {
            val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
            val pendingUpdate by requiredAppUpdate.collectAsState()
            val openingCall by isOpeningIncomingCall.collectAsState()
            CampusNetworkTheme(darkTheme = isDarkMode) {
                val update = pendingUpdate
                if (update != null && !openingCall) {
                    UpdateRequiredScreen(remoteVersion = update)
                } else {
                    MainAppScreen(
                        container = app.container,
                        streamChatEngine = app.streamChatEngine
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        CampusSystemNotificationCenter.isAppInForeground = true
        checkForCloudAppUpdate(force = false)
        CampusNotificationPollManager.resumeForegroundPolling(this)
        val container = (application as CampusApplication).container
        container.liveStreamRealtimeCoordinator.resumeIfStarted()
        container.mapRealtimeCoordinator.resumeIfStarted()
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = lifecycleScope.launch {
            container.studentProfileRepository.studentProfile.collectLatest { profile ->
                val userId = profile.stableUserId().trim()
                if (userId.isBlank()) return@collectLatest
                if (!profile.isOnlineStatusVisible) {
                    container.userPresenceRepository.publishPresence(userId, isOnline = false)
                    return@collectLatest
                }
                while (isActive) {
                    container.userPresenceRepository.publishPresence(userId, isOnline = true)
                    delay(UserPresenceRepository.HEARTBEAT_INTERVAL_MS)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        CampusSystemNotificationCenter.isAppInForeground = false
        presenceHeartbeatJob?.cancel()
        presenceHeartbeatJob = null
        CampusNotificationPollManager.pauseForegroundPolling()
        val container = (application as CampusApplication).container
        container.liveStreamRealtimeCoordinator.pause()
        container.mapRealtimeCoordinator.pause()
        val userId = container.studentProfileRepository.studentProfile.value.stableUserId().trim()
        if (userId.isNotBlank()) {
            CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                container.userPresenceRepository.publishPresence(userId, isOnline = false)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingCallIntentCleanup(intent)
        CampusSystemNotificationCenter.emitDeepLinkFromIntent(intent)
    }

    private fun handleIncomingCallIntentCleanup(targetIntent: Intent?) {
        val isIncomingCall = targetIntent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_PUSH_TYPE) ==
            CampusPushType.INCOMING_CALL.name
        isOpeningIncomingCall.value = isIncomingCall
        if (isIncomingCall) {
            val sessionId = targetIntent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID)
            val peerId = targetIntent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_THREAD_ID).orEmpty()
            IncomingCallService.stopRinging(this, sessionId)
            CampusSystemNotificationCenter.cancelIncomingCallNotification(this, peerId, sessionId)
        }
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

    private fun checkForCloudAppUpdate(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateCheckAtMs < UPDATE_CHECK_THROTTLE_MS) return
        lastUpdateCheckAtMs = now
        lifecycleScope.launch {
            val update = AppUpdateManager.checkForUpdate(
                manifestUrl = BuildConfig.APP_UPDATE_MANIFEST_URL,
                fallbackApkUrl = BuildConfig.APP_UPDATE_APK_URL,
                localVersionCode = BuildConfig.VERSION_CODE,
                localVersionName = BuildConfig.VERSION_NAME
            )
            if (update != null) {
                requiredAppUpdate.value = update
            }
        }
    }

    companion object {
        private const val UPDATE_CHECK_THROTTLE_MS = 60_000L
    }
}
