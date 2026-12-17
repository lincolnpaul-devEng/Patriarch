package com.campus.network.call

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates active incoming call ringing across FCM, WorkManager fallback polling,
 * [IncomingCallService], [IncomingCallActivity], and in-app [MessagesViewModel].
 */
object IncomingCallCoordinator {

    private const val MAX_TRACKED_TERMINATED = 64

    private val lock = Any()
    private val recentlyTerminated = LinkedHashSet<String>()

    private val _activeRingingSessionId = MutableStateFlow<String?>(null)
    val activeRingingSessionId: StateFlow<String?> = _activeRingingSessionId.asStateFlow()

    private val _dismissEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val dismissEvents: SharedFlow<String> = _dismissEvents.asSharedFlow()

    fun tryBeginRinging(sessionId: String): Boolean {
        val cleanId = sessionId.trim()
        if (cleanId.isBlank()) return false
        synchronized(lock) {
            if (_activeRingingSessionId.value == cleanId || cleanId in recentlyTerminated) {
                return false
            }
            _activeRingingSessionId.value = cleanId
            return true
        }
    }

    fun isAlreadyRingingOrTerminated(sessionId: String?): Boolean {
        val cleanId = sessionId?.trim().orEmpty()
        if (cleanId.isBlank()) return false
        synchronized(lock) {
            return _activeRingingSessionId.value == cleanId || cleanId in recentlyTerminated
        }
    }

    fun isTerminated(sessionId: String?): Boolean {
        val cleanId = sessionId?.trim().orEmpty()
        if (cleanId.isBlank()) return false
        synchronized(lock) {
            return cleanId in recentlyTerminated
        }
    }

    fun markTerminated(sessionId: String?) {
        val cleanId = sessionId?.trim().orEmpty()
        synchronized(lock) {
            if (cleanId.isNotBlank()) {
                recentlyTerminated.add(cleanId)
                while (recentlyTerminated.size > MAX_TRACKED_TERMINATED) {
                    val oldest = recentlyTerminated.firstOrNull() ?: break
                    recentlyTerminated.remove(oldest)
                }
                if (_activeRingingSessionId.value == cleanId) {
                    _activeRingingSessionId.value = null
                }
            } else {
                _activeRingingSessionId.value = null
            }
        }
        _dismissEvents.tryEmit(cleanId)
    }

    fun clearActiveSession(sessionId: String? = null) {
        val cleanId = sessionId?.trim().orEmpty()
        synchronized(lock) {
            if (cleanId.isBlank() || _activeRingingSessionId.value == cleanId) {
                _activeRingingSessionId.value = null
            }
        }
    }

    fun isIncomingPushFresh(
        createdAtEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = 50_000L
    ): Boolean {
        if (createdAtEpochMs <= 0L) return false
        val ageMs = nowEpochMs - createdAtEpochMs
        if (ageMs > maxAgeMs) return false
        // Allow up to 5 minutes of clock skew if sender clock is ahead
        return createdAtEpochMs - nowEpochMs <= 300_000L
    }

    fun isPushIntendedForActiveUser(
        calleeId: String?,
        activeUserId: String?,
        activeEmail: String?,
        authUserId: String?
    ): Boolean {
        val target = calleeId?.trim().orEmpty()
        if (target.isBlank()) return false
        val candidates = listOfNotNull(
            activeUserId?.trim()?.takeIf { it.isNotBlank() },
            activeEmail?.trim()?.takeIf { it.isNotBlank() },
            authUserId?.trim()?.takeIf { it.isNotBlank() }
        )
        if (candidates.isEmpty()) return false
        return candidates.any { it.equals(target, ignoreCase = true) }
    }

    fun shouldLaunchLockScreenRinging(
        isAppInForeground: Boolean,
        isScreenInteractive: Boolean,
        isKeyguardLocked: Boolean
    ): Boolean = !isAppInForeground || !isScreenInteractive || isKeyguardLocked
}
