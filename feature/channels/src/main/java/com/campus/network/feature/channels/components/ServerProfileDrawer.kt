package com.campus.network.feature.channels.components

import com.campus.network.core.ui.components.HomescreenOrange
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.OutlinedTextField
import com.campus.network.core.model.ServerBan
import com.campus.network.core.model.ServerMemberSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.campus.network.feature.channels.model.ServerMemberItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.feature.channels.ServerItem

/**
 * Pixel-Perfect Server Profile Bottom Sheet Drawer matching:
 * - uploaded_media_0_1792144247758.png
 * - uploaded_media_1_1792144247758.png
 *
 * Features:
 * - Server avatar squircle, home icon, server name, category pill
 * - Online / member count indicators
 * - Quick Action Buttons: Boosts, Invite, Notifications
 * - Grouped Card 1: Mark As Read, Browse Channels
 * - Grouped Card 2: Edit Per-server Profile, Server Tag, Show All Channels switch,
 *   Hide Muted Channels switch, Allow Direct Messages switch, Allow Message Requests switch,
 *   Report Server, Leave Server
 *
 * ZERO EMOJI POLICY: Strictly vector icons and typography across all UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerProfileDrawer(
    isOpen: Boolean,
    server: ServerItem,
    userProfile: com.campus.network.feature.channels.model.PerServerProfile? = null,
    members: List<ServerMemberItem> = emptyList(),
    isOwner: Boolean = false,
    canModerate: Boolean = false,
    memberSettings: ServerMemberSettings = ServerMemberSettings(serverId = server.id),
    hasUserBoosted: Boolean = false,
    serverBans: List<ServerBan> = emptyList(),
    onDismiss: () -> Unit,
    onInviteClick: () -> Unit,
    onMarkAsReadClick: () -> Unit,
    onBrowseChannelsClick: () -> Unit,
    onEditProfileClick: () -> Unit,
    onMembersClick: () -> Unit = {},
    onLeaveServerClick: () -> Unit,
    onDeleteServerClick: () -> Unit = {},
    onCreateChannelClick: () -> Unit = {},
    onRulesClick: () -> Unit = {},
    onEditServerSettingsClick: () -> Unit = {},
    onNotificationSettingChange: (String) -> Unit = {},
    onMemberSettingsChange: (ServerMemberSettings) -> Unit = {},
    onToggleBoost: () -> Unit = {},
    onSubmitReport: (reason: String, details: String) -> Unit = { _, _ -> },
    onLoadBans: () -> Unit = {},
    onUnbanMember: (userId: String) -> Unit = {},
    onTransferOwnership: (newOwnerUserId: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!isOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val showAllChannels = memberSettings.showAllChannels
    val hideMutedChannels = memberSettings.hideMutedChannels
    val allowDirectMessages = memberSettings.allowDirectMessages
    val allowMessageRequests = memberSettings.allowMessageRequests

    var showBoostsDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var selectedNotificationSetting by remember(server.id, memberSettings.notificationLevel) {
        mutableStateOf(memberSettings.notificationLevel)
    }
    var showReportDialog by remember { mutableStateOf(false) }
    var selectedReportReason by remember { mutableStateOf("Spam or Advertising") }
    var reportDetails by remember { mutableStateOf("") }
    var showBansDialog by remember { mutableStateOf(false) }
    var showTransferOwnershipDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showLeaveConfirmation by remember { mutableStateOf(false) }

    val onlineCount = members.count { it.isOnline }
    val totalCount = if (members.isNotEmpty()) {
        members.size
    } else {
        server.memberCount.coerceAtLeast(1)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HomescreenOrange,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFE3E5E8))
                )
            }
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("${server.name} Server Menu")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.Start
        ) {

                // Server Avatar
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (server.iconResName.startsWith("http")) {
                        coil.compose.AsyncImage(
                            model = server.iconResName,
                            contentDescription = server.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(resolveServerDrawableRes(server.iconResName)),
                            contentDescription = server.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Server Name Row with Purple House/Flower Icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF3E8FF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            tint = Color(0xFFA855F7),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = server.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1F22),
                        letterSpacing = (-0.3).sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Category Pill (e.g. Community Server)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF2F3F5)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            tint = Color(0xFF5C6470),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${server.categoryText} Server",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF5C6470)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Online / Members Stats
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF23A55A))
                    )
                    Text(
                        text = "$onlineCount Online",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF5C6470)
                    )
                    Text(
                        text = "·",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF80848E)
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF80848E))
                    )
                    Text(
                        text = "$totalCount ${if (totalCount == 1) "Member" else "Members"}",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF5C6470)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 3 Top Quick Action Squircle Buttons (Boosts, Invite, Notifications)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Boosts Button
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .accessibleTouchTarget(minHeight = 56.dp)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable { showBoostsDialog = true }
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFF2F3F5)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Diamond,
                                    contentDescription = null,
                                    tint = Color(0xFFBE185D),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${server.boostCount} ${if (server.boostCount == 1) "Boost" else "Boosts"}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E1F22)
                        )
                    }

                    // Invite Button
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .accessibleTouchTarget(minHeight = 56.dp)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(onClick = onInviteClick)
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFF2F3F5)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = null,
                                    tint = Color(0xFF1E1F22),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Invite",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E1F22)
                        )
                    }

                    // Notifications Button
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .accessibleTouchTarget(minHeight = 56.dp)
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable { showNotificationsDialog = true }
                    ) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFF2F3F5)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = Color(0xFF1E1F22),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Notifications",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF1E1F22)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Grouped Card 1: Mark As Read, Browse Channels
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8F9FA)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onMarkAsReadClick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mark As Read",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onBrowseChannelsClick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Browse Channels",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }

                        if (isOwner) {
                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onCreateChannelClick)
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Create Channel",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF5865F2)
                                )
                            }

                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onEditServerSettingsClick()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        tint = Color(0xFF5865F2),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Server Settings",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF5865F2)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onRulesClick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Server Rules & Conduct",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onMembersClick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Server Members",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Grouped Card 2: Per-server settings, toggles, report, leave
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8F9FA)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Edit Per-server Profile
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onEditProfileClick)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Edit Per-server Profile",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22)
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        // Server Tag with Leaf Vector Badge
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onEditProfileClick)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // ZERO EMOJI POLICY: Vector Leaf Icon + Server Tag
                            val tagColor = Color(userProfile?.tagColorHex ?: 0xFFEAB308)
                            val tagText = userProfile?.tag?.ifBlank { null }
                                ?: server.name.split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString("").ifBlank { "CAMP" }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFF2F3F5))
                                    .border(1.dp, Color(0xFFE3E5E8), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Eco,
                                        contentDescription = null,
                                        tint = tagColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = tagText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E1F22)
                                    )
                                }
                            }

                            Text(
                                text = "Server Tag",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22),
                                modifier = Modifier.weight(1f)
                            )
                            if (userProfile?.nickname?.isNotBlank() == true) {
                                Text(
                                    text = userProfile.nickname,
                                    fontSize = 13.sp,
                                    color = Color(0xFF5C6470)
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        // Show All Channels Switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .toggleable(
                                    value = showAllChannels,
                                    role = Role.Switch,
                                    onValueChange = { next ->
                                        onMemberSettingsChange(memberSettings.copy(showAllChannels = next))
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Show All Channels",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22),
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = showAllChannels,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF4F46E5)
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        // Hide Muted Channels Switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .toggleable(
                                    value = hideMutedChannels,
                                    role = Role.Switch,
                                    onValueChange = { next ->
                                        onMemberSettingsChange(memberSettings.copy(hideMutedChannels = next))
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hide Muted Channels",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22),
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = hideMutedChannels,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF4F46E5)
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        // Allow Direct Messages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .toggleable(
                                    value = allowDirectMessages,
                                    role = Role.Switch,
                                    onValueChange = { next ->
                                        onMemberSettingsChange(memberSettings.copy(allowDirectMessages = next))
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Allow Direct Messages",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1E1F22)
                                )
                                Text(
                                    text = "Anyone in the server can message you",
                                    fontSize = 12.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                            Switch(
                                checked = allowDirectMessages,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF4F46E5)
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                        // Allow Message Requests
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .toggleable(
                                    value = allowMessageRequests,
                                    role = Role.Switch,
                                    onValueChange = { next ->
                                        onMemberSettingsChange(memberSettings.copy(allowMessageRequests = next))
                                    }
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Allow Message Requests",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1E1F22)
                                )
                                Text(
                                    text = "Filter messages from members you may not know",
                                    fontSize = 12.sp,
                                    color = Color(0xFF5C6470)
                                )
                            }
                            Switch(
                                checked = allowMessageRequests,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF4F46E5)
                                )
                            )
                        }

                        if (canModerate || isOwner) {
                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onLoadBans()
                                        showBansDialog = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Banned Members",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1E1F22)
                                )
                            }
                        }

                        if (!isOwner) {
                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            // Report Server
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showReportDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Report Server",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF1E1F22)
                                )
                            }

                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            // Leave Server
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showLeaveConfirmation = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Leave Server",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDA373C)
                                )
                            }
                        } else {
                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            // Transfer Ownership
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showTransferOwnershipDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Transfer Ownership",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFD97706)
                                )
                            }

                            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

                            // Delete Server
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDeleteConfirmation = true }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Delete Server",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFDA373C)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }

    if (showBoostsDialog) {
        ServerBoostDialog(
            serverName = server.name,
            boostCount = server.boostCount,
            hasUserBoosted = hasUserBoosted,
            onDismiss = { showBoostsDialog = false },
            onToggleBoost = onToggleBoost
        )
    }

    if (showBansDialog) {
        BannedMembersDialog(
            bans = serverBans,
            onDismiss = { showBansDialog = false },
            onUnban = onUnbanMember
        )
    }

    if (showTransferOwnershipDialog) {
        TransferOwnershipDialog(
            serverName = server.name,
            eligibleMembers = members.filterNot { it.isSelf || it.role.isOwner },
            onDismiss = { showTransferOwnershipDialog = false },
            onConfirmTransfer = { newOwnerUserId ->
                showTransferOwnershipDialog = false
                onTransferOwnership(newOwnerUserId)
            }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = {
                Text(
                    text = "Notification Settings",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color(0xFF1E1F22)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("All Messages", "Only @mentions", "Nothing").forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .selectable(
                                    selected = (selectedNotificationSetting == option),
                                    role = Role.RadioButton,
                                    onClick = { selectedNotificationSetting = option }
                                )
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = (selectedNotificationSetting == option),
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF4F46E5))
                            )
                            Text(
                                text = option,
                                fontSize = 14.5.sp,
                                color = Color(0xFF1E1F22),
                                fontWeight = if (selectedNotificationSetting == option) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onNotificationSettingChange(selectedNotificationSetting)
                        showNotificationsDialog = false
                    }
                ) {
                    Text("Save", color = Color(0xFF5865F2), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNotificationsDialog = false }) {
                    Text("Cancel", color = Color(0xFF5C6470))
                }
            },
            containerColor = HomescreenOrange,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = {
                Text(
                    text = "Report Server",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = Color(0xFF1E1F22)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Why are you reporting this server?",
                        fontSize = 13.sp,
                        color = Color(0xFF5C6470)
                    )
                    listOf("Spam or Advertising", "Harassment or Hate Speech", "Academic Dishonesty", "Inappropriate Content", "Other").forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .selectable(
                                    selected = (selectedReportReason == reason),
                                    role = Role.RadioButton,
                                    onClick = { selectedReportReason = reason }
                                )
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = (selectedReportReason == reason),
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFDC2626))
                            )
                            Text(
                                text = reason,
                                fontSize = 14.sp,
                                color = Color(0xFF1E1F22)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Details (optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReportDialog = false
                        onSubmitReport(selectedReportReason, reportDetails)
                        reportDetails = ""
                    }
                ) {
                    Text("Submit Report", color = Color(0xFFDA373C), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel", color = Color(0xFF5C6470))
                }
            },
            containerColor = HomescreenOrange,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmation = false },
            title = {
                Text("Delete Server", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFDA373C))
            },
            text = {
                Text("Are you sure you want to delete '${server.name}'? This action is permanent and cannot be undone.", fontSize = 14.sp, color = Color(0xFF5C6470))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmation = false
                        onDeleteServerClick()
                    }
                ) {
                    Text("Delete Server", color = Color(0xFFDA373C), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmation = false }) {
                    Text("Cancel", color = Color(0xFF5C6470))
                }
            },
            containerColor = HomescreenOrange,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showLeaveConfirmation) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirmation = false },
            title = {
                Text("Leave Server", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF1E1F22))
            },
            text = {
                Text("Are you sure you want to leave '${server.name}'? You will need an invite link to rejoin.", fontSize = 14.sp, color = Color(0xFF5C6470))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirmation = false
                        onLeaveServerClick()
                    }
                ) {
                    Text("Leave Server", color = Color(0xFFDA373C), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirmation = false }) {
                    Text("Cancel", color = Color(0xFF5C6470))
                }
            },
            containerColor = HomescreenOrange,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

private fun resolveServerDrawableRes(name: String): Int {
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
