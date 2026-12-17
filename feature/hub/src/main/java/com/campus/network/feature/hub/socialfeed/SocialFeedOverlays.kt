package com.campus.network.feature.hub.socialfeed

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.campus.network.core.data.FeedAudience
import com.campus.network.core.data.FeedCreatorProfileSummary
import com.campus.network.core.data.FeedCreatorViewRole
import com.campus.network.core.data.FeedMode
import com.campus.network.core.data.FeedPost
import com.campus.network.core.data.FeedReply
import com.campus.network.core.data.filterFeedPosts
import com.campus.network.core.data.formatFeedRelativeTime
import com.campus.network.core.data.hasFeedComposerContent
import com.campus.network.core.data.isSameCampusIdentity
import com.campus.network.core.data.resolveFeedCreatorViewRole
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.components.EmojiDrawerTab
import com.campus.network.core.ui.components.HomescreenBackground
import com.campus.network.core.ui.components.HybridEmojiReactionDrawer

private enum class FeedComposerTray {
    NONE,
    EMOJI,
    GIF,
    AUDIO
}

@Composable
internal fun SocialFeedOverlaysHost(
    uiState: SocialFeedUiState,
    palette: SocialFeedPalette,
    audioPlayer: FeedAudioPlaybackController,
    viewModel: SocialFeedViewModel,
    onNavigateToProfile: () -> Unit,
    onMessageCreator: (FeedCreatorProfileSummary) -> Unit
) {
    val context = LocalContext.current

    // 1. Repost / Quote / Share Spotlight Scrim Menu
    AnimatedVisibility(
        visible = uiState.repostMenuPost != null,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(220))
    ) {
        val post = uiState.repostMenuPost
        if (post != null) {
            BackHandler { viewModel.closeRepostMenu() }
            RepostSpotlightMenuOverlay(
                post = post,
                palette = palette,
                audioPlayer = audioPlayer,
                currentUserAvatarUrl = uiState.currentUserAvatarUrl,
                currentUserName = uiState.currentUserName,
                onDismiss = { viewModel.closeRepostMenu() },
                onRepost = { viewModel.confirmRepost(post) },
                onQuote = { viewModel.openQuoteComposer(post) },
                onShareVia = {
                    viewModel.closeRepostMenu()
                    val shareText = buildString {
                        append("${post.authorName.ifBlank { "@${post.authorHandle}" }} on Campus Feed")
                        if (post.body.isNotBlank()) {
                            append(":\n\n")
                            append(post.body)
                        }
                    }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share post via"))
                }
            )
        }
    }

    // 2. Reply / Quote Composer Sheet
    AnimatedVisibility(
        visible = uiState.composerTarget != null,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(200))
    ) {
        val target = uiState.composerTarget
        if (target != null) {
            BackHandler { viewModel.closeComposer() }
            ReplyOrQuoteComposerOverlay(
                target = target,
                palette = palette,
                audioPlayer = audioPlayer,
                replies = uiState.composerReplies,
                isRepliesLoading = uiState.isRepliesLoading,
                isSubmitting = uiState.isSubmitting,
                currentUserAvatarUrl = uiState.currentUserAvatarUrl,
                currentUserName = uiState.currentUserName,
                onDismiss = { viewModel.closeComposer() },
                onSubmit = { body, imageUri, gifUrl, audioUri, audioDurationSec, musicTag ->
                    viewModel.submitReplyOrQuote(
                        text = body,
                        imageUri = imageUri,
                        gifUrl = gifUrl,
                        audioUri = audioUri,
                        audioDurationSec = audioDurationSec,
                        musicTag = musicTag
                    )
                }
            )
        }
    }

    // 3. New Post Sheet
    AnimatedVisibility(
        visible = uiState.isNewPostOpen,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(200))
    ) {
        BackHandler { viewModel.closeNewPost() }
        NewPostComposerOverlay(
            palette = palette,
            audioPlayer = audioPlayer,
            isSubmitting = uiState.isSubmitting,
            currentUserAvatarUrl = uiState.currentUserAvatarUrl,
            currentUserName = uiState.currentUserName,
            onDismiss = { viewModel.closeNewPost() },
            onSubmit = { body, imageUri, gifUrl, audioUri, audioDurationSec, musicTag, audience ->
                viewModel.submitNewPost(
                    text = body,
                    imageUri = imageUri,
                    gifUrl = gifUrl,
                    audioUri = audioUri,
                    audioDurationSec = audioDurationSec,
                    musicTag = musicTag,
                    audience = audience
                )
            }
        )
    }

    // 4. Full-Screen Search Overlay
    AnimatedVisibility(
        visible = uiState.isSearchOpen,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(200))
    ) {
        BackHandler { viewModel.closeSearch() }
        FeedSearchOverlay(
            uiState = uiState,
            palette = palette,
            onDismiss = { viewModel.closeSearch() },
            onQueryChange = { viewModel.updateSearchQuery(it) },
            onChipClick = { query ->
                viewModel.updateSearchQuery(query)
                viewModel.rememberSearchQuery(query)
            },
            onCreatorClick = { userId ->
                viewModel.rememberSearchQuery(userId)
                val seed = uiState.allPosts.firstOrNull { it.authorId.equals(userId, ignoreCase = true) }
                viewModel.openCreatorProfile(userId, seedPost = seed)
            },
            onPostClick = { post -> viewModel.jumpToPost(post.id) }
        )
    }

    // 5. Creator Profile Overlay
    AnimatedVisibility(
        visible = uiState.activeCreatorProfile != null,
        enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)),
        exit = fadeOut(tween(200))
    ) {
        val creator = uiState.activeCreatorProfile
        if (creator != null) {
            BackHandler { viewModel.closeCreatorProfile() }
            val viewRole = resolveFeedCreatorViewRole(
                targetUserId = creator.userId,
                selfIdentityIds = uiState.currentUserIdentityIds + uiState.currentUserId,
                isFollowedByMe = creator.isFollowedByMe
            )
            val creatorPosts = remember(uiState.allPosts, creator.userId, viewRole, uiState.currentUserIdentityIds) {
                if (viewRole == FeedCreatorViewRole.OWNER) {
                    uiState.allPosts.filter {
                        isSameCampusIdentity(it.authorId, uiState.currentUserIdentityIds) ||
                            (uiState.currentUserId.isNotBlank() && it.authorId.equals(uiState.currentUserId, ignoreCase = true))
                    }
                } else {
                    uiState.allPosts.filter { it.authorId.equals(creator.userId, ignoreCase = true) }
                }
            }
            FeedCreatorProfileOverlay(
                creator = creator,
                palette = palette,
                creatorPosts = creatorPosts,
                isLoading = uiState.isCreatorProfileLoading,
                viewRole = viewRole,
                onDismiss = { viewModel.closeCreatorProfile() },
                onFollowToggle = {
                    if (viewRole != FeedCreatorViewRole.OWNER) {
                        viewModel.toggleFollowCreator(creator.userId)
                    }
                },
                onMessageClick = {
                    if (viewRole != FeedCreatorViewRole.OWNER) {
                        onMessageCreator(creator)
                    }
                },
                onEditProfileClick = {
                    viewModel.closeCreatorProfile()
                    onNavigateToProfile()
                },
                onNewPostClick = {
                    viewModel.closeCreatorProfile()
                    viewModel.openNewPost()
                },
                onShareProfileClick = {
                    val shareText = "Check out ${creator.displayName.ifBlank { "@${creator.handle}" }} (@${creator.handle}) on Campus Feed — https://campus.club/@${creator.handle}"
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share profile"))
                },
                onCopyProfileLinkClick = { viewModel.showToast("Profile link copied") },
                onDeletePost = { post -> viewModel.deletePost(post) },
                onJumpToPost = { postId -> viewModel.jumpToPost(postId) }
            )
        }
    }
}

@Composable
private fun RepostSpotlightMenuOverlay(
    post: FeedPost,
    palette: SocialFeedPalette,
    audioPlayer: FeedAudioPlaybackController,
    currentUserAvatarUrl: String?,
    currentUserName: String,
    onDismiss: () -> Unit,
    onRepost: () -> Unit,
    onQuote: () -> Unit,
    onShareVia: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.spotlightScrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            // Top bar: Close circle + dimmed self avatar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.5.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.spotlightControlBg)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Close repost menu"
                        }
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = palette.spotlightControlIcon,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .alpha(0.45f)
                        .clip(CircleShape)
                        .background(palette.avatarPlaceholderBg)
                ) {
                    CampusStudentAvatar(
                        avatarUrl = currentUserAvatarUrl,
                        fullName = currentUserName,
                        modifier = Modifier.fillMaxSize(),
                        backgroundColor = palette.avatarPlaceholderBg,
                        initialsColor = palette.avatarPlaceholderText,
                        fontSize = 14.sp
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Spotlighted Post Card with highlighted accent repost pill
            FeedPostCard(
                post = post,
                palette = palette,
                audioPlayer = audioPlayer,
                isMine = false,
                isHighlighted = false,
                forceRepostHot = true,
                onLikeClick = {},
                onCommentClick = {},
                onRepostClick = {},
                onUserClick = {},
                onCopyText = {},
                onDeletePost = {},
                onReportPost = {}
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Large bold menu actions ("Repost", "Quote", "Share via")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SpotlightActionRow(
                    label = if (post.isRepostedByMe) "Undo repost" else "Repost",
                    textColor = palette.onSpotlight,
                    icon = {
                        FeedRepostArrowIcon(
                            color = palette.onSpotlight,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    onClick = onRepost
                )
                SpotlightActionRow(
                    label = "Quote",
                    textColor = palette.onSpotlight,
                    icon = {
                        FeedPlusIcon(
                            color = palette.onSpotlight,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    onClick = onQuote
                )
                SpotlightActionRow(
                    label = "Share via",
                    textColor = palette.onSpotlight,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = palette.onSpotlight,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    onClick = onShareVia
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun SpotlightActionRow(
    label: String,
    textColor: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 32.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.75).sp,
            color = textColor
        )
    }
}

@Composable
private fun ReplyOrQuoteComposerOverlay(
    target: FeedComposerTarget,
    palette: SocialFeedPalette,
    audioPlayer: FeedAudioPlaybackController,
    replies: List<FeedReply>,
    isRepliesLoading: Boolean,
    isSubmitting: Boolean,
    currentUserAvatarUrl: String?,
    currentUserName: String,
    onDismiss: () -> Unit,
    onSubmit: (
        body: String,
        imageUri: Uri?,
        gifUrl: String?,
        audioUri: Uri?,
        audioDurationSec: Int?,
        musicTag: String?
    ) -> Unit
) {
    var text by remember(target.post.id, target.kind) { mutableStateOf("") }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedGifUrl by remember { mutableStateOf<String?>(null) }
    var selectedAudio by remember { mutableStateOf<FeedPendingAudio?>(null) }
    var selectedMusicTag by remember { mutableStateOf<String?>(null) }
    var activeTray by remember { mutableStateOf(FeedComposerTray.NONE) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedImageUri = uri
    }

    val isReady = hasFeedComposerContent(
        body = text,
        hasImage = pickedImageUri != null,
        gifUrl = selectedGifUrl,
        hasAudio = selectedAudio != null
    ) && !isSubmitting
    val targetUserLabel = target.post.authorName.ifBlank { target.post.authorHandle }

    fun submitCurrent() {
        activeTray = FeedComposerTray.NONE
        onSubmit(
            text,
            pickedImageUri,
            selectedGifUrl,
            selectedAudio?.uri,
            selectedAudio?.durationSec,
            selectedAudio?.label ?: selectedMusicTag
        )
    }

    HomescreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // Top preview peek of quoted/replied post + Close & Reply buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                    .background(palette.cardBg)
            ) {
                if (!target.post.imageUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = target.post.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            text = target.post.body,
                            color = palette.cardTextPrimary,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Frosted gradient fade overlay over preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(
                            Brush.verticalGradient(
                                0.0f to palette.headerBackdrop.copy(alpha = 0.72f),
                                0.45f to palette.headerBackdrop.copy(alpha = 0.48f),
                                0.75f to palette.cardBg.copy(alpha = 0.25f),
                                1.0f to palette.cardBg.copy(alpha = 0.96f)
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.canvasButtonBg)
                            .clickable {
                                audioPlayer.stop()
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close composer",
                            tint = palette.onCanvasButton,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isReady) palette.accent else palette.onCanvasPrimary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .height(40.dp)
                            .clickable(enabled = isReady) { submitCurrent() }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = palette.onAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = if (target.kind == FeedComposerKind.REPLY) "Reply" else "Quote",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isReady) palette.onAccent else palette.onCanvasPrimary.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }

            // Thread connector line + "replying to user" / "quoting user"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 37.dp, end = 16.dp)
                    .height(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .height(25.dp)
                        .background(palette.onCanvasPrimary.copy(alpha = 0.7f))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = palette.onCanvasSecondary)) {
                            append(if (target.kind == FeedComposerKind.REPLY) "replying to " else "quoting ")
                        }
                        withStyle(SpanStyle(color = palette.onCanvasPrimary, fontWeight = FontWeight.Medium)) {
                            append(targetUserLabel)
                        }
                    },
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Themed Composer Sheet (25dp top rounded corners)
            Surface(
                shape = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp),
                color = palette.cardBg,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 15.5.dp, vertical = 15.5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CampusStudentAvatar(
                            avatarUrl = currentUserAvatarUrl,
                            fullName = currentUserName,
                            modifier = Modifier.size(40.dp),
                            backgroundColor = palette.avatarPlaceholderBg,
                            initialsColor = palette.avatarPlaceholderText,
                            fontSize = 14.sp
                        )
                        if (!selectedMusicTag.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = palette.pillBg,
                                modifier = Modifier.clickable { selectedMusicTag = null }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.MusicNote, null, tint = palette.onPill, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(selectedMusicTag.orEmpty(), fontSize = 12.sp, color = palette.onPill)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            BasicTextField(
                                value = text,
                                onValueChange = { if (it.length <= 280) text = it },
                                textStyle = TextStyle(
                                    color = palette.cardTextPrimary,
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                decorationBox = { inner ->
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (text.isEmpty()) {
                                            Text(
                                                text = "Add a comment with emojis, GIFs, or audio",
                                                color = palette.cardTextMuted,
                                                fontSize = 16.sp
                                            )
                                        }
                                        inner()
                                    }
                                }
                            )

                            FeedComposerAttachmentPreviews(
                                pickedImageUri = pickedImageUri,
                                selectedGifUrl = selectedGifUrl,
                                selectedAudio = selectedAudio,
                                audioPlayer = audioPlayer,
                                palette = palette,
                                onRemoveImage = { pickedImageUri = null },
                                onRemoveGif = { selectedGifUrl = null },
                                onRemoveAudio = {
                                    audioPlayer.stop()
                                    selectedAudio = null
                                }
                            )

                            if (target.kind == FeedComposerKind.REPLY && (replies.isNotEmpty() || isRepliesLoading)) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Replies (${replies.size})",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.cardTextMuted
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                if (isRepliesLoading) {
                                    CircularProgressIndicator(
                                        color = palette.accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(replies, key = { it.id }) { reply ->
                                            Row(verticalAlignment = Alignment.Top) {
                                                CampusStudentAvatar(
                                                    avatarUrl = reply.authorAvatarUrl,
                                                    fullName = reply.authorName,
                                                    modifier = Modifier.size(28.dp),
                                                    backgroundColor = palette.pillBg,
                                                    initialsColor = palette.onPill,
                                                    fontSize = 11.sp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = reply.authorName.ifBlank { "Student" },
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = palette.cardTextPrimary
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = formatFeedRelativeTime(reply.createdAtEpochMs),
                                                            fontSize = 11.5.sp,
                                                            color = palette.cardTextMuted
                                                        )
                                                    }
                                                    if (reply.body.isNotBlank()) {
                                                        Text(
                                                            text = reply.body,
                                                            fontSize = 14.sp,
                                                            color = palette.cardTextSecondary
                                                        )
                                                    }
                                                    if (!reply.imageUrl.isNullOrBlank()) {
                                                        SubcomposeAsyncImage(
                                                            model = reply.imageUrl,
                                                            contentDescription = "Reply photo",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 100.dp, max = 180.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                        )
                                                    }
                                                    if (!reply.gifUrl.isNullOrBlank()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .heightIn(min = 100.dp, max = 180.dp)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(palette.mediaPlaceholderBg)
                                                        ) {
                                                            SubcomposeAsyncImage(
                                                                model = reply.gifUrl,
                                                                contentDescription = "Reply GIF",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = palette.mediaDismissScrim,
                                                                modifier = Modifier
                                                                    .align(Alignment.BottomStart)
                                                                    .padding(6.dp)
                                                            ) {
                                                                Text(
                                                                    text = "GIF",
                                                                    fontSize = 9.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = palette.onMediaDismiss,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    if (!reply.audioUrl.isNullOrBlank()) {
                                                        FeedAudioPlayerCard(
                                                            audioKey = "reply_${reply.id}",
                                                            audioUrl = reply.audioUrl.orEmpty(),
                                                            durationSec = reply.audioDurationSec,
                                                            label = "Voice comment",
                                                            controller = audioPlayer,
                                                            palette = palette,
                                                            compact = true
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ComposerToolbarRow(
                        charCount = text.length,
                        palette = palette,
                        activeTray = activeTray,
                        hasGif = !selectedGifUrl.isNullOrBlank(),
                        hasAudio = selectedAudio != null,
                        onPickPhoto = {
                            activeTray = FeedComposerTray.NONE
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onToggleAudio = {
                            activeTray = if (activeTray == FeedComposerTray.AUDIO) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.AUDIO
                            }
                        },
                        onToggleGif = {
                            activeTray = if (activeTray == FeedComposerTray.GIF) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.GIF
                            }
                        },
                        onToggleEmoji = {
                            activeTray = if (activeTray == FeedComposerTray.EMOJI) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.EMOJI
                            }
                        }
                    )

                    FeedComposerDrawerHost(
                        activeTray = activeTray,
                        palette = palette,
                        onEmojiPicked = { emoji ->
                            if (text.length + emoji.length <= 280) {
                                text += emoji
                            }
                        },
                        onGifPicked = { gif ->
                            selectedGifUrl = gif.originalUrl
                            activeTray = FeedComposerTray.NONE
                        },
                        onAudioReady = { audio ->
                            selectedAudio = audio
                            activeTray = FeedComposerTray.NONE
                        },
                        onCloseTray = { activeTray = FeedComposerTray.NONE }
                    )
                }
            }
        }
    }
}

@Composable
private fun NewPostComposerOverlay(
    palette: SocialFeedPalette,
    audioPlayer: FeedAudioPlaybackController,
    isSubmitting: Boolean,
    currentUserAvatarUrl: String?,
    currentUserName: String,
    onDismiss: () -> Unit,
    onSubmit: (
        body: String,
        imageUri: Uri?,
        gifUrl: String?,
        audioUri: Uri?,
        audioDurationSec: Int?,
        musicTag: String?,
        audience: FeedAudience
    ) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedGifUrl by remember { mutableStateOf<String?>(null) }
    var selectedAudio by remember { mutableStateOf<FeedPendingAudio?>(null) }
    var selectedMusicTag by remember { mutableStateOf<String?>(null) }
    var audience by remember { mutableStateOf(FeedAudience.EVERYONE) }
    var audienceMenuOpen by remember { mutableStateOf(false) }
    var activeTray by remember { mutableStateOf(FeedComposerTray.NONE) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedImageUri = uri
    }

    val isReady = hasFeedComposerContent(
        body = text,
        hasImage = pickedImageUri != null,
        gifUrl = selectedGifUrl,
        hasAudio = selectedAudio != null
    ) && !isSubmitting

    HomescreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // Header: Close circle, centered "New post", adaptive Post pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 15.5.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.canvasButtonBg)
                        .clickable {
                            audioPlayer.stop()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close new post",
                        tint = palette.onCanvasButton,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Text(
                    text = "New post",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onCanvasPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isReady) palette.accent else palette.onCanvasPrimary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .height(40.dp)
                        .clickable(enabled = isReady) {
                            activeTray = FeedComposerTray.NONE
                            onSubmit(
                                text,
                                pickedImageUri,
                                selectedGifUrl,
                                selectedAudio?.uri,
                                selectedAudio?.durationSec,
                                selectedAudio?.label ?: selectedMusicTag,
                                audience
                            )
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = palette.onAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text(
                                text = "Post",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isReady) palette.onAccent else palette.onCanvasPrimary.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }

            // Composer Sheet
            Surface(
                shape = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp),
                color = palette.cardBg,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = 15.5.dp, vertical = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CampusStudentAvatar(
                            avatarUrl = currentUserAvatarUrl,
                            fullName = currentUserName,
                            modifier = Modifier.size(40.dp),
                            backgroundColor = palette.avatarPlaceholderBg,
                            initialsColor = palette.avatarPlaceholderText,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box {
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = palette.pillBg,
                                modifier = Modifier
                                    .height(30.dp)
                                    .clickable { audienceMenuOpen = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = null,
                                        tint = palette.onPill,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = audience.label,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.onPill
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = palette.onPill,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = audienceMenuOpen,
                                onDismissRequest = { audienceMenuOpen = false },
                                containerColor = palette.cardBg
                            ) {
                                FeedAudience.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label, color = palette.cardTextPrimary) },
                                        onClick = {
                                            audience = option
                                            audienceMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        if (!selectedMusicTag.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = palette.pillBg,
                                modifier = Modifier
                                    .height(30.dp)
                                    .clickable { selectedMusicTag = null }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.MusicNote, null, tint = palette.onPill, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(selectedMusicTag.orEmpty(), fontSize = 12.sp, color = palette.onPill)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 280) text = it },
                        textStyle = TextStyle(
                            color = palette.cardTextPrimary,
                            fontSize = 18.sp,
                            lineHeight = 25.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        decorationBox = { inner ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (text.isEmpty()) {
                                    Text(
                                        text = "What’s on your mind?",
                                        color = palette.cardTextMuted,
                                        fontSize = 18.sp
                                    )
                                }
                                inner()
                            }
                        }
                    )

                    FeedComposerAttachmentPreviews(
                        pickedImageUri = pickedImageUri,
                        selectedGifUrl = selectedGifUrl,
                        selectedAudio = selectedAudio,
                        audioPlayer = audioPlayer,
                        palette = palette,
                        onRemoveImage = { pickedImageUri = null },
                        onRemoveGif = { selectedGifUrl = null },
                        onRemoveAudio = {
                            audioPlayer.stop()
                            selectedAudio = null
                        }
                    )

                    ComposerToolbarRow(
                        charCount = text.length,
                        palette = palette,
                        showCharRing = true,
                        activeTray = activeTray,
                        hasGif = !selectedGifUrl.isNullOrBlank(),
                        hasAudio = selectedAudio != null,
                        onPickPhoto = {
                            activeTray = FeedComposerTray.NONE
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onToggleAudio = {
                            activeTray = if (activeTray == FeedComposerTray.AUDIO) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.AUDIO
                            }
                        },
                        onToggleGif = {
                            activeTray = if (activeTray == FeedComposerTray.GIF) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.GIF
                            }
                        },
                        onToggleEmoji = {
                            activeTray = if (activeTray == FeedComposerTray.EMOJI) {
                                FeedComposerTray.NONE
                            } else {
                                FeedComposerTray.EMOJI
                            }
                        }
                    )

                    FeedComposerDrawerHost(
                        activeTray = activeTray,
                        palette = palette,
                        onEmojiPicked = { emoji ->
                            if (text.length + emoji.length <= 280) {
                                text += emoji
                            }
                        },
                        onGifPicked = { gif ->
                            selectedGifUrl = gif.originalUrl
                            activeTray = FeedComposerTray.NONE
                        },
                        onAudioReady = { audio ->
                            selectedAudio = audio
                            activeTray = FeedComposerTray.NONE
                        },
                        onCloseTray = { activeTray = FeedComposerTray.NONE }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedComposerAttachmentPreviews(
    pickedImageUri: Uri?,
    selectedGifUrl: String?,
    selectedAudio: FeedPendingAudio?,
    audioPlayer: FeedAudioPlaybackController,
    palette: SocialFeedPalette,
    onRemoveImage: () -> Unit,
    onRemoveGif: () -> Unit,
    onRemoveAudio: () -> Unit
) {
    if (pickedImageUri != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
        ) {
            SubcomposeAsyncImage(
                model = pickedImageUri,
                contentDescription = "Selected post photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.mediaDismissScrim)
                    .clickable { onRemoveImage() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, "Remove photo", tint = palette.onMediaDismiss, modifier = Modifier.size(16.dp))
            }
        }
    }

    if (!selectedGifUrl.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.mediaPlaceholderBg)
        ) {
            SubcomposeAsyncImage(
                model = selectedGifUrl,
                contentDescription = "Selected GIF",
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
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(palette.mediaDismissScrim)
                    .clickable { onRemoveGif() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Close, "Remove GIF", tint = palette.onMediaDismiss, modifier = Modifier.size(16.dp))
            }
        }
    }

    if (selectedAudio != null) {
        Spacer(modifier = Modifier.height(10.dp))
        FeedAudioPlayerCard(
            audioKey = "composer_${selectedAudio.uri}",
            audioUrl = selectedAudio.uri.toString(),
            durationSec = selectedAudio.durationSec,
            label = selectedAudio.label,
            controller = audioPlayer,
            palette = palette,
            onRemove = onRemoveAudio
        )
    }
}

@Composable
private fun FeedComposerDrawerHost(
    activeTray: FeedComposerTray,
    palette: SocialFeedPalette,
    onEmojiPicked: (String) -> Unit,
    onGifPicked: (com.campus.network.core.ui.components.GiphyGif) -> Unit,
    onAudioReady: (FeedPendingAudio) -> Unit,
    onCloseTray: () -> Unit
) {
    when (activeTray) {
        FeedComposerTray.EMOJI -> {
            Spacer(modifier = Modifier.height(10.dp))
            HybridEmojiReactionDrawer(
                onEmojiPicked = onEmojiPicked,
                onGifPicked = onGifPicked,
                initialTab = EmojiDrawerTab.ALL_EMOJIS,
                containerColor = palette.cardBg
            )
        }
        FeedComposerTray.GIF -> {
            Spacer(modifier = Modifier.height(10.dp))
            HybridEmojiReactionDrawer(
                onEmojiPicked = onEmojiPicked,
                onGifPicked = onGifPicked,
                initialTab = EmojiDrawerTab.GIFS,
                containerColor = palette.cardBg
            )
        }
        FeedComposerTray.AUDIO -> {
            Spacer(modifier = Modifier.height(10.dp))
            FeedAudioCaptureTray(
                palette = palette,
                onAudioReady = onAudioReady,
                onClose = onCloseTray
            )
        }
        FeedComposerTray.NONE -> Unit
    }
}

@Composable
private fun ComposerToolbarRow(
    charCount: Int,
    palette: SocialFeedPalette,
    showCharRing: Boolean = false,
    activeTray: FeedComposerTray = FeedComposerTray.NONE,
    hasGif: Boolean = false,
    hasAudio: Boolean = false,
    onPickPhoto: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleGif: () -> Unit,
    onToggleEmoji: () -> Unit
) {
    val audioActive = activeTray == FeedComposerTray.AUDIO || hasAudio
    val gifActive = activeTray == FeedComposerTray.GIF || hasGif
    val emojiActive = activeTray == FeedComposerTray.EMOJI

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.pillBg)
                .clickable(onClick = onPickPhoto),
            contentAlignment = Alignment.Center
        ) {
            FeedPlusIcon(color = palette.onPill, modifier = Modifier.size(18.dp))
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (audioActive) palette.accent else palette.pillBg)
                .clickable(onClick = onToggleAudio),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = "Record or attach audio",
                tint = if (audioActive) palette.onAccent else palette.onPill,
                modifier = Modifier.size(18.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (gifActive) palette.accent else palette.pillBg)
                .clickable(onClick = onToggleGif),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "GIF",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (gifActive) palette.onAccent else palette.onPill
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (emojiActive) palette.accent else palette.pillBg)
                .clickable(onClick = onToggleEmoji),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.SentimentSatisfiedAlt,
                contentDescription = "Add emoji",
                tint = if (emojiActive) palette.onAccent else palette.onPill,
                modifier = Modifier.size(19.dp)
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        if (showCharRing) {
            val remaining = 280 - charCount
            val sweep by animateFloatAsState(
                targetValue = (charCount.coerceIn(0, 280) / 280f) * 360f,
                label = "CharProgressRing"
            )
            val ringColor = if (remaining <= 10) palette.error else palette.accent
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Canvas(modifier = Modifier.size(24.dp)) {
                    drawCircle(
                        color = palette.charRingTrack,
                        style = Stroke(width = 2.6.dp.toPx())
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                if (remaining <= 40) {
                    Text(
                        text = remaining.toString(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (remaining <= 10) palette.error else palette.cardTextMuted
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.pillBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Public,
                contentDescription = "Visibility",
                tint = palette.onPill,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedSearchOverlay(
    uiState: SocialFeedUiState,
    palette: SocialFeedPalette,
    onDismiss: () -> Unit,
    onQueryChange: (String) -> Unit,
    onChipClick: (String) -> Unit,
    onCreatorClick: (String) -> Unit,
    onPostClick: (FeedPost) -> Unit
) {
    val query = uiState.searchQuery
    val trimmed = query.trim()

    val people = remember(uiState.allPosts, uiState.currentUserId, trimmed) {
        val uniqueCreators = uiState.allPosts
            .filter { !it.authorId.equals(uiState.currentUserId, ignoreCase = true) }
            .distinctBy { it.authorId.lowercase() }
        if (trimmed.isBlank()) {
            uniqueCreators.take(10)
        } else {
            val q = trimmed.lowercase()
            uniqueCreators.filter {
                it.authorName.lowercase().contains(q) || it.authorHandle.lowercase().contains(q)
            }
        }
    }

    val matchedPosts = remember(uiState.allPosts, trimmed) {
        if (trimmed.isBlank()) emptyList()
        else filterFeedPosts(
            posts = uiState.allPosts,
            feedMode = FeedMode.FOR_YOU,
            followingIds = emptySet(),
            query = trimmed
        )
    }

    val suggestedTopics = remember(uiState.allPosts) {
        val dynamicMusic = uiState.allPosts.mapNotNull { it.musicTag?.trim()?.takeIf { t -> t.isNotBlank() } }.distinct().take(2)
        (dynamicMusic + listOf("campus", "music", "events", "study")).distinct().take(5)
    }

    HomescreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.5.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.canvasButtonBg)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, "Close search", tint = palette.onCanvasButton, modifier = Modifier.size(19.dp))
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.cardBg)
                        .border(0.5.dp, palette.cardBorder, RoundedCornerShape(20.dp))
                        .padding(start = 13.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FeedSearchIcon(color = palette.cardTextMuted, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = palette.cardTextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(palette.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (trimmed.isNotBlank()) onChipClick(trimmed)
                        }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text("Search people and posts", color = palette.cardTextMuted, fontSize = 15.sp)
                                }
                                inner()
                            }
                        }
                    )
                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.pillBg)
                                .clickable { onQueryChange("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Close, "Clear search", tint = palette.onPill, modifier = Modifier.size(11.dp))
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 15.5.dp, end = 15.5.dp, top = 8.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (trimmed.isBlank()) {
                    if (uiState.recentSearches.isNotEmpty()) {
                        item {
                            Text(
                                text = "Recent",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasSecondary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.recentSearches.forEach { item ->
                                    SearchTopicChip(
                                        label = item,
                                        isRecent = true,
                                        palette = palette,
                                        onClick = { onChipClick(item) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Try searching",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onCanvasSecondary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            suggestedTopics.forEach { topic ->
                                SearchTopicChip(
                                    label = topic,
                                    isRecent = false,
                                    palette = palette,
                                    onClick = { onChipClick(topic) }
                                )
                            }
                        }
                    }

                    if (people.isNotEmpty()) {
                        item {
                            Text(
                                text = "People",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasSecondary,
                                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(people, key = { it.authorId }) { creator ->
                                    SearchCreatorCircleItem(
                                        creatorPost = creator,
                                        highlightQuery = "",
                                        hasOrangeRing = !creator.imageUrl.isNullOrBlank(),
                                        palette = palette,
                                        onClick = { onCreatorClick(creator.authorId) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (people.isNotEmpty()) {
                        item {
                            Text(
                                text = "People",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasSecondary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(people, key = { it.authorId }) { creator ->
                                    SearchCreatorCircleItem(
                                        creatorPost = creator,
                                        highlightQuery = trimmed,
                                        hasOrangeRing = !creator.imageUrl.isNullOrBlank(),
                                        palette = palette,
                                        onClick = { onCreatorClick(creator.authorId) }
                                    )
                                }
                            }
                        }
                    }

                    if (matchedPosts.isNotEmpty()) {
                        item {
                            Text(
                                text = "Posts",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasSecondary,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(matchedPosts, key = { it.id }) { post ->
                            SearchResultPostRow(
                                post = post,
                                query = trimmed,
                                palette = palette,
                                onClick = { onPostClick(post) }
                            )
                        }
                    }

                    if (people.isEmpty() && matchedPosts.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 64.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .border(6.dp, palette.cardBorder, CircleShape)
                                        .background(palette.avatarPlaceholderBg)
                                ) {
                                    CampusStudentAvatar(
                                        avatarUrl = uiState.currentUserAvatarUrl,
                                        fullName = uiState.currentUserName,
                                        modifier = Modifier.fillMaxSize(),
                                        backgroundColor = palette.avatarPlaceholderBg,
                                        initialsColor = palette.avatarPlaceholderText,
                                        fontSize = 24.sp
                                    )
                                }
                                Text(
                                    text = "Nothing found",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.onCanvasPrimary
                                )
                                Text(
                                    text = "No people or posts match “$trimmed”",
                                    fontSize = 14.sp,
                                    color = palette.onCanvasSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTopicChip(
    label: String,
    isRecent: Boolean,
    palette: SocialFeedPalette,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(17.dp),
        color = palette.cardBg,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = Modifier
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isRecent) {
                Icon(Icons.Default.AccessTime, null, tint = palette.cardTextMuted, modifier = Modifier.size(14.dp))
            } else {
                FeedSearchIcon(color = palette.cardTextMuted, modifier = Modifier.size(14.dp))
            }
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.cardTextPrimary
            )
        }
    }
}

@Composable
private fun SearchCreatorCircleItem(
    creatorPost: FeedPost,
    highlightQuery: String,
    hasOrangeRing: Boolean,
    palette: SocialFeedPalette,
    onClick: () -> Unit
) {
    val label = creatorPost.authorName.ifBlank { creatorPost.authorHandle }
    Column(
        modifier = Modifier
            .width(70.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    color = if (hasOrangeRing) palette.accent else palette.onCanvasPrimary.copy(alpha = 0.25f),
                    shape = CircleShape
                )
                .padding(3.dp)
                .clip(CircleShape)
                .background(palette.avatarPlaceholderBg)
        ) {
            CampusStudentAvatar(
                avatarUrl = creatorPost.authorAvatarUrl,
                fullName = label,
                modifier = Modifier.fillMaxSize(),
                backgroundColor = palette.avatarPlaceholderBg,
                initialsColor = palette.avatarPlaceholderText,
                fontSize = 18.sp
            )
        }
        Text(
            text = highlightedText(label, highlightQuery, palette),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = palette.onCanvasPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchResultPostRow(
    post: FeedPost,
    query: String,
    palette: SocialFeedPalette,
    onClick: () -> Unit
) {
    val displayAuthor = post.authorName.ifBlank { post.authorHandle }
    val snippet = post.body.ifBlank { if (!post.imageUrl.isNullOrBlank()) "Photo post" else "Post" }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.cardBg,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            CampusStudentAvatar(
                avatarUrl = post.authorAvatarUrl,
                fullName = displayAuthor,
                modifier = Modifier.size(40.dp),
                backgroundColor = palette.avatarPlaceholderBg,
                initialsColor = palette.avatarPlaceholderText,
                fontSize = 14.sp
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = highlightedText(displayAuthor, query, palette),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.cardTextPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatFeedRelativeTime(post.createdAtEpochMs),
                        fontSize = 12.sp,
                        color = palette.cardTextMuted
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = highlightedText(snippet, query, palette),
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    color = palette.cardTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun highlightedText(
    text: String,
    query: String,
    palette: SocialFeedPalette
) = buildAnnotatedString {
    if (query.isBlank()) {
        append(text)
        return@buildAnnotatedString
    }
    val lower = text.lowercase()
    val qLower = query.lowercase()
    var cursor = 0
    while (cursor < text.length) {
        val hit = lower.indexOf(qLower, cursor)
        if (hit < 0) {
            append(text.substring(cursor))
            break
        }
        if (hit > cursor) {
            append(text.substring(cursor, hit))
        }
        withStyle(SpanStyle(background = palette.highlightBg, color = palette.onHighlight)) {
            append(text.substring(hit, hit + qLower.length))
        }
        cursor = hit + qLower.length
    }
}

@Composable
private fun FeedCreatorProfileOverlay(
    creator: FeedCreatorProfileSummary,
    palette: SocialFeedPalette,
    creatorPosts: List<FeedPost>,
    isLoading: Boolean,
    viewRole: FeedCreatorViewRole,
    onDismiss: () -> Unit,
    onFollowToggle: () -> Unit,
    onMessageClick: () -> Unit,
    onEditProfileClick: () -> Unit,
    onNewPostClick: () -> Unit,
    onShareProfileClick: () -> Unit,
    onCopyProfileLinkClick: () -> Unit,
    onDeletePost: (FeedPost) -> Unit,
    onJumpToPost: (String) -> Unit
) {
    var showPostsDrawer by remember { mutableStateOf(false) }
    var isMoreMenuOpen by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val isOwner = viewRole == FeedCreatorViewRole.OWNER
    val profileUrl = "https://campus.club/@${creator.handle}"

    HomescreenBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top bar: Close circle, centered "campus.club/@handle", and "•••" role-tailored menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.5.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(palette.canvasButtonBg)
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, "Close profile", tint = palette.onCanvasButton, modifier = Modifier.size(19.dp))
                    }

                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = palette.onCanvasSecondary)) { append("campus.club/") }
                            withStyle(SpanStyle(color = palette.onCanvasPrimary)) { append("@${creator.handle}") }
                        },
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Box {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(palette.canvasButtonBg)
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "More profile options"
                                }
                                .clickable { isMoreMenuOpen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            FeedThreeDotsIcon(color = palette.onCanvasButton, modifier = Modifier.size(17.dp))
                        }

                        DropdownMenu(
                            expanded = isMoreMenuOpen,
                            onDismissRequest = { isMoreMenuOpen = false },
                            containerColor = palette.cardBg
                        ) {
                            when (viewRole) {
                                FeedCreatorViewRole.OWNER -> {
                                    DropdownMenuItem(
                                        text = { Text("Edit profile", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onEditProfileClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Create new post", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onNewPostClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy profile link", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            clipboard.setText(AnnotatedString(profileUrl))
                                            onCopyProfileLinkClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share profile", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onShareProfileClick()
                                        }
                                    )
                                }

                                FeedCreatorViewRole.FOLLOWER -> {
                                    DropdownMenuItem(
                                        text = { Text("Message", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onMessageClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share profile", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onShareProfileClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy profile link", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            clipboard.setText(AnnotatedString(profileUrl))
                                            onCopyProfileLinkClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Unfollow @${creator.handle}", color = Color(0xFFDC2626)) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onFollowToggle()
                                        }
                                    )
                                }

                                FeedCreatorViewRole.NON_FOLLOWER -> {
                                    DropdownMenuItem(
                                        text = { Text("Message", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onMessageClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share profile", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            onShareProfileClick()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy profile link", color = palette.cardTextPrimary) },
                                        onClick = {
                                            isMoreMenuOpen = false
                                            clipboard.setText(AnnotatedString(profileUrl))
                                            onCopyProfileLinkClick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (!showPostsDrawer) {
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Center Circular Avatar
                CampusStudentAvatar(
                    avatarUrl = creator.avatarUrl,
                    fullName = creator.displayName,
                    modifier = Modifier.size(if (showPostsDrawer) 84.dp else 136.dp),
                    backgroundColor = palette.avatarPlaceholderBg,
                    initialsColor = palette.avatarPlaceholderText,
                    fontSize = if (showPostsDrawer) 28.sp else 44.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = creator.displayName.ifBlank { "@${creator.handle}" },
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.onCanvasPrimary,
                    letterSpacing = (-0.2).sp
                )

                when (viewRole) {
                    FeedCreatorViewRole.OWNER -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.canvasChipBg
                        ) {
                            Text(
                                text = "Your feed profile",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasChip,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    FeedCreatorViewRole.FOLLOWER -> {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.canvasChipBg
                        ) {
                            Text(
                                text = "Following",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.onCanvasChip,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }

                    FeedCreatorViewRole.NON_FOLLOWER -> Unit
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${creator.followersCount} followers", fontSize = 12.5.sp, color = palette.onCanvasPrimary)
                    Text("${creator.followingCount} following", fontSize = 12.5.sp, color = palette.onCanvasPrimary)
                    Text("${creatorPosts.size} posts", fontSize = 12.5.sp, color = palette.onCanvasPrimary)
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Role-specific action chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = palette.canvasChipBg,
                        modifier = Modifier
                            .height(26.dp)
                            .clickable { showPostsDrawer = !showPostsDrawer }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Info, null, tint = palette.onCanvasChip, modifier = Modifier.size(13.dp))
                            Text("POSTS (${creatorPosts.size})", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.onCanvasChip)
                        }
                    }
                    if (isOwner) {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = palette.canvasChipBg,
                            modifier = Modifier
                                .height(26.dp)
                                .clickable(onClick = onNewPostClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Add, null, tint = palette.onCanvasChip, modifier = Modifier.size(13.dp))
                                Text("NEW POST", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.onCanvasChip)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = palette.canvasChipBg,
                            modifier = Modifier
                                .height(26.dp)
                                .clickable(onClick = onShareProfileClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Share, null, tint = palette.onCanvasChip, modifier = Modifier.size(13.dp))
                                Text("SHARE", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.onCanvasChip)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = palette.canvasChipBg,
                            modifier = Modifier
                                .height(26.dp)
                                .clickable(onClick = onMessageClick)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Email, null, tint = palette.onCanvasChip, modifier = Modifier.size(13.dp))
                                Text("MESSAGE", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.onCanvasChip)
                            }
                        }
                    }
                }

                if (showPostsDrawer) {
                    Spacer(modifier = Modifier.height(14.dp))
                    if (creatorPosts.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isOwner) "You haven't posted yet" else "No posts yet",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.onCanvasSecondary
                            )
                            if (isOwner) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = palette.accent,
                                    modifier = Modifier.clickable(onClick = onNewPostClick)
                                ) {
                                    Text(
                                        text = "Create post",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.onAccent,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(creatorPosts, key = { it.id }) { p ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = palette.cardBg,
                                    border = BorderStroke(0.5.dp, palette.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJumpToPost(p.id) }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = formatFeedRelativeTime(p.createdAtEpochMs),
                                                fontSize = 11.5.sp,
                                                color = palette.cardTextMuted
                                            )
                                            if (isOwner) {
                                                IconButton(
                                                    onClick = { onDeletePost(p) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Delete post",
                                                        tint = Color(0xFFDC2626),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (p.body.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(p.body, fontSize = 14.sp, color = palette.cardTextPrimary)
                                        }
                                        if (!p.imageUrl.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            SubcomposeAsyncImage(
                                                model = p.imageUrl,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(18.dp))

                    if (creator.followersCount > 0) {
                        // Follower avatar stack pill ("followed by")
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = palette.cardBg,
                            border = BorderStroke(0.5.dp, palette.cardBorder),
                            modifier = Modifier.height(47.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(68.dp).height(37.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(37.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                            .border(2.dp, palette.cardBg, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (creator.followerAvatars.firstOrNull() != null) {
                                            CampusStudentAvatar(
                                                avatarUrl = creator.followerAvatars.firstOrNull(),
                                                fullName = "",
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 24.dp)
                                            .size(37.dp)
                                            .clip(CircleShape)
                                            .background(palette.pillBg)
                                            .border(2.dp, palette.cardBg, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val badge = if (creator.followersCount > 99) "+99" else creator.followersCount.toString()
                                        Text(
                                            text = badge,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.cardTextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (isLoading) "Loading profile…" else "followed by",
                            fontSize = 13.sp,
                            color = palette.onCanvasPrimary
                        )
                    } else {
                        Text(
                            text = when {
                                isLoading -> "Loading profile…"
                                isOwner -> "Share your profile to grow your audience"
                                else -> "Be the first to follow"
                            },
                            fontSize = 13.sp,
                            color = palette.onCanvasSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))
                }

                // Full-width role-specific CTA: Edit Profile (OWNER) vs Following (FOLLOWER) vs Follow (NON_FOLLOWER)
                val isFollowingState = viewRole == FeedCreatorViewRole.FOLLOWER
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isFollowingState) palette.cardBg else palette.accent,
                    border = if (isFollowingState) BorderStroke(0.5.dp, palette.cardBorder) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 15.5.dp)
                        .height(44.dp)
                        .clickable {
                            if (isOwner) onEditProfileClick() else onFollowToggle()
                        }
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        when (viewRole) {
                            FeedCreatorViewRole.OWNER -> {
                                Icon(Icons.Default.Edit, null, tint = palette.onAccent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Edit Profile",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.onAccent
                                )
                            }

                            FeedCreatorViewRole.FOLLOWER -> {
                                Icon(Icons.Default.Check, null, tint = palette.cardTextPrimary, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Following",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.cardTextPrimary
                                )
                            }

                            FeedCreatorViewRole.NON_FOLLOWER -> {
                                Icon(Icons.Default.PersonAdd, null, tint = palette.onAccent, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Follow",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.onAccent
                                )
                            }
                        }
                    }
                }

                // Bottom chevron handle to expand creator's posts
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .clickable { showPostsDrawer = !showPostsDrawer },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (showPostsDrawer) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = "Toggle creator posts",
                        tint = palette.onCanvasSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
