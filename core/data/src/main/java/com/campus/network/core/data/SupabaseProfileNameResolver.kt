package com.campus.network.core.data

import com.campus.network.core.model.cleanDisplayName
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns

data class ResolvedCampusProfile(
    val name: String,
    val avatarUrl: String?
)

class SupabaseProfileNameResolver(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient
) {
    suspend fun resolve(userIds: Collection<String>): Map<String, String> =
        resolveProfiles(userIds, includeAvatar = false).mapValues { it.value.name }

    suspend fun resolveWithAvatars(userIds: Collection<String>): Map<String, ResolvedCampusProfile> =
        resolveProfiles(userIds, includeAvatar = true)

    /**
     * Resolves profiles strictly by exact account identifiers (`user_id`, `id`, `student_id`,
     * or `university_email`), never by display name, so two users with the same name can never
     * cross-contaminate each other's avatar URL.
     */
    suspend fun resolveByExactUserIds(userIds: Collection<String>): Map<String, ResolvedCampusProfile> =
        resolveByExactUserIdsResult(userIds).getOrDefault(emptyMap())

    /**
     * Exact-ID profile lookup preserving network/server success vs failure, so callers can
     * distinguish transient offline errors (keep loading shimmer & retry) from confirmed
     * deleted/deactivated accounts (`Result.success` with ID absent).
     */
    suspend fun resolveByExactUserIdsResult(userIds: Collection<String>): Result<Map<String, ResolvedCampusProfile>> {
        val requestedIds = userIds.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        if (requestedIds.isEmpty()) return Result.success(emptyMap())

        val requestedLowerSet = requestedIds.map { it.lowercase() }.toSet()
        val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        val profilesResult: Result<List<CampusProfileRow>> = runCatching {
            supabase.from("campusprofile")
                .select(columns = Columns.raw("id,user_id,student_id,university_email,full_name,avatar_url")) {
                    filter {
                        or {
                            requestedIds.forEach { userId ->
                                if (userId.matches(uuidRegex)) {
                                    eq("user_id", userId)
                                    eq("id", userId)
                                }
                                eq("student_id", userId)
                                val lower = userId.lowercase()
                                if (lower != userId) eq("student_id", lower)
                                val upper = userId.uppercase()
                                if (upper != userId) eq("student_id", upper)
                                if ('@' in userId) {
                                    eq("university_email", userId)
                                    if (lower != userId) eq("university_email", lower)
                                }
                            }
                        }
                    }
                    limit(200)
                }
                .decodeList<CampusProfileRow>()
        }
        val profiles = profilesResult.getOrElse { err ->
            return Result.failure(err)
        }

        val profilesById = mutableMapOf<String, ResolvedCampusProfile>()
        for (profile in profiles) {
            val exactKeys = listOfNotNull(
                profile.id,
                profile.user_id,
                profile.student_id,
                profile.university_email
            ).map { it.trim() }.filter { it.isNotEmpty() }
            if (exactKeys.none { it.lowercase() in requestedLowerSet }) continue

            val cleanName = cleanDisplayName(profile.full_name)
            if (!cleanName.isRealProfileDisplayName()) continue

            val avatarUrl = profile.avatar_url
                ?.trim()
                ?.takeIf {
                    it.isNotEmpty() &&
                        !it.startsWith("avatar_", ignoreCase = true) &&
                        (it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true))
                }
            val resolved = ResolvedCampusProfile(cleanName.trim(), avatarUrl)
            exactKeys.forEach { id ->
                profilesById[id] = resolved
                profilesById[id.lowercase()] = resolved
            }
        }
        return Result.success(profilesById)
    }

    private suspend fun resolveProfiles(
        userIds: Collection<String>,
        includeAvatar: Boolean
    ): Map<String, ResolvedCampusProfile> {
        val requestedIds = userIds.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        if (requestedIds.isEmpty()) return emptyMap()

        val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        val selectColumns = if (includeAvatar) {
            "id,user_id,student_id,university_email,full_name,avatar_url"
        } else {
            "id,user_id,student_id,university_email,full_name"
        }

        val profiles: List<CampusProfileRow> = runCatching {
            supabase.from("campusprofile")
                .select(columns = Columns.raw(selectColumns)) {
                    filter {
                        or {
                            requestedIds.forEach { userId ->
                                val clean = cleanDisplayName(userId)
                                if (userId.matches(uuidRegex)) {
                                    eq("user_id", userId)
                                    eq("id", userId)
                                }
                                eq("student_id", userId)
                                if ('@' in userId) eq("university_email", userId)
                                if (clean.isNotBlank()) eq("full_name", clean)
                            }
                        }
                    }
                    limit(200)
                }
                .decodeList<CampusProfileRow>()
        }.getOrDefault(emptyList())

        val profilesById = mutableMapOf<String, ResolvedCampusProfile>()
        for (profile in profiles) {
            val cleanName = cleanDisplayName(profile.full_name)
            if (!cleanName.isRealProfileDisplayName()) continue
            val avatarUrl = if (includeAvatar) {
                profile.avatar_url?.takeIf { it.isNotBlank() && !it.startsWith("avatar_") }
            } else {
                null
            }
            val resolved = ResolvedCampusProfile(cleanName.trim(), avatarUrl)
            listOfNotNull(
                profile.id,
                profile.user_id,
                profile.student_id,
                profile.university_email,
                cleanName,
                cleanName.lowercase().replace(Regex("[^a-z0-9]"), "")
            ).forEach { id ->
                if (id.isNotBlank()) {
                    profilesById[id] = resolved
                    profilesById[id.lowercase()] = resolved
                    profilesById[id.trim().lowercase()] = resolved
                }
            }
        }
        return profilesById
    }
}
