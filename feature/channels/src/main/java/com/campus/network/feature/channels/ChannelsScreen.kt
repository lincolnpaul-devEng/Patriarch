package com.campus.network.feature.channels

import com.campus.network.core.ui.components.HomescreenBackground
import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.homescreenDotGrid
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.feature.channels.audio.VoiceChannelState
import com.campus.network.feature.channels.audio.VoiceConnectionState
import com.campus.network.feature.channels.components.ChannelChatScreen
import com.campus.network.feature.channels.components.ChannelProfileScreen
import com.campus.network.feature.channels.components.ChannelSettingsSheet
import com.campus.network.feature.channels.components.ChannelThreadSheet
import com.campus.network.feature.channels.components.ChannelsAndRolesSheet
import com.campus.network.feature.channels.components.CreateChannelModalSheet
import com.campus.network.feature.channels.components.DiscoverServersPanel
import com.campus.network.feature.channels.components.EditServerProfileSheet
import com.campus.network.feature.channels.components.EditServerSettingsSheet
import com.campus.network.feature.channels.components.ServerBoostDialog
import com.campus.network.feature.channels.components.ServerGuideSheet
import com.campus.network.feature.channels.components.ServerInviteSheet
import com.campus.network.feature.channels.components.ServerMemberProfileSheet
import com.campus.network.feature.channels.components.ServerMembersSheet
import com.campus.network.feature.channels.components.ServerProfileDrawer
import com.campus.network.feature.channels.components.ServerRulesSheet
import com.campus.network.feature.channels.components.VoiceChannelSheet
import com.campus.network.feature.channels.model.ChannelViewMode
import com.campus.network.feature.channels.model.ServerRoleType
import com.campus.network.core.ui.components.CampusInlineNetworkAlertCard
import com.campus.network.core.ui.components.MessageThreadRowSkeleton
import com.campus.network.core.ui.components.ShimmerAsyncImage
import com.campus.network.core.ui.components.rememberCampusNetworkState
import com.campus.network.core.ui.theme.BrandBlueInteractive
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.BrandGold
import com.campus.network.core.ui.theme.BrandGoldDark
import com.campus.network.core.ui.theme.SurfaceSubtle
import com.campus.network.core.ui.theme.TextPrimary
import com.campus.network.core.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BrandNavy = BrandBluePrimary
private val BrandGoldColor = BrandGold
private val BrandGoldDarkColor = BrandGoldDark
private val TextPrimaryNavy = TextPrimary
private val TextSecondarySlate = TextSecondary
private val LinkBlue = BrandBlueInteractive
private val SectionDividerBg = SurfaceSubtle

/**
 * Campus Servers & Channels Screen:
 * - CHANNELS_HUB: Server rail, channel directory, server discovery & member management
 * - CHANNEL_CHAT: Server channel messaging with rich embeds, replies & media drawer
 * - CHANNEL_PROFILE: Channel members, pins, files & settings
 */
@Composable
fun ChannelsScreen(
    viewModel: ChannelsViewModel,
    isActivePage: Boolean = true,
    onNavigateToChannelChat: (String) -> Unit = {},
    onNavigateToMessages: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToNotifications: () -> Unit = {},
    onBackClick: () -> Unit = {},
    onNavigateToDirectChat: ((peerId: String, peerName: String, peerHandle: String?, serverName: String?, serverTag: String?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotionEnabled()
    var showBoostDialog by remember { mutableStateOf(false) }

    // Android back navigation per view mode
    BackHandler(
        enabled = isActivePage && (
            uiState.viewMode != ChannelViewMode.CHANNELS_HUB ||
                uiState.isServerProfileDrawerOpen ||
                uiState.selectedMemberForProfile != null
            )
    ) {
        if (uiState.selectedMemberForProfile != null) {
            viewModel.onEvent(ChannelsEvent.CloseMemberProfile)
        } else {
            viewModel.onEvent(ChannelsEvent.BackToPreviousMode)
        }
    }

    BackHandler(enabled = isActivePage && uiState.previewServer != null) {
        viewModel.onEvent(ChannelsEvent.ExitServerPreview)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshServers()
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.onEvent(ChannelsEvent.ClearFeedback())
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = uiState.viewMode,
            transitionSpec = {
                if (reducedMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    fadeIn() togetherWith fadeOut()
                }
            },
            label = "ChannelsViewModeTransition"
        ) { mode ->
            when (mode) {
                ChannelViewMode.CHANNELS_HUB -> {
                    patriarchServersHubContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onNavigateToChannelChat = onNavigateToChannelChat,
                        onNavigateToMessages = onNavigateToMessages,
                        onProfileClick = onNavigateToProfile,
                        onNotificationClick = onNavigateToNotifications,
                        onOpenBoostDialog = { showBoostDialog = true }
                    )
                }

                ChannelViewMode.CHANNEL_CHAT -> {
                    ChannelChatScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        isActivePage = isActivePage,
                        onBackClick = {
                            viewModel.onEvent(ChannelsEvent.BackToPreviousMode)
                        },
                        onChannelProfileClick = {
                            viewModel.onEvent(ChannelsEvent.OpenChannelProfile)
                        }
                    )
                }

                ChannelViewMode.CHANNEL_PROFILE -> {
                    ChannelProfileScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        isActivePage = isActivePage,
                        onBackClick = {
                            viewModel.onEvent(ChannelsEvent.BackToPreviousMode)
                        }
                    )
                }
            }
        }

        // SERVER MEMBER PROFILE SHEET (Accessible globally across channels hub & channel profile)
        val modalServer = uiState.selectedServer ?: uiState.activeChatServer ?: uiState.previewServer
        val callerRole = uiState.currentUserRoleInSelectedServer
        val isCurrentOwner = callerRole == ServerRoleType.OWNER

        if (uiState.selectedMemberForProfile != null) {
            ServerMemberProfileSheet(
                member = uiState.selectedMemberForProfile,
                isOwner = isCurrentOwner,
                callerRole = callerRole,
                onUpdateMemberRole = { memberId, newRole ->
                    if (modalServer != null) {
                        viewModel.onEvent(ChannelsEvent.UpdateMemberRole(modalServer.id, memberId, newRole))
                    }
                },
                onMuteMember = { userId, durationMinutes ->
                    if (modalServer != null) {
                        viewModel.onEvent(ChannelsEvent.MuteMember(modalServer.id, userId, durationMinutes))
                    }
                },
                onKickMember = { userId, reason ->
                    if (modalServer != null) {
                        viewModel.onEvent(ChannelsEvent.KickMember(modalServer.id, userId, reason))
                    }
                },
                onBanMember = { userId, reason ->
                    if (modalServer != null) {
                        viewModel.onEvent(ChannelsEvent.BanMember(modalServer.id, userId, reason))
                    }
                },
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseMemberProfile)
                },
                onSendFriendRequest = { memberId ->
                    viewModel.onEvent(ChannelsEvent.SendFriendRequest(memberId))
                },
                onCancelFriendRequest = { memberId ->
                    viewModel.onEvent(ChannelsEvent.CancelFriendRequest(memberId))
                },
                onAcceptFriendRequest = { memberId ->
                    viewModel.onEvent(ChannelsEvent.AcceptFriendRequest(memberId))
                },
                onDeclineFriendRequest = { memberId ->
                    viewModel.onEvent(ChannelsEvent.DeclineFriendRequest(memberId))
                },
                onDirectMessage = { member ->
                    viewModel.onEvent(ChannelsEvent.CloseMemberProfile)
                    val currentServerName = uiState.selectedServer?.name
                    // Always use stable userId — member.id is mem_{user}_{server} and created bogus threads.
                    val peerUserId = member.userId.trim().ifBlank {
                        member.id.removePrefix("mem_").let { raw ->
                            val srv = member.serverId
                            if (srv.isNotBlank() && raw.endsWith("_$srv")) raw.removeSuffix("_$srv") else raw
                        }
                    }
                    if (onNavigateToDirectChat != null && peerUserId.isNotBlank()) {
                        onNavigateToDirectChat(
                            peerUserId,
                            member.name,
                            member.handle,
                            currentServerName,
                            member.serverTag
                        )
                    } else {
                        onNavigateToMessages()
                    }
                }
            )
        }

        // CHANNEL SETTINGS SHEET (Accessible from Hub long-press & Channel Profile top bar)
        val channelToEdit = uiState.channelToEdit
        if (channelToEdit != null && modalServer != null) {
            val canManageChannel = callerRole in listOf(
                ServerRoleType.OWNER,
                ServerRoleType.ADMIN,
                ServerRoleType.MODERATOR
            )
            ChannelSettingsSheet(
                channel = channelToEdit,
                canManageChannel = canManageChannel,
                isMuted = uiState.activeServerMemberSettings.mutedChannelIds.contains(channelToEdit.id),
                onDismiss = { viewModel.onEvent(ChannelsEvent.CloseChannelSettings) },
                onSaveChannel = { name, topic, categoryName, minWriteRole ->
                    viewModel.onEvent(
                        ChannelsEvent.UpdateChannelSettings(
                            serverId = modalServer.id,
                            channelId = channelToEdit.id,
                            name = name,
                            topic = topic,
                            categoryName = categoryName,
                            minWriteRole = minWriteRole
                        )
                    )
                },
                onDeleteChannel = {
                    viewModel.onEvent(
                        ChannelsEvent.DeleteChannel(
                            serverId = modalServer.id,
                            channelId = channelToEdit.id
                        )
                    )
                },
                onToggleMute = {
                    viewModel.onEvent(
                        ChannelsEvent.ToggleChannelMuted(
                            serverId = modalServer.id,
                            channelId = channelToEdit.id
                        )
                    )
                }
            )
        }

        // SERVER GUIDE SHEET
        if (uiState.isServerGuideOpen && modalServer != null) {
            val canManageGuide = callerRole == ServerRoleType.OWNER || callerRole == ServerRoleType.ADMIN
            ServerGuideSheet(
                server = modalServer,
                settings = uiState.activeServerMemberSettings,
                canManageGuide = canManageGuide,
                onDismiss = { viewModel.onEvent(ChannelsEvent.CloseServerGuide) },
                onToggleStep = { stepId ->
                    viewModel.onEvent(ChannelsEvent.ToggleGuideStep(modalServer.id, stepId))
                },
                onOpenChannelByName = { channelName ->
                    val matched = modalServer.channels.firstOrNull {
                        it.name.equals(channelName, ignoreCase = true)
                    } ?: modalServer.channels.firstOrNull()
                    viewModel.onEvent(ChannelsEvent.CloseServerGuide)
                    if (matched != null) {
                        if (matched.channelType == "voice") {
                            viewModel.onEvent(ChannelsEvent.JoinVoiceChannel(context, matched))
                        } else {
                            viewModel.onEvent(ChannelsEvent.OpenChannelChat(matched))
                        }
                    }
                },
                onSaveGuide = { welcomeMessage, checklistJson ->
                    viewModel.onEvent(
                        ChannelsEvent.SaveServerGuide(
                            serverId = modalServer.id,
                            welcomeMessage = welcomeMessage,
                            checklistJson = checklistJson
                        )
                    )
                }
            )
        }

        // CHANNELS & ROLES SHEET
        if (uiState.isChannelsAndRolesOpen && modalServer != null) {
            val canManageRoles = callerRole == ServerRoleType.OWNER || callerRole == ServerRoleType.ADMIN
            ChannelsAndRolesSheet(
                server = modalServer,
                settings = uiState.activeServerMemberSettings,
                initialTab = uiState.channelsAndRolesInitialTab,
                canManageRoles = canManageRoles,
                onDismiss = { viewModel.onEvent(ChannelsEvent.CloseChannelsAndRoles) },
                onToggleRoleTag = { tag ->
                    viewModel.onEvent(ChannelsEvent.ToggleSelfRoleTag(modalServer.id, tag))
                },
                onSaveRoleTags = { roleTagsJson ->
                    viewModel.onEvent(ChannelsEvent.SaveServerRoleTags(modalServer.id, roleTagsJson))
                },
                onToggleChannelMuted = { channelId ->
                    viewModel.onEvent(ChannelsEvent.ToggleChannelMuted(modalServer.id, channelId))
                },
                onSelectAndOpenChannel = { channel ->
                    viewModel.onEvent(ChannelsEvent.CloseChannelsAndRoles)
                    if (channel.channelType == "voice") {
                        viewModel.onEvent(ChannelsEvent.JoinVoiceChannel(context, channel))
                    } else {
                        viewModel.onEvent(ChannelsEvent.OpenChannelChat(channel))
                    }
                }
            )
        }

        // CHANNEL THREAD SHEET
        val threadParent = uiState.activeThreadParent
        if (threadParent != null) {
            val threadReplies = remember(uiState.chatMessages, threadParent.id) {
                uiState.chatMessages.filter { it.threadParentId == threadParent.id }
            }
            ChannelThreadSheet(
                parentMessage = threadParent,
                replies = threadReplies,
                canReply = !uiState.isCurrentUserMutedInSelectedServer,
                onDismiss = { viewModel.onEvent(ChannelsEvent.CloseThread) },
                onSendReply = { text ->
                    viewModel.onEvent(ChannelsEvent.SendThreadReply(threadParent.id, text))
                }
            )
        }

        // VOICE CHANNEL AUDIO SHEET
        if (uiState.isVoiceSheetOpen) {
            VoiceChannelSheet(
                voiceState = uiState.voiceChannelState,
                onDismiss = { viewModel.onEvent(ChannelsEvent.CloseVoiceSheet) },
                onToggleMic = { viewModel.onEvent(ChannelsEvent.ToggleVoiceMic(context)) },
                onToggleSpeaker = { viewModel.onEvent(ChannelsEvent.ToggleVoiceSpeaker) },
                onLeaveVoice = { viewModel.onEvent(ChannelsEvent.LeaveVoiceChannel) }
            )
        }

        // SERVER BOOST DIALOG
        if (showBoostDialog && modalServer != null) {
            ServerBoostDialog(
                serverName = modalServer.name,
                boostCount = modalServer.boostCount,
                hasUserBoosted = uiState.hasUserBoostedActiveServer,
                onDismiss = { showBoostDialog = false },
                onToggleBoost = { viewModel.onEvent(ChannelsEvent.ToggleServerBoost(modalServer.id)) }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 80.dp)
        ) { data ->
            com.campus.network.core.ui.components.CampusSuccessSnackBanner(
                message = data.visuals.message,
                onDismiss = { data.dismiss() }
            )
        }
    }
}

/**
 * Pixel-Perfect patriarch Servers Screen matching the reference mobile layout:
 * - 72dp Left Server Rail with honeycomb Home icon, server squircle icons, active pill indicators, and red badges
 * - Pure White Channels Panel with rounded top-start corner (20dp), verified header, search, and channel list
 * - Floating circular steel-blue drawer button (<<) at vertical center right
 * - Floating bottom profile bar with Lincoln Paul avatar, online status, and notification bell
 * ZERO EMOJI POLICY strictly enforced (using Vector Icons for lightning bolt, badges, etc.)
 */
@Composable
private fun patriarchServersHubContent(
    uiState: ChannelsUiState,
    viewModel: ChannelsViewModel,
    onNavigateToChannelChat: (String) -> Unit,
    onNavigateToMessages: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {},
    onOpenBoostDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentServer = uiState.selectedServer ?: uiState.joinedServers.firstOrNull()
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // LEFT RAIL (Server Column - Width 72.dp)
            ServerRail(
                servers = uiState.joinedServers,
                selectedServerId = if (uiState.previewServer != null) "" else uiState.selectedServerId,
                isAddServerSelected = uiState.isAddServerSelected || (uiState.joinedServers.isEmpty() && uiState.previewServer == null),
                unreadDmCount = uiState.activeUserUnreadCount,
                onNavigateToMessages = onNavigateToMessages,
                onSelectServer = { serverId ->
                    viewModel.onEvent(ChannelsEvent.SelectServer(serverId))
                },
                onAddServer = {
                    viewModel.onEvent(ChannelsEvent.AddServerClick)
                },
                modifier = Modifier
                    .width(72.dp)
                    .fillMaxHeight()
            )

            // RIGHT MAIN PANEL (White rounded panel)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(topStart = 20.dp),
                color = Color.White
            ) {
                val currentUserId = uiState.studentProfile?.studentId?.ifBlank { uiState.studentProfile?.universityEmail }.orEmpty().trim()
                val currentUserEmail = uiState.studentProfile?.universityEmail.orEmpty().trim().lowercase()
                if (uiState.isAddServerSelected || currentServer == null) {
                    DiscoverServersPanel(
                        discoverableServers = uiState.discoverableServers,
                        joinedServerIds = uiState.joinedServerIds,
                        currentUserId = currentUserId,
                        currentUserEmail = currentUserEmail,
                        onSelectServer = { serverId ->
                            viewModel.onEvent(ChannelsEvent.SelectServer(serverId))
                        },
                        onCreateServerSubmit = { name, category ->
                            viewModel.onEvent(ChannelsEvent.CreateServer(name, category))
                        },
                        onCreateServerFullSubmit = { name, category, description, avatarResName, bannerResName, onResult ->
                            viewModel.onEvent(
                                ChannelsEvent.CreateServer(
                                    name = name,
                                    category = category,
                                    description = description,
                                    avatarResName = avatarResName,
                                    bannerResName = bannerResName,
                                    onResult = onResult
                                )
                            )
                        },
                        onCreateServerTemplateSubmit = { name, category, description, avatarResName, bannerResName, isPublic, starterChannels, onResult ->
                            viewModel.onEvent(
                                ChannelsEvent.CreateServer(
                                    name = name,
                                    category = category,
                                    description = description,
                                    avatarResName = avatarResName,
                                    bannerResName = bannerResName,
                                    isPublic = isPublic,
                                    starterChannels = starterChannels,
                                    onResult = onResult
                                )
                            )
                        },
                        onJoinInviteSubmit = { inviteCode ->
                            viewModel.onEvent(ChannelsEvent.JoinServerByInvite(inviteCode))
                        },
                        onPreviewCommunitySubmit = { serverName ->
                            viewModel.onEvent(ChannelsEvent.PreviewCommunityServer(serverName))
                        },
                        loadingPreviewServerName = uiState.loadingPreviewServerName
                    )
                } else {
                    val isOwner = uiState.currentUserRoleInSelectedServer == ServerRoleType.OWNER
                    val isAdmin = isOwner || uiState.currentUserRoleInSelectedServer == ServerRoleType.ADMIN
                    val isMember = uiState.joinedServerIds.contains(currentServer.id) || isOwner
                    ServerDetailsPanel(
                        server = currentServer,
                        selectedChannelId = uiState.selectedChannelId,
                        isOwner = isOwner,
                        isAdmin = isAdmin,
                        isMember = isMember,
                        isJoining = uiState.isJoiningServer,
                        voiceState = uiState.voiceChannelState,
                        onChannelClick = { channel ->
                            if (channel.channelType == "voice") {
                                viewModel.onEvent(ChannelsEvent.JoinVoiceChannel(context, channel))
                            } else {
                                viewModel.onEvent(ChannelsEvent.OpenChannelChat(channel))
                            }
                        },
                        onChannelLongClick = { channel ->
                            viewModel.onEvent(ChannelsEvent.OpenChannelSettings(channel))
                        },
                        onServerGuideClick = {
                            viewModel.onEvent(ChannelsEvent.OpenServerGuide)
                        },
                        onChannelsAndRolesClick = {
                            viewModel.onEvent(ChannelsEvent.OpenChannelsAndRoles(initialTab = 0))
                        },
                        onBoostGoalClick = onOpenBoostDialog,
                        onSearchQueryChange = { query ->
                            viewModel.onEvent(ChannelsEvent.SearchChannels(query))
                        },
                        onInviteClick = {
                            viewModel.onEvent(ChannelsEvent.OpenServerInviteSheet)
                        },
                        onServerProfileClick = {
                            viewModel.onEvent(ChannelsEvent.OpenServerProfileDrawer)
                        },
                        onBackFromPreview = {
                            viewModel.onEvent(ChannelsEvent.ExitServerPreview)
                        },
                        onJoinServerClick = {
                            viewModel.onEvent(ChannelsEvent.JoinCurrentPreviewServer)
                        },
                        onAddChannelClick = { categoryName ->
                            viewModel.onEvent(ChannelsEvent.OpenCreateChannelSheet(categoryName))
                        }
                    )
                }
            }
        }

        // SERVER PROFILE BOTTOM SHEET DRAWER
        if (currentServer != null) {
            val currentMembers = uiState.serverMembers[currentServer.id].orEmpty()
            val isCurrentOwner = uiState.currentUserRoleInSelectedServer == ServerRoleType.OWNER
            val canModerate = isCurrentOwner || uiState.currentUserRoleInSelectedServer in listOf(
                ServerRoleType.ADMIN,
                ServerRoleType.MODERATOR
            )
            ServerProfileDrawer(
                isOpen = uiState.isServerProfileDrawerOpen,
                server = currentServer,
                userProfile = uiState.perServerProfiles[currentServer.id],
                members = currentMembers,
                isOwner = isCurrentOwner,
                canModerate = canModerate,
                memberSettings = uiState.activeServerMemberSettings,
                hasUserBoosted = uiState.hasUserBoostedActiveServer,
                serverBans = uiState.activeServerBans,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseServerProfileDrawer)
                },
                onInviteClick = {
                    viewModel.onEvent(ChannelsEvent.OpenServerInviteSheet)
                },
                onCreateChannelClick = {
                    viewModel.onEvent(ChannelsEvent.OpenCreateChannelSheet())
                },
                onRulesClick = {
                    viewModel.onEvent(ChannelsEvent.OpenRulesSheet)
                },
                onEditServerSettingsClick = {
                    viewModel.onEvent(ChannelsEvent.OpenEditServerSettings)
                },
                onMarkAsReadClick = {
                    viewModel.onEvent(ChannelsEvent.MarkAllChannelsRead(currentServer.id))
                },
                onBrowseChannelsClick = {
                    viewModel.onEvent(ChannelsEvent.OpenChannelsAndRoles(initialTab = 1))
                },
                onEditProfileClick = {
                    viewModel.onEvent(ChannelsEvent.OpenEditServerProfile)
                },
                onMembersClick = {
                    viewModel.onEvent(ChannelsEvent.OpenServerMembersSheet(currentServer.id))
                },
                onLeaveServerClick = {
                    viewModel.onEvent(ChannelsEvent.LeaveServer(currentServer.id))
                },
                onDeleteServerClick = {
                    viewModel.onEvent(ChannelsEvent.DeleteServer(currentServer.id))
                },
                onNotificationSettingChange = { setting ->
                    viewModel.onEvent(ChannelsEvent.UpdateServerNotificationSetting(currentServer.id, setting))
                },
                onMemberSettingsChange = { updated ->
                    viewModel.onEvent(ChannelsEvent.UpdateMemberSettings(updated))
                },
                onToggleBoost = {
                    viewModel.onEvent(ChannelsEvent.ToggleServerBoost(currentServer.id))
                },
                onSubmitReport = { reason, details ->
                    viewModel.onEvent(ChannelsEvent.SubmitServerReport(currentServer.id, reason, details))
                },
                onLoadBans = {
                    viewModel.onEvent(ChannelsEvent.LoadServerBans(currentServer.id))
                },
                onUnbanMember = { userId ->
                    viewModel.onEvent(ChannelsEvent.UnbanMember(currentServer.id, userId))
                },
                onTransferOwnership = { newOwnerUserId ->
                    viewModel.onEvent(ChannelsEvent.TransferOwnership(currentServer.id, newOwnerUserId))
                }
            )
        }

        // CREATE CHANNEL MODAL SHEET
        if (uiState.isCreateChannelSheetOpen && currentServer != null) {
            val existingCats = remember(currentServer.channels) {
                currentServer.channels.map { it.categoryName }.distinct().ifEmpty {
                    listOf("WELCOME", "TEXT CHANNELS", "DEVELOPMENT", "COMMUNITY", "STUDY JAMS")
                }
            }
            CreateChannelModalSheet(
                serverName = currentServer.name,
                initialCategory = uiState.targetChannelCategory,
                existingCategories = existingCats,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseCreateChannelSheet)
                },
                onCreateChannel = { name, category, type, topic ->
                    viewModel.onEvent(
                        ChannelsEvent.CreateChannel(
                            serverId = currentServer.id,
                            name = name,
                            categoryName = category,
                            channelType = type,
                            topic = topic
                        )
                    )
                }
            )
        }

        // SERVER RULES MANAGEMENT SHEET
        if (uiState.isRulesSheetOpen && currentServer != null) {
            val isCurrentOwner = uiState.currentUserRoleInSelectedServer == ServerRoleType.OWNER
            val isCurrentAdmin = isCurrentOwner || uiState.currentUserRoleInSelectedServer == ServerRoleType.ADMIN

            ServerRulesSheet(
                serverName = currentServer.name,
                rules = uiState.currentServerRules,
                canManageRules = isCurrentOwner || isCurrentAdmin,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseRulesSheet)
                },
                onAddRule = { title, desc ->
                    viewModel.onEvent(
                        ChannelsEvent.CreateServerRule(
                            serverId = currentServer.id,
                            title = title,
                            description = desc
                        )
                    )
                },
                onDeleteRule = { ruleId ->
                    viewModel.onEvent(
                        ChannelsEvent.DeleteServerRule(
                            serverId = currentServer.id,
                            ruleId = ruleId
                        )
                    )
                }
            )
        }

        // SERVER INVITE SHEET
        if (uiState.isServerInviteSheetOpen && currentServer != null) {
            ServerInviteSheet(
                serverName = currentServer.name,
                inviteCode = uiState.currentServerInviteCode.ifBlank { currentServer.inviteCode },
                memberCountText = currentServer.memberCountText,
                avatarResId = getServerDrawableRes(currentServer.iconResName),
                avatarUrl = currentServer.iconResName.takeIf { it.startsWith("http") },
                invites = uiState.activeServerInvites,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseServerInviteSheet)
                },
                onCopiedFeedback = {
                    viewModel.onEvent(ChannelsEvent.ShowFeedback("Invite link copied to clipboard!"))
                },
                onGenerateNewInvite = {
                    viewModel.onEvent(ChannelsEvent.CreateNewServerInvite(currentServer.id))
                },
                onRevokeInvite = { code ->
                    viewModel.onEvent(ChannelsEvent.RevokeServerInvite(currentServer.id, code))
                }
            )
        }

        // EDIT PER-SERVER PROFILE SHEET
        if (uiState.isEditServerProfileOpen && currentServer != null) {
            EditServerProfileSheet(
                isOpen = uiState.isEditServerProfileOpen,
                serverId = currentServer.id,
                serverName = currentServer.name,
                initialProfile = uiState.perServerProfiles[currentServer.id],
                defaultNickname = uiState.activeUserName,
                avatarUrl = uiState.activeUserAvatar,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseEditServerProfile)
                },
                onSaveProfile = { nick, tag, colorHex ->
                    viewModel.onEvent(
                        ChannelsEvent.SavePerServerProfile(
                            serverId = currentServer.id,
                            nickname = nick,
                            tag = tag,
                            tagColorHex = colorHex
                        )
                    )
                }
            )
        }

        // EDIT SERVER SETTINGS SHEET (Owner / Admin)
        if (uiState.isEditServerSettingsOpen && currentServer != null) {
            EditServerSettingsSheet(
                isOpen = uiState.isEditServerSettingsOpen,
                server = currentServer,
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseEditServerSettings)
                },
                onSaveSettings = { name, description, category, avatarResName, bannerResName, isPublic ->
                    viewModel.onEvent(
                        ChannelsEvent.UpdateServerSettings(
                            serverId = currentServer.id,
                            name = name,
                            category = category,
                            description = description,
                            avatarResName = avatarResName,
                            bannerResName = bannerResName,
                            isPublic = isPublic
                        )
                    )
                }
            )
        }

        // SERVER / CHANNEL MEMBERS SHEET
        if (uiState.isServerMembersSheetOpen && currentServer != null) {
            val serverMembers = uiState.serverMembers[currentServer.id].orEmpty()
            val filterChannelId = uiState.currentMemberFilterChannelId
            val channelName = currentServer.channels.firstOrNull { it.id == filterChannelId }?.name
            val filteredByChannel = if (filterChannelId != null) {
                serverMembers.filter { member ->
                    member.channels.isEmpty() ||
                        member.channels.contains(filterChannelId) ||
                        (channelName != null && member.channels.any { it.equals(channelName, ignoreCase = true) })
                }
            } else {
                serverMembers
            }
            ServerMembersSheet(
                isOpen = uiState.isServerMembersSheetOpen,
                serverName = currentServer.name,
                channelName = channelName,
                channelId = filterChannelId,
                members = filteredByChannel,
                remoteSearchResults = uiState.memberSearchResults,
                isSearchingRemote = uiState.isSearchingMembers,
                onSearchQueryChange = { query ->
                    viewModel.onEvent(ChannelsEvent.SearchMembersRemote(currentServer.id, query))
                },
                onLoadMore = {
                    viewModel.onEvent(ChannelsEvent.LoadMoreMembers(currentServer.id))
                },
                onDismiss = {
                    viewModel.onEvent(ChannelsEvent.CloseServerMembersSheet)
                },
                onMemberClick = { member ->
                    viewModel.onEvent(ChannelsEvent.OpenMemberProfile(member))
                }
            )
        }

        // FLOATING DRAWER COLLAPSE BUTTON (Right edge, vertically centered)
        if (!uiState.isServerProfileDrawerOpen && !uiState.isAddServerSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(52.dp),
                contentAlignment = Alignment.Center
            ) {
                // Outer subtle blue halo
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0x33003B68))
                )
                // Inner navy blue button
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget()
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF003B68))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable {
                            viewModel.onEvent(ChannelsEvent.ToggleRail)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((-6).dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Collapse drawer",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // FLOATING USER PROFILE BAR (Bottom centered)
        if (!uiState.isServerProfileDrawerOpen) {
            UserProfileFloatingBar(
                name = uiState.activeUserName,
                avatarUrl = uiState.activeUserAvatar,
                status = uiState.activeUserStatus,
                unreadCount = uiState.activeUserUnreadCount,
                onProfileClick = onProfileClick,
                onNotificationClick = onNotificationClick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun ServerRail(
    servers: List<ServerItem>,
    selectedServerId: String,
    isAddServerSelected: Boolean,
    unreadDmCount: Int = 0,
    onNavigateToMessages: () -> Unit,
    onSelectServer: (String) -> Unit,
    onAddServer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color.Transparent)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top DM / Messages Chat Icon (Matching reference image)
        Box(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .accessibleTouchTarget()
                .size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFD1D5DB))
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .clickable(onClick = onNavigateToMessages),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubble,
                    contentDescription = "Direct Messages",
                    tint = Color(0xFF1E1F22),
                    modifier = Modifier.size(24.dp)
                )
            }

            if (unreadDmCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 2.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFDA373C))
                        .border(2.dp, Color(0xFFE3E5E8), RoundedCornerShape(10.dp))
                        .padding(horizontal = 4.dp, vertical = 0.5.dp)
                ) {
                    Text(
                        text = if (unreadDmCount > 99) "99+" else unreadDmCount.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Gray divider
        Box(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .width(32.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Color(0xFFD1D5DB))
        )

        // Scrollable Server List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            items(servers, key = { it.id }) { server ->
                val isSelected = !isAddServerSelected && (server.id == selectedServerId)
                val cornerRadius by animateDpAsState(
                    targetValue = if (isSelected) 16.dp else 24.dp,
                    label = "ServerCornerRadius"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Left edge indicator pill
                    val indicatorHeight by animateDpAsState(
                        targetValue = when {
                            isSelected -> 36.dp
                            server.hasUnread -> 8.dp
                            else -> 0.dp
                        },
                        label = "IndicatorHeight"
                    )

                    if (indicatorHeight > 0.dp) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(4.dp)
                                .height(indicatorHeight)
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(Color.White)
                        )
                    }

                    // Server Icon Box with Red Badge
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (server.iconResName.startsWith("http") || server.iconResName.startsWith("content:")) {
                            coil.compose.AsyncImage(
                                model = server.iconResName,
                                contentDescription = "${server.name} server",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(cornerRadius))
                                    .semantics {
                                        role = Role.Button
                                        selected = isSelected
                                    }
                                    .clickable { onSelectServer(server.id) }
                            )
                        } else {
                            Image(
                                painter = painterResource(getServerDrawableRes(server.iconResName)),
                                contentDescription = "${server.name} server",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(cornerRadius))
                                    .semantics {
                                        role = Role.Button
                                        selected = isSelected
                                    }
                                    .clickable { onSelectServer(server.id) }
                            )
                        }

                        // Red mention badge at bottom right
                        if (server.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 5.dp, y = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFDC2626))
                                    .border(2.dp, Color(0xFFE3E5E8), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 4.dp, vertical = 0.5.dp)
                            ) {
                                Text(
                                    text = "${server.badgeCount}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Add Server Button '+'
            item {
                Spacer(modifier = Modifier.height(4.dp))
                val addCornerRadius by animateDpAsState(
                    targetValue = if (isAddServerSelected) 16.dp else 24.dp,
                    label = "AddCornerRadius"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isAddServerSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(4.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                                .background(Color(0xFF1E1F22))
                        )
                    }

                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .size(48.dp)
                            .clip(RoundedCornerShape(addCornerRadius))
                            .background(if (isAddServerSelected) Color(0xFF4F46E5) else Color(0xFFEBEDEF))
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(onClick = onAddServer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add a server",
                            tint = if (isAddServerSelected) Color.White else Color(0xFF047857),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerDetailsPanel(
    server: ServerItem,
    selectedChannelId: String,
    isOwner: Boolean = false,
    isAdmin: Boolean = false,
    isMember: Boolean = false,
    isJoining: Boolean = false,
    voiceState: VoiceChannelState = VoiceChannelState(),
    onChannelClick: (ServerChannelItem) -> Unit,
    onChannelLongClick: (ServerChannelItem) -> Unit = {},
    onServerGuideClick: () -> Unit = {},
    onChannelsAndRolesClick: () -> Unit = {},
    onBoostGoalClick: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onInviteClick: () -> Unit,
    onServerProfileClick: () -> Unit,
    onBackFromPreview: () -> Unit = {},
    onJoinServerClick: () -> Unit = {},
    onAddChannelClick: (categoryName: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var collapsedCategories by remember { mutableStateOf(setOf<String>()) }

    val bannerResId: Int? = when (server.bannerResName) {
        "server_banner_clash" -> com.campus.network.core.ui.R.drawable.server_banner_clash
        "server_banner_basi" -> com.campus.network.core.ui.R.drawable.server_banner_basi
        "banner_gradient_cyber" -> com.campus.network.core.ui.R.drawable.banner_gradient_cyber
        "banner_campus_quad" -> com.campus.network.core.ui.R.drawable.banner_campus_quad
        "banner_tech_neon" -> com.campus.network.core.ui.R.drawable.banner_tech_neon
        "banner_welcome_perk" -> com.campus.network.core.ui.R.drawable.banner_welcome_perk
        else -> null
    }
    val isBannerUrl = server.bannerResName?.startsWith("http") == true

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HomescreenPurple)
            .homescreenDotGrid()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
        // 1. OPTIONAL SERVER BANNER (Rendered if server owner created a banner)
        if (isBannerUrl || bannerResId != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(138.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp))
            ) {
                if (isBannerUrl) {
                    coil.compose.AsyncImage(
                        model = server.bannerResName,
                        contentDescription = "Server Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (bannerResId != null) {
                    Image(
                        painter = painterResource(id = bannerResId),
                        contentDescription = "Server Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // If in Preview Mode (Matching Image 1): overlay back button and SERVER PREVIEW badge (only if non-member and non-owner)
                if (server.isPreview && !isOwner && !isMember) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconButton(
                            onClick = onBackFromPreview,
                            modifier = Modifier.accessibleTouchTarget()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = Color.White,
                            shadowElevation = 2.dp
                        ) {
                            Text(
                                text = "SERVER PREVIEW",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF1E1F22),
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. SERVER HEADER: Title, Badges, Member Count & Category, Search Row, Action Buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .accessibleTouchTarget(minHeight = 48.dp)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .clickable(enabled = !server.isPreview || isOwner || isMember, onClick = onServerProfileClick)
            ) {
                Text(
                    text = server.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF060607),
                    letterSpacing = (-0.3).sp,
                    modifier = Modifier.accessibleHeading()
                )

                // Flower booster badge or verified badge
                if (server.badgeType == "booster") {
                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE879F9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Booster Badge",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else if (server.isVerified) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF5865F2)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Verified Server",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color(0xFF747F8D),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${server.memberCountText} \u2022 ${server.categoryText}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF5C6470)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Search Bar + Add Person Button Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Search Bar
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF2F3F5))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(18.dp)
                        )
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                onSearchQueryChange(it)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            textStyle = androidx.compose.ui.text.TextStyle(
                                fontSize = 14.sp,
                                color = Color(0xFF1E1F22),
                                fontWeight = FontWeight.Normal
                            ),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search",
                                        fontSize = 14.sp,
                                        color = Color(0xFF475569)
                                    )
                                }
                                innerTextField()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Search channels in ${server.name}" }
                        )
                    }
                }

                // Add Member / Invite Button (only if not previewing, or if member/owner)
                if (!server.isPreview || isOwner || isMember) {
                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .size(width = 48.dp, height = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF2F3F5))
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(onClick = onInviteClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = "Invite Members",
                            tint = Color(0xFF334155),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Preview Mode: Solid blurple "Join Server" button (Exact match to Preview button, only if not owner and not member)
            if (server.isPreview && !isOwner && !isMember) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onJoinServerClick,
                    enabled = !isJoining,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5865F2)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    if (isJoining) {
                        com.campus.network.core.ui.components.DiscordBouncingDotsLoader(
                            dotSize = 6.dp,
                            dotSpacing = 5.dp,
                            dotColor = Color.White
                        )
                    } else {
                        Text(
                            text = "Join Server",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else if (!server.isPreview && (server.bannerResName != null || server.boostCount > 0 || server.boostGoalText != null)) {
                val boostTarget = com.campus.network.core.data.ServerRepository.nextBoostTargetForCount(server.boostCount)
                val boostDisplayText = "${server.boostCount}/$boostTarget Boosts"
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF7EEFF),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable(onClick = onBoostGoalClick)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Boost Goal",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E1F22)
                            )
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFFEC4899),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "$boostDisplayText >",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF9333EA)
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFF2F3F5))

        // 3. SERVER GUIDE & CHANNELS & ROLES
        if (server.hasServerGuide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleTouchTarget(minHeight = 48.dp)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .clickable(onClick = onServerGuideClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Signpost,
                    contentDescription = null,
                    tint = Color(0xFF334155),
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Server Guide",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF334155)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .accessibleTouchTarget(minHeight = 48.dp)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clickable(onClick = onChannelsAndRolesClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = Color(0xFF334155),
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Channels & Roles",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF4E5058)
            )
        }

        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFF2F3F5))

        val networkState = rememberCampusNetworkState()
        var isChannelsSyncing by remember(server.id) {
            mutableStateOf(server.channels.isEmpty() && networkState.isOnline)
        }

        LaunchedEffect(server.id, server.channels.size, networkState.isOnline) {
            isChannelsSyncing = if (server.channels.isNotEmpty() || !networkState.isOnline) {
                false
            } else {
                delay(450L)
                false
            }
        }

        if (!networkState.isOnline) {
            CampusInlineNetworkAlertCard(
                featureName = "Server Channels",
                description = "You can browse cached channels in ${server.name}. Live messages will sync once reconnected.",
                actionLabel = "Reconnect channels",
                onActionClick = { networkState.triggerRetry() },
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // 4. CHANNELS LIST GROUPED BY CATEGORY
        val distinctChannels = remember(server.channels) {
            server.channels.distinctBy { it.id }
        }
        val channelsByCategory = remember(distinctChannels) {
            distinctChannels.groupBy { it.categoryName }
        }

        if (isChannelsSyncing) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 100.dp)
            ) {
                items(6) {
                    MessageThreadRowSkeleton()
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = 100.dp)
            ) {
                channelsByCategory.forEach { (categoryName, channelsInCategory) ->
                    val isCollapsed = collapsedCategories.contains(categoryName)
                    item(key = "cat_$categoryName") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    stateDescription = if (isCollapsed) "Collapsed" else "Expanded"
                                }
                                .clickable {
                                    collapsedCategories = if (isCollapsed) {
                                        collapsedCategories - categoryName
                                    } else {
                                        collapsedCategories + categoryName
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color(0xFF475569),
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(if (isCollapsed) -90f else 0f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = categoryName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF475569),
                                letterSpacing = 0.4.sp
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (isOwner || isAdmin) {
                                IconButton(
                                    onClick = { onAddChannelClick(categoryName) },
                                    modifier = Modifier.accessibleTouchTarget()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add Channel to $categoryName",
                                        tint = Color(0xFF475569),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isCollapsed) {
                        items(channelsInCategory, key = { "${categoryName}_${it.id}" }) { channel ->
                            val isCurrentSelected = channel.id == selectedChannelId || channel.isSelected
                            val isProminent = channel.isUnread || isCurrentSelected

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .accessibleTouchTarget(minHeight = 48.dp)
                                    .padding(horizontal = 8.dp, vertical = 1.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrentSelected) Color(0xFFE3E5E8) else Color.Transparent)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        selected = isCurrentSelected
                                    }
                                    .combinedClickable(
                                        onClick = { onChannelClick(channel) },
                                        onLongClick = { onChannelLongClick(channel) }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val isVoiceActive = channel.channelType == "voice" &&
                                        voiceState.channelId == channel.id &&
                                        voiceState.connectionState != VoiceConnectionState.IDLE
                                    when (channel.channelType) {
                                        "rules" -> {
                                            Icon(
                                                imageVector = Icons.Default.AssignmentTurnedIn,
                                                contentDescription = "Rules",
                                                tint = if (isProminent) Color(0xFF1E1F22) else Color(0xFF80848E),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        "announcements" -> {
                                            Icon(
                                                imageVector = Icons.Default.Campaign,
                                                contentDescription = "Announcements",
                                                tint = if (isProminent) Color(0xFF1E1F22) else Color(0xFF80848E),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        "voice" -> {
                                            Icon(
                                                imageVector = Icons.Default.VolumeUp,
                                                contentDescription = "Voice Channel",
                                                tint = if (isVoiceActive) Color(0xFF16A34A) else if (isProminent) Color(0xFF1E1F22) else Color(0xFF80848E),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = "#",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isProminent) Color(0xFF1E1F22) else Color(0xFF80848E)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(9.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = channel.name,
                                            fontSize = 14.5.sp,
                                            fontWeight = if (isProminent) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isProminent) Color(0xFF1E1F22) else Color(0xFF5C6470),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isVoiceActive) {
                                            val liveText = if (voiceState.connectionState == VoiceConnectionState.CONNECTING) {
                                                "Connecting to voice..."
                                            } else {
                                                "Voice live (${voiceState.participants.size} connected)"
                                            }
                                            Text(
                                                text = liveText,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF16A34A),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else if (!channel.typingLabel.isNullOrBlank()) {
                                            Text(
                                                text = channel.typingLabel,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF047857),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Per-channel thread unread badge (real count only)
                                    val channelUnread = channel.unreadBadgeCount.coerceAtLeast(
                                        if (channel.isUnread) 1 else 0
                                    )
                                    if (channelUnread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFDA373C))
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (channelUnread > 99) "99+" else "$channelUnread",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    } else if (channel.badgeText != null) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFDA373C))
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = channel.badgeText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }

                                    if (channel.hasBoltIcon) {
                                        Icon(
                                            imageVector = Icons.Default.Bolt,
                                            contentDescription = "Special",
                                            tint = Color(0xFFF59E0B),
                                            modifier = Modifier.size(19.dp)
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
    }
}

@Composable
private fun UserProfileFloatingBar(
    name: String,
    avatarUrl: String?,
    status: String,
    unreadCount: Int,
    onProfileClick: () -> Unit,
    onNotificationClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .accessibleTouchTarget(minHeight = 60.dp)
            .height(60.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(onClick = onProfileClick),
        shape = RoundedCornerShape(26.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE3E5E8)),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // User Avatar with Online Dot
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center
            ) {
                com.campus.network.core.ui.components.CampusStudentAvatar(
                    avatarUrl = avatarUrl,
                    fullName = name,
                    modifier = Modifier.fillMaxSize()
                )

                // Green online status dot
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF23A55A))
                        .border(2.dp, Color.White, CircleShape)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // User Name and Status
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1F22)
                    )

                    // Status Pill with Mascot & OvO (matching reference image)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFE9EBEE))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF7A4A28),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "OvO",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Color(0xFF5C6470),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = status,
                    fontSize = 12.sp,
                    color = Color(0xFF5C6470)
                )
            }

            // Bell Notification Icon with Badge
            Box(
                modifier = Modifier
                    .accessibleTouchTarget()
                    .size(48.dp)
                    .clip(CircleShape)
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .clickable(onClick = onNotificationClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Notifications",
                    tint = Color(0xFF4E5058),
                    modifier = Modifier.size(22.dp)
                )

                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-2).dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFDA373C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$unreadCount",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun getServerDrawableRes(name: String): Int {
    return when (name) {
        "server_home_cluster" -> com.campus.network.core.ui.R.drawable.server_home_cluster
        "server_codesistency" -> com.campus.network.core.ui.R.drawable.server_codesistency
        "server_avatar2" -> com.campus.network.core.ui.R.drawable.server_avatar2
        "server_w_red" -> com.campus.network.core.ui.R.drawable.server_w_red
        "server_gradient" -> com.campus.network.core.ui.R.drawable.server_gradient
        "server_ai_brain" -> com.campus.network.core.ui.R.drawable.server_ai_brain
        "server_logo2" -> com.campus.network.core.ui.R.drawable.server_logo2
        "server_dragon" -> com.campus.network.core.ui.R.drawable.server_dragon
        "server_curly" -> com.campus.network.core.ui.R.drawable.server_curly
        "server_eureka" -> com.campus.network.core.ui.R.drawable.server_eureka
        "server_nvidia" -> com.campus.network.core.ui.R.drawable.server_nvidia
        "server_owl" -> com.campus.network.core.ui.R.drawable.server_owl
        else -> com.campus.network.core.ui.R.drawable.server_codesistency
    }
}
