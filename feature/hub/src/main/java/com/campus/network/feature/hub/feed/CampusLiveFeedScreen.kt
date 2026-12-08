package com.campus.network.feature.hub.feed

import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.model.stableUserId

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.components.HomescreenInk
import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.homescreenDotGrid
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campus.network.core.network.call.LiveMediaConnectionState
import com.campus.network.core.network.call.LiveMediaState
import com.campus.network.core.network.call.LiveStreamMediaRegistry
import com.campus.network.feature.hub.liveroom.ViewerLiveVideoSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.campus.network.core.ui.components.HybridEmojiReactionDrawer
import com.campus.network.core.ui.components.StreamCogLoaderOverlay
import com.campus.network.core.ui.components.rememberCampusNetworkState
import com.campus.network.feature.hub.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Data Model for a Campus Live Stream / Interactive Vertical Story.
 */
data class CampusLiveFeedStory(
    val id: String,
    val broadcasterId: String = "",
    val broadcasterName: String,
    val broadcasterHandle: String,
    val broadcasterAvatarRes: Int = 0,
    val broadcasterAvatarUrl: String? = null,
    val viewerCount: String = "1",
    val likeCount: Int = 0,
    val isLive: Boolean = true,
    val title: String,
    val description: String,
    val backdropImageRes: Int = 0,
    val backdropImageUrl: String? = null,
    val initialComments: List<LiveStoryComment> = emptyList(),
    // Streamer profile details
    val location: String = "Nairobi, KE",
    val joinedDate: String = "",
    val hoursLive: Int = 0,
    val followers: String = "0",
    val topTopics: List<StreamTopic> = emptyList(),
    val bestDay: String = "-",
    val streamsPerWeek: Int = 0,
    /** 8 weeks x 7 days of streaming activity, levels 0..3 (56 values). */
    val weeklyActivity: List<Int> = List(56) { 0 },
    val pastStreams: List<PastStream> = emptyList(),
    val servers: List<StreamerServer> = emptyList(),
    val isMe: Boolean = false
)

enum class StreamTopic { TECH, ACADEMICS, MARKET, POLITICS, MUSIC }

data class PastStream(
    val title: String,
    val whenLabel: String,
    val viewers: String,
    val duration: String
)

data class StreamerServer(
    val name: String,
    val role: String,
    val members: String,
    val category: String,
    val description: String,
    val avatarRes: Int = 0
)

/** Deterministic 8-week activity grid (levels 0..3) for a streamer. */
private fun activityGrid(seed: Int, busy: Float): List<Int> {
    val rnd = kotlin.random.Random(seed)
    return List(56) {
        val r = rnd.nextFloat()
        when {
            r > 1f - busy * 0.25f -> 3
            r > 1f - busy * 0.6f -> 2
            r > 1f - busy -> 1
            else -> 0
        }
    }
}

data class LiveStoryComment(
    val id: String,
    val userName: String,
    val userAvatarRes: Int = 0,
    val commentText: String,
    val gifUrl: String? = null,
    val avatarUrl: String? = null
)

/**
 * Floating Heart Particle Model.
 */
private data class HeartParticle(
    val id: Long,
    val startX: Float,
    val scale: Float,
    val color: Color
)

/**
 * Curated Campus Feeds & Livestreams (Starting with Student Founders).
 */
val defaultCampusLiveStories: List<CampusLiveFeedStory> = emptyList()

/**
 * TikTok / Instagram Live Fullscreen Campus Feed Screen.
 * Implements vertical swipe navigation between broadcasts, real-time comment stream,
 * glassy bottom dock, floating heart particles, and high-end broadcast overlays.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CampusLiveFeedScreen(
    initialStoryId: String = "founders",
    stories: List<CampusLiveFeedStory> = defaultCampusLiveStories,
    studentProfileRepository: com.campus.network.core.data.StudentProfileRepository? = null,
    liveStreamRepository: com.campus.network.core.data.LiveStreamRepository? = null,
    serverRepository: com.campus.network.core.data.ServerRepository? = null,
    onNavigateBack: () -> Unit
) {
    val activeProfile by (studentProfileRepository?.studentProfile?.collectAsState(initial = null) ?: remember { mutableStateOf<com.campus.network.core.model.StudentProfile?>(null) })
    val knownProfiles by (studentProfileRepository?.knownProfiles?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })
    val realActiveStreams by (liveStreamRepository?.getActiveStreams()?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) })
    val realAllStreams by (liveStreamRepository?.getAllStreams()?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) })
    val realServers by (serverRepository?.getServers()?.collectAsState(initial = emptyList()) ?: remember { mutableStateOf(emptyList()) })
    val context = LocalContext.current

    // Session dwell tracker for live feed viewing
    com.campus.network.core.ui.components.MoodSessionTracker(
        source = com.campus.network.core.ui.components.MoodSource.LIVE_FEED
    )

    var isInitialSyncInFlight by remember(initialStoryId) {
        mutableStateOf(liveStreamRepository != null)
    }

    LaunchedEffect(liveStreamRepository, initialStoryId) {
        isInitialSyncInFlight = liveStreamRepository != null
        runCatching { liveStreamRepository?.syncRemoteLiveStreams() }
        isInitialSyncInFlight = false
    }
    val activeProfileName = activeProfile?.stableUserId()?.let { userId ->
        (knownProfiles[userId] ?: knownProfiles.values.firstOrNull {
            it.stableUserId().equals(userId, ignoreCase = true)
        })?.fullName?.takeIf(String::isRealProfileDisplayName)
    } ?: activeProfile?.fullName?.takeIf(String::isRealProfileDisplayName)

    val combinedStories = remember(stories, realActiveStreams, realAllStreams, initialStoryId, activeProfile, knownProfiles) {
        val targetFromAll = if (
            initialStoryId.isNotBlank() &&
            !initialStoryId.equals("founders", ignoreCase = true) &&
            realActiveStreams.none { it.id.equals(initialStoryId, ignoreCase = true) }
        ) {
            realAllStreams.filter { it.id.equals(initialStoryId, ignoreCase = true) }
        } else {
            emptyList()
        }
        val mergedStreams = (realActiveStreams + targetFromAll).distinctBy { it.id }
        val streamStories = mergedStreams.map { s ->
            val isMyStream = s.broadcasterId.equals(activeProfile?.stableUserId(), ignoreCase = true)
            val resolvedAvatarUrl = s.broadcasterAvatarUrl?.takeIf { it.isNotBlank() && !it.startsWith("avatar_") }
                ?: knownProfiles[s.broadcasterId]?.avatarUrl
                ?: knownProfiles[s.broadcasterId.lowercase()]?.avatarUrl
                ?: (if (isMyStream) activeProfile?.avatarUrl else null)
            CampusLiveFeedStory(
                id = s.id,
                broadcasterId = s.broadcasterId,
                broadcasterName = s.broadcasterName,
                broadcasterHandle = s.broadcasterHandle,
                broadcasterAvatarUrl = resolvedAvatarUrl,
                viewerCount = s.viewerCount.coerceAtLeast(1).toString(),
                likeCount = s.likeCount,
                isLive = s.isLive,
                title = s.title,
                description = s.description,
                backdropImageRes = if (s.backdropImageRes != 0) s.backdropImageRes else R.drawable.card_student_founder,
                backdropImageUrl = s.backdropImageUrl,
                initialComments = emptyList(),
                location = if (isMyStream) (activeProfile?.universityName?.ifBlank { "Kenya" } ?: "Kenya") else "Kenya",
                isMe = isMyStream
            )
        }
        val remainingDefaults = stories.filter { def -> mergedStreams.none { it.id == def.id } }
        streamStories + remainingDefaults
    }

    val initialIndex = if (combinedStories.isEmpty()) 0 else combinedStories.indexOfFirst { it.id.equals(initialStoryId, ignoreCase = true) }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { combinedStories.size }
    )
    var hasAlignedInitialStory by remember(initialStoryId) { mutableStateOf(false) }
    LaunchedEffect(combinedStories, initialStoryId) {
        if (!hasAlignedInitialStory && combinedStories.isNotEmpty()) {
            val targetIdx = combinedStories.indexOfFirst { it.id.equals(initialStoryId, ignoreCase = true) }
            if (targetIdx >= 0) {
                hasAlignedInitialStory = true
                if (pagerState.currentPage != targetIdx) {
                    pagerState.scrollToPage(targetIdx)
                }
            }
        }
    }
    var profileStory by remember { mutableStateOf<CampusLiveFeedStory?>(null) }

    val currentActiveStoryId = combinedStories.getOrNull(pagerState.currentPage)?.id
    DisposableEffect(currentActiveStoryId) {
        com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.activeVisibleStreamId =
            currentActiveStoryId
        onDispose {
            if (com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.activeVisibleStreamId == currentActiveStoryId) {
                com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.activeVisibleStreamId = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (combinedStories.isEmpty() && isInitialSyncInFlight) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Joining live broadcast…",
                    color = Color.White.copy(alpha = 0.8f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        } else if (combinedStories.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(HomescreenPurple)
                    .homescreenDotGrid()
                    .statusBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .accessibleTouchTarget()
                        .background(HomescreenInk.copy(alpha = 0.85f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = null,
                                tint = HomescreenInk.copy(alpha = 0.6f),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Text(
                        text = "No Live Broadcasts Right Now",
                        color = HomescreenInk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        modifier = Modifier.accessibleHeading()
                    )
                    Text(
                        text = "No students are currently broadcasting live on campus. Check back later or go live from the Hub!",
                        color = HomescreenInk.copy(alpha = 0.78f),
                        fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Button(
                        onClick = onNavigateBack,
                        modifier = Modifier.accessibleTouchTarget(minHeight = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = HomescreenInk
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Return to Hub", color = HomescreenInk, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val story = combinedStories[pageIndex]
                SingleLiveFeedPage(
                    story = story,
                    isCurrentPage = pagerState.currentPage == pageIndex,
                    activeProfile = activeProfile,
                    currentProfileName = activeProfileName,
                    liveStreamRepository = liveStreamRepository,
                    onClose = {
                        com.campus.network.core.ui.components.MoodCheckIn.request(
                            context,
                            com.campus.network.core.ui.components.MoodSource.LIVE_FEED
                        )
                        onNavigateBack()
                    },
                    onBroadcasterClick = { profileStory = story }
                )
            }
        }

        profileStory?.let { story ->
            StreamerProfileScreen(
                story = story,
                activeProfile = activeProfile,
                userServers = realServers,
                userStreams = realAllStreams,
                onBack = { profileStory = null }
            )
        }
    }
}

/**
 * Single Fullscreen Live Stream / Story View matching referenced UI.
 */
@Composable
private fun SingleLiveFeedPage(
    story: CampusLiveFeedStory,
    isCurrentPage: Boolean,
    activeProfile: com.campus.network.core.model.StudentProfile? = null,
    currentProfileName: String? = null,
    liveStreamRepository: com.campus.network.core.data.LiveStreamRepository? = null,
    onClose: () -> Unit,
    onBroadcasterClick: () -> Unit
) {
    val liveStreamRow by (
        liveStreamRepository?.getStreamById(story.id)?.collectAsState(initial = null)
            ?: remember { mutableStateOf<com.campus.network.core.model.LiveStream?>(null) }
        )
    val isCurrentlyLive = liveStreamRow?.isLive ?: story.isLive
    val liveViewerCount = (liveStreamRow?.viewerCount ?: story.viewerCount.toIntOrNull() ?: 1).coerceAtLeast(1).toString()
    val liveLikeCount = liveStreamRow?.likeCount ?: story.likeCount

    val persistedComments by (
        liveStreamRepository?.getCommentsForStream(story.id)?.collectAsState(initial = emptyList())
            ?: remember { mutableStateOf(emptyList()) }
        )
    val localGifComments = remember(story.id) { mutableStateListOf<LiveStoryComment>() }
    val comments = remember(persistedComments, localGifComments.size, story.initialComments) {
        val repoComments = persistedComments.map { c ->
            LiveStoryComment(
                id = c.id,
                userName = c.senderName.ifBlank { "Student" },
                userAvatarRes = 0,
                commentText = c.commentText,
                avatarUrl = c.senderAvatarUrl
            )
        }
        val extraGifs = localGifComments.filter { gif -> repoComments.none { it.id == gif.id } }
        if (repoComments.isEmpty() && extraGifs.isEmpty()) story.initialComments else repoComments + extraGifs
    }

    var commentText by remember { mutableStateOf("") }
    var isLiked by remember(story.id) { mutableStateOf(false) }
    var isEmojiDrawerOpen by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val commentListState = rememberLazyListState()
    val interactionSource = remember { MutableInteractionSource() }

    val mediaManager = remember { LiveStreamMediaRegistry.resolve() }
    val mediaState by (
        mediaManager?.state?.collectAsStateWithLifecycle()
            ?: remember { mutableStateOf(LiveMediaState()) }
        )
    var hasRemoteParticipant by remember(story.id) { mutableStateOf(false) }
    var hasRemoteVideo by remember(story.id) { mutableStateOf(false) }
    var hasIncrementedViewer by remember(story.id, isCurrentPage) { mutableStateOf(false) }

    BackHandler(enabled = isEmojiDrawerOpen) {
        isEmojiDrawerOpen = false
    }

    if (liveStreamRepository != null) {
        LaunchedEffect(story.id) {
            liveStreamRepository.syncRemoteCommentsForStream(story.id)
        }
    }

    LaunchedEffect(comments.size) {
        if (comments.isNotEmpty()) {
            runCatching { commentListState.animateScrollToItem(comments.size - 1) }
        }
    }

    LaunchedEffect(story.id, isCurrentPage, isCurrentlyLive, activeProfile?.stableUserId()) {
        if (!isCurrentPage || !isCurrentlyLive) {
            if (mediaState.streamId == story.id) {
                mediaManager?.leaveStream(story.id)
            }
            return@LaunchedEffect
        }
        val uid = activeProfile?.stableUserId().orEmpty()
        val uname = currentProfileName ?: activeProfile?.fullName.orEmpty()
        if (uid.isNotBlank()) {
            mediaManager?.joinAsViewer(
                streamId = story.id,
                localUserId = uid,
                displayName = uname.ifBlank { uid }
            )
        }
        if (liveStreamRepository != null && !hasIncrementedViewer) {
            hasIncrementedViewer = true
            liveStreamRepository.joinStreamAsViewer(story.id)
        }
    }

    DisposableEffect(story.id, isCurrentPage) {
        onDispose {
            if (isCurrentPage) {
                val joinedViewer = hasIncrementedViewer
                CoroutineScope(Dispatchers.IO + NonCancellable).launch {
                    if (joinedViewer) {
                        runCatching { liveStreamRepository?.leaveStreamAsViewer(story.id) }
                    }
                    runCatching { mediaManager?.leaveStream(story.id) }
                }
            }
        }
    }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release || interaction is FocusInteraction.Focus) {
                if (isEmojiDrawerOpen) {
                    isEmojiDrawerOpen = false
                }
            }
        }
    }

    // Floating heart particles
    val heartParticles = remember { mutableStateListOf<HeartParticle>() }

    fun spawnHeart() {
        isLiked = true
        if (liveStreamRepository != null) {
            coroutineScope.launch {
                liveStreamRepository.incrementLikes(story.id)
            }
        }
        val randomX = Random.nextFloat() * 80f - 40f
        val randomScale = 0.8f + Random.nextFloat() * 0.5f
        val heartColors = listOf(
            Color(0xFFFF512F),
            Color(0xFFDD2476),
            Color.White.copy(alpha = 0.9f),
            Color(0xFFFF8DA1)
        )
        val particle = HeartParticle(
            id = System.currentTimeMillis() + Random.nextLong(1000),
            startX = randomX,
            scale = randomScale,
            color = heartColors.random()
        )
        heartParticles.add(particle)
    }

    fun submitComment() {
        val trimmed = commentText.trim()
        if (trimmed.isNotEmpty()) {
            val authorName = currentProfileName
                ?: activeProfile?.fullName?.takeIf(String::isRealProfileDisplayName)
                .orEmpty()
            val authorId = activeProfile?.stableUserId().orEmpty()
            if (authorName.isBlank() || authorId.isBlank()) return
            val authorAvatar = activeProfile?.avatarUrl
            if (liveStreamRepository != null) {
                coroutineScope.launch {
                    val posted = runCatching {
                        liveStreamRepository.postComment(
                            streamId = story.id,
                            senderId = authorId,
                            senderAvatarRes = 0,
                            commentText = trimmed,
                            senderAvatarUrl = authorAvatar,
                            senderDisplayName = authorName
                        )
                    }.getOrNull()
                    if (posted == null || posted.syncStatus != "SYNCED") {
                        android.widget.Toast.makeText(
                            context,
                            "Could not post comment to the remote database. Please check your connection and try again.",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                localGifComments.add(
                    LiveStoryComment(
                        id = "user_${System.currentTimeMillis()}",
                        userName = authorName,
                        userAvatarRes = 0,
                        commentText = trimmed,
                        avatarUrl = authorAvatar
                    )
                )
            }
            commentText = ""
            focusManager.clearFocus()
            keyboardController?.hide()
            isEmojiDrawerOpen = false
        }
    }

    val networkState = rememberCampusNetworkState()
    val reducedMotion = rememberReducedMotionEnabled()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { spawnHeart() },
                    onTap = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        isEmojiDrawerOpen = false
                    }
                )
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Like live broadcast") {
                        spawnHeart()
                        true
                    }
                )
            }
    ) {
        // 1. Photographic fallback underneath real live WebRTC video
        val backdropModel = story.backdropImageUrl?.takeIf { it.isNotBlank() }
            ?: story.broadcasterAvatarUrl?.takeIf { story.backdropImageRes == 0 && it.isNotBlank() }
        if (backdropModel != null) {
            AsyncImage(
                model = backdropModel,
                contentDescription = story.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(story.backdropImageRes),
                contentDescription = story.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isCurrentPage && isCurrentlyLive && mediaState.streamId == story.id) {
            ViewerLiveVideoSurface(
                call = mediaState.activeCall,
                broadcasterUserId = story.broadcasterId,
                modifier = Modifier.fillMaxSize(),
                onRemoteVideoState = { hasPeer, hasVideo ->
                    hasRemoteParticipant = hasPeer
                    hasRemoteVideo = hasVideo
                }
            )
        }

        // 2. High-End Editorial Vignette Gradients (Top & Bottom)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.70f),
                            0.20f to Color.Black.copy(alpha = 0.25f),
                            0.45f to Color.Transparent,
                            0.70f to Color.Black.copy(alpha = 0.55f),
                            1.0f to Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // 2b. Real stream status / connecting / ended states
        val isConnectingVideo = isCurrentlyLive &&
            isCurrentPage &&
            mediaState.streamId == story.id &&
            mediaState.connectionState == LiveMediaConnectionState.CONNECTING
        AnimatedVisibility(
            visible = !networkState.isOnline || isConnectingVideo,
            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(200)),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(350)),
            modifier = Modifier.fillMaxSize()
        ) {
            StreamCogLoaderOverlay(
                message = if (!networkState.isOnline) {
                    "Waiting for network to resume stream..."
                } else {
                    "Connecting to live broadcast..."
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!isCurrentlyLive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Broadcast has ended",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = HomescreenInk
                        ),
                        shape = CircleShape
                    ) {
                        Text("Back to Live Room", color = HomescreenInk, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (isCurrentPage && mediaState.streamId == story.id && mediaState.connectionState == LiveMediaConnectionState.FAILED) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
                    .accessibleTouchTarget(minHeight = 48.dp)
                    .accessibleLiveRegion(assertive = true)
                    .clickable {
                        val uid = activeProfile?.stableUserId().orEmpty()
                        val uname = currentProfileName ?: activeProfile?.fullName.orEmpty()
                        if (uid.isNotBlank()) {
                            coroutineScope.launch {
                                mediaManager?.joinAsViewer(story.id, uid, uname.ifBlank { uid })
                            }
                        }
                    }
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                    }
            ) {
                Text(
                    text = "Video reconnecting · Tap to retry",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
        } else if (isCurrentPage && mediaState.streamId == story.id && mediaState.connectionState == LiveMediaConnectionState.LIVE && !hasRemoteVideo) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
                    .accessibleLiveRegion()
            ) {
                Text(
                    text = if (hasRemoteParticipant) "Host camera off · audio live" else "Waiting for host video…",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // 3. Floating Heart Particles Engine (Drifting up along the right edge)
        heartParticles.forEach { particle ->
            FloatingHeart(
                particle = particle,
                onFinished = { heartParticles.remove(particle) }
            )
        }

        val bottomInsetsModifier = if (isEmojiDrawerOpen) {
            Modifier.windowInsetsPadding(WindowInsets.ime)
        } else {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        }

        // 4. Screen Layout Stack
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // ==========================================
            // TOP BAR: Broadcaster Info & Live Badges (Matching Reference)
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Top Left: Broadcaster Avatar & Username (tap opens streamer profile)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(onClick = onBroadcasterClick)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Open profile for ${story.broadcasterName}, @${story.broadcasterHandle}"
                        }
                ) {
                    CampusStudentAvatar(
                        avatarUrl = story.broadcasterAvatarUrl,
                        fullName = story.broadcasterName,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, Color.White, CircleShape)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = story.broadcasterName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = "@${story.broadcasterHandle}",
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                }

                // Top Right: Viewers Pill, Gradient LIVE Pill & Close Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Viewer Count Pill (Translucent dark glass)
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = liveViewerCount,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    // Bright Gradient LIVE Pill (Matching reference image)
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFFF512F), Color(0xFFDD2476))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "LIVE",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            letterSpacing = 0.5.sp
                        )
                    }

                    // Close Button
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ==========================================
            // BOTTOM SECTION: Live Chat Overlay & Action Dock
            // ==========================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(bottomInsetsModifier)
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            ) {
                // Broadcast Title / Caption Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.15f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = story.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = story.description,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f),
                            lineHeight = 16.sp,
                            maxLines = 2
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Scrollable Live Comments Stream (Bottom Left matching reference image)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .heightIn(min = 60.dp, max = 150.dp)
                ) {
                    LazyColumn(
                        state = commentListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(comments, key = { it.id }) { comment ->
                            LiveCommentRow(comment = comment)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Interactive Bottom Dock: Glassmorphic Input + Send + Like
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Glassmorphic Input Field with integrated Emoji & GIF access
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Emoji / GIF Trigger Icon Button (matching Chat Screen behaviour)
                            IconButton(
                                onClick = {
                                    if (!isEmojiDrawerOpen) {
                                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                        imm?.hideSoftInputFromWindow(view.windowToken, 0)
                                        keyboardController?.hide()
                                        isEmojiDrawerOpen = true
                                    } else {
                                        isEmojiDrawerOpen = false
                                    }
                                },
                                modifier = Modifier.accessibleTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SentimentSatisfiedAlt,
                                    contentDescription = if (isEmojiDrawerOpen) "Close emojis and GIFs" else "Open emojis and GIFs",
                                    tint = if (isEmojiDrawerOpen) Color(0xFFFF512F) else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(23.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            BasicTextField(
                                value = commentText,
                                onValueChange = {
                                    commentText = it
                                    if (isEmojiDrawerOpen) {
                                        isEmojiDrawerOpen = false
                                    }
                                },
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                singleLine = true,
                                cursorBrush = SolidColor(Color.White),
                                interactionSource = interactionSource,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = { submitComment() }
                                ),
                                modifier = Modifier.weight(1f),
                                decorationBox = { innerTextField ->
                                    if (commentText.isEmpty()) {
                                        Text(
                                            text = "Add a Comment ...",
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 14.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                        }
                    }

                    // Send Action (Paper Plane icon)
                    IconButton(
                        onClick = { submitComment() },
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Comment",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Like / Heart Button (Persisted to database + floating hearts)
                    Surface(
                        onClick = { spawnHeart() },
                        shape = CircleShape,
                        color = if (isLiked) Color(0xFFDD2476).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.20f),
                        modifier = Modifier
                            .accessibleTouchTarget(minHeight = 48.dp)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Like live broadcast, $liveLikeCount likes"
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isLiked) Color(0xFFFF512F) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = liveLikeCount.toString(),
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // ==========================================
            // 5. Hybrid Emoji & GIF Drawer (Docks cleanly at bottom)
            // ==========================================
            AnimatedVisibility(
                visible = isEmojiDrawerOpen,
                enter = if (reducedMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                    color = Color.White,
                    shadowElevation = 8.dp
                ) {
                    HybridEmojiReactionDrawer(
                        onEmojiPicked = { emoji ->
                            commentText += emoji
                        },
                        onGifPicked = { gif ->
                            val authorName = currentProfileName
                                ?: activeProfile?.fullName?.takeIf(String::isRealProfileDisplayName)
                                .orEmpty()
                            if (authorName.isNotBlank()) {
                                val authorAvatar = activeProfile?.avatarUrl
                                localGifComments.add(
                                    LiveStoryComment(
                                        id = "user_${System.currentTimeMillis()}",
                                        userName = authorName,
                                        userAvatarRes = 0,
                                        commentText = "",
                                        gifUrl = gif.originalUrl,
                                        avatarUrl = authorAvatar
                                    )
                                )
                            }
                            isEmojiDrawerOpen = false
                            coroutineScope.launch {
                                delay(100)
                                if (comments.isNotEmpty()) {
                                    commentListState.animateScrollToItem(comments.size - 1)
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Single Comment Item matching the reference image:
 * Small circular avatar + Username in white bold + Comment text in white.
 */
@Composable
private fun LiveCommentRow(comment: LiveStoryComment) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        CampusStudentAvatar(
            avatarUrl = comment.avatarUrl,
            fullName = comment.userName,
            fontSize = 10.sp,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = comment.userName,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
            if (comment.commentText.isNotBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = comment.commentText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.95f),
                    lineHeight = 16.sp
                )
            }
            if (!comment.gifUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                AsyncImage(
                    model = comment.gifUrl,
                    contentDescription = "GIF Comment",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 120.dp, height = 80.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
    }
}

/**
 * Floating Heart Particle Animation:
 * Rises vertically along the bottom right and gently fades out.
 */
@Composable
private fun FloatingHeart(
    particle: HeartParticle,
    onFinished: () -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val progress = remember { Animatable(0f) }

    LaunchedEffect(particle.id, reducedMotion) {
        if (reducedMotion) {
            onFinished()
            return@LaunchedEffect
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2200, easing = LinearEasing)
        )
        onFinished()
    }

    val currentProgress = progress.value
    val yOffset = (-340 * currentProgress).dp
    val xWobble = (kotlin.math.sin(currentProgress * 6.28f * 1.5f) * 18f).dp
    val alpha = (1f - currentProgress).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 70.dp, end = 26.dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        Icon(
            imageVector = Icons.Default.Favorite,
            contentDescription = null,
            tint = particle.color.copy(alpha = alpha),
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = (particle.startX + xWobble.value).dp.roundToPx(),
                        y = yOffset.roundToPx()
                    )
                }
                .size((26 * particle.scale).dp)
        )
    }
}
