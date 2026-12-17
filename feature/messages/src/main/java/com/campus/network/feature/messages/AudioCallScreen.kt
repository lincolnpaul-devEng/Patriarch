package com.campus.network.feature.messages

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.theme.AlertRed
import com.campus.network.core.ui.theme.BrandBlueAction
import com.campus.network.core.ui.theme.BrandBlueMid
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.BrandGreen
import com.campus.network.core.ui.theme.TextMuted
import com.campus.network.core.ui.theme.TextWhite
import com.campus.network.feature.messages.audio.VoiceFilterPreset
import com.campus.network.feature.messages.components.InCallMoreOptionsSheet
import com.campus.network.feature.messages.components.VoiceMorphSheet

@Composable
fun AudioCallScreen(
    callState: CallUiState,
    onEvent: (MessagesEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var isMoreOptionsOpen by remember { mutableStateOf(false) }
    var isVoiceFilterOpen by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotionEnabled()
    val view = LocalView.current
    val context = LocalContext.current
    var pendingPermissionEvent by remember { mutableStateOf<MessagesEvent?>(null) }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val eventToRun = pendingPermissionEvent
        pendingPermissionEvent = null
        if (granted && eventToRun != null) {
            onEvent(eventToRun)
        }
    }
    val launchWithMicPermission: (MessagesEvent) -> Unit = { targetEvent ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            onEvent(targetEvent)
        } else {
            pendingPermissionEvent = targetEvent
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(callState.callSessionId, callState.pendingAutoAccept, callState.status) {
        if (callState.status == CallStatus.INCOMING && callState.pendingAutoAccept) {
            launchWithMicPermission(MessagesEvent.AcceptCall)
        }
    }

    // Keep white status-bar icons legible against the dark navy Audio Call backdrop.
    DisposableEffect(view) {
        var ctx: Context = view.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (controller != null && prevLightStatus != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
            }
        }
    }

    val pulseScale: Float
    val pulseAlpha: Float
    if (reducedMotion) {
        pulseScale = 1.0f
        pulseAlpha = 0.16f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "AcousticPulse")
        pulseScale = infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "PulseScale"
        ).value
        pulseAlpha = infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "PulseAlpha"
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF070E18),
                        Color(0xFF0E1726),
                        Color(0xFF09111D)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Bar: Minimize (Left) | Peer Name & Encryption (Center) | Add Participant (Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Minimize Button
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0x26FFFFFF))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable { onEvent(MessagesEvent.EndCall) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloseFullscreen,
                        contentDescription = "Minimize Call",
                        tint = TextWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Peer Name, Call Status & End-to-end Encrypted indicator
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = callState.peerName.ifBlank { "Campus Peer" },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.accessibleHeading()
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (callState.status) {
                            CallStatus.CALLING -> "Calling…"
                            CallStatus.RINGING -> "Ringing…"
                            CallStatus.INCOMING -> "Incoming audio call"
                            CallStatus.CONNECTING -> "Connecting…"
                            CallStatus.CONNECTED -> formatCallDuration(callState.durationSeconds)
                            CallStatus.FAILED -> "Call couldn't connect"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = when (callState.status) {
                            CallStatus.CONNECTED -> Color(0xFF4ADE80)
                            CallStatus.FAILED -> Color(0xFFFCA5A5)
                            else -> Color(0xCCFFFFFF)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = if (callState.status != CallStatus.CONNECTED) {
                            Modifier.accessibleLiveRegion(assertive = false)
                        } else {
                            Modifier
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Encrypted",
                            tint = Color(0xB3FFFFFF),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "End-to-end encrypted",
                            fontSize = 12.sp,
                            color = Color(0xB3FFFFFF),
                            maxLines = 1
                        )
                    }

                    if (callState.activeVoiceFilter != VoiceFilterPreset.NATURAL) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFDD2476).copy(alpha = 0.25f),
                            border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0xFFFF512F)),
                            modifier = Modifier
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .semantics(mergeDescendants = true) { role = Role.Button }
                                .clickable { isVoiceFilterOpen = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = Color(0xFFFFB3C1),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Voice: ${callState.activeVoiceFilter.title}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB3C1)
                                )
                            }
                        }
                    }
                }

                // Add Participant Button
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0x26FFFFFF))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable { isMoreOptionsOpen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = "Add Participant",
                        tint = TextWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 2. Center: Failed Call Recovery Card OR Prominent Circular Avatar
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (callState.status == CallStatus.FAILED) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF101924),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                Color(0xFF1E2D44),
                                                Color(0xFF131D2E)
                                            )
                                        )
                                    )
                                    .border(1.5.dp, Color(0x3338BDF8), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                CampusStudentAvatar(
                                    avatarUrl = callState.peerAvatarUrl,
                                    fullName = callState.peerName,
                                    backgroundColor = Color.Transparent,
                                    initialsColor = TextWhite,
                                    fontSize = 22.sp,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = "Let's try that again",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextWhite,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = callState.connectionState.ifBlank {
                                    "Could not connect the call. Please try again."
                                },
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                color = Color(0xCCFFFFFF),
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onEvent(MessagesEvent.EndCall) },
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                    modifier = Modifier.accessibleTouchTarget()
                                ) {
                                    Text("Close", color = TextWhite, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { launchWithMicPermission(MessagesEvent.RetryCall) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF0B0612)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                                    modifier = Modifier.accessibleTouchTarget()
                                ) {
                                    Text("Try again", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    // Subtle Ambient Wave Ring
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(BrandBlueAction.copy(alpha = pulseAlpha))
                    )

                    // Large Primary Avatar Circle (Mirroring reference layout)
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF1E2D44),
                                        Color(0xFF131D2E)
                                    )
                                )
                            )
                            .border(3.dp, Color(0x3338BDF8), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        CampusStudentAvatar(
                            avatarUrl = callState.peerAvatarUrl,
                            fullName = callState.peerName,
                            backgroundColor = Color.Transparent,
                            initialsColor = TextWhite,
                            fontSize = 68.sp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // 3. Bottom controls — Answer/Decline ONLY while incoming, otherwise in-call grid
            if (callState.status == CallStatus.INCOMING) {
                IncomingCallActions(
                    onDecline = { onEvent(MessagesEvent.DeclineCall) },
                    onAccept = { launchWithMicPermission(MessagesEvent.AcceptCall) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = Color(0xFF101924),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x26FFFFFF)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallGridButton(
                                icon = if (callState.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                label = "Speaker",
                                isActive = callState.isSpeakerOn,
                                stateLabel = if (callState.isSpeakerOn) "On" else "Off",
                                onClick = { onEvent(MessagesEvent.ToggleSpeaker) }
                            )

                            CallGridButton(
                                icon = if (callState.isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                label = "Video",
                                isActive = callState.isVideoEnabled,
                                stateLabel = if (callState.isVideoEnabled) "On" else "Off",
                                onClick = { onEvent(MessagesEvent.ToggleVideo) }
                            )

                            CallGridButton(
                                icon = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                label = if (callState.isMuted) "Unmute" else "Mute",
                                isActive = callState.isMuted,
                                stateLabel = if (callState.isMuted) "Muted" else "Unmuted",
                                onClick = { onEvent(MessagesEvent.ToggleMute) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CallGridButton(
                                icon = Icons.Default.MoreHoriz,
                                label = "More",
                                isActive = isMoreOptionsOpen || isVoiceFilterOpen || (callState.activeVoiceFilter != VoiceFilterPreset.NATURAL),
                                onClick = { isMoreOptionsOpen = true }
                            )

                            EndCallButton(
                                onClick = { onEvent(MessagesEvent.EndCall) }
                            )

                            CallGridButton(
                                icon = Icons.Default.PresentToAll,
                                label = "Share",
                                isActive = false,
                                onClick = { }
                            )
                        }
                    }
                }
            }
        }

        // In-Call More Options Sheet
        if (isMoreOptionsOpen) {
            InCallMoreOptionsSheet(
                callState = callState,
                onOpenVoiceFilter = {
                    isMoreOptionsOpen = false
                    isVoiceFilterOpen = true
                },
                onDismiss = { isMoreOptionsOpen = false }
            )
        }

        // Dedicated Voice Morphing Sheet
        if (isVoiceFilterOpen) {
            VoiceMorphSheet(
                callState = callState,
                onEvent = onEvent,
                onDismiss = { isVoiceFilterOpen = false }
            )
        }
    }
}

@Composable
private fun CallGridButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    stateLabel: String? = null,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .accessibleTouchTarget(minWidth = 60.dp, minHeight = 60.dp)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (stateLabel != null) {
                    stateDescription = stateLabel
                }
            }
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(if (isActive) BrandBlueAction else Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TextWhite,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextWhite
        )
    }
}

@Composable
private fun EndCallButton(
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .accessibleTouchTarget(minWidth = 64.dp, minHeight = 64.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(AlertRed),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CallEnd,
                contentDescription = "End Call",
                tint = TextWhite,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "End",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextWhite
        )
    }
}

@Composable
fun IncomingCallActions(
    onDecline: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .accessibleTouchTarget()
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Decline incoming call"
                }
                .clickable(onClick = onDecline)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(AlertRed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CallEnd,
                    contentDescription = null,
                    tint = TextWhite,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Decline", fontSize = 13.sp, color = TextWhite, fontWeight = FontWeight.Medium)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .accessibleTouchTarget()
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "Accept incoming call"
                }
                .clickable(onClick = onAccept)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF047857)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "Answer",
                    tint = TextWhite,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Answer", fontSize = 13.sp, color = TextWhite, fontWeight = FontWeight.Medium)
        }
    }
}

fun formatCallDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}
