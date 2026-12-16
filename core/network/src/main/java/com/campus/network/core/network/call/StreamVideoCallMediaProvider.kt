package com.campus.network.core.network.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import io.getstream.video.android.core.Call
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stream Video backend for [CallMediaProvider].
 *
 * Uses the same Stream API key + JWT edge function as Stream Chat.
 * Campus signaling ([CallSignalingRepository]) still owns ring/accept/decline;
 * this provider only joins the media room after accept.
 */
class StreamVideoCallMediaProvider(
    private val appContext: Context,
    private val apiKey: String,
    private val tokenFetcher: suspend (userId: String) -> Result<String>,
    private val displayNameResolver: suspend (userId: String) -> String = { it }
) : CallMediaProvider {

    override val providerId: String = "stream-video"
    override val displayName: String = "Stream Video"
    override val isConfigured: Boolean = apiKey.isNotBlank()

    private val mutex = Mutex()
    private val _activeCall = MutableStateFlow<Call?>(null)
    val activeCallFlow: StateFlow<Call?> = _activeCall.asStateFlow()

    val activeCall: Call?
        get() = _activeCall.value

    override suspend fun prewarm(localUserId: String): Result<Unit> {
        if (!isConfigured || localUserId.isBlank()) {
            return Result.success(Unit)
        }
        return runCatching {
            val client = StreamVideoClientHost.ensureClient(
                appContext = appContext,
                apiKey = apiKey,
                userId = localUserId,
                tokenFetcher = tokenFetcher,
                displayNameResolver = displayNameResolver
            )
            client.connectIfNotAlreadyConnected()
            Unit
        }
    }

    override suspend fun joinCall(
        sessionId: String,
        isVideo: Boolean,
        localUserId: String
    ): Result<Unit> = mutex.withLock {
        if (!isConfigured) {
            return Result.failure(IllegalStateException("STREAM_API_KEY is blank"))
        }
        if (localUserId.isBlank()) {
            return Result.failure(IllegalArgumentException("localUserId required for Stream Video"))
        }
        val hasAudioPermission =
            appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPermission) {
            return Result.failure(
                SecurityException("Microphone permission is required for calls")
            )
        }
        val hasCameraPermission =
            appContext.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        val callId = sanitizeCallId(sessionId)
        return runCatching {
            _activeCall.value?.let { previous ->
                if (previous.id != callId) {
                    runCatching { previous.camera.setEnabled(false) }
                    runCatching { previous.microphone.setEnabled(false) }
                    runCatching { previous.leave() }
                    _activeCall.value = null
                }
            }
            val client = StreamVideoClientHost.ensureClient(
                appContext = appContext,
                apiKey = apiKey,
                userId = localUserId,
                tokenFetcher = tokenFetcher,
                displayNameResolver = displayNameResolver
            )
            client.connectIfNotAlreadyConnected()
            val call = client.call(CALL_TYPE, callId)
            val joinResult = call.join(create = true)
            if (joinResult.isFailure) {
                runCatching { call.leave() }
                throw joinResult.errorOrNull()?.let { Exception(it.message) }
                    ?: IllegalStateException("Stream join failed")
            }
            call.microphone.setEnabled(true)
            call.camera.setEnabled(isVideo && hasCameraPermission)
            call.speaker.setEnabled(isVideo)
            _activeCall.value = call
            Log.i(TAG, "Joined Stream call type=$CALL_TYPE id=$callId video=$isVideo cameraPerm=$hasCameraPermission")
        }
    }

    override suspend fun leaveCall(sessionId: String): Result<Unit> = mutex.withLock {
        return runCatching {
            val call = _activeCall.value
            if (call != null) {
                runCatching { call.camera.setEnabled(false) }
                runCatching { call.microphone.setEnabled(false) }
                runCatching { call.leave() }
                _activeCall.value = null
            }
            Unit
        }
    }

    override suspend fun setMuted(muted: Boolean) {
        _activeCall.value?.microphone?.setEnabled(!muted)
    }

    override suspend fun setVideoEnabled(enabled: Boolean) {
        if (enabled &&
            appContext.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        _activeCall.value?.camera?.setEnabled(enabled)
    }

    override suspend fun flipCamera() {
        _activeCall.value?.camera?.flip()
    }

    override suspend fun setSpeakerphone(enabled: Boolean) {
        _activeCall.value?.speaker?.setEnabled(enabled)
    }

    companion object {
        private const val TAG = "StreamVideoMedia"
        private const val CALL_TYPE = "default"

        /** Stream call ids: alphanumeric, underscore, hyphen. */
        fun sanitizeCallId(raw: String): String {
            val cleaned = raw.trim().lowercase()
                .replace(Regex("[^a-z0-9_\\-]"), "-")
                .trim('-')
                .take(64)
            return cleaned.ifBlank { "campus-call" }
        }

        /**
         * Stream user ids only permit lowercase `[a-z0-9@_-]`.
         * Must stay identical to `supabase/functions/stream-token/index.ts`.
         */
        fun sanitizeUserId(raw: String): String {
            val cleaned = raw.trim().lowercase()
                .replace(Regex("[^a-z0-9_\\-@]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(255)
            return cleaned.ifBlank { "anon" }
        }
    }
}
