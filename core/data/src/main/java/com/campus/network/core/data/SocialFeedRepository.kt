package com.campus.network.core.data

import com.campus.network.core.model.cleanDisplayName
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.model.sanitizeUserFacingName
import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

enum class FeedAudience(val label: String) {
    EVERYONE("Everyone"),
    FOLLOWERS("Followers")
}

enum class FeedMode(val label: String) {
    FOR_YOU("For You"),
    FOLLOWING("Following")
}

enum class FeedCreatorViewRole {
    OWNER,
    FOLLOWER,
    NON_FOLLOWER
}

data class FeedPost(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String?,
    val body: String,
    val imageUrl: String?,
    val gifUrl: String? = null,
    val audioUrl: String? = null,
    val audioDurationSec: Int? = null,
    val musicTag: String? = null,
    val audience: FeedAudience = FeedAudience.EVERYONE,
    val quotedPostId: String? = null,
    val quotedAuthorName: String? = null,
    val quotedBody: String? = null,
    val quotedImageUrl: String? = null,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val repostCount: Int = 0,
    val isLikedByMe: Boolean = false,
    val isRepostedByMe: Boolean = false,
    val createdAtEpochMs: Long = 0L
)

data class FeedReply(
    val id: String,
    val postId: String,
    val authorId: String,
    val authorName: String,
    val authorAvatarUrl: String?,
    val body: String,
    val imageUrl: String? = null,
    val gifUrl: String? = null,
    val audioUrl: String? = null,
    val audioDurationSec: Int? = null,
    val createdAtEpochMs: Long = 0L
)

data class FeedCreatorProfileSummary(
    val userId: String,
    val displayName: String,
    val handle: String,
    val avatarUrl: String?,
    val followersCount: Int,
    val followingCount: Int,
    val postsCount: Int,
    val isFollowedByMe: Boolean,
    val followerAvatars: List<String> = emptyList()
)

@Serializable
internal data class CampusFeedPostRow(
    val id: String = "",
    val author_id: String = "",
    val author_name: String = "",
    val author_handle: String = "",
    val author_avatar_url: String? = null,
    val body: String = "",
    val image_url: String? = null,
    val gif_url: String? = null,
    val audio_url: String? = null,
    val audio_duration_sec: Int? = null,
    val music_tag: String? = null,
    val audience: String = "EVERYONE",
    val quoted_post_id: String? = null,
    val quoted_author_name: String? = null,
    val quoted_body: String? = null,
    val quoted_image_url: String? = null,
    val like_count: Int = 0,
    val reply_count: Int = 0,
    val repost_count: Int = 0,
    val created_at_epoch_ms: Long = 0L
)

@Serializable
internal data class CampusFeedReactionRow(
    val post_id: String = "",
    val user_id: String = ""
)

@Serializable
internal data class CampusFeedReplyRow(
    val id: String = "",
    val post_id: String = "",
    val author_id: String = "",
    val author_name: String = "",
    val author_avatar_url: String? = null,
    val body: String = "",
    val image_url: String? = null,
    val gif_url: String? = null,
    val audio_url: String? = null,
    val audio_duration_sec: Int? = null,
    val created_at_epoch_ms: Long = 0L
)

@Serializable
internal data class CampusUserFollowRow(
    val follower_id: String = "",
    val following_id: String = ""
)

@Serializable
internal data class ToggleFeedPostParams(
    val p_post_id: String,
    val p_user_id: String
)

@Serializable
internal data class ToggleFeedLikeResult(
    val is_liked: Boolean = false,
    val like_count: Int = 0
)

@Serializable
internal data class ToggleFeedRepostResult(
    val is_reposted: Boolean = false,
    val repost_count: Int = 0
)

@Serializable
internal data class AddFeedReplyParams(
    val p_reply_id: String,
    val p_post_id: String,
    val p_author_id: String,
    val p_author_name: String,
    val p_author_avatar_url: String? = null,
    val p_body: String,
    val p_image_url: String? = null,
    val p_gif_url: String? = null,
    val p_audio_url: String? = null,
    val p_audio_duration_sec: Int? = null
)

@Serializable
internal data class ToggleCampusFollowParams(
    val p_follower_id: String,
    val p_following_id: String
)

@Serializable
internal data class ToggleCampusFollowResult(
    val is_following: Boolean = false,
    val follower_count: Int = 0
)

/**
 * Formats compact feed timestamps matching `"now"`, `"6m ago"`, `"2h ago"`, `"3d ago"`.
 */
fun formatFeedRelativeTime(
    createdAtEpochMs: Long,
    nowEpochMs: Long = System.currentTimeMillis()
): String {
    if (createdAtEpochMs <= 0L) return "now"
    val diffMs = (nowEpochMs - createdAtEpochMs).coerceAtLeast(0L)
    return when {
        diffMs < 60_000L -> "now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m ago"
        diffMs < 86_400_000L -> "${diffMs / 3_600_000L}h ago"
        else -> "${diffMs / 86_400_000L}d ago"
    }
}

/**
 * Derives a clean handle segment (without leading `@`) from a real display name or user ID.
 */
fun sanitizeFeedHandle(rawName: String, fallbackId: String = ""): String {
    val cleanName = cleanDisplayName(rawName)
    val base = if (cleanName.isRealProfileDisplayName()) cleanName else fallbackId
    val slug = base.trim()
        .lowercase()
        .replace(Regex("[^a-z0-9_.]"), "")
        .take(24)
    return slug.ifBlank { "student" }
}

/**
 * Returns true if [targetId] matches any normalized alias in [selfIdentityIds].
 */
fun isSameCampusIdentity(targetId: String?, selfIdentityIds: Set<String>): Boolean {
    val cleanTarget = targetId?.trim()?.lowercase().orEmpty()
    if (cleanTarget.isBlank() || selfIdentityIds.isEmpty()) return false
    return selfIdentityIds.any { it.trim().equals(cleanTarget, ignoreCase = true) }
}

/**
 * Resolves the UI mode for a Social Feed creator profile:
 * OWNER always wins over any stale follow state.
 */
fun resolveFeedCreatorViewRole(
    targetUserId: String,
    selfIdentityIds: Set<String>,
    isFollowedByMe: Boolean
): FeedCreatorViewRole {
    return when {
        isSameCampusIdentity(targetUserId, selfIdentityIds) -> FeedCreatorViewRole.OWNER
        isFollowedByMe -> FeedCreatorViewRole.FOLLOWER
        else -> FeedCreatorViewRole.NON_FOLLOWER
    }
}

/**
 * Formats audio clip duration in seconds cleanly as `m:ss` (e.g. `0:14`, `1:05`).
 */
fun formatFeedAudioDuration(durationSec: Int?): String {
    val clean = (durationSec ?: 0).coerceAtLeast(0)
    val mins = clean / 60
    val secs = clean % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

/**
 * Returns true if the feed composer has publishable text or a supported attachment (photo, GIF, audio).
 */
fun hasFeedComposerContent(
    body: String,
    hasImage: Boolean = false,
    gifUrl: String? = null,
    hasAudio: Boolean = false
): Boolean {
    return body.trim().isNotEmpty() ||
        hasImage ||
        !gifUrl.isNullOrBlank() ||
        hasAudio
}

/**
 * Filters posts by stream mode ([FeedMode.FOR_YOU] vs [FeedMode.FOLLOWING]) and optional search query.
 */
fun filterFeedPosts(
    posts: List<FeedPost>,
    feedMode: FeedMode,
    followingIds: Set<String>,
    query: String = "",
    currentUserId: String = ""
): List<FeedPost> {
    val cleanQuery = query.trim().lowercase()
    val normalizedFollowing = followingIds.map { it.trim().lowercase() }.toSet()
    val meLower = currentUserId.trim().lowercase()

    return posts.filter { post ->
        val matchesMode = when (feedMode) {
            FeedMode.FOR_YOU -> true
            FeedMode.FOLLOWING -> {
                val authorLower = post.authorId.trim().lowercase()
                authorLower in normalizedFollowing || (meLower.isNotBlank() && authorLower == meLower)
            }
        }
        if (!matchesMode) return@filter false
        if (cleanQuery.isBlank()) return@filter true

        post.authorName.lowercase().contains(cleanQuery) ||
            post.authorHandle.lowercase().contains(cleanQuery) ||
            post.body.lowercase().contains(cleanQuery) ||
            post.musicTag.orEmpty().lowercase().contains(cleanQuery) ||
            post.quotedBody.orEmpty().lowercase().contains(cleanQuery)
    }
}

/**
 * Supabase-backed repository for the Campus Social Feed.
 */
class SocialFeedRepository(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val profileNameResolver = SupabaseProfileNameResolver(supabase)

    private suspend fun ensureAuthSessionIfDefaultClient() {
        if (supabase === SupabaseSdkClientProvider.defaultClient) {
            runCatching { SupabaseSdkClientProvider.ensureSessionLoaded() }
        }
    }

    suspend fun fetchFeed(currentUserId: String, limit: Int = 60): Result<List<FeedPost>> =
        withContext(ioDispatcher) {
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val rows = supabase.from("campus_feed_posts")
                    .select(columns = Columns.ALL) {
                        order("created_at_epoch_ms", order = Order.DESCENDING)
                        limit(limit.toLong())
                    }
                    .decodeList<CampusFeedPostRow>()

                val cleanUser = currentUserId.trim()
                val postIds = rows.map { it.id }.filter { it.isNotBlank() }

                val likedIds: Set<String> = if (cleanUser.isNotBlank() && postIds.isNotEmpty()) {
                    runCatching {
                        supabase.from("campus_feed_likes")
                            .select(columns = Columns.list("post_id", "user_id")) {
                                filter {
                                    eq("user_id", cleanUser.lowercase())
                                    isIn("post_id", postIds)
                                }
                            }
                            .decodeList<CampusFeedReactionRow>()
                            .map { it.post_id }
                            .toSet()
                    }.getOrDefault(emptySet())
                } else {
                    emptySet()
                }

                val repostedIds: Set<String> = if (cleanUser.isNotBlank() && postIds.isNotEmpty()) {
                    runCatching {
                        supabase.from("campus_feed_reposts")
                            .select(columns = Columns.list("post_id", "user_id")) {
                                filter {
                                    eq("user_id", cleanUser.lowercase())
                                    isIn("post_id", postIds)
                                }
                            }
                            .decodeList<CampusFeedReactionRow>()
                            .map { it.post_id }
                            .toSet()
                    }.getOrDefault(emptySet())
                } else {
                    emptySet()
                }

                val authorIds = rows.map { it.author_id.trim() }.filter { it.isNotEmpty() }.distinct()
                val exactProfiles = runCatching {
                    profileNameResolver.resolveByExactUserIds(authorIds)
                }.getOrDefault(emptyMap())

                rows.map { row ->
                    val authorKey = row.author_id.trim().lowercase()
                    val exact = exactProfiles[authorKey]
                    val resolvedName = exact?.name
                        ?: sanitizeUserFacingName(row.author_name).ifBlank {
                            sanitizeFeedHandle(row.author_handle, row.author_id)
                        }
                    val resolvedHandle = row.author_handle.trim()
                        .removePrefix("@")
                        .takeIf { it.isNotBlank() }
                        ?: sanitizeFeedHandle(resolvedName, row.author_id)
                    FeedPost(
                        id = row.id,
                        authorId = row.author_id,
                        authorName = resolvedName,
                        authorHandle = resolvedHandle,
                        authorAvatarUrl = exact?.avatarUrl ?: row.author_avatar_url?.takeIf { it.isNotBlank() },
                        body = row.body,
                        imageUrl = row.image_url?.takeIf { it.isNotBlank() },
                        gifUrl = row.gif_url?.takeIf { it.isNotBlank() },
                        audioUrl = row.audio_url?.takeIf { it.isNotBlank() },
                        audioDurationSec = row.audio_duration_sec?.takeIf { it >= 0 },
                        musicTag = row.music_tag?.takeIf { it.isNotBlank() },
                        audience = runCatching { FeedAudience.valueOf(row.audience.uppercase()) }
                            .getOrDefault(FeedAudience.EVERYONE),
                        quotedPostId = row.quoted_post_id?.takeIf { it.isNotBlank() },
                        quotedAuthorName = row.quoted_author_name?.takeIf { it.isNotBlank() },
                        quotedBody = row.quoted_body?.takeIf { it.isNotBlank() },
                        quotedImageUrl = row.quoted_image_url?.takeIf { it.isNotBlank() },
                        likeCount = row.like_count.coerceAtLeast(0),
                        replyCount = row.reply_count.coerceAtLeast(0),
                        repostCount = row.repost_count.coerceAtLeast(0),
                        isLikedByMe = row.id in likedIds,
                        isRepostedByMe = row.id in repostedIds,
                        createdAtEpochMs = row.created_at_epoch_ms
                    )
                }
            }
        }

    suspend fun createPost(
        postId: String,
        authorId: String,
        authorName: String,
        authorHandle: String,
        authorAvatarUrl: String?,
        body: String,
        imageUrl: String? = null,
        gifUrl: String? = null,
        audioUrl: String? = null,
        audioDurationSec: Int? = null,
        musicTag: String? = null,
        audience: FeedAudience = FeedAudience.EVERYONE,
        quotedPost: FeedPost? = null
    ): Result<FeedPost> = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        runCatching {
            val cleanAuthorId = authorId.trim()
            val cleanName = sanitizeUserFacingName(authorName)
            val handle = authorHandle.trim().removePrefix("@").ifBlank {
                sanitizeFeedHandle(cleanName, cleanAuthorId)
            }
            val nowMs = System.currentTimeMillis()
            val cleanGif = gifUrl?.trim()?.takeIf { it.isNotBlank() }
            val cleanAudio = audioUrl?.trim()?.takeIf { it.isNotBlank() }
            val cleanDuration = if (cleanAudio != null) audioDurationSec?.coerceAtLeast(0) else null
            val row = CampusFeedPostRow(
                id = postId,
                author_id = cleanAuthorId,
                author_name = cleanName,
                author_handle = handle,
                author_avatar_url = authorAvatarUrl?.takeIf { it.isNotBlank() },
                body = body.trim(),
                image_url = imageUrl?.takeIf { it.isNotBlank() },
                gif_url = cleanGif,
                audio_url = cleanAudio,
                audio_duration_sec = cleanDuration,
                music_tag = musicTag?.takeIf { it.isNotBlank() },
                audience = audience.name,
                quoted_post_id = quotedPost?.id,
                quoted_author_name = quotedPost?.authorName?.takeIf { it.isNotBlank() },
                quoted_body = quotedPost?.body?.takeIf { it.isNotBlank() },
                quoted_image_url = quotedPost?.imageUrl?.takeIf { it.isNotBlank() },
                like_count = 0,
                reply_count = 0,
                repost_count = 0,
                created_at_epoch_ms = nowMs
            )
            supabase.from("campus_feed_posts").insert(row)
            FeedPost(
                id = postId,
                authorId = cleanAuthorId,
                authorName = cleanName.ifBlank { handle },
                authorHandle = handle,
                authorAvatarUrl = row.author_avatar_url,
                body = row.body,
                imageUrl = row.image_url,
                gifUrl = row.gif_url,
                audioUrl = row.audio_url,
                audioDurationSec = row.audio_duration_sec,
                musicTag = row.music_tag,
                audience = audience,
                quotedPostId = quotedPost?.id,
                quotedAuthorName = row.quoted_author_name,
                quotedBody = row.quoted_body,
                quotedImageUrl = row.quoted_image_url,
                likeCount = 0,
                replyCount = 0,
                repostCount = 0,
                isLikedByMe = false,
                isRepostedByMe = false,
                createdAtEpochMs = nowMs
            )
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        runCatching {
            supabase.from("campus_feed_posts").delete {
                filter { eq("id", postId) }
            }
            Unit
        }
    }

    suspend fun toggleLike(postId: String, userId: String): Result<Pair<Boolean, Int>> =
        withContext(ioDispatcher) {
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val res = supabase.postgrest.rpc(
                    "toggle_feed_post_like",
                    ToggleFeedPostParams(p_post_id = postId, p_user_id = userId.trim().lowercase())
                ).decodeList<ToggleFeedLikeResult>().firstOrNull()
                    ?: ToggleFeedLikeResult(is_liked = false, like_count = 0)
                res.is_liked to res.like_count
            }
        }

    suspend fun toggleRepost(postId: String, userId: String): Result<Pair<Boolean, Int>> =
        withContext(ioDispatcher) {
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val res = supabase.postgrest.rpc(
                    "toggle_feed_post_repost",
                    ToggleFeedPostParams(p_post_id = postId, p_user_id = userId.trim().lowercase())
                ).decodeList<ToggleFeedRepostResult>().firstOrNull()
                    ?: ToggleFeedRepostResult(is_reposted = false, repost_count = 0)
                res.is_reposted to res.repost_count
            }
        }

    suspend fun fetchReplies(postId: String): Result<List<FeedReply>> = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        runCatching {
            val rows = supabase.from("campus_feed_replies")
                .select(columns = Columns.ALL) {
                    filter { eq("post_id", postId) }
                    order("created_at_epoch_ms", order = Order.ASCENDING)
                    limit(100)
                }
                .decodeList<CampusFeedReplyRow>()
            val authorIds = rows.map { it.author_id.trim() }.filter { it.isNotEmpty() }.distinct()
            val exactProfiles = runCatching {
                profileNameResolver.resolveByExactUserIds(authorIds)
            }.getOrDefault(emptyMap())
            rows.map { row ->
                val exact = exactProfiles[row.author_id.trim().lowercase()]
                FeedReply(
                    id = row.id,
                    postId = row.post_id,
                    authorId = row.author_id,
                    authorName = exact?.name ?: sanitizeUserFacingName(row.author_name).ifBlank {
                        sanitizeFeedHandle("", row.author_id)
                    },
                    authorAvatarUrl = exact?.avatarUrl ?: row.author_avatar_url?.takeIf { it.isNotBlank() },
                    body = row.body,
                    imageUrl = row.image_url?.takeIf { it.isNotBlank() },
                    gifUrl = row.gif_url?.takeIf { it.isNotBlank() },
                    audioUrl = row.audio_url?.takeIf { it.isNotBlank() },
                    audioDurationSec = row.audio_duration_sec?.takeIf { it >= 0 },
                    createdAtEpochMs = row.created_at_epoch_ms
                )
            }
        }
    }

    suspend fun addReply(
        replyId: String,
        postId: String,
        authorId: String,
        authorName: String,
        authorAvatarUrl: String?,
        body: String,
        imageUrl: String? = null,
        gifUrl: String? = null,
        audioUrl: String? = null,
        audioDurationSec: Int? = null
    ): Result<Int> = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        runCatching {
            val cleanGif = gifUrl?.trim()?.takeIf { it.isNotBlank() }
            val cleanAudio = audioUrl?.trim()?.takeIf { it.isNotBlank() }
            val cleanDuration = if (cleanAudio != null) audioDurationSec?.coerceAtLeast(0) else null
            supabase.postgrest.rpc(
                "add_feed_post_reply",
                AddFeedReplyParams(
                    p_reply_id = replyId,
                    p_post_id = postId,
                    p_author_id = authorId.trim(),
                    p_author_name = sanitizeUserFacingName(authorName),
                    p_author_avatar_url = authorAvatarUrl?.takeIf { it.isNotBlank() },
                    p_body = body.trim(),
                    p_image_url = imageUrl?.takeIf { it.isNotBlank() },
                    p_gif_url = cleanGif,
                    p_audio_url = cleanAudio,
                    p_audio_duration_sec = cleanDuration
                )
            ).decodeAs<Int>()
        }
    }

    suspend fun fetchFollowingIds(userId: String): Result<Set<String>> = withContext(ioDispatcher) {
        val cleanId = userId.trim().lowercase()
        if (cleanId.isBlank()) return@withContext Result.success(emptySet())
        ensureAuthSessionIfDefaultClient()
        runCatching {
            supabase.from("campus_user_follows")
                .select(columns = Columns.list("follower_id", "following_id")) {
                    filter { eq("follower_id", cleanId) }
                }
                .decodeList<CampusUserFollowRow>()
                .map { it.following_id.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()
        }
    }

    suspend fun fetchCreatorProfile(
        targetUserId: String,
        currentUserId: String,
        knownPosts: List<FeedPost> = emptyList(),
        selfIdentityIds: Set<String> = emptySet()
    ): Result<FeedCreatorProfileSummary> = withContext(ioDispatcher) {
        ensureAuthSessionIfDefaultClient()
        runCatching {
            val cleanTarget = targetUserId.trim()
            val targetLower = cleanTarget.lowercase()
            val effectiveSelfIds = (selfIdentityIds + currentUserId)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .toSet()
            val isSelf = isSameCampusIdentity(cleanTarget, effectiveSelfIds)

            val exact = runCatching {
                profileNameResolver.resolveByExactUserIds(listOf(cleanTarget))[targetLower]
            }.getOrNull()

            val rawFollowerRows = runCatching {
                supabase.from("campus_user_follows")
                    .select(columns = Columns.list("follower_id", "following_id")) {
                        filter { eq("following_id", targetLower) }
                        limit(200)
                    }
                    .decodeList<CampusUserFollowRow>()
            }.getOrDefault(emptyList())
            val followerRows = rawFollowerRows.filterNot {
                it.follower_id.trim().equals(cleanTarget, ignoreCase = true)
            }

            val followingRows = runCatching {
                supabase.from("campus_user_follows")
                    .select(columns = Columns.list("follower_id", "following_id")) {
                        filter { eq("follower_id", targetLower) }
                        limit(200)
                    }
                    .decodeList<CampusUserFollowRow>()
            }.getOrDefault(emptyList())

            val sampleFollowerIds = followerRows.take(3).map { it.follower_id }.filter { it.isNotBlank() }
            val followerProfiles = if (sampleFollowerIds.isNotEmpty()) {
                runCatching { profileNameResolver.resolveByExactUserIds(sampleFollowerIds) }
                    .getOrDefault(emptyMap())
            } else {
                emptyMap()
            }
            val sampleAvatars = sampleFollowerIds.mapNotNull { id ->
                followerProfiles[id.trim().lowercase()]?.avatarUrl?.takeIf { it.isNotBlank() }
            }

            val postFromFeed = knownPosts.firstOrNull { it.authorId.equals(cleanTarget, ignoreCase = true) }
            val displayName = exact?.name
                ?: postFromFeed?.authorName?.takeIf { it.isNotBlank() }
                ?: sanitizeFeedHandle("", cleanTarget)
            val handle = postFromFeed?.authorHandle?.takeIf { it.isNotBlank() }
                ?: sanitizeFeedHandle(displayName, cleanTarget)
            val avatarUrl = exact?.avatarUrl ?: postFromFeed?.authorAvatarUrl
            val postsCount = if (isSelf) {
                knownPosts.count { isSameCampusIdentity(it.authorId, effectiveSelfIds) }
            } else {
                knownPosts.count { it.authorId.equals(cleanTarget, ignoreCase = true) }
            }
            val isFollowed = !isSelf && effectiveSelfIds.any { selfId ->
                followerRows.any { it.follower_id.trim().equals(selfId, ignoreCase = true) }
            }

            FeedCreatorProfileSummary(
                userId = cleanTarget,
                displayName = displayName,
                handle = handle,
                avatarUrl = avatarUrl,
                followersCount = followerRows.size,
                followingCount = followingRows.size,
                postsCount = postsCount,
                isFollowedByMe = isFollowed,
                followerAvatars = sampleAvatars
            )
        }
    }

    suspend fun toggleFollow(
        followerId: String,
        followingId: String,
        selfIdentityIds: Set<String> = emptySet()
    ): Result<Pair<Boolean, Int>> =
        withContext(ioDispatcher) {
            val cleanFollower = followerId.trim().lowercase()
            val cleanFollowing = followingId.trim().lowercase()
            if (cleanFollower.isBlank() || cleanFollowing.isBlank() ||
                cleanFollower == cleanFollowing ||
                isSameCampusIdentity(cleanFollowing, selfIdentityIds)
            ) {
                return@withContext Result.failure(IllegalArgumentException("Cannot follow yourself"))
            }
            ensureAuthSessionIfDefaultClient()
            runCatching {
                val res = supabase.postgrest.rpc(
                    "toggle_campus_follow",
                    ToggleCampusFollowParams(
                        p_follower_id = cleanFollower,
                        p_following_id = cleanFollowing
                    )
                ).decodeList<ToggleCampusFollowResult>().firstOrNull()
                    ?: ToggleCampusFollowResult(is_following = false, follower_count = 0)
                res.is_following to res.follower_count
            }
        }
}
