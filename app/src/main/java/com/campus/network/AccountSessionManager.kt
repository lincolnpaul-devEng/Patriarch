package com.campus.network

import android.content.Context
import coil.Coil
import com.campus.network.call.IncomingCallService
import com.campus.network.core.data.CallSignalingRepository
import com.campus.network.core.data.SyncWatermarkStore
import com.campus.network.core.model.stableUserId
import com.campus.network.core.network.StreamChatEngine
import com.campus.network.core.network.SupabaseGoogleAuthClient
import com.campus.network.core.network.SupabaseSessionStore
import com.campus.network.core.network.call.StreamVideoClientHost
import com.campus.network.core.ui.components.MoodCheckIn
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.feature.channels.ChannelsViewModel
import com.campus.network.feature.hub.socialfeed.SocialFeedViewModel
import com.campus.network.feature.messages.MessagesViewModel
import com.campus.network.feature.profile.ProfileViewModel
import com.campus.network.notifications.CampusDeltaSyncWorker
import com.campus.network.notifications.CampusNotificationPollManager
import com.campus.network.notifications.SyncRetryWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single authoritative session boundary coordinator (WhatsApp / Messenger UserSession pattern).
 * Guarantees synchronous teardown of active ViewModels, sockets, auth tokens, Room cache,
 * watermarks, and notifications before a logout finishes or a different account logs in.
 */
object AccountSessionManager {

    suspend fun signOutCompletely(
        context: Context,
        container: AppContainer?,
        authClient: SupabaseGoogleAuthClient,
        streamChatEngine: StreamChatEngine?,
        messagesViewModel: MessagesViewModel?,
        channelsViewModel: ChannelsViewModel?,
        profileViewModel: ProfileViewModel?,
        socialFeedViewModel: SocialFeedViewModel? = null
    ) {
        val appContext = context.applicationContext

        // 0. Publish offline presence while the outgoing account JWT is still valid
        val outgoingUserId = container?.studentProfileRepository?.studentProfile?.value?.stableUserId().orEmpty()
        if (outgoingUserId.isNotBlank()) {
            runCatching { container?.userPresenceRepository?.publishPresence(outgoingUserId, isOnline = false) }
        }

        // 1. Stop user-scoped ViewModels and realtime coordinators FIRST
        messagesViewModel?.clearSession()
        channelsViewModel?.clearSession()
        socialFeedViewModel?.clearSession()
        container?.liveStreamRealtimeCoordinator?.stop()
        container?.mapRealtimeCoordinator?.stop()
        profileViewModel?.resetDeletionState()

        // 2. Stop & clear notifications, incoming call ringing, and unregister this device's FCM token
        val activeToken = CampusSystemNotificationCenter.getFcmToken(appContext)
        if (outgoingUserId.isNotBlank() && !activeToken.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                runCatching { CallSignalingRepository().unregisterPushToken(outgoingUserId, activeToken) }
            }
        }
        IncomingCallService.stopRinging(appContext, null)
        CampusNotificationPollManager.pauseForegroundPolling()
        CampusNotificationPollManager.setRecipientUserId(appContext, null, null)
        CampusSystemNotificationCenter.setActiveUserId(appContext, null)
        CampusSystemNotificationCenter.cancelAllUserNotifications(appContext)

        // 3. Clear session-scoped feature state
        MoodCheckIn.clearActiveUser()
        container?.moodCheckInRepository?.clearSession()

        // 4. Cancel background sync WorkManager jobs
        CampusDeltaSyncWorker.cancel(appContext)
        SyncRetryWorker.cancel(appContext)

        // 5. Disconnect Stream Chat & Stream Video sockets
        runCatching { streamChatEngine?.disconnect(flushPersistence = true) }
        runCatching { StreamVideoClientHost.disconnect() }

        // 6. Synchronously clear persisted + SDK auth tokens
        authClient.signOutAndAwait()
        SupabaseSessionStore.setLastActiveAccountId(null)

        // 7. Wipe local Room database, repository caches, watermarks, and image memory cache
        withContext(Dispatchers.IO) {
            runCatching { container?.database?.clearAllTables() }
        }
        runCatching { container?.serverRepository?.clearLocalCache() }
        runCatching { SyncWatermarkStore.clearAllWatermarks() }
        runCatching { Coil.imageLoader(appContext).memoryCache?.clear() }

        // 8. Reset StudentProfileRepository StateFlows LAST (after SQLite is already empty)
        container?.studentProfileRepository?.signOut()
    }

    suspend fun prepareForAccountLogin(
        context: Context,
        container: AppContainer?,
        newAccountKey: String,
        streamChatEngine: StreamChatEngine?,
        messagesViewModel: MessagesViewModel?,
        channelsViewModel: ChannelsViewModel?,
        socialFeedViewModel: SocialFeedViewModel? = null
    ) {
        val appContext = context.applicationContext
        val cleanAccount = newAccountKey.trim().lowercase()
        val previousAccount = SupabaseSessionStore.getLastActiveAccountId()?.lowercase()

        if (!previousAccount.isNullOrBlank() && previousAccount != cleanAccount) {
            messagesViewModel?.clearSession()
            channelsViewModel?.clearSession()
            socialFeedViewModel?.clearSession()
            runCatching { streamChatEngine?.disconnect(flushPersistence = true) }
            runCatching { StreamVideoClientHost.disconnect() }
            withContext(Dispatchers.IO) {
                runCatching { container?.database?.clearAllTables() }
            }
            runCatching { container?.serverRepository?.clearLocalCache() }
            runCatching { SyncWatermarkStore.clearAllWatermarks() }
            CampusSystemNotificationCenter.setActiveUserId(appContext, null)
            CampusSystemNotificationCenter.cancelAllUserNotifications(appContext)
            runCatching { Coil.imageLoader(appContext).memoryCache?.clear() }
        }

        if (cleanAccount.isNotBlank()) {
            SupabaseSessionStore.setLastActiveAccountId(cleanAccount)
        }
        CampusDeltaSyncWorker.schedule(appContext)
        SyncRetryWorker.schedule(appContext)
        CampusNotificationPollManager.resumeForegroundPolling(appContext)
    }
}
