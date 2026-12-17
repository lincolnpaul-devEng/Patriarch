package com.campus.network.core.data

import com.campus.network.core.model.CallMediaKind
import com.campus.network.core.model.CallSession
import com.campus.network.core.model.CallSessionStatus
import com.campus.network.core.model.OutgoingCallInvite
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.network.PostgrestHttpException
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.network.SupabaseSessionStore
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class CallSessionRow(
    val id: String = "",
    val channel_id: String = "",
    val caller_id: String = "",
    val caller_name: String = "",
    val callee_id: String = "",
    val callee_name: String = "",
    val media_kind: String = "AUDIO",
    val status: String = "RINGING",
    val created_at_epoch_ms: Long = 0L,
    val updated_at_epoch_ms: Long = 0L
)

@Serializable
data class PushTokenRow(
    val user_id: String,
    val fcm_token: String,
    val device_id: String = "default",
    val platform: String = "android",
    val updated_at_epoch_ms: Long
)

@Serializable
internal data class CallSessionStatusUpdateRow(
    val status: String,
    val updated_at_epoch_ms: Long
)

@Serializable
internal data class CallSessionStatusOnlyRow(
    val status: String = ""
)

internal fun resolveCallParticipantName(
    resolvedMap: Map<String, String>,
    participantId: String,
    fallbackName: String,
    defaultLabel: String
): String {
    val cleanIdKey = participantId.trim().lowercase()
    val byId = cleanIdKey.takeIf { it.isNotBlank() }?.let { resolvedMap[it] }
        ?.takeIf(String::isRealProfileDisplayName)
    if (byId != null) return byId.trim()

    val cleanFallback = fallbackName.trim()
    val byFallbackKey = cleanFallback.lowercase().takeIf { it.isNotBlank() }?.let { resolvedMap[it] }
        ?.takeIf(String::isRealProfileDisplayName)
    if (byFallbackKey != null) return byFallbackKey.trim()

    if (cleanFallback.isRealProfileDisplayName()) return cleanFallback
    return defaultLabel
}

/**
 * Supabase-backed call invite signaling.
 * Works across two devices when both can reach PostgREST.
 */
class CallSignalingRepository(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val profileNameResolver = SupabaseProfileNameResolver(supabase)

    private suspend fun ensureAuthSessionIfDefaultClient() {
        if (supabase === SupabaseSdkClientProvider.defaultClient) {
            runCatching { SupabaseSdkClientProvider.ensureSessionLoaded() }
        }
    }

    private fun isAuthOrJwtFailure(err: Throwable): Boolean {
        if (err is PostgrestHttpException && (err.status == 401 || err.status == 403)) {
            return true
        }
        val msg = err.message?.lowercase().orEmpty()
        return msg.contains("401") ||
            msg.contains("403") ||
            msg.contains("jwt") ||
            msg.contains("expired") ||
            msg.contains("unauthorized")
    }

    suspend fun createOutgoingInvite(invite: OutgoingCallInvite): Result<CallSession> =
        withContext(ioDispatcher) {
            ensureAuthSessionIfDefaultClient()
            val needsProfileResolution =
                !invite.callerName.trim().isRealProfileDisplayName() ||
                    !invite.calleeName.trim().isRealProfileDisplayName()
            val profileNames = if (needsProfileResolution) {
                runCatching {
                    profileNameResolver.resolve(
                        listOf(invite.callerId, invite.calleeId, invite.callerName, invite.calleeName)
                    )
                }.getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val callerName = resolveCallParticipantName(
                resolvedMap = profileNames,
                participantId = invite.callerId,
                fallbackName = invite.callerName,
                defaultLabel = ""
            )
            val calleeName = resolveCallParticipantName(
                resolvedMap = profileNames,
                participantId = invite.calleeId,
                fallbackName = invite.calleeName,
                defaultLabel = ""
            )
            val now = System.currentTimeMillis()
            val session = CallSession(
                id = "call_${UUID.randomUUID()}",
                channelId = invite.channelId,
                callerId = invite.callerId,
                callerName = callerName,
                calleeId = invite.calleeId,
                calleeName = calleeName,
                mediaKind = invite.mediaKind,
                status = CallSessionStatus.RINGING,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
            val row = CallSessionRow(
                id = session.id,
                channel_id = session.channelId,
                caller_id = session.callerId,
                caller_name = session.callerName,
                callee_id = session.calleeId,
                callee_name = session.calleeName,
                media_kind = session.mediaKind.name,
                status = session.status.name,
                created_at_epoch_ms = session.createdAtEpochMs,
                updated_at_epoch_ms = session.updatedAtEpochMs
            )
            val firstAttempt = runCatching {
                supabase.from("campus_call_sessions").insert(row)
                session
            }
            val firstErr = firstAttempt.exceptionOrNull()
            if (firstErr != null && isAuthOrJwtFailure(firstErr) &&
                supabase === SupabaseSdkClientProvider.defaultClient
            ) {
                val refreshToken = runCatching {
                    SupabaseSessionStore.session()?.optString("refresh_token")
                }.getOrNull()
                val refreshed = runCatching {
                    SupabaseSdkClientProvider.refreshSession(refreshToken)
                }.getOrNull()
                if (refreshed.isNullOrBlank()) {
                    runCatching { SupabaseSdkClientProvider.ensureSessionLoaded() }
                }
                runCatching {
                    supabase.from("campus_call_sessions").insert(row)
                    session
                }
            } else {
                firstAttempt
            }
        }

    suspend fun updateStatus(sessionId: String, status: CallSessionStatus): Result<Unit> =
        withContext(ioDispatcher) {
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val now = System.currentTimeMillis()
                supabase.from("campus_call_sessions").update(
                    CallSessionStatusUpdateRow(
                        status = status.name,
                        updated_at_epoch_ms = now
                    )
                ) {
                    filter {
                        eq("id", sessionId)
                    }
                }
                Unit
            }
        }

    suspend fun getSessionStatus(sessionId: String): CallSessionStatus? = withContext(ioDispatcher) {
        val cleanId = sessionId.trim()
        if (cleanId.isBlank()) return@withContext null
        ensureAuthSessionIfDefaultClient()
        val row = runCatching {
            supabase.from("campus_call_sessions")
                .select(columns = Columns.list("status")) {
                    filter {
                        eq("id", cleanId)
                    }
                    limit(1)
                }
                .decodeList<CallSessionStatusOnlyRow>()
                .firstOrNull()
        }.getOrNull() ?: return@withContext null
        runCatching { CallSessionStatus.valueOf(row.status.trim().uppercase()) }.getOrNull()
    }

    suspend fun getSession(sessionId: String): CallSession? = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        val rows: List<CallSessionRow> = runCatching {
            supabase.from("campus_call_sessions")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("id", sessionId)
                    }
                    limit(1)
                }
                .decodeList<CallSessionRow>()
        }.getOrNull() ?: return@withContext null

        val row = rows.firstOrNull() ?: return@withContext null
        resolveSessionNames(listOf(row.toDomain())).firstOrNull()
    }

    /** Incoming RINGING invites for this user (newest first). */
    suspend fun fetchIncomingRinging(calleeUserId: String): List<CallSession> =
        withContext(ioDispatcher) {
            if (calleeUserId.isBlank()) return@withContext emptyList()
            ensureAuthSessionIfDefaultClient()
            val rows: List<CallSessionRow> = runCatching {
                supabase.from("campus_call_sessions")
                    .select(columns = Columns.ALL) {
                        filter {
                            eq("callee_id", calleeUserId)
                            eq("status", "RINGING")
                        }
                        order("created_at_epoch_ms", order = Order.DESCENDING)
                        limit(5)
                    }
                    .decodeList<CallSessionRow>()
            }.getOrDefault(emptyList())

            val sessions = rows.map { it.toDomain() }
            resolveSessionNames(sessions)
        }

    /**
     * Fetches recent call sessions involving [userId] (as caller or callee), newest first.
     * Enforces strict participant identity filtering on client in addition to Supabase RLS.
     */
    suspend fun fetchRecentCallsForUser(userId: String, limit: Int = 80): List<CallSession> =
        withContext(ioDispatcher) {
            val cleanId = userId.trim()
            if (cleanId.isBlank()) return@withContext emptyList()
            ensureAuthSessionIfDefaultClient()
            val rows: List<CallSessionRow> = runCatching {
                supabase.from("campus_call_sessions")
                    .select(columns = Columns.ALL) {
                        filter {
                            or {
                                eq("caller_id", cleanId)
                                eq("callee_id", cleanId)
                                val lower = cleanId.lowercase()
                                if (lower != cleanId) {
                                    eq("caller_id", lower)
                                    eq("callee_id", lower)
                                }
                            }
                        }
                        order("created_at_epoch_ms", order = Order.DESCENDING)
                        limit(limit.toLong())
                    }
                    .decodeList<CallSessionRow>()
            }.getOrDefault(emptyList())

            val scoped = rows.map { it.toDomain() }.filter { session ->
                session.callerId.trim().equals(cleanId, ignoreCase = true) ||
                    session.calleeId.trim().equals(cleanId, ignoreCase = true)
            }
            resolveSessionNames(scoped)
        }

    /**
     * Fetches recent call sessions on [channelId] involving [currentUserId], newest first.
     */
    suspend fun fetchRecentCallsForChannel(
        channelId: String,
        currentUserId: String,
        limit: Int = 50
    ): List<CallSession> = withContext(ioDispatcher) {
        val cleanChannel = channelId.trim()
        val cleanUser = currentUserId.trim()
        if (cleanChannel.isBlank() || cleanUser.isBlank()) return@withContext emptyList()
        ensureAuthSessionIfDefaultClient()
        val rows: List<CallSessionRow> = runCatching {
            supabase.from("campus_call_sessions")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("channel_id", cleanChannel)
                    }
                    order("created_at_epoch_ms", order = Order.DESCENDING)
                    limit(limit.toLong())
                }
                .decodeList<CallSessionRow>()
        }.getOrDefault(emptyList())

        val scoped = rows.map { it.toDomain() }.filter { session ->
            session.callerId.trim().equals(cleanUser, ignoreCase = true) ||
                session.calleeId.trim().equals(cleanUser, ignoreCase = true)
        }
        resolveSessionNames(scoped)
    }

    suspend fun registerPushToken(
        userId: String,
        fcmToken: String,
        deviceId: String = "default"
    ): Result<Unit> =
        withContext(ioDispatcher) {
            val cleanUser = userId.trim()
            val cleanToken = fcmToken.trim()
            if (cleanUser.isBlank() || cleanToken.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("userId/token required"))
            }
            ensureAuthSessionIfDefaultClient()
            runCatching {
                supabase.from("campus_device_push_tokens").upsert(
                    PushTokenRow(
                        user_id = cleanUser,
                        fcm_token = cleanToken,
                        device_id = deviceId.ifBlank { "default" },
                        platform = "android",
                        updated_at_epoch_ms = System.currentTimeMillis()
                    ),
                    onConflict = "user_id,fcm_token"
                )
                Unit
            }
        }

    suspend fun unregisterPushToken(userId: String, fcmToken: String): Result<Unit> =
        withContext(ioDispatcher) {
            val cleanUser = userId.trim()
            val cleanToken = fcmToken.trim()
            if (cleanUser.isBlank() || cleanToken.isBlank()) {
                return@withContext Result.success(Unit)
            }
            ensureAuthSessionIfDefaultClient()
            runCatching {
                supabase.from("campus_device_push_tokens").delete {
                    filter {
                        eq("user_id", cleanUser)
                        eq("fcm_token", cleanToken)
                    }
                }
                Unit
            }
        }

    suspend fun notifyCallPush(
        sessionId: String,
        event: String,
        reason: String = ""
    ): Result<Unit> = SupabaseSdkClientProvider.notifyCallPush(
        sessionId = sessionId,
        event = event,
        reason = reason
    )

    private suspend fun resolveSessionNames(sessions: List<CallSession>): List<CallSession> {
        if (sessions.isEmpty()) return emptyList()
        val exactProfiles = runCatching {
            profileNameResolver.resolveByExactUserIds(
                sessions.flatMap { listOf(it.callerId, it.calleeId) }
            )
        }.getOrDefault(emptyMap())
        return sessions.map { session ->
            session.copy(
                callerName = exactProfiles[session.callerId.trim().lowercase()]?.name.orEmpty(),
                calleeName = exactProfiles[session.calleeId.trim().lowercase()]?.name.orEmpty()
            )
        }
    }
}

private fun CallSessionRow.toDomain(): CallSession = CallSession(
    id = id,
    channelId = channel_id,
    callerId = caller_id,
    callerName = caller_name,
    calleeId = callee_id,
    calleeName = callee_name,
    mediaKind = runCatching { CallMediaKind.valueOf(media_kind.uppercase()) }.getOrDefault(CallMediaKind.AUDIO),
    status = runCatching { CallSessionStatus.valueOf(status.uppercase()) }.getOrDefault(CallSessionStatus.RINGING),
    createdAtEpochMs = created_at_epoch_ms,
    updatedAtEpochMs = updated_at_epoch_ms
)
