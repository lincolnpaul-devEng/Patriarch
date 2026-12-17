package com.campus.network.notifications

import android.util.Log
import com.campus.network.call.IncomingCallCoordinator
import com.campus.network.call.IncomingCallService
import com.campus.network.core.data.CallSignalingRepository
import com.campus.network.core.data.ResolvedCampusProfile
import com.campus.network.core.data.SupabaseProfileNameResolver
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.network.SupabaseSessionStore
import com.campus.network.core.ui.notifications.CampusPushType
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Firebase Cloud Messaging (FCM) Service for Patriarch (`com.campus.network`).
 * Works alongside `CampusNotificationPollManager` to route push payloads into
 * the type-tailored Android system notification channels.
 */
class CampusFirebaseMessagingService : FirebaseMessagingService() {
    private val notificationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val appContext = applicationContext
        CampusSystemNotificationCenter.saveFcmToken(appContext, token)
        notificationScope.launch {
            runCatching { SupabaseSessionStore.initialize(appContext) }
            val activeUserId = CampusSystemNotificationCenter.getActiveUserId(appContext)
                ?: SupabaseSessionStore.currentAuthUserId()
                ?: return@launch
            runCatching {
                SupabaseSdkClientProvider.ensureSessionLoaded()
                CallSignalingRepository().registerPushToken(activeUserId, token)
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync rotated FCM token: ${err.message}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val data = remoteMessage.data
        val typeStr = data["type"]?.uppercase() ?: CampusPushType.DIRECT_MESSAGE.name
        val type = runCatching { CampusPushType.valueOf(typeStr) }.getOrDefault(CampusPushType.DIRECT_MESSAGE)

        val title = data["title"] ?: remoteMessage.notification?.title ?: "Patriarch Campus"
        val body = data["body"] ?: remoteMessage.notification?.body ?: "You have a new campus update"

        when (type) {
            CampusPushType.DIRECT_MESSAGE -> {
                val threadId = data["threadId"] ?: data["peerId"] ?: return
                val senderId = data["senderId"] ?: data["peerId"] ?: return
                val senderHandle = data["senderHandle"] ?: "@campus_peer"
                notificationScope.launch {
                    val senderProfile = resolveProfile(senderId) ?: return@launch
                    CampusSystemNotificationCenter.showDirectMessageNotification(
                        context = applicationContext,
                        threadId = threadId,
                        senderName = senderProfile.name,
                        senderHandle = senderHandle,
                        messageText = body,
                        senderUserId = senderId,
                        senderAvatarUrl = senderProfile.avatarUrl
                    )
                }
            }

            CampusPushType.INCOMING_CALL -> {
                val peerId = (data["peerId"] ?: data["callerId"]).orEmpty().trim()
                if (peerId.isBlank()) return
                val sessionId = (data["callSessionId"] ?: data["sessionId"])
                    ?.trim().orEmpty()
                    .ifBlank { "fcm_${peerId}_${System.currentTimeMillis()}" }
                val calleeId = (data["calleeId"] ?: data["recipientUserId"])?.trim()
                val isVideo = data["isVideo"]?.toBooleanStrictOrNull() ?: true
                val createdAtMs = (data["createdAtEpochMs"]?.toLongOrNull() ?: remoteMessage.sentTime)
                    .takeIf { it > 0L } ?: System.currentTimeMillis()
                val payloadName = data["callerName"]?.trim().orEmpty()
                val payloadAvatar = data["callerAvatarUrl"]?.trim()?.takeIf { it.isNotBlank() }

                runCatching { SupabaseSessionStore.initialize(applicationContext) }
                if (!calleeId.isNullOrBlank()) {
                    val activeUser = CampusSystemNotificationCenter.getActiveUserId(applicationContext)
                    val activeEmail = CampusNotificationPollManager.getSavedRecipientEmail(applicationContext)
                    val authUserId = SupabaseSessionStore.currentAuthUserId()
                    if (!IncomingCallCoordinator.isPushIntendedForActiveUser(calleeId, activeUser, activeEmail, authUserId)) {
                        Log.i(TAG, "Ignoring incoming call push meant for another account")
                        return
                    }
                }

                // Resolve verified profile synchronously within a short bound only if payload lacks a real name
                var callerName = payloadName.takeIf { it.isRealProfileDisplayName() }.orEmpty()
                var callerAvatarUrl = payloadAvatar
                if (callerName.isBlank()) {
                    val resolved = runCatching {
                        runBlocking(Dispatchers.IO) {
                            withTimeoutOrNull(2_500L) {
                                SupabaseSdkClientProvider.ensureSessionLoaded()
                                resolveProfile(peerId)
                            }
                        }
                    }.getOrNull()
                    if (resolved != null && resolved.name.isRealProfileDisplayName()) {
                        callerName = resolved.name
                        if (callerAvatarUrl.isNullOrBlank()) {
                            callerAvatarUrl = resolved.avatarUrl
                        }
                    }
                }
                if (!callerName.isRealProfileDisplayName()) {
                    callerName = "Campus Call"
                }

                if (!IncomingCallCoordinator.isIncomingPushFresh(createdAtMs)) {
                    CampusSystemNotificationCenter.showMissedCallNotification(
                        context = applicationContext,
                        peerId = peerId,
                        callerName = callerName,
                        isVideoCall = isVideo,
                        callerAvatarUrl = callerAvatarUrl
                    )
                    return
                }

                // If UI is already resumed in foreground, Realtime / ViewModel presents the in-app call screen
                if (CampusSystemNotificationCenter.isAppInForeground) {
                    return
                }

                IncomingCallService.startRingingSafely(
                    context = applicationContext,
                    sessionId = sessionId,
                    peerId = peerId,
                    callerName = callerName,
                    callerAvatarUrl = callerAvatarUrl,
                    isVideo = isVideo
                )
            }

            CampusPushType.CALL_CANCELLED -> {
                val peerId = (data["peerId"] ?: data["callerId"]).orEmpty().trim()
                val sessionId = (data["callSessionId"] ?: data["sessionId"])?.trim()?.takeIf { it.isNotBlank() }
                val calleeId = (data["calleeId"] ?: data["recipientUserId"])?.trim()
                runCatching { SupabaseSessionStore.initialize(applicationContext) }
                if (!calleeId.isNullOrBlank()) {
                    val activeUser = CampusSystemNotificationCenter.getActiveUserId(applicationContext)
                    val activeEmail = CampusNotificationPollManager.getSavedRecipientEmail(applicationContext)
                    val authUserId = SupabaseSessionStore.currentAuthUserId()
                    if (!IncomingCallCoordinator.isPushIntendedForActiveUser(calleeId, activeUser, activeEmail, authUserId)) {
                        return
                    }
                }

                IncomingCallCoordinator.markTerminated(sessionId)
                IncomingCallService.stopRinging(applicationContext, sessionId)
                CampusSystemNotificationCenter.cancelIncomingCallNotification(applicationContext, peerId, sessionId)

                val reason = data["reason"]?.trim()?.uppercase().orEmpty()
                val callerName = data["callerName"]?.trim().orEmpty()
                val callerAvatar = data["callerAvatarUrl"]?.trim()?.takeIf { it.isNotBlank() }
                val isVideo = data["isVideo"]?.toBooleanStrictOrNull() ?: true
                if (reason !in setOf("DECLINED", "ACCEPTED") && callerName.isRealProfileDisplayName()) {
                    CampusSystemNotificationCenter.showMissedCallNotification(
                        context = applicationContext,
                        peerId = peerId,
                        callerName = callerName,
                        isVideoCall = isVideo,
                        callerAvatarUrl = callerAvatar
                    )
                }
            }

            CampusPushType.FLASH_MEET -> {
                val meetId = data["meetId"]?.takeIf { it.isNotBlank() } ?: return
                val locationName = data["locationName"].orEmpty().ifBlank { "Campus Location" }
                val attendees = data["attendeeCount"]?.toIntOrNull() ?: 1
                val lat = data["latitude"]?.toDoubleOrNull() ?: return
                val lng = data["longitude"]?.toDoubleOrNull() ?: return

                CampusSystemNotificationCenter.showFlashMeetNotification(
                    context = applicationContext,
                    meetId = meetId,
                    title = title,
                    locationName = locationName,
                    attendeeCount = attendees,
                    timeRemainingLabel = data["timeRemaining"].orEmpty().ifBlank { "Starting soon" },
                    latitude = lat,
                    longitude = lng
                )
            }

            CampusPushType.SAFEPAY_ORDER -> {
                val sellerId = data["sellerId"] ?: data["sellerUserId"] ?: return
                val orderRef = data["orderRef"]?.takeIf { it.isNotBlank() } ?: return
                notificationScope.launch {
                    val sellerProfile = resolveProfile(sellerId) ?: return@launch
                    CampusSystemNotificationCenter.showSafePayOrderNotification(
                        context = applicationContext,
                        orderRef = orderRef,
                        itemTitle = data["itemTitle"] ?: title,
                        amountFormatted = data["amount"].orEmpty(),
                        pickupSpotName = data["pickupSpot"].orEmpty().ifBlank { "Designated SafeSpot" },
                        sellerName = sellerProfile.name,
                        statusHeadline = body,
                        sellerUserId = sellerId,
                        sellerAvatarUrl = sellerProfile.avatarUrl
                    )
                }
            }

            CampusPushType.LIVE_STREAM -> {
                val streamId = data["streamId"] ?: data["stream_id"] ?: "live_1"
                val streamTitle = data["streamTitle"] ?: data["title"] ?: body
                val categoryTag = data["category"] ?: "CAMPUS LIVE"
                val viewers = data["viewerCount"]?.toIntOrNull()
                    ?: data["viewer_count"]?.toIntOrNull()
                    ?: 1
                val hostId = data["hostId"] ?: data["broadcasterId"] ?: data["actorUserId"]
                notificationScope.launch {
                    val hostProfile = if (!hostId.isNullOrBlank()) resolveProfile(hostId) else null
                    val hostName = hostProfile?.name ?: data["hostName"].orEmpty().ifBlank { title }
                    CampusSystemNotificationCenter.showLiveStreamNotification(
                        context = applicationContext,
                        streamId = streamId,
                        hostName = hostName,
                        streamTitle = streamTitle,
                        viewerCount = viewers,
                        categoryTag = categoryTag,
                        hostUserId = hostId.orEmpty(),
                        hostAvatarUrl = hostProfile?.avatarUrl
                    )
                }
            }

            CampusPushType.MARKET_LISTING -> {
                val itemId = data["itemId"] ?: data["item_id"] ?: return
                val itemTitle = data["itemTitle"] ?: data["title"] ?: title
                val priceLabel = data["priceLabel"] ?: data["price"].orEmpty()
                val category = data["category"].orEmpty()
                val isUpdate = data["isUpdate"]?.toBooleanStrictOrNull()
                    ?: data["is_update"]?.toBooleanStrictOrNull()
                    ?: false
                val sellerId = data["sellerId"] ?: data["sellerUserId"] ?: data["actorUserId"]
                notificationScope.launch {
                    val sellerProfile = if (!sellerId.isNullOrBlank()) resolveProfile(sellerId) else null
                    val sellerName = sellerProfile?.name ?: data["sellerName"].orEmpty()
                    CampusSystemNotificationCenter.showMarketListingNotification(
                        context = applicationContext,
                        itemId = itemId,
                        title = itemTitle,
                        sellerName = sellerName,
                        priceLabel = priceLabel,
                        category = category,
                        isUpdate = isUpdate,
                        sellerUserId = sellerId.orEmpty(),
                        sellerAvatarUrl = sellerProfile?.avatarUrl
                    )
                }
            }

            CampusPushType.CAMPUS_UPDATE -> {
                CampusSystemNotificationCenter.showCampusUpdateNotification(
                    context = applicationContext,
                    updateId = data["updateId"] ?: "upd_1",
                    guildName = title,
                    headline = body,
                    digestLines = listOf(body)
                )
            }

            CampusPushType.FRIEND_REQUEST -> {
                val peerId = data["peerId"] ?: data["actorUserId"] ?: return
                notificationScope.launch {
                    val peerProfile = resolveProfile(peerId) ?: return@launch
                    CampusSystemNotificationCenter.showFriendRequestNotification(
                        context = applicationContext,
                        peerUserId = peerId,
                        peerName = peerProfile.name,
                        serverId = data["serverId"],
                        body = body,
                        peerAvatarUrl = peerProfile.avatarUrl
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        notificationScope.cancel()
        super.onDestroy()
    }

    private suspend fun resolveProfile(userId: String): ResolvedCampusProfile? =
        try {
            val cleanId = userId.trim()
            if (cleanId.isEmpty()) null
            else SupabaseProfileNameResolver(SupabaseSdkClientProvider.defaultClient)
                .resolveByExactUserIds(listOf(cleanId))[cleanId.lowercase()]
        } catch (error: Exception) {
            Log.w(TAG, "Could not resolve a notification profile from campusprofile", error)
            null
        }

    private companion object {
        const val TAG = "CampusFcmService"
    }
}
