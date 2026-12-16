package com.campus.network.feature.messages.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campus.network.core.network.call.CallMediaProviderRegistry
import com.campus.network.core.network.call.StreamVideoCallMediaProvider
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.theme.BrandBlueMid
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.TextWhite
import io.getstream.video.android.compose.theme.VideoTheme
import io.getstream.video.android.compose.ui.components.video.VideoRenderer
import io.getstream.video.android.core.Call

@Composable
fun rememberActiveStreamCall(): Call? {
    val provider = CallMediaProviderRegistry.resolve() as? StreamVideoCallMediaProvider
    return if (provider != null) {
        val active by provider.activeCallFlow.collectAsStateWithLifecycle()
        active
    } else {
        null
    }
}

@Composable
private fun PeerVideoAvatarFallback(
    peerName: String,
    peerAvatarUrl: String?,
    statusText: String,
    isPip: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(
            Brush.radialGradient(
                colors = listOf(
                    Color(0xFF1E2D44),
                    Color(0xFF0F172A),
                    Color(0xFF030712)
                )
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(if (isPip) 6.dp else 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isPip) 48.dp else 110.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(BrandBluePrimary, BrandBlueMid)))
                    .border(2.dp, Color(0x66FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CampusStudentAvatar(
                    avatarUrl = peerAvatarUrl,
                    fullName = peerName,
                    backgroundColor = Color.Transparent,
                    initialsColor = TextWhite,
                    fontSize = if (isPip) 18.sp else 40.sp,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (!isPip) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = statusText,
                    color = Color(0xCCFFFFFF),
                    fontSize = 13.sp
                )
            }
        }
    }
}

/**
 * Renders Stream Video tracks inside Campus custom call chrome.
 * Local CameraX preview must be unbound while this is active (camera exclusive).
 */
@Composable
fun StreamRemoteParticipantVideo(
    peerName: String = "",
    peerAvatarUrl: String? = null,
    isPip: Boolean = false,
    modifier: Modifier = Modifier
) {
    val call = rememberActiveStreamCall()
    if (call == null) {
        PeerVideoAvatarFallback(
            peerName = peerName,
            peerAvatarUrl = peerAvatarUrl,
            statusText = "Connecting peer video…",
            isPip = isPip,
            modifier = modifier
        )
        return
    }
    val participants by call.state.participants.collectAsStateWithLifecycle()
    val me by call.state.me.collectAsStateWithLifecycle()
    val remote = participants.firstOrNull { it.sessionId != me?.sessionId }
    VideoTheme {
        if (remote == null) {
            PeerVideoAvatarFallback(
                peerName = peerName,
                peerAvatarUrl = peerAvatarUrl,
                statusText = "Waiting for peer…",
                isPip = isPip,
                modifier = modifier
            )
        } else {
            val remoteVideo by remote.video.collectAsStateWithLifecycle()
            val videoTrack = remoteVideo
            if (videoTrack != null) {
                VideoRenderer(
                    modifier = modifier.fillMaxSize(),
                    call = call,
                    video = videoTrack
                )
            } else {
                PeerVideoAvatarFallback(
                    peerName = peerName,
                    peerAvatarUrl = peerAvatarUrl,
                    statusText = "Peer camera off",
                    isPip = isPip,
                    modifier = modifier
                )
            }
        }
    }
}

@Composable
fun StreamLocalParticipantVideo(
    modifier: Modifier = Modifier
) {
    val call = rememberActiveStreamCall()
    if (call == null) {
        Box(modifier = modifier.background(Color(0xFF101722)))
        return
    }
    val me by call.state.me.collectAsStateWithLifecycle()
    VideoTheme {
        val local = me
        if (local == null) {
            Box(modifier = modifier.background(Color(0xFF101722)))
        } else {
            val localVideo by local.video.collectAsStateWithLifecycle()
            val videoTrack = localVideo
            if (videoTrack != null) {
                VideoRenderer(
                    modifier = modifier.fillMaxSize(),
                    call = call,
                    video = videoTrack
                )
            } else {
                Box(modifier = modifier.background(Color(0xFF101722)))
            }
        }
    }
}

fun peekActiveStreamCall(): Call? {
    return (CallMediaProviderRegistry.resolve() as? StreamVideoCallMediaProvider)?.activeCall
}
