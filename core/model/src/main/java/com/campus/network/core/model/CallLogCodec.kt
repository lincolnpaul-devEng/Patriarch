package com.campus.network.core.model

enum class CallLogOutcome {
    COMPLETED,
    MISSED,
    DECLINED,
    FAILED
}

enum class CallLogDirection {
    INCOMING,
    OUTGOING
}

data class CallLogMetadata(
    val sessionId: String,
    val mediaKind: CallMediaKind,
    val outcome: CallLogOutcome,
    val direction: CallLogDirection,
    val durationSeconds: Int = 0
)

/**
 * Encodes and decodes call-log entries stored as canonical `call_log_<sessionId>` messages
 * inside `campus_chat_messages`, or synthesized directly from `campus_call_sessions`.
 */
object CallLogCodec {
    const val CALL_LOG_ID_PREFIX = "call_log_"

    fun messageIdForSession(sessionId: String): String {
        val clean = sessionId.trim()
        return if (clean.startsWith(CALL_LOG_ID_PREFIX)) clean else "$CALL_LOG_ID_PREFIX$clean"
    }

    fun isCallLogMessageId(messageId: String): Boolean =
        messageId.trim().startsWith(CALL_LOG_ID_PREFIX)

    fun extractSessionId(messageId: String): String =
        messageId.trim().removePrefix(CALL_LOG_ID_PREFIX)

    fun formatCompactDuration(durationSeconds: Int): String {
        if (durationSeconds <= 0) return ""
        val hours = durationSeconds / 3600
        val minutes = (durationSeconds % 3600) / 60
        val seconds = durationSeconds % 60
        return if (hours > 0) {
            "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        } else {
            "$minutes:${seconds.toString().padStart(2, '0')}"
        }
    }

    fun formatHumanDuration(durationSeconds: Int): String {
        if (durationSeconds <= 0) return ""
        val hours = durationSeconds / 3600
        val minutes = (durationSeconds % 3600) / 60
        val seconds = durationSeconds % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours hr $minutes min"
            hours > 0 -> "$hours hr"
            minutes > 0 && seconds > 0 -> "$minutes min $seconds sec"
            minutes > 0 -> "$minutes min"
            else -> "$seconds sec"
        }
    }

    fun encodeMessageText(
        mediaKind: CallMediaKind,
        outcome: CallLogOutcome,
        durationSeconds: Int = 0
    ): String {
        val isVideo = mediaKind == CallMediaKind.VIDEO
        return when (outcome) {
            CallLogOutcome.COMPLETED -> {
                val base = if (isVideo) "Video call" else "Voice call"
                val compact = formatCompactDuration(durationSeconds)
                if (compact.isNotBlank()) "$base · $compact" else base
            }
            CallLogOutcome.MISSED -> if (isVideo) "Missed video call" else "Missed voice call"
            CallLogOutcome.DECLINED -> if (isVideo) "Declined video call" else "Declined voice call"
            CallLogOutcome.FAILED -> if (isVideo) "Failed video call" else "Failed voice call"
        }
    }

    fun parseMessage(messageId: String, text: String, isMine: Boolean): CallLogMetadata? {
        if (!isCallLogMessageId(messageId)) return null
        val sessionId = extractSessionId(messageId)
        val normalized = text.trim()
        val lower = normalized.lowercase()
        val mediaKind = if (lower.contains("video")) CallMediaKind.VIDEO else CallMediaKind.AUDIO
        val direction = if (isMine) CallLogDirection.OUTGOING else CallLogDirection.INCOMING
        val outcome = when {
            lower.contains("missed") -> CallLogOutcome.MISSED
            lower.contains("declined") -> CallLogOutcome.DECLINED
            lower.contains("failed") -> CallLogOutcome.FAILED
            else -> CallLogOutcome.COMPLETED
        }
        val durationSeconds = if (outcome == CallLogOutcome.COMPLETED) {
            parseCompactDurationSeconds(normalized)
        } else {
            0
        }
        return CallLogMetadata(
            sessionId = sessionId,
            mediaKind = mediaKind,
            outcome = outcome,
            direction = direction,
            durationSeconds = durationSeconds
        )
    }

    fun fromCallSession(
        session: CallSession,
        currentUserId: String,
        durationSecondsOverride: Int? = null
    ): CallLogMetadata {
        val isOutgoing = currentUserId.isNotBlank() &&
            session.callerId.trim().equals(currentUserId.trim(), ignoreCase = true)
        val direction = if (isOutgoing) CallLogDirection.OUTGOING else CallLogDirection.INCOMING
        val outcome = when (session.status) {
            CallSessionStatus.ENDED,
            CallSessionStatus.ACCEPTED -> CallLogOutcome.COMPLETED
            CallSessionStatus.DECLINED -> CallLogOutcome.DECLINED
            CallSessionStatus.FAILED -> CallLogOutcome.FAILED
            CallSessionStatus.MISSED,
            CallSessionStatus.RINGING -> CallLogOutcome.MISSED
        }
        val durationSeconds = if (outcome == CallLogOutcome.COMPLETED) {
            durationSecondsOverride ?: 0
        } else {
            0
        }
        return CallLogMetadata(
            sessionId = session.id,
            mediaKind = session.mediaKind,
            outcome = outcome,
            direction = direction,
            durationSeconds = durationSeconds.coerceAtLeast(0)
        )
    }

    fun threadPreviewText(meta: CallLogMetadata): String {
        val isVideo = meta.mediaKind == CallMediaKind.VIDEO
        return when (meta.outcome) {
            CallLogOutcome.MISSED -> {
                if (meta.direction == CallLogDirection.OUTGOING) {
                    if (isVideo) "Video call · No answer" else "Voice call · No answer"
                } else {
                    if (isVideo) "Missed video call" else "Missed voice call"
                }
            }
            CallLogOutcome.DECLINED -> if (isVideo) "Declined video call" else "Declined voice call"
            CallLogOutcome.FAILED -> if (isVideo) "Failed video call" else "Failed voice call"
            CallLogOutcome.COMPLETED -> {
                val base = if (isVideo) "Video call" else "Voice call"
                val compact = formatCompactDuration(meta.durationSeconds)
                if (compact.isNotBlank()) "$base · $compact" else base
            }
        }
    }

    private fun parseCompactDurationSeconds(text: String): Int {
        val suffix = text.substringAfter('·', "").trim()
        if (suffix.isBlank()) return 0
        val parts = suffix.split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]).coerceAtLeast(0)
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).coerceAtLeast(0)
            else -> 0
        }
    }
}
