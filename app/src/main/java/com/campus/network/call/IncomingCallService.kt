package com.campus.network.call

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.campus.network.core.data.CallSignalingRepository
import com.campus.network.core.model.CallSessionStatus
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Dedicated Android 8-15 (API 26-35) Foreground Service (`phoneCall`) for incoming VoIP calls.
 * Posts the high-priority `CallStyle` + `FullScreenIntent` notification synchronously on start,
 * plays native looping ringtone/vibration respecting the device ringer mode, and auto-stops
 * if the caller cancels or the 45-second ring window expires.
 */
class IncomingCallService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchdogJob: Job? = null
    private var ringLoopJob: Job? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var currentSessionId: String? = null
    private var currentNotificationId: Int = 0
    private var currentPeerId: String = ""
    private var currentCallerName: String = ""
    private var currentCallerAvatarUrl: String? = null
    private var currentIsVideo: Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_RINGING
        if (action == ACTION_STOP_RINGING) {
            val targetSession = intent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID)
            if (targetSession.isNullOrBlank() || targetSession == currentSessionId) {
                stopAllAndFinish(removeNotification = true)
            }
            return START_NOT_STICKY
        }

        val sessionId = intent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID)
            ?.trim().orEmpty()
        val peerId = intent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_THREAD_ID)
            ?.trim().orEmpty()
        val callerName = intent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_PEER_NAME)
            ?.trim().orEmpty().ifBlank { "Campus Call" }
        val callerAvatarUrl = intent?.getStringExtra(CampusSystemNotificationCenter.EXTRA_PEER_AVATAR_URL)
        val isVideo = intent?.getBooleanExtra(CampusSystemNotificationCenter.EXTRA_IS_VIDEO_CALL, true) ?: true

        if (sessionId.isBlank() || peerId.isBlank() || IncomingCallCoordinator.isTerminated(sessionId)) {
            stopAllAndFinish(removeNotification = true)
            return START_NOT_STICKY
        }

        currentSessionId = sessionId
        currentPeerId = peerId
        currentCallerName = callerName
        currentCallerAvatarUrl = callerAvatarUrl
        currentIsVideo = isVideo
        val notificationId = CampusSystemNotificationCenter.incomingCallNotificationId(peerId, sessionId)
        currentNotificationId = notificationId

        // Must promote to Foreground synchronously before any async I/O to avoid API 26+/34+ FGS crashes.
        val initialNotification = CampusSystemNotificationCenter.buildIncomingCallNotification(
            context = applicationContext,
            notificationId = notificationId,
            peerId = peerId,
            callerName = callerName,
            callerRoleOrHandle = "Campus call",
            isVideoCall = isVideo,
            callSessionId = sessionId,
            callerAvatarUrl = callerAvatarUrl,
            useFallbackChannel = false,
            isSilentRePost = false
        )

        val foregroundStarted = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            } else {
                0
            }
            ServiceCompat.startForeground(this, notificationId, initialNotification, fgsType)
            true
        }.getOrElse { err ->
            Log.w(TAG, "Unable to promote IncomingCallService to foreground; posting fallback notification", err)
            IncomingCallCoordinator.clearActiveSession(sessionId)
            CampusSystemNotificationCenter.showIncomingCallNotification(
                context = applicationContext,
                peerId = peerId,
                callerName = callerName,
                callerRoleOrHandle = "Campus call",
                isVideoCall = isVideo,
                callSessionId = sessionId,
                callerAvatarUrl = callerAvatarUrl
            )
            stopSelf()
            false
        }

        if (!foregroundStarted) {
            return START_NOT_STICKY
        }

        startNativeRinging()
        loadAndUpdateCallerAvatar(notificationId, peerId, callerName, callerAvatarUrl, isVideo, sessionId)
        startRemoteSessionWatchdog(sessionId)

        return START_NOT_STICKY
    }

    private fun startNativeRinging() {
        stopNativeRinging()
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringerMode == AudioManager.RINGER_MODE_SILENT) return

        // Vibrate in both NORMAL and VIBRATE modes
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0L, 900L, 900L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(pattern, 0)
            }
        }.onFailure { Log.w(TAG, "Vibration start warning", it) }

        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) return

        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val created = RingtoneManager.getRingtone(applicationContext, uri) ?: return@runCatching
            created.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                created.isLooping = true
            }
            created.play()
            ringtone = created

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                ringLoopJob = serviceScope.launch(Dispatchers.Main) {
                    while (isActive) {
                        delay(3_500L)
                        if (!created.isPlaying) {
                            runCatching { created.play() }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Native ringtone start warning", it) }
    }

    private fun stopNativeRinging() {
        ringLoopJob?.cancel()
        ringLoopJob = null
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun loadAndUpdateCallerAvatar(
        notificationId: Int,
        peerId: String,
        callerName: String,
        callerAvatarUrl: String?,
        isVideo: Boolean,
        sessionId: String
    ) {
        serviceScope.launch {
            val photo = CampusSystemNotificationCenter.loadCallerAvatarBitmapBlocking(peerId, callerAvatarUrl)
                ?: return@launch
            if (!isActive || currentSessionId != sessionId) return@launch
            val updated = CampusSystemNotificationCenter.buildIncomingCallNotification(
                context = applicationContext,
                notificationId = notificationId,
                peerId = peerId,
                callerName = callerName,
                callerRoleOrHandle = "Campus call",
                isVideoCall = isVideo,
                callSessionId = sessionId,
                callerAvatarUrl = callerAvatarUrl,
                callerAvatarBitmap = photo,
                useFallbackChannel = false,
                isSilentRePost = true
            )
            runCatching { NotificationManagerCompat.from(applicationContext).notify(notificationId, updated) }
        }
    }

    private fun startRemoteSessionWatchdog(sessionId: String) {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            val startedAtMs = System.currentTimeMillis()
            val signalingRepo = CallSignalingRepository()
            while (isActive && currentSessionId == sessionId) {
                if (System.currentTimeMillis() - startedAtMs >= MAX_RING_DURATION_MS) {
                    IncomingCallCoordinator.markTerminated(sessionId)
                    runCatching {
                        SupabaseSdkClientProvider.ensureSessionLoaded()
                        signalingRepo.updateStatus(sessionId, CallSessionStatus.MISSED)
                    }
                    CampusSystemNotificationCenter.showMissedCallNotification(
                        context = applicationContext,
                        peerId = currentPeerId,
                        callerName = currentCallerName,
                        isVideoCall = currentIsVideo,
                        callerAvatarUrl = currentCallerAvatarUrl
                    )
                    stopAllAndFinish(removeNotification = true)
                    return@launch
                }
                delay(WATCHDOG_POLL_MS)
                val status = runCatching {
                    SupabaseSdkClientProvider.ensureSessionLoaded()
                    signalingRepo.getSessionStatus(sessionId)
                }.getOrNull() ?: continue

                when (status) {
                    CallSessionStatus.ACCEPTED -> {
                        IncomingCallCoordinator.markTerminated(sessionId)
                        stopAllAndFinish(removeNotification = true)
                        return@launch
                    }
                    CallSessionStatus.DECLINED,
                    CallSessionStatus.ENDED,
                    CallSessionStatus.MISSED,
                    CallSessionStatus.FAILED -> {
                        IncomingCallCoordinator.markTerminated(sessionId)
                        if (status == CallSessionStatus.ENDED || status == CallSessionStatus.MISSED) {
                            CampusSystemNotificationCenter.showMissedCallNotification(
                                context = applicationContext,
                                peerId = currentPeerId,
                                callerName = currentCallerName,
                                isVideoCall = currentIsVideo,
                                callerAvatarUrl = currentCallerAvatarUrl
                            )
                        }
                        stopAllAndFinish(removeNotification = true)
                        return@launch
                    }
                    CallSessionStatus.RINGING -> Unit
                }
            }
        }
    }

    private fun stopAllAndFinish(removeNotification: Boolean) {
        val endedSession = currentSessionId
        currentSessionId = null
        watchdogJob?.cancel()
        watchdogJob = null
        stopNativeRinging()
        if (!endedSession.isNullOrBlank()) {
            IncomingCallCoordinator.clearActiveSession(endedSession)
        }
        runCatching { stopForeground(if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH) }
        if (removeNotification && currentNotificationId != 0) {
            runCatching { NotificationManagerCompat.from(applicationContext).cancel(currentNotificationId) }
        }
        stopSelf()
    }

    override fun onDestroy() {
        stopNativeRinging()
        watchdogJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "IncomingCallService"
        private const val MAX_RING_DURATION_MS = 45_000L
        private const val WATCHDOG_POLL_MS = 2_500L

        const val ACTION_START_RINGING = "com.campus.network.action.START_INCOMING_RINGING"
        const val ACTION_STOP_RINGING = "com.campus.network.action.STOP_INCOMING_RINGING"

        fun startRingingSafely(
            context: Context,
            sessionId: String,
            peerId: String,
            callerName: String,
            callerAvatarUrl: String? = null,
            isVideo: Boolean
        ) {
            val appContext = context.applicationContext
            if (!IncomingCallCoordinator.tryBeginRinging(sessionId)) {
                return
            }
            val intent = Intent(appContext, IncomingCallService::class.java).apply {
                action = ACTION_START_RINGING
                putExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID, sessionId)
                putExtra(CampusSystemNotificationCenter.EXTRA_THREAD_ID, peerId)
                putExtra(CampusSystemNotificationCenter.EXTRA_PEER_NAME, callerName)
                if (!callerAvatarUrl.isNullOrBlank()) {
                    putExtra(CampusSystemNotificationCenter.EXTRA_PEER_AVATAR_URL, callerAvatarUrl)
                }
                putExtra(CampusSystemNotificationCenter.EXTRA_IS_VIDEO_CALL, isVideo)
            }
            try {
                ContextCompat.startForegroundService(appContext, intent)
            } catch (t: Throwable) {
                Log.w(TAG, "Background FGS start denied on this OS; posting fallback CallStyle notification", t)
                IncomingCallCoordinator.clearActiveSession(sessionId)
                CampusSystemNotificationCenter.showIncomingCallNotification(
                    context = appContext,
                    peerId = peerId,
                    callerName = callerName,
                    callerRoleOrHandle = "Campus call",
                    isVideoCall = isVideo,
                    callSessionId = sessionId,
                    callerAvatarUrl = callerAvatarUrl
                )
            }
        }

        fun stopRinging(context: Context, sessionId: String? = null) {
            val appContext = context.applicationContext
            if (!sessionId.isNullOrBlank()) {
                IncomingCallCoordinator.clearActiveSession(sessionId)
            }
            IncomingCallCoordinator.markTerminated(sessionId)
            val stopIntent = Intent(appContext, IncomingCallService::class.java).apply {
                action = ACTION_STOP_RINGING
                if (!sessionId.isNullOrBlank()) {
                    putExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID, sessionId)
                }
            }
            runCatching { appContext.stopService(stopIntent) }
        }
    }
}
