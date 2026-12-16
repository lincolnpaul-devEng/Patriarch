package com.campus.network.core.data

import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PeerPresenceStatus(
    val userId: String,
    val isOnline: Boolean,
    val lastSeenEpochMs: Long,
    val serverNowMs: Long = 0L
)

@Serializable
internal data class UpsertUserPresenceParams(
    val p_user_id: String,
    val p_is_online: Boolean
)

@Serializable
internal data class GetUsersPresenceParams(
    val p_user_ids: List<String>
)

@Serializable
internal data class UserPresenceRpcRow(
    val requested_id: String = "",
    val is_online: Boolean = false,
    val last_seen_epoch_ms: Long = 0L,
    val server_now_ms: Long = 0L
)

/**
 * Pure server-TTL evaluator matching `get_users_presence` in SQL: a user is online
 * only when their online flag is true AND their heartbeat is within [ttlMs].
 */
fun computeEffectiveOnlineStatus(
    isOnlineFlag: Boolean,
    lastSeenEpochMs: Long,
    nowEpochMs: Long,
    ttlMs: Long = UserPresenceRepository.ONLINE_TTL_MS
): Boolean {
    if (!isOnlineFlag || lastSeenEpochMs <= 0L) return false
    val ageMs = nowEpochMs - lastSeenEpochMs
    return ageMs <= ttlMs && lastSeenEpochMs <= (nowEpochMs + 15_000L)
}

/**
 * Formats an honest WhatsApp-style presence subtitle from real server presence state.
 */
fun formatPresenceSubtitle(
    isOnline: Boolean,
    lastSeenEpochMs: Long,
    nowEpochMs: Long = System.currentTimeMillis()
): String {
    if (isOnline) return "Online"
    if (lastSeenEpochMs <= 0L) return "Offline"
    val diffMs = (nowEpochMs - lastSeenEpochMs).coerceAtLeast(0L)
    return when {
        diffMs < 60_000L -> "Last seen just now"
        diffMs < 3_600_000L -> "Last seen ${diffMs / 60_000L}m ago"
        diffMs < 86_400_000L -> "Last seen ${diffMs / 3_600_000L}h ago"
        diffMs < 172_800_000L -> "Last seen yesterday"
        else -> {
            val dateLabel = SimpleDateFormat("MMM d", Locale.US).format(Date(lastSeenEpochMs))
            "Last seen $dateLabel"
        }
    }
}

/**
 * Real Supabase-backed user online presence & last-seen repository.
 */
class UserPresenceRepository(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private suspend fun ensureAuthSessionIfDefaultClient() {
        if (supabase === SupabaseSdkClientProvider.defaultClient) {
            runCatching { SupabaseSdkClientProvider.ensureSessionLoaded() }
        }
    }

    suspend fun publishPresence(userId: String, isOnline: Boolean): Result<Unit> =
        withContext(ioDispatcher) {
            val cleanId = userId.trim()
            if (cleanId.isBlank()) return@withContext Result.success(Unit)
            ensureAuthSessionIfDefaultClient()
            runCatching {
                supabase.postgrest.rpc(
                    "upsert_user_presence",
                    UpsertUserPresenceParams(
                        p_user_id = cleanId,
                        p_is_online = isOnline
                    )
                )
                Unit
            }
        }

    suspend fun fetchPresence(userIds: Collection<String>): Result<Map<String, PeerPresenceStatus>> =
        withContext(ioDispatcher) {
            val requestedIds = userIds.map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
            if (requestedIds.isEmpty()) return@withContext Result.success(emptyMap())
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val rows = supabase.postgrest.rpc(
                    "get_users_presence",
                    GetUsersPresenceParams(p_user_ids = requestedIds)
                ).decodeList<UserPresenceRpcRow>()
                val map = LinkedHashMap<String, PeerPresenceStatus>(rows.size)
                for (row in rows) {
                    val key = row.requested_id.trim().lowercase()
                    if (key.isEmpty()) continue
                    map[key] = PeerPresenceStatus(
                        userId = row.requested_id.trim(),
                        isOnline = row.is_online,
                        lastSeenEpochMs = row.last_seen_epoch_ms,
                        serverNowMs = row.server_now_ms
                    )
                }
                map
            }
        }

    companion object {
        const val HEARTBEAT_INTERVAL_MS = 30_000L
        const val ONLINE_TTL_MS = 75_000L
    }
}
