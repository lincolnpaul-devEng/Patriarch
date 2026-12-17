package com.campus.network.feature.hub.socialfeed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.campus.network.core.data.FeedMode
import com.campus.network.core.data.FeedPost
import com.campus.network.core.data.formatFeedRelativeTime
import com.campus.network.core.data.isSameCampusIdentity
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.components.CampusStudentAvatar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SocialFeedScreen(
    viewModel: SocialFeedViewModel,
    isActivePage: Boolean,
    onNavigateHome: () -> Unit = {},
    onNavigateToNotifications: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToDirectChat: (peerId: String, peerName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val palette = rememberSocialFeedPalette()
    val audioPlayer = rememberFeedAudioPlaybackController()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            audioPlayer.stop()
        }
    }

    LaunchedEffect(isActivePage, uiState.currentUserId) {
        if (isActivePage && uiState.currentUserId.isNotBlank() && uiState.allPosts.isEmpty() && !uiState.isLoading) {
            viewModel.refreshFeed(showSpinner = true)
        }
    }

    LaunchedEffect(uiState.scrollToTopTrigger) {
        if (uiState.scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0)
        }
    }

    LaunchedEffect(uiState.scrollToPostId, uiState.visiblePosts) {
        val targetId = uiState.scrollToPostId ?: return@LaunchedEffect
        val idx = uiState.visiblePosts.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
        }
        viewModel.consumeScrollToPost()
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Scrollable Feed Timeline (themed cards separated by 4.dp gaps over HomescreenBackground)
        when {
            uiState.isLoading && uiState.visiblePosts.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }

            uiState.errorMessage != null && uiState.visiblePosts.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            color = palette.onCanvasPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.accent,
                            modifier = Modifier.clickable { viewModel.refreshFeed(showSpinner = true) }
                        ) {
                            Text(
                                text = "Retry",
                                color = palette.onAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            uiState.visiblePosts.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (uiState.feedMode == FeedMode.FOLLOWING) {
                                "No posts from followed creators yet"
                            } else {
                                "Your campus feed is quiet"
                            },
                            color = palette.onCanvasPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.feedMode == FeedMode.FOLLOWING) {
                                "Follow classmates or switch back to For You."
                            } else {
                                "Tap + to share your first thought or photo with campus."
                            },
                            color = palette.onCanvasSecondary,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = palette.accent,
                            modifier = Modifier.clickable {
                                if (uiState.feedMode == FeedMode.FOLLOWING) {
                                    viewModel.selectFeedMode(FeedMode.FOR_YOU)
                                } else {
                                    viewModel.openNewPost()
                                }
                            }
                        ) {
                            Text(
                                text = if (uiState.feedMode == FeedMode.FOLLOWING) "Switch to For You" else "Create post",
                                color = palette.onAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 6.dp,
                        end = 6.dp,
                        top = 108.dp,
                        bottom = 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(uiState.visiblePosts, key = { it.id }) { post ->
                        FeedPostCard(
                            post = post,
                            palette = palette,
                            audioPlayer = audioPlayer,
                            isMine = isSameCampusIdentity(post.authorId, uiState.currentUserIdentityIds) ||
                                (uiState.currentUserId.isNotBlank() &&
                                    post.authorId.equals(uiState.currentUserId, ignoreCase = true)),
                            isHighlighted = uiState.highlightedPostId == post.id,
                            forceRepostHot = false,
                            onLikeClick = { viewModel.toggleLike(post) },
                            onCommentClick = { viewModel.openReplyComposer(post) },
                            onRepostClick = { viewModel.openRepostMenu(post) },
                            onUserClick = {
                                viewModel.openCreatorProfile(post.authorId, seedPost = post)
                            },
                            onCopyText = {
                                val textToCopy = post.body.ifBlank { post.authorName }
                                clipboard.setText(AnnotatedString(textToCopy))
                                viewModel.showToast("Copied post text")
                            },
                            onDeletePost = { viewModel.deletePost(post) },
                            onReportPost = { viewModel.showToast("Post reported") }
                        )
                    }
                }
            }
        }

        // 2. Frosted Translucent Header Overlay ("For You" + chevron, bell, self avatar)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 6.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                .background(
                    Brush.verticalGradient(
                        0.0f to palette.headerBackdrop.copy(alpha = 0.94f),
                        0.45f to palette.headerBackdrop.copy(alpha = 0.72f),
                        0.82f to palette.headerBackdrop.copy(alpha = 0.30f),
                        1.0f to palette.headerBackdrop.copy(alpha = 0.0f)
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 11.dp, end = 9.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { viewModel.toggleFeedModeMenu() }
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = uiState.feedMode.label,
                            fontSize = 33.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp,
                            color = palette.onCanvasPrimary,
                            modifier = Modifier.accessibleHeading()
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(27.dp)
                                .clip(CircleShape)
                                .background(palette.canvasButtonBg),
                            contentAlignment = Alignment.Center
                        ) {
                            FeedChevronDownIcon(
                                color = palette.onCanvasButton,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = uiState.isFeedModeMenuOpen,
                        onDismissRequest = { viewModel.dismissFeedModeMenu() },
                        containerColor = palette.cardBg
                    ) {
                        FeedMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = mode.label,
                                        color = if (uiState.feedMode == mode) palette.accent else palette.cardTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    )
                                },
                                onClick = { viewModel.selectFeedMode(mode) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Bell Circle
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.canvasButtonBg)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Notifications"
                        }
                        .clickable { onNavigateToNotifications() },
                    contentAlignment = Alignment.Center
                ) {
                    FeedBellIcon(
                        color = palette.onCanvasButton,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Current User Profile Avatar Circle
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.avatarPlaceholderBg)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Open my profile"
                        }
                        .clickable { onNavigateToProfile() },
                    contentAlignment = Alignment.Center
                ) {
                    CampusStudentAvatar(
                        avatarUrl = uiState.currentUserAvatarUrl,
                        fullName = uiState.currentUserName,
                        modifier = Modifier.fillMaxSize(),
                        backgroundColor = palette.avatarPlaceholderBg,
                        initialsColor = palette.avatarPlaceholderText,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // 3. Floating Circular Bottom Controls (Accent Home, Search, Plus)
        AnimatedVisibility(
            visible = !uiState.hasActiveOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 10.dp, end = 10.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Back to Home"
                        }
                        .clickable { onNavigateHome() },
                    contentAlignment = Alignment.Center
                ) {
                    FeedHomeIcon(
                        color = palette.onAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(5.dp))

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(palette.canvasButtonBg)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Search feed"
                        }
                        .clickable { viewModel.openSearch() },
                    contentAlignment = Alignment.Center
                ) {
                    FeedSearchIcon(
                        color = palette.onCanvasButton,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(palette.canvasButtonBg)
                        .semantics {
                            role = Role.Button
                            contentDescription = "New post"
                        }
                        .clickable { viewModel.openNewPost() },
                    contentAlignment = Alignment.Center
                ) {
                    FeedPlusIcon(
                        color = palette.onCanvasButton,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // 4. All 5 Interactive Overlays
        SocialFeedOverlaysHost(
            uiState = uiState,
            palette = palette,
            audioPlayer = audioPlayer,
            viewModel = viewModel,
            onNavigateToProfile = onNavigateToProfile,
            onMessageCreator = { creator ->
                viewModel.closeCreatorProfile()
                val isSelfCreator = isSameCampusIdentity(creator.userId, uiState.currentUserIdentityIds) ||
                    (uiState.currentUserId.isNotBlank() &&
                        creator.userId.equals(uiState.currentUserId, ignoreCase = true))
                if (!isSelfCreator) {
                    onNavigateToDirectChat(creator.userId, creator.displayName)
                }
            }
        )

        // 5. Floating Toast Pill
        AnimatedVisibility(
            visible = !uiState.toastMessage.isNullOrBlank(),
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 94.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.toastBg,
                shadowElevation = 10.dp
            ) {
                Text(
                    text = uiState.toastMessage.orEmpty(),
                    color = palette.onToast,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
internal fun FeedPostCard(
    post: FeedPost,
    palette: SocialFeedPalette,
    audioPlayer: FeedAudioPlaybackController,
    isMine: Boolean,
    isHighlighted: Boolean,
    forceRepostHot: Boolean,
    onLikeClick: () -> Unit,
    onCommentClick: () -> Unit,
    onRepostClick: () -> Unit,
    onUserClick: () -> Unit,
    onCopyText: () -> Unit,
    onDeletePost: () -> Unit,
    onReportPost: () -> Unit,
    modifier: Modifier = Modifier
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var likePopActive by remember { mutableStateOf(false) }

    LaunchedEffect(likePopActive) {
        if (likePopActive) {
            delay(320L)
            likePopActive = false
        }
    }

    val heartScale by animateFloatAsState(
        targetValue = if (likePopActive) 1.35f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "HeartPopScale"
    )

    val cardBorder = if (isHighlighted) {
        BorderStroke(2.dp, palette.accent)
    } else {
        BorderStroke(0.5.dp, palette.cardBorder)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardBg,
        border = cardBorder,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.5.dp, vertical = 12.dp)
        ) {
            // Header Row: 40dp Avatar + Author Name + Relative Timestamp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !forceRepostHot) { onUserClick() }
            ) {
                CampusStudentAvatar(
                    avatarUrl = post.authorAvatarUrl,
                    fullName = post.authorName,
                    modifier = Modifier.size(40.dp),
                    backgroundColor = palette.avatarPlaceholderBg,
                    initialsColor = palette.avatarPlaceholderText,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = post.authorName.ifBlank { post.authorHandle },
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.2).sp,
                        color = palette.cardTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatFeedRelativeTime(post.createdAtEpochMs),
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.cardTextMuted
                    )
                }
            }

            if (post.body.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = post.body,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = palette.cardTextPrimary,
                    letterSpacing = (-0.08).sp
                )
            }

            if (!post.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(11.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.mediaPlaceholderBg)
                ) {
                    SubcomposeAsyncImage(
                        model = post.imageUrl,
                        contentDescription = "Post photo by ${post.authorName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (!post.gifUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.mediaPlaceholderBg)
                ) {
                    SubcomposeAsyncImage(
                        model = post.gifUrl,
                        contentDescription = "GIF posted by ${post.authorName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.mediaDismissScrim,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "GIF",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onMediaDismiss,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (!post.audioUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                FeedAudioPlayerCard(
                    audioKey = "post_${post.id}",
                    audioUrl = post.audioUrl.orEmpty(),
                    durationSec = post.audioDurationSec,
                    label = post.musicTag,
                    controller = audioPlayer,
                    palette = palette
                )
            }

            if (!post.musicTag.isNullOrBlank() && post.audioUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.pillBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = palette.onPill,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = post.musicTag.orEmpty(),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.onPill,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!post.quotedBody.isNullOrBlank() || !post.quotedImageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.pillBg,
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        if (!post.quotedAuthorName.isNullOrBlank()) {
                            Text(
                                text = post.quotedAuthorName.orEmpty(),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.cardTextPrimary
                            )
                        }
                        if (!post.quotedBody.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = post.quotedBody.orEmpty(),
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                color = palette.cardTextSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!post.quotedImageUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            SubcomposeAsyncImage(
                                model = post.quotedImageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(130.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Action Pills Row (Heart, Comment, Repost, More)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Like Pill
                FeedActionPill(
                    isActive = post.isLikedByMe,
                    count = post.likeCount,
                    palette = palette,
                    onClick = {
                        likePopActive = true
                        onLikeClick()
                    },
                    icon = { contentColor ->
                        FeedHeartIcon(
                            color = contentColor,
                            modifier = Modifier
                                .size(17.dp)
                                .scale(heartScale)
                        )
                    }
                )

                // Comment Pill
                FeedActionPill(
                    isActive = false,
                    count = post.replyCount,
                    palette = palette,
                    onClick = onCommentClick,
                    icon = { contentColor ->
                        FeedCommentIcon(
                            color = contentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                )

                // Repost Pill
                FeedActionPill(
                    isActive = post.isRepostedByMe || forceRepostHot,
                    count = post.repostCount,
                    palette = palette,
                    onClick = onRepostClick,
                    icon = { contentColor ->
                        FeedRepostArrowIcon(
                            color = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )

                Spacer(modifier = Modifier.weight(1f))

                // More ("•••") Pill
                Box {
                    Box(
                        modifier = Modifier
                            .width(31.dp)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(palette.pillBg)
                            .semantics {
                                role = Role.Button
                                contentDescription = "More post options"
                            }
                            .clickable(enabled = !forceRepostHot) { moreMenuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        FeedThreeDotsIcon(
                            color = palette.onPill,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                        containerColor = palette.cardBg
                    ) {
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = palette.cardTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = { Text("Copy text", color = palette.cardTextPrimary) },
                            onClick = {
                                moreMenuExpanded = false
                                onCopyText()
                            }
                        )
                        if (isMine) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = palette.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = { Text("Delete post", color = palette.error) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onDeletePost()
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = null,
                                        tint = palette.cardTextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                text = { Text("Report post", color = palette.cardTextPrimary) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onReportPost()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedActionPill(
    isActive: Boolean,
    count: Int,
    palette: SocialFeedPalette,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val bg = if (isActive) palette.accent else palette.pillBg
    val contentColor = if (isActive) palette.onAccent else palette.onPill
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (count > 0) 10.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon(contentColor)
        if (count > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = count.toString(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

/* ============================================================================
 * Custom Vector Icons matching the exact SVG paths from the reference mockup
 * ============================================================================ */

@Composable
internal fun FeedHeartIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(12f * sx, 21.2f * sy)
            cubicTo(5.2f * sx, 15.6f * sy, 2f * sx, 12.4f * sy, 2f * sx, 8.6f * sy)
            cubicTo(2f * sx, 5.7f * sy, 4.2f * sx, 3.5f * sx, 7f * sx, 3.5f * sy)
            cubicTo(8.9f * sx, 3.5f * sy, 10.6f * sx, 4.5f * sy, 12f * sx, 6.4f * sy)
            cubicTo(13.4f * sx, 4.5f * sy, 15.1f * sx, 3.5f * sy, 17f * sx, 3.5f * sy)
            cubicTo(19.8f * sx, 3.5f * sy, 22f * sx, 5.7f * sy, 22f * sx, 8.6f * sy)
            cubicTo(22f * sx, 12.4f * sy, 18.8f * sx, 15.6f * sy, 12f * sx, 21.2f * sy)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
internal fun FeedCommentIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(5.5f * sx, 3f * sy)
            lineTo(18.5f * sx, 3f * sy)
            cubicTo(20.43f * sx, 3f * sy, 22f * sx, 4.57f * sy, 22f * sx, 6.5f * sy)
            lineTo(22f * sx, 14.5f * sy)
            cubicTo(22f * sx, 16.43f * sy, 20.43f * sx, 18f * sy, 18.5f * sx, 18f * sy)
            lineTo(12f * sx, 18f * sy)
            lineTo(6.8f * sx, 21.8f * sy)
            cubicTo(6.1f * sx, 22.3f * sy, 5.5f * sx, 21.8f * sy, 5.5f * sx, 21.0f * sy)
            lineTo(5.5f * sx, 18f * sy)
            cubicTo(3.57f * sx, 18f * sy, 2f * sx, 16.43f * sy, 2f * sx, 14.5f * sy)
            lineTo(2f * sx, 6.5f * sy)
            cubicTo(2f * sx, 4.57f * sy, 3.57f * sx, 3f * sy, 5.5f * sx, 3f * sy)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
internal fun FeedRepostArrowIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(14.2f * sx, 3.4f * sy)
            lineTo(21.4f * sx, 9.5f * sy)
            lineTo(14.2f * sx, 15.6f * sy)
            lineTo(14.2f * sx, 11.7f * sy)
            cubicTo(8.5f * sx, 11.7f * sy, 4.8f * sx, 14.2f * sy, 3f * sx, 19.3f * sy)
            cubicTo(2.4f * sx, 20.4f * sy, 1.5f * sx, 20f * sy, 1.5f * sx, 19.0f * sy)
            cubicTo(2f * sx, 11.3f * sy, 6.5f * sx, 7.5f * sy, 14.2f * sx, 7.1f * sy)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
internal fun FeedThreeDotsIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.092f
        val cy = size.height / 2f
        drawCircle(color = color, radius = r, center = Offset(size.width * 0.20f, cy))
        drawCircle(color = color, radius = r, center = Offset(size.width * 0.50f, cy))
        drawCircle(color = color, radius = r, center = Offset(size.width * 0.80f, cy))
    }
}

@Composable
internal fun FeedHomeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(12f * sx, 2.8f * sy)
            lineTo(21.4f * sx, 11.1f * sy)
            cubicTo(22f * sx, 11.6f * sy, 21.6f * sx, 12.6f * sy, 20.8f * sx, 12.6f * sy)
            lineTo(19f * sx, 12.6f * sy)
            lineTo(19f * sx, 20.1f * sy)
            cubicTo(19f * sx, 20.8f * sy, 18.4f * sx, 21.3f * sy, 17.8f * sx, 21.3f * sy)
            lineTo(14.5f * sx, 21.3f * sy)
            lineTo(14.5f * sx, 15.8f * sy)
            lineTo(9.5f * sx, 15.8f * sy)
            lineTo(9.5f * sx, 21.3f * sy)
            lineTo(6.2f * sx, 21.3f * sy)
            cubicTo(5.5f * sx, 21.3f * sy, 5f * sx, 20.8f * sy, 5f * sx, 20.1f * sy)
            lineTo(5f * sx, 12.6f * sy)
            lineTo(3.2f * sx, 12.6f * sy)
            cubicTo(2.4f * sx, 12.6f * sy, 2f * sx, 11.6f * sy, 2.6f * sx, 11.1f * sy)
            close()
        }
        drawPath(p, color = color)
    }
}

@Composable
internal fun FeedSearchIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = size.minDimension * 0.095f, cap = StrokeCap.Round)
        val cx = size.width * 0.44f
        val cy = size.height * 0.44f
        val radius = size.minDimension * 0.27f
        drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = stroke)
        drawLine(
            color = color,
            start = Offset(size.width * 0.65f, size.height * 0.65f),
            end = Offset(size.width * 0.88f, size.height * 0.88f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun FeedPlusIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.minDimension * 0.09f
        val cX = size.width / 2f
        val cY = size.height / 2f
        drawLine(
            color = color,
            start = Offset(cX, size.height * 0.17f),
            end = Offset(cX, size.height * 0.83f),
            strokeWidth = w,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.17f, cY),
            end = Offset(size.width * 0.83f, cY),
            strokeWidth = w,
            cap = StrokeCap.Round
        )
    }
}

@Composable
internal fun FeedChevronDownIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(5f * sx, 9f * sy)
            lineTo(12f * sx, 16f * sy)
            lineTo(19f * sx, 9f * sy)
        }
        drawPath(
            path = p,
            color = color,
            style = Stroke(
                width = size.minDimension * 0.15f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
internal fun FeedBellIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val p = Path().apply {
            moveTo(12f * sx, 2.5f * sy)
            cubicTo(8.4f * sx, 2.5f * sy, 5.5f * sx, 5.4f * sy, 5.5f * sx, 9f * sy)
            lineTo(5.5f * sx, 12.2f * sy)
            lineTo(3.5f * sx, 15.5f * sy)
            cubicTo(2.7f * sx, 16.5f * sy, 3.3f * sx, 17.7f * sy, 4.4f * sx, 17.7f * sy)
            lineTo(19.6f * sx, 17.7f * sy)
            cubicTo(20.7f * sx, 17.7f * sy, 21.3f * sx, 16.5f * sy, 20.5f * sx, 15.5f * sy)
            lineTo(18.5f * sx, 12.2f * sy)
            lineTo(18.5f * sx, 9f * sy)
            cubicTo(18.5f * sx, 5.4f * sy, 15.6f * sx, 2.5f * sy, 12f * sx, 2.5f * sy)
            close()
        }
        drawPath(p, color = color)
        drawCircle(color = color, radius = 2.2f * sx, center = Offset(12f * sx, 19.8f * sy))
    }
}
