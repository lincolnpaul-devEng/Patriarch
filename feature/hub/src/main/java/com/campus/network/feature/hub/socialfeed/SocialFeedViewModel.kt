package com.campus.network.feature.hub.socialfeed

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campus.network.core.data.FeedAudience
import com.campus.network.core.data.FeedCreatorProfileSummary
import com.campus.network.core.data.FeedMode
import com.campus.network.core.data.FeedPost
import com.campus.network.core.data.FeedReply
import com.campus.network.core.data.SocialFeedRepository
import com.campus.network.core.data.StudentProfileRepository
import com.campus.network.core.data.filterFeedPosts
import com.campus.network.core.data.hasFeedComposerContent
import com.campus.network.core.data.isSameCampusIdentity
import com.campus.network.core.data.sanitizeFeedHandle
import com.campus.network.core.model.StudentProfile
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.model.sanitizeUserFacingName
import com.campus.network.core.model.stableUserId
import com.campus.network.core.network.CloudinaryUploader
import com.campus.network.core.network.SupabaseRealtimeClient
import com.campus.network.core.network.SupabaseSessionStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class FeedComposerKind {
    REPLY,
    QUOTE
}

data class FeedComposerTarget(
    val post: FeedPost,
    val kind: FeedComposerKind
)

data class SocialFeedUiState(
    val allPosts: List<FeedPost> = emptyList(),
    val visiblePosts: List<FeedPost> = emptyList(),
    val feedMode: FeedMode = FeedMode.FOR_YOU,
    val isFeedModeMenuOpen: Boolean = false,
    val followingIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val currentUserId: String = "",
    val currentUserIdentityIds: Set<String> = emptySet(),
    val currentUserName: String = "",
    val currentUserHandle: String = "",
    val currentUserAvatarUrl: String? = null,
    val repostMenuPost: FeedPost? = null,
    val composerTarget: FeedComposerTarget? = null,
    val composerReplies: List<FeedReply> = emptyList(),
    val isRepliesLoading: Boolean = false,
    val isNewPostOpen: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val recentSearches: List<String> = emptyList(),
    val activeCreatorProfile: FeedCreatorProfileSummary? = null,
    val isCreatorProfileLoading: Boolean = false,
    val highlightedPostId: String? = null,
    val scrollToPostId: String? = null,
    val scrollToTopTrigger: Int = 0,
    val toastMessage: String? = null
) {
    val hasActiveOverlay: Boolean
        get() = repostMenuPost != null ||
            composerTarget != null ||
            isNewPostOpen ||
            isSearchOpen ||
            activeCreatorProfile != null
}

class SocialFeedViewModel(
    private val feedRepository: SocialFeedRepository = SocialFeedRepository(),
    private val studentProfileRepository: StudentProfileRepository,
    context: Context? = null,
    private val realtimeClient: SupabaseRealtimeClient = SupabaseRealtimeClient()
) : ViewModel() {

    private val appContext: Context? = context?.applicationContext
    private val cloudinaryUploader = CloudinaryUploader()
    private val sessionGeneration = AtomicLong(0L)
    private var lastObservedUserId: String = ""
    private var toastJob: Job? = null
    private var highlightJob: Job? = null

    private val _uiState = MutableStateFlow(SocialFeedUiState())
    val uiState: StateFlow<SocialFeedUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            studentProfileRepository.studentProfile.collect { profile ->
                val userId = profile.stableUserId().trim()
                val realName = sanitizeUserFacingName(profile.fullName)
                    .takeIf { it.isRealProfileDisplayName() }
                    .orEmpty()
                val handle = sanitizeFeedHandle(realName, userId)
                val avatarUrl = profile.avatarUrl?.trim()?.takeIf { it.isNotBlank() }
                val identityIds = listOfNotNull(
                    userId,
                    profile.studentId,
                    profile.universityEmail,
                    runCatching { SupabaseSessionStore.currentAuthUserId() }.getOrNull()
                )
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .toSet()

                _uiState.update { state ->
                    state.copy(
                        currentUserId = userId,
                        currentUserIdentityIds = identityIds,
                        currentUserName = realName,
                        currentUserHandle = handle,
                        currentUserAvatarUrl = avatarUrl
                    )
                }

                if (userId.isBlank()) {
                    if (lastObservedUserId.isNotBlank()) {
                        clearSession()
                    }
                    lastObservedUserId = ""
                } else if (!userId.equals(lastObservedUserId, ignoreCase = true)) {
                    lastObservedUserId = userId
                    activateSession(userId, profile)
                }
            }
        }

        viewModelScope.launch {
            realtimeClient.changes.collect { change ->
                if (change.table == "campus_feed_posts" && _uiState.value.currentUserId.isNotBlank()) {
                    refreshFeed(showSpinner = false)
                }
            }
        }
    }

    private fun activateSession(userId: String, profile: StudentProfile) {
        sessionGeneration.incrementAndGet()
        realtimeClient.start(listOf("campus_feed_posts"))
        refreshFeed(showSpinner = _uiState.value.allPosts.isEmpty())
    }

    fun clearSession() {
        sessionGeneration.incrementAndGet()
        realtimeClient.stop()
        toastJob?.cancel()
        highlightJob?.cancel()
        lastObservedUserId = ""
        _uiState.value = SocialFeedUiState(isLoading = false)
    }

    fun refreshFeed(showSpinner: Boolean = false) {
        val cleanUserId = _uiState.value.currentUserId.trim()
        if (cleanUserId.isBlank()) {
            _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            return
        }
        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            if (showSpinner) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            } else {
                _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            }

            val following = feedRepository.fetchFollowingIds(cleanUserId).getOrDefault(emptySet())
            val feedResult = feedRepository.fetchFeed(currentUserId = cleanUserId)

            if (sessionGeneration.get() != expectedGen) return@launch

            feedResult.onSuccess { posts ->
                _uiState.update { state ->
                    val filtered = filterFeedPosts(
                        posts = posts,
                        feedMode = state.feedMode,
                        followingIds = following,
                        currentUserId = cleanUserId
                    )
                    val refreshedCreator = state.activeCreatorProfile?.let { creator ->
                        val isSelfCreator = isSameCampusIdentity(creator.userId, state.currentUserIdentityIds)
                        val isFollowed = !isSelfCreator && (creator.userId.trim().lowercase() in following)
                        val count = if (isSelfCreator) {
                            posts.count { isSameCampusIdentity(it.authorId, state.currentUserIdentityIds) }
                        } else {
                            posts.count { it.authorId.equals(creator.userId, ignoreCase = true) }
                        }
                        creator.copy(isFollowedByMe = isFollowed, postsCount = count)
                    }
                    state.copy(
                        allPosts = posts,
                        visiblePosts = filtered,
                        followingIds = following,
                        activeCreatorProfile = refreshedCreator,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to fetch social feed: ${err.message}", err)
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (state.allPosts.isEmpty()) {
                            "Unable to load feed right now. Tap to retry."
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    fun toggleFeedModeMenu() {
        _uiState.update { it.copy(isFeedModeMenuOpen = !it.isFeedModeMenuOpen) }
    }

    fun selectFeedMode(mode: FeedMode) {
        _uiState.update { state ->
            val filtered = filterFeedPosts(
                posts = state.allPosts,
                feedMode = mode,
                followingIds = state.followingIds,
                currentUserId = state.currentUserId
            )
            state.copy(
                feedMode = mode,
                isFeedModeMenuOpen = false,
                visiblePosts = filtered
            )
        }
    }

    fun dismissFeedModeMenu() {
        _uiState.update { it.copy(isFeedModeMenuOpen = false) }
    }

    fun onHomeTap() {
        _uiState.update { it.copy(scrollToTopTrigger = it.scrollToTopTrigger + 1) }
        refreshFeed(showSpinner = false)
    }

    fun toggleLike(post: FeedPost) {
        val userId = _uiState.value.currentUserId.trim()
        if (userId.isBlank()) {
            showToast("Sign in to like posts")
            return
        }
        val nextLiked = !post.isLikedByMe
        val nextCount = (post.likeCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
        patchPostInState(post.id) { it.copy(isLikedByMe = nextLiked, likeCount = nextCount) }

        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            feedRepository.toggleLike(post.id, userId)
                .onSuccess { (serverLiked, serverCount) ->
                    if (sessionGeneration.get() == expectedGen) {
                        patchPostInState(post.id) {
                            it.copy(isLikedByMe = serverLiked, likeCount = serverCount)
                        }
                    }
                }
                .onFailure {
                    if (sessionGeneration.get() == expectedGen) {
                        patchPostInState(post.id) {
                            it.copy(isLikedByMe = post.isLikedByMe, likeCount = post.likeCount)
                        }
                        showToast("Could not update like")
                    }
                }
        }
    }

    fun openRepostMenu(post: FeedPost) {
        _uiState.update { it.copy(repostMenuPost = post, isFeedModeMenuOpen = false) }
    }

    fun closeRepostMenu() {
        _uiState.update { it.copy(repostMenuPost = null) }
    }

    fun confirmRepost(post: FeedPost) {
        val userId = _uiState.value.currentUserId.trim()
        if (userId.isBlank()) {
            showToast("Sign in to repost")
            return
        }
        val nextReposted = !post.isRepostedByMe
        val nextCount = (post.repostCount + if (nextReposted) 1 else -1).coerceAtLeast(0)
        patchPostInState(post.id) { it.copy(isRepostedByMe = nextReposted, repostCount = nextCount) }
        _uiState.update { it.copy(repostMenuPost = null) }
        showToast(if (nextReposted) "Reposted" else "Repost removed")

        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            feedRepository.toggleRepost(post.id, userId)
                .onSuccess { (serverReposted, serverCount) ->
                    if (sessionGeneration.get() == expectedGen) {
                        patchPostInState(post.id) {
                            it.copy(isRepostedByMe = serverReposted, repostCount = serverCount)
                        }
                    }
                }
                .onFailure {
                    if (sessionGeneration.get() == expectedGen) {
                        patchPostInState(post.id) {
                            it.copy(isRepostedByMe = post.isRepostedByMe, repostCount = post.repostCount)
                        }
                        showToast("Could not update repost")
                    }
                }
        }
    }

    fun openReplyComposer(post: FeedPost) {
        _uiState.update {
            it.copy(
                repostMenuPost = null,
                composerTarget = FeedComposerTarget(post = post, kind = FeedComposerKind.REPLY),
                composerReplies = emptyList(),
                isRepliesLoading = true
            )
        }
        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            feedRepository.fetchReplies(post.id)
                .onSuccess { replies ->
                    if (sessionGeneration.get() == expectedGen &&
                        _uiState.value.composerTarget?.post?.id == post.id
                    ) {
                        _uiState.update { it.copy(composerReplies = replies, isRepliesLoading = false) }
                    }
                }
                .onFailure {
                    if (sessionGeneration.get() == expectedGen) {
                        _uiState.update { it.copy(isRepliesLoading = false) }
                    }
                }
        }
    }

    fun openQuoteComposer(post: FeedPost) {
        _uiState.update {
            it.copy(
                repostMenuPost = null,
                composerTarget = FeedComposerTarget(post = post, kind = FeedComposerKind.QUOTE),
                composerReplies = emptyList(),
                isRepliesLoading = false
            )
        }
    }

    fun closeComposer() {
        _uiState.update {
            it.copy(
                composerTarget = null,
                composerReplies = emptyList(),
                isRepliesLoading = false
            )
        }
    }

    fun submitReplyOrQuote(
        text: String,
        imageUri: Uri? = null,
        gifUrl: String? = null,
        audioUri: Uri? = null,
        audioDurationSec: Int? = null,
        musicTag: String? = null
    ) {
        val target = _uiState.value.composerTarget ?: return
        val cleanText = text.trim()
        val cleanGif = gifUrl?.trim()?.takeIf { it.isNotBlank() }
        if (!hasFeedComposerContent(cleanText, imageUri != null, cleanGif, audioUri != null)) return

        val state = _uiState.value
        if (state.currentUserId.isBlank() || state.isSubmitting) return

        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val uploadedImageUrl = if (imageUri != null && appContext != null) {
                cloudinaryUploader.uploadFromUri(
                    context = appContext,
                    uri = imageUri,
                    category = "feed"
                ).getOrNull()
            } else {
                null
            }
            if (imageUri != null && uploadedImageUrl.isNullOrBlank()) {
                _uiState.update { it.copy(isSubmitting = false) }
                showToast("Could not upload image")
                return@launch
            }

            val uploadedAudioUrl = if (audioUri != null && appContext != null) {
                cloudinaryUploader.uploadAudioFromUri(
                    context = appContext,
                    uri = audioUri,
                    category = "feed_audio"
                ).getOrNull()
            } else {
                null
            }
            if (audioUri != null && uploadedAudioUrl.isNullOrBlank()) {
                _uiState.update { it.copy(isSubmitting = false) }
                showToast("Could not upload audio")
                return@launch
            }

            if (target.kind == FeedComposerKind.REPLY) {
                val replyId = "reply_${UUID.randomUUID()}"
                feedRepository.addReply(
                    replyId = replyId,
                    postId = target.post.id,
                    authorId = state.currentUserId,
                    authorName = state.currentUserName,
                    authorAvatarUrl = state.currentUserAvatarUrl,
                    body = cleanText,
                    imageUrl = uploadedImageUrl,
                    gifUrl = cleanGif,
                    audioUrl = uploadedAudioUrl,
                    audioDurationSec = if (uploadedAudioUrl != null) audioDurationSec else null
                ).onSuccess { updatedReplyCount ->
                    if (sessionGeneration.get() != expectedGen) return@onSuccess
                    patchPostInState(target.post.id) { it.copy(replyCount = updatedReplyCount) }
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            composerTarget = null,
                            composerReplies = emptyList()
                        )
                    }
                    showToast("Reply posted")
                }.onFailure {
                    if (sessionGeneration.get() != expectedGen) return@onFailure
                    _uiState.update { it.copy(isSubmitting = false) }
                    showToast("Failed to post reply")
                }
            } else {
                val postId = "post_${UUID.randomUUID()}"
                feedRepository.createPost(
                    postId = postId,
                    authorId = state.currentUserId,
                    authorName = state.currentUserName,
                    authorHandle = state.currentUserHandle,
                    authorAvatarUrl = state.currentUserAvatarUrl,
                    body = cleanText,
                    imageUrl = uploadedImageUrl,
                    gifUrl = cleanGif,
                    audioUrl = uploadedAudioUrl,
                    audioDurationSec = if (uploadedAudioUrl != null) audioDurationSec else null,
                    musicTag = musicTag,
                    audience = FeedAudience.EVERYONE,
                    quotedPost = target.post
                ).onSuccess { createdPost ->
                    if (sessionGeneration.get() != expectedGen) return@onSuccess
                    prependPostToState(createdPost)
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            composerTarget = null,
                            scrollToTopTrigger = it.scrollToTopTrigger + 1
                        )
                    }
                    showToast("Quote posted")
                }.onFailure {
                    if (sessionGeneration.get() != expectedGen) return@onFailure
                    _uiState.update { it.copy(isSubmitting = false) }
                    showToast("Failed to post quote")
                }
            }
        }
    }

    fun openNewPost() {
        _uiState.update { it.copy(isNewPostOpen = true, isFeedModeMenuOpen = false) }
    }

    fun closeNewPost() {
        _uiState.update { it.copy(isNewPostOpen = false) }
    }

    fun submitNewPost(
        text: String,
        imageUri: Uri? = null,
        gifUrl: String? = null,
        audioUri: Uri? = null,
        audioDurationSec: Int? = null,
        musicTag: String? = null,
        audience: FeedAudience = FeedAudience.EVERYONE
    ) {
        val cleanText = text.trim()
        val cleanGif = gifUrl?.trim()?.takeIf { it.isNotBlank() }
        if (!hasFeedComposerContent(cleanText, imageUri != null, cleanGif, audioUri != null)) return
        val state = _uiState.value
        if (state.currentUserId.isBlank() || state.isSubmitting) return

        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            val uploadedImageUrl = if (imageUri != null && appContext != null) {
                cloudinaryUploader.uploadFromUri(
                    context = appContext,
                    uri = imageUri,
                    category = "feed"
                ).getOrNull()
            } else {
                null
            }
            if (imageUri != null && uploadedImageUrl.isNullOrBlank()) {
                _uiState.update { it.copy(isSubmitting = false) }
                showToast("Could not upload image")
                return@launch
            }

            val uploadedAudioUrl = if (audioUri != null && appContext != null) {
                cloudinaryUploader.uploadAudioFromUri(
                    context = appContext,
                    uri = audioUri,
                    category = "feed_audio"
                ).getOrNull()
            } else {
                null
            }
            if (audioUri != null && uploadedAudioUrl.isNullOrBlank()) {
                _uiState.update { it.copy(isSubmitting = false) }
                showToast("Could not upload audio")
                return@launch
            }

            val postId = "post_${UUID.randomUUID()}"
            feedRepository.createPost(
                postId = postId,
                authorId = state.currentUserId,
                authorName = state.currentUserName,
                authorHandle = state.currentUserHandle,
                authorAvatarUrl = state.currentUserAvatarUrl,
                body = cleanText,
                imageUrl = uploadedImageUrl,
                gifUrl = cleanGif,
                audioUrl = uploadedAudioUrl,
                audioDurationSec = if (uploadedAudioUrl != null) audioDurationSec else null,
                musicTag = musicTag,
                audience = audience
            ).onSuccess { createdPost ->
                if (sessionGeneration.get() != expectedGen) return@onSuccess
                prependPostToState(createdPost)
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isNewPostOpen = false,
                        scrollToTopTrigger = it.scrollToTopTrigger + 1
                    )
                }
                showToast("Posted")
            }.onFailure { err ->
                Log.w(TAG, "createPost failed: ${err.message}", err)
                if (sessionGeneration.get() != expectedGen) return@onFailure
                _uiState.update { it.copy(isSubmitting = false) }
                showToast("Could not publish post")
            }
        }
    }

    fun deletePost(post: FeedPost) {
        val state = _uiState.value
        if (!isSameCampusIdentity(post.authorId, state.currentUserIdentityIds) &&
            !post.authorId.equals(state.currentUserId, ignoreCase = true)
        ) return
        val previousAll = state.allPosts
        val nextAll = previousAll.filterNot { it.id == post.id }
        _uiState.update { s ->
            s.copy(
                allPosts = nextAll,
                visiblePosts = filterFeedPosts(nextAll, s.feedMode, s.followingIds, currentUserId = s.currentUserId)
            )
        }
        viewModelScope.launch {
            feedRepository.deletePost(post.id)
                .onSuccess { showToast("Post deleted") }
                .onFailure {
                    _uiState.update { s ->
                        s.copy(
                            allPosts = previousAll,
                            visiblePosts = filterFeedPosts(previousAll, s.feedMode, s.followingIds, currentUserId = s.currentUserId)
                        )
                    }
                    showToast("Could not delete post")
                }
        }
    }

    fun openSearch() {
        _uiState.update { it.copy(isSearchOpen = true, searchQuery = "", isFeedModeMenuOpen = false) }
    }

    fun closeSearch() {
        _uiState.update { it.copy(isSearchOpen = false) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun rememberSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        _uiState.update { state ->
            val next = (listOf(clean) + state.recentSearches.filterNot { it.equals(clean, ignoreCase = true) })
                .take(4)
            state.copy(recentSearches = next)
        }
    }

    fun jumpToPost(postId: String) {
        rememberSearchQuery(_uiState.value.searchQuery)
        _uiState.update {
            it.copy(
                isSearchOpen = false,
                activeCreatorProfile = null,
                feedMode = FeedMode.FOR_YOU,
                visiblePosts = filterFeedPosts(
                    posts = it.allPosts,
                    feedMode = FeedMode.FOR_YOU,
                    followingIds = it.followingIds,
                    currentUserId = it.currentUserId
                ),
                scrollToPostId = postId,
                highlightedPostId = postId
            )
        }
        highlightJob?.cancel()
        highlightJob = viewModelScope.launch {
            delay(1_800L)
            _uiState.update { it.copy(highlightedPostId = null, scrollToPostId = null) }
        }
    }

    fun consumeScrollToPost() {
        _uiState.update { it.copy(scrollToPostId = null) }
    }

    fun openCreatorProfile(targetUserId: String, seedPost: FeedPost? = null) {
        val cleanTarget = targetUserId.trim()
        if (cleanTarget.isBlank()) return
        val state = _uiState.value
        val isSelf = isSameCampusIdentity(cleanTarget, state.currentUserIdentityIds) ||
            (state.currentUserId.isNotBlank() && cleanTarget.equals(state.currentUserId, ignoreCase = true))
        val seededDisplayName = seedPost?.authorName?.takeIf { it.isNotBlank() }
            ?: if (isSelf && state.currentUserName.isNotBlank()) state.currentUserName else sanitizeFeedHandle("", cleanTarget)
        val seededHandle = seedPost?.authorHandle?.takeIf { it.isNotBlank() }
            ?: if (isSelf && state.currentUserHandle.isNotBlank()) state.currentUserHandle else sanitizeFeedHandle("", cleanTarget)
        val seededAvatar = seedPost?.authorAvatarUrl
            ?: if (isSelf) state.currentUserAvatarUrl else null
        val placeholder = FeedCreatorProfileSummary(
            userId = cleanTarget,
            displayName = seededDisplayName,
            handle = seededHandle,
            avatarUrl = seededAvatar,
            followersCount = 0,
            followingCount = 0,
            postsCount = if (isSelf) {
                state.allPosts.count { isSameCampusIdentity(it.authorId, state.currentUserIdentityIds) }
            } else {
                state.allPosts.count { it.authorId.equals(cleanTarget, ignoreCase = true) }
            },
            isFollowedByMe = !isSelf && (cleanTarget.lowercase() in state.followingIds)
        )
        _uiState.update {
            it.copy(
                isSearchOpen = false,
                repostMenuPost = null,
                composerTarget = null,
                isFeedModeMenuOpen = false,
                activeCreatorProfile = placeholder,
                isCreatorProfileLoading = true
            )
        }
        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            feedRepository.fetchCreatorProfile(
                targetUserId = cleanTarget,
                currentUserId = state.currentUserId,
                knownPosts = _uiState.value.allPosts,
                selfIdentityIds = state.currentUserIdentityIds
            ).onSuccess { summary ->
                if (sessionGeneration.get() == expectedGen &&
                    _uiState.value.activeCreatorProfile?.userId.equals(cleanTarget, ignoreCase = true)
                ) {
                    _uiState.update {
                        it.copy(
                            activeCreatorProfile = summary,
                            isCreatorProfileLoading = false
                        )
                    }
                }
            }.onFailure {
                if (sessionGeneration.get() == expectedGen) {
                    _uiState.update { it.copy(isCreatorProfileLoading = false) }
                }
            }
        }
    }

    fun closeCreatorProfile() {
        _uiState.update { it.copy(activeCreatorProfile = null, isCreatorProfileLoading = false) }
    }

    fun toggleFollowCreator(targetUserId: String) {
        val state = _uiState.value
        val followerId = state.currentUserId.trim()
        val cleanTarget = targetUserId.trim()
        if (followerId.isBlank() ||
            cleanTarget.isBlank() ||
            followerId.equals(cleanTarget, ignoreCase = true) ||
            isSameCampusIdentity(cleanTarget, state.currentUserIdentityIds)
        ) {
            return
        }
        val currentSummary = state.activeCreatorProfile
        val wasFollowing = cleanTarget.lowercase() in state.followingIds
        val optimisticFollowing = !wasFollowing
        val nextFollowingSet = if (optimisticFollowing) {
            state.followingIds + cleanTarget.lowercase()
        } else {
            state.followingIds - cleanTarget.lowercase()
        }
        _uiState.update { s ->
            s.copy(
                followingIds = nextFollowingSet,
                visiblePosts = filterFeedPosts(s.allPosts, s.feedMode, nextFollowingSet, currentUserId = s.currentUserId),
                activeCreatorProfile = currentSummary?.let { summary ->
                    if (summary.userId.equals(cleanTarget, ignoreCase = true)) {
                        summary.copy(
                            isFollowedByMe = optimisticFollowing,
                            followersCount = (summary.followersCount + if (optimisticFollowing) 1 else -1).coerceAtLeast(0)
                        )
                    } else {
                        summary
                    }
                }
            )
        }

        val expectedGen = sessionGeneration.get()
        viewModelScope.launch {
            feedRepository.toggleFollow(followerId, cleanTarget, state.currentUserIdentityIds)
                .onSuccess { (serverFollowing, serverFollowers) ->
                    if (sessionGeneration.get() != expectedGen) return@onSuccess
                    _uiState.update { s ->
                        val updatedSet = if (serverFollowing) {
                            s.followingIds + cleanTarget.lowercase()
                        } else {
                            s.followingIds - cleanTarget.lowercase()
                        }
                        s.copy(
                            followingIds = updatedSet,
                            visiblePosts = filterFeedPosts(s.allPosts, s.feedMode, updatedSet, currentUserId = s.currentUserId),
                            activeCreatorProfile = s.activeCreatorProfile?.let { summary ->
                                if (summary.userId.equals(cleanTarget, ignoreCase = true)) {
                                    summary.copy(isFollowedByMe = serverFollowing, followersCount = serverFollowers)
                                } else {
                                    summary
                                }
                            }
                        )
                    }
                }
                .onFailure {
                    showToast("Could not update follow status")
                }
        }
    }

    fun showToast(message: String) {
        if (message.isBlank()) return
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(1_800L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    private fun prependPostToState(post: FeedPost) {
        _uiState.update { state ->
            val nextAll = listOf(post) + state.allPosts.filterNot { it.id == post.id }
            state.copy(
                allPosts = nextAll,
                visiblePosts = filterFeedPosts(
                    posts = nextAll,
                    feedMode = state.feedMode,
                    followingIds = state.followingIds,
                    currentUserId = state.currentUserId
                )
            )
        }
    }

    private fun patchPostInState(postId: String, transform: (FeedPost) -> FeedPost) {
        _uiState.update { state ->
            val nextAll = state.allPosts.map { if (it.id == postId) transform(it) else it }
            state.copy(
                allPosts = nextAll,
                visiblePosts = filterFeedPosts(
                    posts = nextAll,
                    feedMode = state.feedMode,
                    followingIds = state.followingIds,
                    currentUserId = state.currentUserId
                )
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        realtimeClient.stop()
    }

    companion object {
        private const val TAG = "SocialFeedViewModel"
    }
}
