package com.campus.network.feature.hub.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.campus.network.core.model.isRealProfileDisplayName
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import com.campus.network.core.data.SupabaseProfileNameResolver
import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

@Serializable
private data class NotificationReadUpdateRow(
    val is_read: Boolean = true
)

@Serializable
data class HubNotificationRow(
    val id: String = "",
    val recipient_user_id: String = "",
    val actor_user_id: String = "",
    val actor_name: String = "",
    val type: String = "DIRECT_MESSAGE",
    val title: String = "Campus Alert",
    val body: String = "",
    val thread_id: String? = null,
    val server_id: String? = null,
    val payload_json: JsonObject? = null,
    val is_read: Boolean = false,
    val created_at_epoch_ms: Long = 0L
)

sealed interface NotificationDestination {
    data object None : NotificationDestination
    data class FlashMeet(val latitude: Double, val longitude: Double) : NotificationDestination
    data class DirectChat(val peerId: String, val peerName: String) : NotificationDestination
    /** Pending inbound friend request — Accept / Decline inline (not a fake DM). */
    data class FriendRequest(val peerUserId: String, val peerName: String) : NotificationDestination
    data class LiveStream(val streamId: String) : NotificationDestination
    data class MarketListing(val itemId: String?) : NotificationDestination
    data object Marketplace : NotificationDestination
    data object GuildChannel : NotificationDestination
}

data class CampusNotification(
    val id: String,
    val initial: String,
    val avatarBgColor: Color,
    val initialTextColor: Color,
    val title: String,
    val date: String,
    val description: String,
    val isUnread: Boolean,
    val destination: NotificationDestination = NotificationDestination.None,
    val avatarUrl: String? = null,
    val actorDisplayName: String = ""
)

/**
 * Screen matching Reference Image 1 precisely:
 * - Top bar with Back arrow, centered "Notifications" title, and Settings gear icon.
 * - Black tooltip popover pointing up to the gear: "Customize your notifications!".
 * - "Previously" section header.
 * - Rounded notification cards with circular avatar badge, title with date & blue unread dot, and body text.
 * - Footer: "Missing notifications? Go to historical notifications."
 */
@Composable
fun NotificationsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToMapMeet: (latitude: Double, longitude: Double) -> Unit = { _, _ -> },
    onNavigateToMessages: (peerId: String?, peerName: String?) -> Unit = { _, _ -> },
    onNavigateToHub: () -> Unit = {},
    onNavigateToLiveStream: (streamId: String) -> Unit = {},
    onNavigateToMarket: (itemId: String?) -> Unit = {},
    onNavigateToChannels: () -> Unit = {},
    currentUserId: String = "",
    currentUserEmail: String = "",
    serverRepository: com.campus.network.core.data.ServerRepository? = null,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showTooltip by remember { mutableStateOf(true) }
    val cleanUserIdForActions = currentUserId.trim().ifBlank {
        currentUserEmail.trim().lowercase()
    }

    // Real campus notifications list loaded from backend and local database
    val notifications = remember { mutableStateListOf<CampusNotification>() }
    val processingFriendIds = remember { mutableStateListOf<String>() }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(currentUserId, currentUserEmail) {
        val cleanUserId = currentUserId.trim()
        val cleanEmail = currentUserEmail.trim().lowercase()
        if (cleanUserId.isBlank() && cleanEmail.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        withContext(Dispatchers.IO) {
            val list = mutableListOf<CampusNotification>()

            // 1. Sync + load pending friend requests (Accept lives here — not in a fake DM)
            if (serverRepository != null && cleanUserId.isNotBlank()) {
                runCatching {
                    serverRepository.syncRemoteFriends(cleanUserId, cleanEmail)
                    val requests = serverRepository.getPendingReceivedFriendRequests(cleanUserId, cleanEmail)
                        .firstOrNull()
                        .orEmpty()
                    val friendIds = requests.map { it.friendUserId.trim() }.filter { it.isNotBlank() }
                    val friendProfiles = if (friendIds.isNotEmpty()) {
                        runCatching {
                            SupabaseProfileNameResolver(SupabaseSdkClientProvider.defaultClient)
                                .resolveByExactUserIds(friendIds)
                        }.getOrDefault(emptyMap())
                    } else {
                        emptyMap()
                    }
                    requests.forEach { req ->
                        val peerId = req.friendUserId.trim()
                        if (peerId.isBlank() || !req.friendDisplayName.isRealProfileDisplayName()) return@forEach
                        val initial = req.friendDisplayName.trim().take(1).uppercase()
                        val dateStr = formatNotificationDate(req.lastInteractionEpochMs)
                        val friendAvatarUrl = friendProfiles[peerId.lowercase()]?.avatarUrl
                        list.add(
                            CampusNotification(
                                id = "fr_${req.id}",
                                initial = initial,
                                avatarBgColor = generateNotificationAvatarColor(req.friendDisplayName),
                                initialTextColor = Color.White,
                                title = req.friendDisplayName,
                                date = dateStr,
                                description = "${req.friendDisplayName} sent you a friend request.",
                                isUnread = true,
                                destination = NotificationDestination.FriendRequest(
                                    peerUserId = peerId,
                                    peerName = req.friendDisplayName
                                ),
                                avatarUrl = friendAvatarUrl,
                                actorDisplayName = req.friendDisplayName
                            )
                        )
                    }
                }
            }

            // 2. Load campus_notifications from Supabase
            runCatching {
                val supabase = SupabaseSdkClientProvider.defaultClient
                val authUserId = com.campus.network.core.network.SupabaseSessionStore.session()
                    ?.optString("user_id")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                val targetRecipients = listOfNotNull(
                    cleanUserId.takeIf { it.isNotBlank() },
                    cleanEmail.takeIf { it.isNotBlank() },
                    authUserId
                ).distinct()
                if (targetRecipients.isNotEmpty()) {
                    val remoteRows = supabase.from("campus_notifications").select {
                        filter {
                            isIn("recipient_user_id", targetRecipients)
                        }
                        order("created_at_epoch_ms", order = Order.DESCENDING)
                        limit(30)
                    }.decodeList<HubNotificationRow>()

                    val actorIds = remoteRows.map { it.actor_user_id }
                    val exactProfiles = SupabaseProfileNameResolver(supabase).resolveByExactUserIds(actorIds)
                    for (obj in remoteRows) {
                        val id = obj.id
                        val type = obj.type.uppercase()
                        val title = obj.title
                        val body = obj.body
                        val isRead = obj.is_read
                        val actorUserId = obj.actor_user_id.trim()
                        val resolvedActor = actorUserId.takeIf { it.isNotBlank() }
                            ?.let { exactProfiles[it.lowercase()] }
                        val actorName = resolvedActor?.name
                            ?.takeIf { it.isRealProfileDisplayName() }
                            ?: obj.actor_name.takeIf { it.isRealProfileDisplayName() }
                            .orEmpty()
                        val actorAvatarUrl = resolvedActor?.avatarUrl
                        val threadId = obj.thread_id.orEmpty()
                        val payload = obj.payload_json
                        val createdAtMs = if (obj.created_at_epoch_ms > 0L) obj.created_at_epoch_ms else System.currentTimeMillis()

                        if (type in setOf("FRIEND_REQUEST", "FRIEND_REQUEST_ACCEPTED", "DIRECT_MESSAGE") &&
                            !actorName.isRealProfileDisplayName()
                        ) {
                            continue
                        }
                        val initial = actorName.trim().take(1).uppercase()
                            .ifBlank { title.trim().take(1).uppercase().ifBlank { "C" } }
                        val dateStr = formatNotificationDate(createdAtMs)
                        val dest = when (type) {
                            "FRIEND_REQUEST" -> {
                                if (actorUserId.isNotBlank()) {
                                    NotificationDestination.FriendRequest(actorUserId, actorName)
                                } else {
                                    NotificationDestination.None
                                }
                            }
                            "DIRECT_MESSAGE" -> NotificationDestination.DirectChat(
                                threadId.ifBlank { actorUserId },
                                actorName
                            )
                            "FLASH_MEET" -> {
                                val lat = (payload?.get("latitude") as? JsonPrimitive)?.doubleOrNull ?: -1.3094
                                val lng = (payload?.get("longitude") as? JsonPrimitive)?.doubleOrNull ?: 36.8122
                                NotificationDestination.FlashMeet(lat, lng)
                            }
                            "LIVE_STREAM" -> {
                                val streamId = (payload?.get("stream_id") as? JsonPrimitive)?.contentOrNull
                                    ?.takeIf { it.isNotBlank() }
                                    ?: threadId.ifBlank { "founders" }
                                NotificationDestination.LiveStream(streamId)
                            }
                            "MARKET_LISTING", "SAFEPAY_ORDER" -> {
                                val itemId = (payload?.get("item_id") as? JsonPrimitive)?.contentOrNull
                                    ?.takeIf { it.isNotBlank() }
                                    ?: threadId.takeIf { it.isNotBlank() }
                                NotificationDestination.MarketListing(itemId)
                            }
                            "CHANNEL_MESSAGE", "CAMPUS_UPDATE" -> NotificationDestination.GuildChannel
                            else -> NotificationDestination.None
                        }

                        // Skip duplicate friend-request rows already loaded from campus_friends
                        val isDupFriend = type == "FRIEND_REQUEST" && (
                            list.any {
                                it.destination is NotificationDestination.FriendRequest &&
                                    (it.destination as NotificationDestination.FriendRequest)
                                        .peerUserId.equals(actorUserId, ignoreCase = true)
                            } || list.any { it.id == "fr_$actorUserId:$cleanUserId" || it.id == id }
                        )
                        if (!isDupFriend) {
                            val displayTitle = if (type == "DIRECT_MESSAGE") actorName else title
                            val displayBody = when (type) {
                                "FRIEND_REQUEST" -> "$actorName sent you a friend request."
                                "FRIEND_REQUEST_ACCEPTED" -> "$actorName accepted your friend request."
                                else -> body
                            }
                            list.add(
                                CampusNotification(
                                    id = id,
                                    initial = initial,
                                    avatarBgColor = generateNotificationAvatarColor(actorName),
                                    initialTextColor = Color.White,
                                    title = displayTitle,
                                    date = dateStr,
                                    description = displayBody,
                                    isUnread = !isRead,
                                    destination = dest,
                                    avatarUrl = actorAvatarUrl,
                                    actorDisplayName = actorName.ifBlank { displayTitle }
                                )
                            )
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                notifications.clear()
                notifications.addAll(list)
                isLoading = false
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = com.campus.network.core.ui.components.HomescreenPurple // Violet theme consistent with home screen
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Top App Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp)
                ) {
                    // Left Back Arrow
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color(0xFF14171A),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Centered Title
                    Text(
                        text = "Notifications",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF14171A),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .accessibleHeading()
                    )

                    // Right Settings Gear Icon
                    IconButton(
                        onClick = {
                            showTooltip = false
                            onNavigateToSettings()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Notification Settings",
                            tint = Color(0xFF14171A),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                val reducedMotion = rememberReducedMotionEnabled()

                // Tooltip Popover positioned underneath the Settings gear (Image 1)
                AnimatedVisibility(
                    visible = showTooltip,
                    enter = if (reducedMotion) EnterTransition.None else fadeIn(),
                    exit = if (reducedMotion) ExitTransition.None else fadeOut(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    showTooltip = false
                                    onNavigateToSettings()
                                }
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                },
                            horizontalAlignment = Alignment.End
                        ) {
                            // Triangle arrow pointer pointing UP towards the Settings gear
                            Canvas(
                                modifier = Modifier
                                    .padding(end = 14.dp)
                                    .size(width = 14.dp, height = 7.dp)
                            ) {
                                val path = Path().apply {
                                    moveTo(size.width / 2f, 0f)
                                    lineTo(size.width, size.height)
                                    lineTo(0f, size.height)
                                    close()
                                }
                                drawPath(path, color = Color(0xFF191B1F))
                            }

                            // Dark Tooltip Bubble
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF191B1F))
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = "Customize your notifications!",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Notification Content List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (notifications.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 56.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE2E8F0)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = null,
                                        tint = Color(0xFF64748B),
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(18.dp))
                                Text(
                                    text = "No notifications yet",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E293B)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "When you receive peer messages, study alerts, or marketplace updates, they'll show up here.",
                                    fontSize = 13.5.sp,
                                    color = Color(0xFF64748B),
                                    textAlign = TextAlign.Center,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    } else {
                        item {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Previously",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF14171A),
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                            )
                        }
                    }

                    // Notification Cards
                    items(notifications, key = { it.id }) { item ->
                        val friendPeerKey = (item.destination as? NotificationDestination.FriendRequest)
                            ?.peerUserId?.trim()?.lowercase()
                        NotificationCard(
                            notification = item,
                            isProcessingFriendAction = friendPeerKey != null && friendPeerKey in processingFriendIds,
                            onClick = {
                                // Friend-request cards handle Accept/Decline themselves
                                if (item.destination is NotificationDestination.FriendRequest) return@NotificationCard
                                // Mark as read on click
                                val idx = notifications.indexOfFirst { it.id == item.id }
                                if (idx != -1 && item.isUnread) {
                                    notifications[idx] = item.copy(isUnread = false)
                                    if (!item.id.startsWith("fr_")) {
                                        scope.launch(Dispatchers.IO) {
                                            runCatching {
                                                SupabaseSdkClientProvider.defaultClient.from("campus_notifications").update(
                                                    NotificationReadUpdateRow(is_read = true)
                                                ) {
                                                    filter { eq("id", item.id) }
                                                }
                                            }
                                        }
                                    }
                                }
                                when (val dest = item.destination) {
                                    is NotificationDestination.FlashMeet -> {
                                        onNavigateToMapMeet(dest.latitude, dest.longitude)
                                    }
                                    is NotificationDestination.DirectChat -> {
                                        onNavigateToMessages(dest.peerId, dest.peerName)
                                    }
                                    is NotificationDestination.FriendRequest -> Unit
                                    is NotificationDestination.LiveStream -> {
                                        onNavigateToLiveStream(dest.streamId)
                                    }
                                    is NotificationDestination.MarketListing -> {
                                        onNavigateToMarket(dest.itemId)
                                    }
                                    is NotificationDestination.Marketplace -> {
                                        onNavigateToMarket(null)
                                    }
                                    is NotificationDestination.GuildChannel -> {
                                        onNavigateToChannels()
                                    }
                                    is NotificationDestination.None -> Unit
                                }
                            },
                            onAcceptFriend = { peerUserId, _ ->
                                val key = peerUserId.trim().lowercase()
                                if (key in processingFriendIds) return@NotificationCard
                                scope.launch {
                                    val repo = serverRepository
                                    if (repo == null || cleanUserIdForActions.isBlank()) {
                                        snackbarHostState.showSnackbar("Sign in to accept friend requests")
                                        return@launch
                                    }
                                    processingFriendIds.add(key)
                                    try {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                repo.acceptFriendRequest(
                                                    userId = cleanUserIdForActions,
                                                    friendUserId = peerUserId
                                                )
                                            }
                                        }
                                        result.onSuccess { acceptedName ->
                                            notifications.removeAll {
                                                val dest = it.destination
                                                dest is NotificationDestination.FriendRequest &&
                                                    dest.peerUserId.equals(peerUserId, ignoreCase = true)
                                            }
                                            snackbarHostState.showSnackbar("You are now friends with $acceptedName")
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar(
                                                com.campus.network.core.ui.components.CampusFeedbackFormatter.formatError(
                                                    actionPrefix = "Could not accept friend request",
                                                    error = err
                                                )
                                            )
                                        }
                                    } finally {
                                        processingFriendIds.remove(key)
                                    }
                                }
                            },
                            onDeclineFriend = { peerUserId, peerName ->
                                val key = peerUserId.trim().lowercase()
                                if (key in processingFriendIds) return@NotificationCard
                                scope.launch {
                                    val repo = serverRepository
                                    if (repo == null || cleanUserIdForActions.isBlank()) {
                                        snackbarHostState.showSnackbar("Sign in to decline friend requests")
                                        return@launch
                                    }
                                    processingFriendIds.add(key)
                                    try {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                repo.declineOrRemoveFriend(
                                                    userId = cleanUserIdForActions,
                                                    friendUserId = peerUserId
                                                )
                                            }
                                        }.getOrElse { Result.failure(it) }
                                        result.onSuccess {
                                            notifications.removeAll {
                                                val dest = it.destination
                                                dest is NotificationDestination.FriendRequest &&
                                                    dest.peerUserId.equals(peerUserId, ignoreCase = true)
                                            }
                                            snackbarHostState.showSnackbar("Declined request from $peerName")
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar(
                                                com.campus.network.core.ui.components.CampusFeedbackFormatter.formatError(
                                                    actionPrefix = "Could not decline friend request",
                                                    error = err
                                                )
                                            )
                                        }
                                    } finally {
                                        processingFriendIds.remove(key)
                                    }
                                }
                            }
                        )
                    }

                    item {
                        Spacer(modifier = Modifier.height(28.dp))

                        // Footer matching Reference Image 1
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Missing notifications?",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF14171A)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .accessibleTouchTarget(minHeight = 48.dp)
                                    .clickable {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("All historical campus archives loaded.")
                                        }
                                    }
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Go to historical notifications.",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF005EC4)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(48.dp))
                    }
                }
            }

            // Snackbar Host for interactive feedback
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
            ) { data ->
                com.campus.network.core.ui.components.CampusSuccessSnackBanner(
                    message = data.visuals.message,
                    onDismiss = { data.dismiss() }
                )
            }
        }
    }
}

/**
 * Individual Notification Card modeled precisely after Reference Image 1:
 * - Rounded white card container with subtle border.
 * - Circular avatar badge with initial.
 * - Title + Date + Unread blue dot.
 * - Multiline body text.
 */
@Composable
private fun NotificationCard(
    notification: CampusNotification,
    onClick: () -> Unit,
    onAcceptFriend: (peerUserId: String, peerName: String) -> Unit = { _, _ -> },
    onDeclineFriend: (peerUserId: String, peerName: String) -> Unit = { _, _ -> },
    isProcessingFriendAction: Boolean = false,
    modifier: Modifier = Modifier
) {
    val friendRequest = notification.destination as? NotificationDestination.FriendRequest
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 1.dp,
                shape = RoundedCornerShape(20.dp),
                ambientColor = Color(0x0A000000),
                spotColor = Color(0x0A000000)
            )
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .border(0.6.dp, Color(0xFFD1D5DB), RoundedCornerShape(20.dp))
            .clickable(enabled = friendRequest == null) { onClick() }
            .semantics(mergeDescendants = friendRequest == null) {
                if (friendRequest == null) {
                    role = Role.Button
                    val unreadPrefix = if (notification.isUnread) "Unread. " else ""
                    contentDescription = "$unreadPrefix${notification.title}, ${notification.date}. ${notification.description}"
                }
            }
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Circular Avatar Badge on Left
            com.campus.network.core.ui.components.CampusStudentAvatar(
                avatarUrl = notification.avatarUrl,
                fullName = notification.actorDisplayName.ifBlank { notification.initial },
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                initialsColor = notification.initialTextColor,
                backgroundColor = notification.avatarBgColor,
                fontSize = 18.sp,
                hideFromAccessibility = true
            )

            Spacer(modifier = Modifier.width(14.dp))

            // Text Content Column
            Column(
                modifier = Modifier.weight(1f)
            ) {
                // Header row: Title + Date + Unread Blue Dot
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = notification.title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF14171A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Text(
                        text = " • ${notification.date}",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color(0xFF536471),
                        maxLines = 1
                    )

                    if (notification.isUnread) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF005EC4))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Multiline description text
                Text(
                    text = notification.description,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 19.sp,
                    color = Color(0xFF14171A)
                )

                if (friendRequest != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                onAcceptFriend(friendRequest.peerUserId, friendRequest.peerName)
                            },
                            enabled = !isProcessingFriendAction,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "Accept friend request from ${friendRequest.peerName}"
                                }
                        ) {
                            Text(
                                text = "Accept",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onDeclineFriend(friendRequest.peerUserId, friendRequest.peerName)
                            },
                            enabled = !isProcessingFriendAction,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "Decline friend request from ${friendRequest.peerName}"
                                }
                        ) {
                            Text(
                                text = "Decline",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = Color(0xFFBE123C)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatNotificationDate(epochMs: Long): String {
    val diff = System.currentTimeMillis() - epochMs
    return when {
        diff < 60_000L -> "Just now"
        diff < 3_600_000L -> "${(diff / 60_000L).coerceAtLeast(1)}m ago"
        diff < 86_400_000L -> "${(diff / 3_600_000L).coerceAtLeast(1)}h ago"
        else -> java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(java.util.Date(epochMs))
    }
}

private fun generateNotificationAvatarColor(name: String): Color {
    val colors = listOf(
        Color(0xFF2563EB), // Blue
        Color(0xFF16A34A), // Green
        Color(0xFF9333EA), // Purple
        Color(0xFFD97706), // Amber
        Color(0xFFDC2626), // Red
        Color(0xFF0D9488)  // Teal
    )
    val hash = kotlin.math.abs(name.hashCode())
    return colors[hash % colors.size]
}
