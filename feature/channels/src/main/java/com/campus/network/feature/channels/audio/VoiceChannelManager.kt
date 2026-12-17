package com.campus.network.feature.channels.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.campus.network.core.network.BuildConfig
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.network.call.StreamVideoCallMediaProvider
import com.campus.network.core.network.call.StreamVideoClientHost
import io.getstream.video.android.core.Call
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class VoiceConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    FAILED
}

data class VoiceParticipant(
    val sessionId: String,
    val userId: String,
    val displayName: String,
    val avatarUrl: String?,
    val isAudioEnabled: Boolean,
    val isSelf: Boolean
)

data class VoiceChannelState(
    val channelId: String? = null,
    val serverId: String? = null,
    val channelName: String = "",
    val connectionState: VoiceConnectionState = VoiceConnectionState.IDLE,
    val isMicMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val participants: List<VoiceParticipant> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Coordinates real Stream Video WebRTC audio-room sessions for server voice channels.
 * Joins with camera disabled, mic active when RECORD_AUDIO is granted, and speakerphone enabled.
 */
class VoiceChannelManager {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(VoiceChannelState())
    val state: StateFlow<VoiceChannelState> = _state.asStateFlow()

    private var activeCall: Call? = null
    private var participantCollectorJob: Job? = null

    suspend fun joinVoiceChannel(
        context: Context,
        channelId: String,
        serverId: String,
        channelName: String,
        userId: String,
        displayName: String
    ): Result<Unit> = mutex.withLock {
        val apiKey = BuildConfig.STREAM_API_KEY
        if (apiKey.isBlank()) {
            val err = IllegalStateException("Voice service is not configured")
            _state.value = VoiceChannelState(
                channelId = channelId,
                serverId = serverId,
                channelName = channelName,
                connectionState = VoiceConnectionState.FAILED,
                errorMessage = err.message
            )
            return@withLock Result.failure(err)
        }
        if (userId.isBlank()) {
            val err = IllegalArgumentException("Sign in before joining a voice channel")
            _state.value = VoiceChannelState(
                channelId = channelId,
                serverId = serverId,
                channelName = channelName,
                connectionState = VoiceConnectionState.FAILED,
                errorMessage = err.message
            )
            return@withLock Result.failure(err)
        }

        val current = _state.value
        if (current.channelId == channelId &&
            current.connectionState == VoiceConnectionState.CONNECTED &&
            activeCall != null
        ) {
            return@withLock Result.success(Unit)
        }

        leaveActiveCallLocked()
        _state.value = VoiceChannelState(
            channelId = channelId,
            serverId = serverId,
            channelName = channelName,
            connectionState = VoiceConnectionState.CONNECTING,
            isMicMuted = false,
            isSpeakerOn = true
        )

        val appCtx = context.applicationContext
        val hasAudioPermission = appCtx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        return@withLock runCatching {
            val client = StreamVideoClientHost.ensureClient(
                appContext = appCtx,
                apiKey = apiKey,
                userId = userId,
                tokenFetcher = { uid -> SupabaseSdkClientProvider.fetchStreamToken(userId = uid) },
                displayNameResolver = { displayName.ifBlank { it } }
            )
            client.connectIfNotAlreadyConnected()

            val callId = StreamVideoCallMediaProvider.sanitizeCallId("voice_$channelId")
            val call = client.call("default", callId)
            val joinResult = call.join(create = true)
            if (joinResult.isFailure) {
                throw joinResult.errorOrNull()?.let { Exception(it.message) }
                    ?: IllegalStateException("Could not connect to voice channel")
            }

            runCatching { call.camera.setEnabled(false) }
            runCatching { call.microphone.setEnabled(hasAudioPermission) }
            runCatching { call.speaker.setEnabled(true) }

            activeCall = call
            _state.value = VoiceChannelState(
                channelId = channelId,
                serverId = serverId,
                channelName = channelName,
                connectionState = VoiceConnectionState.CONNECTED,
                isMicMuted = !hasAudioPermission,
                isSpeakerOn = true,
                errorMessage = if (!hasAudioPermission) {
                    "Microphone permission not granted — listening muted"
                } else null
            )

            observeParticipants(call)
            Unit
        }.onFailure { err ->
            _state.value = VoiceChannelState(
                channelId = channelId,
                serverId = serverId,
                channelName = channelName,
                connectionState = VoiceConnectionState.FAILED,
                errorMessage = err.message ?: "Unable to join voice channel"
            )
        }
    }

    private fun observeParticipants(call: Call) {
        participantCollectorJob?.cancel()
        participantCollectorJob = scope.launch {
            call.state.participants.collectLatest { list ->
                val meSession = call.state.me.value?.sessionId
                val mapped = list.map { p ->
                    val uid = runCatching { p.userId.value }.getOrDefault("")
                    val name = runCatching { p.name.value }.getOrDefault("").ifBlank { uid }
                    val image = runCatching { p.image.value }.getOrNull()
                    val audio = runCatching { p.audioEnabled.value }.getOrDefault(false)
                    VoiceParticipant(
                        sessionId = p.sessionId,
                        userId = uid,
                        displayName = name,
                        avatarUrl = image,
                        isAudioEnabled = audio,
                        isSelf = p.sessionId == meSession
                    )
                }
                _state.update { it.copy(participants = mapped) }
            }
        }
    }

    suspend fun toggleMic(context: Context): Result<Unit> = mutex.withLock {
        val call = activeCall ?: return@withLock Result.success(Unit)
        val currentlyMuted = _state.value.isMicMuted
        if (currentlyMuted) {
            val granted = context.applicationContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return@withLock Result.failure(SecurityException("Microphone permission required to unmute"))
            }
        }
        val nextMuted = !currentlyMuted
        runCatching { call.microphone.setEnabled(!nextMuted) }
        _state.update { it.copy(isMicMuted = nextMuted, errorMessage = null) }
        Result.success(Unit)
    }

    suspend fun toggleSpeaker() = mutex.withLock {
        val call = activeCall ?: return@withLock
        val nextSpeaker = !_state.value.isSpeakerOn
        runCatching { call.speaker.setEnabled(nextSpeaker) }
        _state.update { it.copy(isSpeakerOn = nextSpeaker) }
    }

    suspend fun leaveVoiceChannel() = mutex.withLock {
        leaveActiveCallLocked()
        _state.value = VoiceChannelState()
    }

    private fun leaveActiveCallLocked() {
        participantCollectorJob?.cancel()
        participantCollectorJob = null
        activeCall?.let { call ->
            runCatching { call.camera.setEnabled(false) }
            runCatching { call.microphone.setEnabled(false) }
            runCatching { call.leave() }
        }
        activeCall = null
    }

    fun release() {
        scope.launch {
            leaveVoiceChannel()
            scope.cancel()
        }
    }
}
