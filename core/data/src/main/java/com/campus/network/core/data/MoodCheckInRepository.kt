package com.campus.network.core.data

import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.UUID

data class MoodCheckInEntry(
    val id: String,
    val userId: String,
    val score: Float,
    val label: String,
    val source: String,
    val createdAtEpochMs: Long
)

@Serializable
private data class MoodCheckInRow(
    val id: String = "",
    val user_id: String = "",
    val score: Float = 0.5f,
    val label: String = "",
    val source: String = "PROFILE",
    val created_at_epoch_ms: Long = 0L
)

/**
 * Remote-confirmed repository for student mood check-ins (`public.campus_mood_checkins`).
 * Writes are confirmed against Supabase before updating reactive local state.
 */
class MoodCheckInRepository(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _recentEntries = MutableStateFlow<List<MoodCheckInEntry>>(emptyList())
    val recentEntries: StateFlow<List<MoodCheckInEntry>> = _recentEntries.asStateFlow()

    private val _latestEntry = MutableStateFlow<MoodCheckInEntry?>(null)
    val latestEntry: StateFlow<MoodCheckInEntry?> = _latestEntry.asStateFlow()

    suspend fun syncRecentMoods(userId: String): Result<List<MoodCheckInEntry>> = withContext(ioDispatcher) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.success(emptyList())
        }
        runCatching {
            val rows: List<MoodCheckInRow> = supabase.from("campus_mood_checkins")
                .select {
                    filter { eq("user_id", cleanId) }
                    order("created_at_epoch_ms", Order.DESCENDING)
                    limit(14)
                }
                .decodeList()

            val domain = rows.map { it.toDomain() }
            _recentEntries.value = domain
            _latestEntry.value = domain.firstOrNull()
            domain
        }
    }

    suspend fun recordMood(
        userId: String,
        source: String,
        score: Float,
        label: String
    ): Result<MoodCheckInEntry> = withContext(ioDispatcher) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Sign in to save your mood check-in."))
        }
        val clamped = score.coerceIn(0f, 1f)
        val nowMs = System.currentTimeMillis()
        val id = "mood_${UUID.randomUUID()}"
        val row = MoodCheckInRow(
            id = id,
            user_id = cleanId,
            score = clamped,
            label = label.trim().ifBlank { labelForScore(clamped) },
            source = source.trim().ifBlank { "PROFILE" },
            created_at_epoch_ms = nowMs
        )
        runCatching {
            supabase.from("campus_mood_checkins").insert(row)
            val entry = row.toDomain()
            val updated = (listOf(entry) + _recentEntries.value.filterNot { it.id == entry.id }).take(14)
            _recentEntries.value = updated
            _latestEntry.value = entry
            entry
        }
    }

    fun clearSession() {
        _recentEntries.value = emptyList()
        _latestEntry.value = null
    }

    private fun MoodCheckInRow.toDomain() = MoodCheckInEntry(
        id = id,
        userId = user_id,
        score = score.coerceIn(0f, 1f),
        label = label.ifBlank { labelForScore(score) },
        source = source,
        createdAtEpochMs = created_at_epoch_ms
    )

    companion object {
        fun labelForScore(score: Float): String {
            val s = score.coerceIn(0f, 1f)
            return when {
                s < 0.25f -> "Not great"
                s < 0.50f -> "Hanging in"
                s < 0.75f -> "Good vibes"
                else -> "Amazing"
            }
        }
    }
}
