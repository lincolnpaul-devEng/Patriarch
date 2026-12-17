package com.campus.network.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.campus.network.MainActivity
import com.campus.network.core.data.CallSignalingRepository
import com.campus.network.core.model.CallSessionStatus
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.notifications.CampusPushType
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.core.ui.theme.AlertRed
import com.campus.network.core.ui.theme.BrandGreen
import com.campus.network.core.ui.theme.TextWhite
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight standalone lock-screen Activity launched by `FullScreenIntent` for incoming calls.
 * Avoids mounting NavHost / Splash / heavy app screens until the user explicitly Accepts.
 */
class IncomingCallActivity : ComponentActivity() {

    private var sessionId: String = ""
    private var peerId: String = ""
    private var callerName: String = ""
    private var callerAvatarUrl: String? = null
    private var isVideo: Boolean = true
    private var actionHandled: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWindow()

        if (!bindFromIntent(intent)) {
            finishSafely()
            return
        }

        lifecycleScope.launch {
            IncomingCallCoordinator.dismissEvents.collect { dismissedSessionId ->
                if (!actionHandled &&
                    (dismissedSessionId.isBlank() || dismissedSessionId == sessionId)
                ) {
                    finishSafely()
                }
            }
        }

        setContent {
            LockScreenIncomingCallUi(
                callerName = callerName,
                callerAvatarUrl = callerAvatarUrl,
                isVideo = isVideo,
                onDecline = { handleDecline() },
                onAccept = { handleAccept() }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!bindFromIntent(intent)) {
            finishSafely()
        }
    }

    private fun bindFromIntent(source: Intent?): Boolean {
        if (source == null) return false
        val incomingSession = source.getStringExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID)
            ?.trim().orEmpty()
        val incomingPeer = source.getStringExtra(CampusSystemNotificationCenter.EXTRA_THREAD_ID)
            ?.trim().orEmpty()
        if (incomingPeer.isBlank() ||
            (incomingSession.isNotBlank() && IncomingCallCoordinator.isTerminated(incomingSession))
        ) {
            return false
        }
        sessionId = incomingSession
        peerId = incomingPeer
        callerName = source.getStringExtra(CampusSystemNotificationCenter.EXTRA_PEER_NAME)
            ?.trim().orEmpty().ifBlank { "Campus Call" }
        callerAvatarUrl = source.getStringExtra(CampusSystemNotificationCenter.EXTRA_PEER_AVATAR_URL)
        isVideo = source.getBooleanExtra(CampusSystemNotificationCenter.EXTRA_IS_VIDEO_CALL, true)
        return true
    }

    @Suppress("DEPRECATION")
    private fun configureLockScreenWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleDecline() {
        if (actionHandled) return
        actionHandled = true
        val sid = sessionId
        val pid = peerId
        IncomingCallService.stopRinging(this, sid.ifBlank { null })
        CampusSystemNotificationCenter.cancelIncomingCallNotification(this, pid, sid.ifBlank { null })

        if (sid.isNotBlank()) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    SupabaseSdkClientProvider.ensureSessionLoaded()
                    CallSignalingRepository().updateStatus(sid, CallSessionStatus.DECLINED)
                }
            }
        }
        finishSafely()
    }

    private fun handleAccept() {
        if (actionHandled) return
        actionHandled = true
        val sid = sessionId
        val pid = peerId
        IncomingCallService.stopRinging(this, sid.ifBlank { null })
        CampusSystemNotificationCenter.cancelIncomingCallNotification(this, pid, sid.ifBlank { null })

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CampusSystemNotificationCenter.EXTRA_PUSH_TYPE, CampusPushType.INCOMING_CALL.name)
            putExtra(CampusSystemNotificationCenter.EXTRA_AUTO_ACCEPT_CALL, true)
            putExtra(CampusSystemNotificationCenter.EXTRA_THREAD_ID, pid)
            putExtra(CampusSystemNotificationCenter.EXTRA_PEER_NAME, callerName)
            if (!callerAvatarUrl.isNullOrBlank()) {
                putExtra(CampusSystemNotificationCenter.EXTRA_PEER_AVATAR_URL, callerAvatarUrl)
            }
            putExtra(CampusSystemNotificationCenter.EXTRA_IS_VIDEO_CALL, isVideo)
            if (sid.isNotBlank()) {
                putExtra(CampusSystemNotificationCenter.EXTRA_CALL_SESSION_ID, sid)
            }
        }

        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager != null && keyguardManager.isKeyguardLocked) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        startActivity(mainIntent)
                        finishSafely()
                    }

                    override fun onDismissError() {
                        runCatching { startActivity(mainIntent) }
                        finishSafely()
                    }

                    override fun onDismissCancelled() {
                        finishSafely()
                    }
                }
            )
        } else {
            startActivity(mainIntent)
            finishSafely()
        }
    }

    private fun finishSafely() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                finishAndRemoveTask()
            } else {
                finish()
            }
        }.onFailure {
            finish()
        }
    }
}

@Composable
private fun LockScreenIncomingCallUi(
    callerName: String,
    callerAvatarUrl: String?,
    isVideo: Boolean,
    onDecline: () -> Unit,
    onAccept: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A141E), Color(0xFF0F1D2C), Color(0xFF080E16))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = Color(0x26FFFFFF),
                    border = BorderStroke(1.dp, Color(0x33FFFFFF))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "End-to-end encrypted",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(36.dp))

                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color(0x44FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CampusStudentAvatar(
                        avatarUrl = callerAvatarUrl,
                        fullName = callerName,
                        fontSize = 42.sp,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = callerName,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isVideo) "Incoming Campus Video Call..." else "Incoming Campus Audio Call...",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF94A3B8)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IncomingActionCircleButton(
                    icon = Icons.Default.CallEnd,
                    label = "Decline",
                    containerColor = AlertRed,
                    onClick = onDecline
                )
                IncomingActionCircleButton(
                    icon = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                    label = "Accept",
                    containerColor = BrandGreen,
                    onClick = onAccept
                )
            }
        }
    }
}

@Composable
private fun IncomingActionCircleButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .accessibleTouchTarget(minHeight = 88.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextWhite,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextWhite
        )
    }
}
