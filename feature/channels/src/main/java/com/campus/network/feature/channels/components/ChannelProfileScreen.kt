package com.campus.network.feature.channels.components

import com.campus.network.core.ui.components.homescreenDotGrid
import com.campus.network.core.ui.components.HomescreenPurple
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.feature.channels.ChannelMessage
import com.campus.network.feature.channels.ChannelsEvent
import com.campus.network.feature.channels.ChannelsUiState
import com.campus.network.feature.channels.ChannelsViewModel
import com.campus.network.feature.channels.model.ServerMemberItem
import com.campus.network.feature.channels.model.ServerRoleType
import org.json.JSONObject

/**
 * Pixel-Perfect Channel Profile / Details Screen matching uploaded_media_1792143197305.png
 * Features:
 * - Top App Bar: Back arrow, Search, Notifications, Settings
 * - Channel Header: Squircle Hash icon, channel name, 'Text Channel' subtitle
 * - Channel Topic / Description: 'A place where people who want to make music for the game are free to post their work!'
 * - Horizontal Tabs: Members, Media, Pins, Threads, Links, Files with blue active underline indicator
 * - Members tab: 'Invite Members' card button, Online & Offline member roster
 *
 * ZERO EMOJI POLICY: Strictly vector icons and typography across all UI.
 */
@Composable
fun ChannelProfileScreen(
    uiState: ChannelsUiState,
    viewModel: ChannelsViewModel,
    onBackClick: () -> Unit,
    isActivePage: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activeChannel = uiState.activeChatChannel
    val channelName = activeChannel?.name ?: "channel"
    val channelId = activeChannel?.id.orEmpty()
    val serverId = uiState.activeChatServer?.id ?: uiState.selectedServerId
    val isChannelMuted = channelId.isNotBlank() && channelId in uiState.activeServerMemberSettings.mutedChannelIds
    val canModerate = uiState.currentUserRoleInSelectedServer in setOf(
        ServerRoleType.OWNER, ServerRoleType.ADMIN, ServerRoleType.MODERATOR
    )
    var selectedTab by remember { mutableStateOf(uiState.activeChannelProfileTab) }

    BackHandler(enabled = isActivePage) {
        onBackClick()
    }

    val channelDescription = activeChannel?.topic?.takeIf { it.isNotBlank() }
        ?: "Channel in ${uiState.activeChatServer?.name.orEmpty().ifBlank { "this server" }} for topic discussions and shared updates."

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HomescreenPurple).homescreenDotGrid()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. TOP APP BAR (Back, Search, Notifications, Settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color(0xFF1E1F22),
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = {
                    viewModel.onEvent(ChannelsEvent.SetChannelSearchActive(true))
                    onBackClick()
                },
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search in channel",
                    tint = Color(0xFF1E1F22),
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    if (serverId.isNotBlank() && channelId.isNotBlank()) {
                        viewModel.onEvent(ChannelsEvent.ToggleChannelMuted(serverId, channelId))
                    }
                },
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = if (isChannelMuted) Icons.Default.NotificationsOff else Icons.Default.NotificationsNone,
                    contentDescription = if (isChannelMuted) "Unmute channel" else "Mute channel",
                    tint = if (isChannelMuted) Color(0xFFDC2626) else Color(0xFF1E1F22),
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    activeChannel?.let { ch ->
                        viewModel.onEvent(ChannelsEvent.OpenChannelSettings(ch))
                    }
                },
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Channel Settings",
                    tint = Color(0xFF1E1F22),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. CHANNEL SQUIRCLE ICON & TITLE SECTION
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Squircle Hash Icon
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF2F3F5)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "#",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
            }

            // Channel Name & Subtitle
            Column {
                Text(
                    text = channelName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
                Text(
                    text = "Text Channel",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF5C6470)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3. CHANNEL TOPIC / DESCRIPTION
        Text(
            text = channelDescription,
            fontSize = 14.5.sp,
            color = Color(0xFF4E5058),
            lineHeight = 21.sp,
            modifier = Modifier.padding(horizontal = 18.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        // 4. HORIZONTAL TABS (Members, Media, Pins, Threads, Links, Files)
        val tabList = listOf("Members", "Media", "Pins", "Threads", "Links", "Files")

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            tabList.forEach { tabName ->
                val isSelected = selectedTab == tabName
                Column(
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = {
                                selectedTab = tabName
                                viewModel.onEvent(ChannelsEvent.SelectChannelProfileTab(tabName))
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tabName,
                        fontSize = 15.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color(0xFF4338CA) else Color(0xFF475569)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    // Active indicator bar
                    Box(
                        modifier = Modifier
                            .height(2.5.dp)
                            .width(if (isSelected) 54.dp else 0.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) Color(0xFF4338CA) else Color.Transparent)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

        // 5. TAB CONTENT
        when (selectedTab) {
            "Members" -> {
                val currentServerId = uiState.activeChatServer?.id ?: uiState.selectedServerId
                val serverMemberList = uiState.serverMembers[currentServerId].orEmpty()
                MembersTabContent(
                    channelName = channelName,
                    members = serverMemberList,
                    onMemberClick = { member ->
                        viewModel.onEvent(ChannelsEvent.OpenMemberProfile(member))
                    },
                    onInviteClick = {
                        viewModel.onEvent(ChannelsEvent.OpenServerInviteSheet)
                    }
                )
            }
            "Media" -> {
                MediaTabContent(messages = uiState.chatMessages)
            }
            "Pins" -> {
                PinsTabContent(
                    messages = uiState.chatMessages,
                    canUnpin = canModerate,
                    onUnpin = { msgId -> viewModel.onEvent(ChannelsEvent.TogglePinMessage(msgId)) }
                )
            }
            "Threads" -> {
                ThreadsTabContent(
                    messages = uiState.chatMessages,
                    onOpenThread = { parent ->
                        viewModel.onEvent(ChannelsEvent.OpenThread(parent))
                    }
                )
            }
            "Links" -> {
                LinksTabContent(messages = uiState.chatMessages)
            }
            "Files" -> {
                FilesTabContent(messages = uiState.chatMessages)
            }
            else -> {
                val currentServerId = uiState.activeChatServer?.id ?: uiState.selectedServerId
                val serverMemberList = uiState.serverMembers[currentServerId].orEmpty()
                MembersTabContent(
                    channelName = channelName,
                    members = serverMemberList,
                    onMemberClick = { member ->
                        viewModel.onEvent(ChannelsEvent.OpenMemberProfile(member))
                    },
                    onInviteClick = {
                        viewModel.onEvent(ChannelsEvent.OpenServerInviteSheet)
                    }
                )
            }
        }
    }
}

/**
 * Dynamic Members tab matching reference layout.
 * Top card: 'Invite Members' with user-plus icon and chevron
 * Followed by categorized members by Server Role Hierarchy.
 */
@Composable
private fun MembersTabContent(
    channelName: String,
    members: List<ServerMemberItem>,
    onMemberClick: (ServerMemberItem) -> Unit,
    onInviteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channelMembers = members.filter { it.channels.isEmpty() || it.channels.contains(channelName) }
    val owners = channelMembers.filter { it.role.roleType == ServerRoleType.OWNER }
    val admins = channelMembers.filter { it.role.roleType == ServerRoleType.ADMIN || it.role.roleType == ServerRoleType.MODERATOR }
    val contributors = channelMembers.filter { it.role.roleType == ServerRoleType.CONTRIBUTOR }
    val onlineMembers = channelMembers.filter { it.role.roleType == ServerRoleType.MEMBER && it.isOnline }
    val offlineMembers = channelMembers.filter { it.role.roleType == ServerRoleType.MEMBER && !it.isOnline }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentPadding = PaddingValues(bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Invite Members Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleTouchTarget(minHeight = 56.dp)
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .semantics(mergeDescendants = true) { role = Role.Button }
                    .clickable(onClick = onInviteClick),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF2F3F5)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = "Invite Members",
                        tint = Color(0xFF1E1F22),
                        modifier = Modifier.size(22.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Text(
                        text = "Invite Members",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E1F22),
                        modifier = Modifier.weight(1f)
                    )

                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color(0xFF5C6470),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (owners.isNotEmpty()) {
            item {
                Text(
                    text = "SERVER OWNER — ${owners.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5C6470),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp)
                )
            }
            items(owners, key = { "cp_owner_${it.id}" }) { member ->
                ServerMemberRow(member = member, onClick = { onMemberClick(member) })
            }
        }

        if (admins.isNotEmpty()) {
            item {
                Text(
                    text = "ADMINS & MODS — ${admins.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5C6470),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp)
                )
            }
            items(admins, key = { "cp_admin_${it.id}" }) { member ->
                ServerMemberRow(member = member, onClick = { onMemberClick(member) })
            }
        }

        if (contributors.isNotEmpty()) {
            item {
                Text(
                    text = "CONTRIBUTORS — ${contributors.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5C6470),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp)
                )
            }
            items(contributors, key = { "cp_contrib_${it.id}" }) { member ->
                ServerMemberRow(member = member, onClick = { onMemberClick(member) })
            }
        }

        if (onlineMembers.isNotEmpty()) {
            item {
                Text(
                    text = "ONLINE — ${onlineMembers.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5C6470),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp)
                )
            }
            items(onlineMembers, key = { "cp_online_${it.id}" }) { member ->
                ServerMemberRow(member = member, onClick = { onMemberClick(member) })
            }
        }

        if (offlineMembers.isNotEmpty()) {
            item {
                Text(
                    text = "OFFLINE — ${offlineMembers.size}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF5C6470),
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 4.dp)
                )
            }
            items(offlineMembers, key = { "cp_offline_${it.id}" }) { member ->
                ServerMemberRow(member = member, onClick = { onMemberClick(member) })
            }
        }
    }
}

@Composable
private fun MediaTabContent(messages: List<ChannelMessage>) {
    val mediaUrls = remember(messages) {
        messages.flatMap { msg ->
            buildList {
                msg.gifUrl?.takeIf { it.isNotBlank() }?.let(::add)
                addAll(msg.imageUris.filter { it.isNotBlank() })
            }
        }.distinct()
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Shared Media (${mediaUrls.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E1F22)
            )
        }
        if (mediaUrls.isEmpty()) {
            item {
                Text(
                    text = "No photos or GIFs have been shared in this channel yet.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF5C6470)
                )
            }
        } else {
            items(mediaUrls.chunked(3)) { rowUrls ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowUrls.forEach { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = "Channel media",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .height(104.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFE2E8F0))
                        )
                    }
                    repeat(3 - rowUrls.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PinsTabContent(
    messages: List<ChannelMessage>,
    canUnpin: Boolean,
    onUnpin: (String) -> Unit
) {
    val pinned = remember(messages) { messages.filter { it.isPinned } }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = Color(0xFF5865F2),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Pinned Messages (${pinned.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
            }
        }
        if (pinned.isEmpty()) {
            item {
                Text(
                    text = "No pinned messages yet. Long-press any message in chat to pin it.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF5C6470)
                )
            }
        } else {
            items(pinned, key = { "pin_${it.id}" }) { msg ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8F9FA),
                    border = BorderStroke(1.dp, Color(0xFFE3E5E8))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${msg.authorName.ifBlank { "Member" }} · ${msg.timestamp}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF23A55A),
                                modifier = Modifier.weight(1f)
                            )
                            if (canUnpin) {
                                TextButton(onClick = { onUnpin(msg.id) }) {
                                    Text("Unpin", fontSize = 12.sp, color = Color(0xFFDC2626))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.text.ifBlank { "Shared media attachment" },
                            fontSize = 13.5.sp,
                            color = Color(0xFF313338)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadsTabContent(
    messages: List<ChannelMessage>,
    onOpenThread: (ChannelMessage) -> Unit
) {
    val threads = remember(messages) {
        val replyCounts = messages.mapNotNull { it.threadParentId }.groupingBy { it }.eachCount()
        messages.filter { msg ->
            (replyCounts[msg.id] ?: 0) > 0 || msg.messageType == "thread_starter"
        }.map { it to (replyCounts[it.id] ?: 0) }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Forum,
                    contentDescription = null,
                    tint = Color(0xFF5865F2),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Active Threads (${threads.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
            }
        }
        if (threads.isEmpty()) {
            item {
                Text(
                    text = "No active threads in this channel yet. Start one from '+' -> Thread or long-press any message.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF5C6470)
                )
            }
        } else {
            items(threads, key = { "thr_${it.first.id}" }) { (parent, count) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenThread(parent) },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8F9FA),
                    border = BorderStroke(1.dp, Color(0xFFE3E5E8))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = parent.text.ifBlank { "Discussion thread" },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E1F22),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Started by ${parent.authorName.ifBlank { "Member" }} · $count ${if (count == 1) "reply" else "replies"}",
                            fontSize = 12.sp,
                            color = Color(0xFF5C6470)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LinksTabContent(messages: List<ChannelMessage>) {
    val uriHandler = LocalUriHandler.current
    val linkItems = remember(messages) {
        val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
        buildList {
            messages.forEach { msg ->
                msg.linkUrl?.takeIf { it.isNotBlank() }?.let { add(it to msg.authorName) }
                urlRegex.findAll(msg.text).forEach { m -> add(m.value to msg.authorName) }
            }
        }.distinctBy { it.first }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = Color(0xFF5865F2),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Shared Links (${linkItems.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
            }
        }
        if (linkItems.isEmpty()) {
            item {
                Text(
                    text = "No web links have been shared in this channel yet.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF5C6470)
                )
            }
        } else {
            items(linkItems, key = { "lnk_${it.first}" }) { (url, senderName) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri(url) } },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8F9FA),
                    border = BorderStroke(1.dp, Color(0xFFE3E5E8))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = url,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0066CC),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Shared by ${senderName.ifBlank { "Member" }}",
                            fontSize = 12.sp,
                            color = Color(0xFF5C6470)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilesTabContent(messages: List<ChannelMessage>) {
    val uriHandler = LocalUriHandler.current
    val fileMessages = remember(messages) {
        messages.filter { it.messageType == "file" }.mapNotNull { msg ->
            runCatching {
                val obj = JSONObject(msg.metadataJson.ifBlank { "{}" })
                val url = obj.optString("fileUrl")
                val name = obj.optString("fileName").ifBlank { msg.text.ifBlank { "Attachment" } }
                val bytes = obj.optLong("sizeBytes", 0L)
                if (url.isBlank()) null else Triple(name, url, bytes to msg.authorName)
            }.getOrNull()
        }
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = Color(0xFF5865F2),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Shared Files (${fileMessages.size})",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22)
                )
            }
        }
        if (fileMessages.isEmpty()) {
            item {
                Text(
                    text = "No files have been uploaded in this channel yet.",
                    fontSize = 13.5.sp,
                    color = Color(0xFF5C6470)
                )
            }
        } else {
            items(fileMessages, key = { "file_${it.second}" }) { (name, url, info) ->
                val (sizeBytes, uploader) = info
                val sizeText = if (sizeBytes > 1024 * 1024) {
                    String.format(java.util.Locale.getDefault(), "%.1f MB", sizeBytes / (1024.0 * 1024.0))
                } else {
                    "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { runCatching { uriHandler.openUri(url) } },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8F9FA),
                    border = BorderStroke(1.dp, Color(0xFFE3E5E8))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = Color(0xFF5C6470),
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                            Text(
                                text = "$sizeText · Uploaded by ${uploader.ifBlank { "Member" }}",
                                fontSize = 12.sp,
                                color = Color(0xFF80848E)
                            )
                        }
                    }
                }
            }
        }
    }
}
