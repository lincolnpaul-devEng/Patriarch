package com.campus.network.core.ui.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.campus.network.core.model.isRealProfileDisplayName
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class CampusPushType {
    DIRECT_MESSAGE,
    INCOMING_CALL,
    CALL_CANCELLED,
    FLASH_MEET,
    SAFEPAY_ORDER,
    LIVE_STREAM,
    MARKET_LISTING,
    CAMPUS_UPDATE,
    FRIEND_REQUEST
}

data class CampusInlineReplyEvent(
    val threadId: String,
    val peerName: String,
    val replyText: String,
    val timestampLabel: String
)

data class CampusMarkReadEvent(
    val threadId: String
)

sealed interface CampusNotificationDeepLink {
    data class OpenDirectChat(val threadId: String, val peerName: String) : CampusNotificationDeepLink
    data class OpenIncomingCall(
        val peerId: String,
        val peerName: String,
        val isVideo: Boolean,
        val callSessionId: String? = null,
        val peerAvatarUrl: String? = null,
        val autoAccept: Boolean = false
    ) : CampusNotificationDeepLink
    data class OpenFlashMeetOnMap(val latitude: Double, val longitude: Double, val title: String) : CampusNotificationDeepLink
    data class OpenSharedLocation(val token: String) : CampusNotificationDeepLink
    data class OpenSafePayMarketplace(val itemId: String?, val orderRef: String?) : CampusNotificationDeepLink
    data class OpenLiveStream(val streamId: String?) : CampusNotificationDeepLink
    data class OpenGuildChannels(val channelId: String?) : CampusNotificationDeepLink
    data class OpenServerInvite(val code: String) : CampusNotificationDeepLink
    data class OpenFriendRequest(
        val peerId: String,
        val peerName: String,
        val serverId: String? = null
    ) : CampusNotificationDeepLink
}

data class QueuedNotificationBubble(
    val senderName: String,
    val text: String,
    val timestampMs: Long,
    val isSelf: Boolean = false
)

/**
 * Central Android System Notification Engine for Patriarch.
 * Supports:
 * 1. WhatsApp-Style Direct & Guild Message Notifications (`MessagingStyle` + `RemoteInput` Inline Reply + `Mark as Read`)
 * 2. Incoming Audio & Video Call Notifications (`CallStyle.forIncomingCall` with Answer & Decline)
 * 3. Map Flash-Meet Proximity Notifications (`BigTextStyle` with "Open on Map" & "Check In")
 * 4. Marketplace SafePay Escrow Notifications (`BigPictureStyle` with "Scan QR" & "Message Seller")
 * 5. Campus Live Stream Broadcast Notifications (`BigPictureStyle` with "Watch Live")
 * 6. Academic & Guild Update Digest Notifications (`InboxStyle`)
 */
object CampusSystemNotificationCenter {

    const val CHANNEL_DIRECT_MESSAGES = "campus_channel_messages"
    const val CHANNEL_INCOMING_CALLS = "campus_channel_calls_v2"
    const val CHANNEL_INCOMING_CALLS_FALLBACK = "campus_channel_calls_fallback_v2"
    private const val LEGACY_CHANNEL_INCOMING_CALLS = "campus_channel_calls"
    const val CHANNEL_FLASH_MEETS = "campus_channel_flash_meets"
    const val CHANNEL_SAFEPAY_MARKET = "campus_channel_safepay"
    const val CHANNEL_LIVE_STREAMS = "campus_channel_live_streams"
    const val CHANNEL_CAMPUS_UPDATES = "campus_channel_updates"

    const val ACTION_INLINE_REPLY = "com.campus.network.action.INLINE_REPLY"
    const val ACTION_MARK_AS_READ = "com.campus.network.action.MARK_AS_READ"
    const val ACTION_DECLINE_CALL = "com.campus.network.action.DECLINE_CALL"
    const val ACTION_CHECK_IN_MEET = "com.campus.network.action.CHECK_IN_MEET"

    const val KEY_TEXT_REPLY = "key_whatsapp_style_inline_reply"

    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_PUSH_TYPE = "extra_push_type"
    const val EXTRA_THREAD_ID = "extra_thread_id"
    const val EXTRA_PEER_NAME = "extra_peer_name"
    const val EXTRA_PEER_HANDLE = "extra_peer_handle"
    const val EXTRA_IS_VIDEO_CALL = "extra_is_video_call"
    const val EXTRA_CALL_SESSION_ID = "extra_call_session_id"
    const val EXTRA_AUTO_ACCEPT_CALL = "extra_auto_accept_call"
    const val EXTRA_PEER_AVATAR_URL = "extra_peer_avatar_url"
    const val EXTRA_LATITUDE = "extra_latitude"
    const val EXTRA_LONGITUDE = "extra_longitude"
    const val EXTRA_MEET_TITLE = "extra_meet_title"
    const val EXTRA_ORDER_REF = "extra_order_ref"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_STREAM_ID = "extra_stream_id"
    const val EXTRA_CHANNEL_ID = "extra_channel_id"
    const val EXTRA_SERVER_ID = "extra_server_id"
    const val EXTRA_PEER_USER_ID = "extra_peer_user_id"

    private const val GROUP_KEY_MESSAGES = "com.campus.network.GROUP_DIRECT_MESSAGES"
    private const val MESSAGE_GROUP_SUMMARY_ID = 1000
    private const val AVATAR_SIZE_PX = 144
    private const val MAX_AVATAR_BYTES = 8L * 1024L * 1024L

    private const val PREFS_NAME = "campus_notification_prefs"
    private const val KEY_PUSH_ENABLED = "push_notifications_enabled"
    private const val KEY_FCM_TOKEN = "fcm_registration_token"
    private const val KEY_ACTIVE_USER_ID = "active_user_id_for_inbox"

    private data class ThreadPeerAvatar(
        val userId: String,
        val avatarUrl: String?
    )

    /**
     * Tracks the threadId of the Direct Chat currently open and visible on screen.
     * When non-null, incoming messages for that exact thread do not trigger a noisy heads-up banner.
     */
    @Volatile
    var activeVisibleThreadId: String? = null

    /**
     * Tracks the streamId of the Live Stream Watch Room currently open and visible on screen.
     * When non-null, duplicate notifications for that active stream are suppressed.
     */
    @Volatile
    var activeVisibleStreamId: String? = null

    /**
     * Tracks whether the UI is currently resumed/started in the foreground.
     * Incoming calls when false trigger the foreground service + lock-screen/FSI flow.
     */
    @Volatile
    var isAppInForeground: Boolean = false

    /**
     * Hook registered by [com.campus.network.CampusApplication] so core/feature modules can stop
     * `IncomingCallService` when a call is answered/declined from inside the app.
     */
    @Volatile
    var activeIncomingCallStopHandler: ((Context, String?) -> Unit)? = null

    private val threadHistories = ConcurrentHashMap<String, MutableList<QueuedNotificationBubble>>()
    private val threadSenderNames = ConcurrentHashMap<String, String>()
    private val threadPeerAvatars = ConcurrentHashMap<String, ThreadPeerAvatar>()
    private val pendingInlineReplies = ConcurrentHashMap<String, MutableList<CampusInlineReplyEvent>>()
    private val sessionGeneration = AtomicLong(0L)

    @Volatile
    private var activeUserIdMemory: String? = null

    @Volatile
    private var activeUserAvatarUrl: String? = null

    private val notificationIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val avatarHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * In-memory LruCaches for notification avatar and banner bitmaps so repeated messages
     * or inline replies reuse pre-rendered Bitmaps in O(1) with zero GC churn.
     */
    private val avatarBitmapCache = object : android.util.LruCache<String, Bitmap>(24) {}
    private val bannerBitmapCache = object : android.util.LruCache<String, Bitmap>(8) {}

    private val _inlineRepliesFlow = MutableSharedFlow<CampusInlineReplyEvent>(extraBufferCapacity = 32)
    val inlineRepliesFlow: SharedFlow<CampusInlineReplyEvent> = _inlineRepliesFlow.asSharedFlow()

    private val _markReadFlow = MutableSharedFlow<CampusMarkReadEvent>(extraBufferCapacity = 32)
    val markReadFlow: SharedFlow<CampusMarkReadEvent> = _markReadFlow.asSharedFlow()

    // replay = 1 ensures cold-start notification taps emitted in MainActivity.onCreate()
    // are buffered until MainAppScreen mounts its LaunchedEffect collector.
    private val _deepLinkFlow = MutableSharedFlow<CampusNotificationDeepLink>(
        replay = 1,
        extraBufferCapacity = 16
    )
    val deepLinkFlow: SharedFlow<CampusNotificationDeepLink> = _deepLinkFlow.asSharedFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun consumeDeepLink() {
        _deepLinkFlow.resetReplayCache()
    }

    fun ensureChannelsCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_INCOMING_CALLS) }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringtoneAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(
                CHANNEL_DIRECT_MESSAGES,
                "Direct & Guild Messages",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant messages and mentions with inline reply support"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 90, 180)
            },
            NotificationChannel(
                CHANNEL_INCOMING_CALLS,
                "Incoming Audio & Video Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alerts while IncomingCallService plays your ringtone"
                // IncomingCallService plays the live looping ringtone directly so channel sound is null.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
            NotificationChannel(
                CHANNEL_INCOMING_CALLS_FALLBACK,
                "Incoming Calls (Fallback Ring)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Heads-up incoming call ringtone when background service launch is restricted"
                setSound(ringtoneUri, ringtoneAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 300, 500, 300, 500)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
            NotificationChannel(
                CHANNEL_FLASH_MEETS,
                "Map Flash-Meets & Campus Radar",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Live study sprints, hackathons, and campus quad meetups near you"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_SAFEPAY_MARKET,
                "SafePay Escrow & Marketplace Orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Escrow payment locks, QR handoff verification, and buyer messages"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_LIVE_STREAMS,
                "Campus Live Streams & Stories",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when verified students or guilds go live on campus"
            },
            NotificationChannel(
                CHANNEL_CAMPUS_UPDATES,
                "Academic & Guild Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Course-mate matches, helper reputation rewards, and server announcements"
            }
        )

        manager.createNotificationChannels(channels)
    }

    fun isPushEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_PUSH_ENABLED, true)
    }

    fun setPushEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PUSH_ENABLED, enabled)
            .apply()
    }

    fun saveFcmToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FCM_TOKEN, token)
            .apply()
    }

    fun getFcmToken(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FCM_TOKEN, null)
    }

    fun setActiveUserId(context: Context, userId: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newId = userId?.trim().orEmpty()
        val previousId = activeUserIdMemory
            ?: prefs.getString(KEY_ACTIVE_USER_ID, null)?.trim().orEmpty()
        if (newId.isBlank() || !newId.equals(previousId, ignoreCase = true)) {
            sessionGeneration.incrementAndGet()
            threadHistories.clear()
            threadSenderNames.clear()
            threadPeerAvatars.clear()
            activeUserAvatarUrl = null
            synchronized(avatarBitmapCache) {
                avatarBitmapCache.evictAll()
            }
        }
        activeUserIdMemory = newId.ifBlank { null }
        prefs.edit()
            .putString(KEY_ACTIVE_USER_ID, newId)
            .apply()
    }

    fun setActiveUserProfile(context: Context, userId: String?, avatarUrl: String?) {
        setActiveUserId(context, userId)
        if (!activeUserIdMemory.isNullOrBlank()) {
            activeUserAvatarUrl = sanitizeHttpAvatarUrl(avatarUrl)
        }
    }

    fun cancelAllUserNotifications(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancelAll()
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return runCatching { manager.canUseFullScreenIntent() }.getOrDefault(false)
    }

    fun createManageFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
    }

    fun incomingCallNotificationId(peerId: String, callSessionId: String? = null): Int {
        val key = callSessionId?.trim()?.takeIf { it.isNotBlank() } ?: peerId.trim()
        return 2001 + ((key.hashCode() and 0x7FFFFFFF) % 900)
    }

    fun cancelIncomingCallNotification(context: Context, peerId: String, callSessionId: String? = null) {
        val cleanPeer = peerId.trim()
        val cleanSession = callSessionId?.trim()?.takeIf { it.isNotBlank() }
        val mgr = NotificationManagerCompat.from(context)
        runCatching {
            if (cleanSession != null) {
                mgr.cancel(incomingCallNotificationId(cleanPeer, cleanSession))
            }
            if (cleanPeer.isNotBlank()) {
                mgr.cancel(incomingCallNotificationId(cleanPeer, null))
            }
            activeIncomingCallStopHandler?.invoke(context.applicationContext, cleanSession)
        }
    }

    fun getActiveUserId(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_USER_ID, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun consumePendingInlineReplies(threadId: String): List<CampusInlineReplyEvent> {
        return pendingInlineReplies.remove(threadId) ?: emptyList()
    }

    fun consumeAllPendingInlineReplies(): List<CampusInlineReplyEvent> {
        val all = mutableListOf<CampusInlineReplyEvent>()
        val keys = pendingInlineReplies.keys.toList()
        for (k in keys) {
            pendingInlineReplies.remove(k)?.let { all.addAll(it) }
        }
        return all
    }

    /**
     * 1. WHATSAPP-STYLE DIRECT MESSAGE & GUILD MENTION NOTIFICATION
     * Uses `NotificationCompat.MessagingStyle` with stacked conversation history,
     * circular sender avatar, inline `RemoteInput` Reply button, and `Mark as Read`.
     */
    fun showDirectMessageNotification(
        context: Context,
        threadId: String,
        senderName: String,
        senderHandle: String = "",
        messageText: String,
        conversationTitle: String? = null,
        avatarColorArgb: Int = 0xFF014784.toInt(),
        isSilentUpdate: Boolean = false,
        senderUserId: String = "",
        senderAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context) || !senderName.isRealProfileDisplayName()) return
        // Suppress duplicate heads-up notification if the user is actively viewing this exact chat thread
        if (!isSilentUpdate && activeVisibleThreadId == threadId) return

        ensureChannelsCreated(context)

        val notificationId = threadId.hashCode().let { if (it < 0) -it else it } + 1001
        val cleanSenderId = senderUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(senderAvatarUrl)
        if (cleanSenderId.isNotBlank()) {
            threadPeerAvatars[threadId] = ThreadPeerAvatar(
                userId = cleanSenderId,
                avatarUrl = cleanAvatarUrl
            )
        } else {
            threadPeerAvatars.remove(threadId)
        }
        threadSenderNames[threadId] = senderName

        val history = threadHistories.getOrPut(threadId) { mutableListOf() }
        val historySnapshot = synchronized(history) {
            history.add(
                QueuedNotificationBubble(
                    senderName = senderName,
                    text = messageText,
                    timestampMs = System.currentTimeMillis(),
                    isSelf = false
                )
            )
            if (history.size > 6) {
                history.removeAt(0)
            }
            history.toList()
        }

        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanSenderId, cleanAvatarUrl) ||
            needsBackgroundAvatarFetch(activeUserIdMemory, activeUserAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            if (!isSilentUpdate && activeVisibleThreadId == threadId) return@dispatchForNotificationPost
            postMessagingStyleNotification(
                context = context,
                notificationId = notificationId,
                threadId = threadId,
                peerName = senderName,
                peerHandle = senderHandle,
                conversationTitle = conversationTitle,
                avatarColorArgb = avatarColorArgb,
                history = historySnapshot,
                isSilentUpdate = isSilentUpdate,
                peerUserId = cleanSenderId,
                peerAvatarUrl = cleanAvatarUrl,
                expectedGeneration = gen
            )
        }
    }

    private fun postMessagingStyleNotification(
        context: Context,
        notificationId: Int,
        threadId: String,
        peerName: String,
        peerHandle: String,
        conversationTitle: String?,
        avatarColorArgb: Int,
        history: List<QueuedNotificationBubble>,
        isSilentUpdate: Boolean,
        peerUserId: String = "",
        peerAvatarUrl: String? = null,
        expectedGeneration: Long = sessionGeneration.get()
    ) {
        val selfAvatar = resolveAvatarBitmapBlocking(
            userId = activeUserIdMemory,
            avatarUrl = activeUserAvatarUrl,
            fallbackName = "You",
            bgColorArgb = 0xFF0284C7.toInt(),
            expectedGeneration = expectedGeneration
        )
        val peerAvatar = resolveAvatarBitmapBlocking(
            userId = peerUserId,
            avatarUrl = peerAvatarUrl,
            fallbackName = peerName,
            bgColorArgb = avatarColorArgb,
            expectedGeneration = expectedGeneration
        )

        val selfPerson = Person.Builder()
            .setName("You")
            .setKey(activeUserIdMemory?.takeIf { it.isNotBlank() } ?: "self_user")
            .setIcon(IconCompat.createWithBitmap(selfAvatar))
            .build()

        val peerPerson = Person.Builder()
            .setName(peerName)
            .setKey(peerUserId.ifBlank { threadId })
            .setIcon(IconCompat.createWithBitmap(peerAvatar))
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(selfPerson)
            .setConversationTitle(conversationTitle)
            .setGroupConversation(conversationTitle != null)

        for (bubble in history) {
            val sender = if (bubble.isSelf) selfPerson else peerPerson
            messagingStyle.addMessage(bubble.text, bubble.timestampMs, sender)
        }

        // 1. Tap Notification -> Open Direct Chat Thread in MainActivity
        val openChatIntent = createMainActivityIntent(context).apply {
            putExtra(EXTRA_PUSH_TYPE, CampusPushType.DIRECT_MESSAGE.name)
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_HANDLE, peerHandle)
            if (peerUserId.isNotBlank()) putExtra(EXTRA_PEER_USER_ID, peerUserId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openChatIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. WhatsApp-Style Inline Reply Action with RemoteInput
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Reply to $peerName...")
            .build()

        val replyBroadcastIntent = Intent().apply {
            setClassName(context.packageName, "com.campus.network.notifications.CampusNotificationActionReceiver")
            action = ACTION_INLINE_REPLY
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_PEER_NAME, peerName)
            putExtra(EXTRA_PEER_HANDLE, peerHandle)
            if (peerUserId.isNotBlank()) putExtra(EXTRA_PEER_USER_ID, peerUserId)
        }

        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 10_000,
            replyBroadcastIntent,
            replyFlags
        )

        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()

        // 3. "Mark as Read" Action
        val markReadBroadcastIntent = Intent().apply {
            setClassName(context.packageName, "com.campus.network.notifications.CampusNotificationActionReceiver")
            action = ACTION_MARK_AS_READ
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_THREAD_ID, threadId)
            putExtra(EXTRA_PEER_NAME, peerName)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 20_000,
            markReadBroadcastIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_view,
            "Mark as Read",
            markReadPendingIntent
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setLargeIcon(peerAvatar)
            .setColor(0xFF014784.toInt())
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(isSilentUpdate)
            .addAction(replyAction)
            .addAction(markReadAction)

        notifySafely(context, notificationId, builder.build())
        postOrUpdateMessageGroupSummary(context)
    }

    private fun postOrUpdateMessageGroupSummary(context: Context) {
        val activeCount = threadHistories.size
        if (activeCount < 2) {
            if (activeCount == 0) {
                NotificationManagerCompat.from(context).cancel(MESSAGE_GROUP_SUMMARY_ID)
            }
            return
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("$activeCount active conversations")
            .setSummaryText("Patriarch Campus Messages")

        var totalMessages = 0
        for ((tId, bubbles) in threadHistories) {
            val peer = threadSenderNames[tId].orEmpty()
            val lastBubble = synchronized(bubbles) { bubbles.lastOrNull() }
            if (lastBubble != null) {
                totalMessages += synchronized(bubbles) { bubbles.size }
                inboxStyle.addLine(if (peer.isBlank()) lastBubble.text else "$peer: ${lastBubble.text}")
            }
        }

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setColor(0xFF014784.toInt())
            .setContentTitle("$activeCount conversations")
            .setContentText("$totalMessages new messages")
            .setStyle(inboxStyle)
            .setGroup(GROUP_KEY_MESSAGES)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setAutoCancel(true)
            .build()

        notifySafely(context, MESSAGE_GROUP_SUMMARY_ID, summaryNotification)
    }

    /**
     * Called by `CampusNotificationActionReceiver` when the user types an inline reply
     * inside the Android notification shade (WhatsApp-style).
     */
    fun onInlineReplySubmitted(
        context: Context,
        notificationId: Int,
        threadId: String,
        peerName: String,
        peerHandle: String,
        replyText: String,
        peerUserId: String = ""
    ) {
        val timeLabel = SimpleDateFormat("h:mm a", Locale.US).format(Date())
        val event = CampusInlineReplyEvent(
            threadId = threadId,
            peerName = peerName,
            replyText = replyText,
            timestampLabel = "Today $timeLabel"
        )

        // Store in pending queue & emit to live SharedFlow so MessagesViewModel updates immediately
        pendingInlineReplies.getOrPut(threadId) { mutableListOf() }.add(event)
        _inlineRepliesFlow.tryEmit(event)

        // Append user's own reply bubble to the notification's MessagingStyle conversation
        val history = threadHistories.getOrPut(threadId) { mutableListOf() }
        val historySnapshot = synchronized(history) {
            history.add(
                QueuedNotificationBubble(
                    senderName = "You",
                    text = replyText,
                    timestampMs = System.currentTimeMillis(),
                    isSelf = true
                )
            )
            if (history.size > 6) {
                history.removeAt(0)
            }
            history.toList()
        }

        val cleanPeerId = peerUserId.trim()
        val storedPeer = threadPeerAvatars[threadId]
        val matchedAvatarUrl = if (
            storedPeer != null &&
            cleanPeerId.isNotBlank() &&
            storedPeer.userId.equals(cleanPeerId, ignoreCase = true)
        ) {
            storedPeer.avatarUrl
        } else {
            null
        }
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanPeerId, matchedAvatarUrl) ||
            needsBackgroundAvatarFetch(activeUserIdMemory, activeUserAvatarUrl)

        // Re-post the notification silently so the Android inline reply spinner stops and displays "You: <replyText>"
        dispatchForNotificationPost(needsFetch, gen) {
            postMessagingStyleNotification(
                context = context,
                notificationId = notificationId,
                threadId = threadId,
                peerName = peerName,
                peerHandle = peerHandle,
                conversationTitle = null,
                avatarColorArgb = 0xFF014784.toInt(),
                history = historySnapshot,
                isSilentUpdate = true,
                peerUserId = cleanPeerId,
                peerAvatarUrl = matchedAvatarUrl,
                expectedGeneration = gen
            )
        }
    }

    fun onMarkThreadAsRead(context: Context, notificationId: Int, threadId: String) {
        threadHistories.remove(threadId)
        threadSenderNames.remove(threadId)
        threadPeerAvatars.remove(threadId)
        _markReadFlow.tryEmit(CampusMarkReadEvent(threadId = threadId))
        NotificationManagerCompat.from(context).cancel(notificationId)
        postOrUpdateMessageGroupSummary(context)
    }

    /**
     * 2. INCOMING AUDIO & VIDEO CALL NOTIFICATION (`CallStyle.forIncomingCall`)
     */
    fun buildIncomingCallNotification(
        context: Context,
        notificationId: Int,
        peerId: String,
        callerName: String,
        callerRoleOrHandle: String,
        isVideoCall: Boolean,
        callSessionId: String? = null,
        callerAvatarUrl: String? = null,
        callerAvatarBitmap: Bitmap? = null,
        useFallbackChannel: Boolean = false,
        isSilentRePost: Boolean = false
    ): Notification {
        ensureChannelsCreated(context)
        val safeCallerName = callerName.trim().ifBlank { "Campus Call" }
        val cleanCallerId = peerId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(callerAvatarUrl)
        val avatar = callerAvatarBitmap ?: createCircularAvatarBitmap(safeCallerName, 0xFF059669.toInt())

        val callerPerson = Person.Builder()
            .setName(safeCallerName)
            .setKey(cleanCallerId.ifBlank { safeCallerName })
            .setIcon(IconCompat.createWithBitmap(avatar))
            .setImportant(true)
            .build()

        // Body tap & Full-Screen Intent -> lightweight lock-screen IncomingCallActivity
        val fullScreenIntent = Intent().apply {
            setClassName(context.packageName, "com.campus.network.call.IncomingCallActivity")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_THREAD_ID, peerId)
            putExtra(EXTRA_PEER_NAME, safeCallerName)
            if (cleanAvatarUrl != null) putExtra(EXTRA_PEER_AVATAR_URL, cleanAvatarUrl)
            putExtra(EXTRA_IS_VIDEO_CALL, isVideoCall)
            if (!callSessionId.isNullOrBlank()) putExtra(EXTRA_CALL_SESSION_ID, callSessionId)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationId + 3,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Answer button -> Opens MainActivity with autoAccept = true
        val answerIntent = createMainActivityIntent(context).apply {
            putExtra(EXTRA_PUSH_TYPE, CampusPushType.INCOMING_CALL.name)
            putExtra(EXTRA_AUTO_ACCEPT_CALL, true)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_THREAD_ID, peerId)
            putExtra(EXTRA_PEER_NAME, safeCallerName)
            if (cleanAvatarUrl != null) putExtra(EXTRA_PEER_AVATAR_URL, cleanAvatarUrl)
            putExtra(EXTRA_IS_VIDEO_CALL, isVideoCall)
            if (!callSessionId.isNullOrBlank()) putExtra(EXTRA_CALL_SESSION_ID, callSessionId)
        }
        val answerPendingIntent = PendingIntent.getActivity(
            context,
            notificationId + 1,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Decline button -> Updates remote call session to DECLINED & stops ringtone/FGS
        val declineIntent = Intent().apply {
            setClassName(context.packageName, "com.campus.network.notifications.CampusNotificationActionReceiver")
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_THREAD_ID, peerId)
            if (!callSessionId.isNullOrBlank()) putExtra(EXTRA_CALL_SESSION_ID, callSessionId)
        }
        val declinePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 2,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callTypeLabel = if (isVideoCall) "Incoming Campus Video Call" else "Incoming Campus Audio Call"
        val channelId = if (useFallbackChannel) CHANNEL_INCOMING_CALLS_FALLBACK else CHANNEL_INCOMING_CALLS

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_phone_call)
            .setLargeIcon(avatar)
            .setContentTitle(safeCallerName)
            .setContentText(if (callerRoleOrHandle.isBlank()) callTypeLabel else "$callTypeLabel • $callerRoleOrHandle")
            .setColor(0xFF059669.toInt())
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(45_000L)
            .setOnlyAlertOnce(isSilentRePost)
            .setContentIntent(fullScreenPendingIntent)

        if (canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        val styled = runCatching {
            builder.setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    callerPerson,
                    declinePendingIntent,
                    answerPendingIntent
                ).setIsVideo(isVideoCall)
            )
            true
        }.getOrDefault(false)

        if (!styled) {
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", declinePendingIntent)
            builder.addAction(android.R.drawable.sym_action_call, "Answer", answerPendingIntent)
        }

        return builder.build()
    }

    fun loadCallerAvatarBitmapBlocking(
        callerId: String,
        callerAvatarUrl: String?
    ): Bitmap? {
        val cleanCallerId = callerId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(callerAvatarUrl)
        if (!needsBackgroundAvatarFetch(cleanCallerId, cleanAvatarUrl)) {
            return getCachedPhotoBitmap(cleanCallerId, cleanAvatarUrl)
        }
        return loadCircularPhotoBitmapBlocking(cleanCallerId, cleanAvatarUrl, sessionGeneration.get())
    }

    fun showIncomingCallNotification(
        context: Context,
        peerId: String,
        callerName: String,
        callerRoleOrHandle: String,
        isVideoCall: Boolean,
        callSessionId: String? = null,
        callerAvatarUrl: String? = null
    ) {
        if (!callerName.isRealProfileDisplayName()) return
        ensureChannelsCreated(context)
        if (!canPostNotifications(context)) return

        val notificationId = incomingCallNotificationId(peerId, callSessionId)
        val cleanCallerId = peerId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(callerAvatarUrl)
        val gen = sessionGeneration.get()

        fun post(callerAvatar: Bitmap, isSilentRePost: Boolean) {
            val notification = buildIncomingCallNotification(
                context = context,
                notificationId = notificationId,
                peerId = peerId,
                callerName = callerName,
                callerRoleOrHandle = callerRoleOrHandle,
                isVideoCall = isVideoCall,
                callSessionId = callSessionId,
                callerAvatarUrl = callerAvatarUrl,
                callerAvatarBitmap = callerAvatar,
                useFallbackChannel = true,
                isSilentRePost = isSilentRePost
            )
            notifySafely(context, notificationId, notification)
        }

        if (Looper.myLooper() != Looper.getMainLooper() || !needsBackgroundAvatarFetch(cleanCallerId, cleanAvatarUrl)) {
            val callerAvatar = resolveAvatarBitmapBlocking(
                userId = cleanCallerId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = callerName,
                bgColorArgb = 0xFF059669.toInt(),
                expectedGeneration = gen
            )
            post(callerAvatar, isSilentRePost = false)
        } else {
            val fallbackAvatar = createCircularAvatarBitmap(callerName, 0xFF059669.toInt())
            post(fallbackAvatar, isSilentRePost = false)
            notificationIoScope.launch {
                if (sessionGeneration.get() != gen) return@launch
                val photo = loadCircularPhotoBitmapBlocking(cleanCallerId, cleanAvatarUrl, gen) ?: return@launch
                if (sessionGeneration.get() == gen) {
                    post(photo, isSilentRePost = true)
                }
            }
        }
    }

    fun showMissedCallNotification(
        context: Context,
        peerId: String,
        callerName: String,
        isVideoCall: Boolean,
        callerAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context) || !callerName.isRealProfileDisplayName()) return
        ensureChannelsCreated(context)

        val cleanCallerId = peerId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(callerAvatarUrl)
        val notificationId = 2900 + ((cleanCallerId.hashCode() and 0x7FFFFFFF) % 99)
        val gen = sessionGeneration.get()

        notificationIoScope.launch {
            val avatar = resolveAvatarBitmapBlocking(
                userId = cleanCallerId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = callerName,
                bgColorArgb = 0xFFDC2626.toInt(),
                expectedGeneration = gen
            )
            val openChatIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.DIRECT_MESSAGE.name)
                putExtra(EXTRA_THREAD_ID, cleanCallerId)
                putExtra(EXTRA_PEER_NAME, callerName)
                putExtra(EXTRA_PEER_USER_ID, cleanCallerId)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openChatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val label = if (isVideoCall) "Missed video call" else "Missed audio call"
            val notification = NotificationCompat.Builder(context, CHANNEL_DIRECT_MESSAGES)
                .setSmallIcon(android.R.drawable.sym_call_missed)
                .setLargeIcon(avatar)
                .setColor(0xFFDC2626.toInt())
                .setContentTitle(label)
                .setContentText(callerName)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)
                .build()
            notifySafely(context, notificationId, notification)
        }
    }

    /**
     * 3. MAP FLASH-MEET & PROXIMITY RADAR NOTIFICATION (`BigTextStyle` + Map Deep-Link)
     */
    fun showFlashMeetNotification(
        context: Context,
        meetId: String,
        title: String,
        locationName: String,
        attendeeCount: Int,
        timeRemainingLabel: String,
        latitude: Double,
        longitude: Double
    ) {
        if (!canPostNotifications(context)) return
        ensureChannelsCreated(context)

        val notificationId = 3000 + (meetId.hashCode().let { if (it < 0) -it else it } % 900)
        val pinBadgeBitmap = createCircularAvatarBitmap("FM", 0xFF0284C7.toInt())

        val openMapIntent = createMainActivityIntent(context).apply {
            putExtra(EXTRA_PUSH_TYPE, CampusPushType.FLASH_MEET.name)
            putExtra(EXTRA_LATITUDE, latitude)
            putExtra(EXTRA_LONGITUDE, longitude)
            putExtra(EXTRA_MEET_TITLE, title)
        }
        val openMapPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openMapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val checkInIntent = Intent().apply {
            setClassName(context.packageName, "com.campus.network.notifications.CampusNotificationActionReceiver")
            action = ACTION_CHECK_IN_MEET
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_MEET_TITLE, title)
        }
        val checkInPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 500,
            checkInIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailedBody = "$locationName • $attendeeCount students checked in ($timeRemainingLabel). Tap to view live pin on the campus radar map."

        val builder = NotificationCompat.Builder(context, CHANNEL_FLASH_MEETS)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setLargeIcon(pinBadgeBitmap)
            .setColor(0xFF0284C7.toInt())
            .setContentTitle("Flash-Meet: $title")
            .setContentText("$locationName • $attendeeCount students active")
            .setSubText("Campus Radar")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle("Flash-Meet Starting: $title")
                    .bigText(detailedBody)
                    .setSummaryText("$attendeeCount peers nearby")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openMapPendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_dialog_map,
                "Open on Map",
                openMapPendingIntent
            )
            .addAction(
                android.R.drawable.checkbox_on_background,
                "Check In",
                checkInPendingIntent
            )

        notifySafely(context, notificationId, builder.build())
    }

    /**
     * 4. SAFEPAY ESCROW & MARKETPLACE ORDER NOTIFICATION (`BigPictureStyle`)
     */
    fun showSafePayOrderNotification(
        context: Context,
        orderRef: String,
        itemTitle: String,
        amountFormatted: String,
        pickupSpotName: String,
        sellerName: String,
        statusHeadline: String = "Escrow Locked • Ready for QR Handoff",
        sellerUserId: String = "",
        sellerAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context)) return
        ensureChannelsCreated(context)

        val notificationId = 4000 + (orderRef.hashCode().let { if (it < 0) -it else it } % 900)
        val cleanSellerId = sellerUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(sellerAvatarUrl)
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanSellerId, cleanAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            val avatarBitmap = resolveAvatarBitmapBlocking(
                userId = cleanSellerId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = sellerName.ifBlank { "SP" },
                bgColorArgb = 0xFF059669.toInt(),
                expectedGeneration = gen
            )
            val bannerBitmap = createRichBannerBitmap(
                badgeLabel = "SAFEPAY ESCROW • $orderRef",
                headline = itemTitle,
                subline = "$amountFormatted • Pickup at $pickupSpotName",
                startColorArgb = 0xFF014784.toInt(),
                endColorArgb = 0xFF059669.toInt()
            )

            val openOrderIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.SAFEPAY_ORDER.name)
                putExtra(EXTRA_ORDER_REF, orderRef)
                putExtra(EXTRA_PEER_NAME, sellerName)
            }
            val openOrderPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openOrderIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val chatSellerIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.SAFEPAY_ORDER.name)
                putExtra(EXTRA_ORDER_REF, orderRef)
                putExtra(EXTRA_PEER_NAME, sellerName)
            }
            val chatSellerPendingIntent = PendingIntent.getActivity(
                context,
                notificationId + 300,
                chatSellerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_SAFEPAY_MARKET)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setLargeIcon(avatarBitmap)
                .setColor(0xFF059669.toInt())
                .setSubText("SafePay Escrow")
                .setContentTitle("$statusHeadline ($amountFormatted)")
                .setContentText("$itemTitle • Meet $sellerName at $pickupSpotName")
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(bannerBitmap)
                        .setBigContentTitle("$statusHeadline • $amountFormatted")
                        .setSummaryText("$itemTitle • Pickup at $pickupSpotName")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openOrderPendingIntent)
                .setAutoCancel(true)
                .addAction(
                    android.R.drawable.ic_menu_camera,
                    "Scan QR Code",
                    openOrderPendingIntent
                )
                .addAction(
                    android.R.drawable.sym_action_chat,
                    "Message Seller",
                    chatSellerPendingIntent
                )

            notifySafely(context, notificationId, builder.build())
        }
    }

    /**
     * 5. LIVE CAMPUS STREAM & BROADCAST NOTIFICATION (`BigPictureStyle`)
     */
    fun showLiveStreamNotification(
        context: Context,
        streamId: String,
        hostName: String,
        streamTitle: String,
        viewerCount: Int,
        categoryTag: String = "CAMPUS LIVE",
        hostUserId: String = "",
        hostAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context)) return
        if (streamId.isNotBlank() && activeVisibleStreamId.equals(streamId, ignoreCase = true)) return
        ensureChannelsCreated(context)

        val notificationId = 5000 + (streamId.hashCode().let { if (it < 0) -it else it } % 900)
        val cleanHostId = hostUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(hostAvatarUrl)
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanHostId, cleanAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            if (streamId.isNotBlank() && activeVisibleStreamId.equals(streamId, ignoreCase = true)) {
                return@dispatchForNotificationPost
            }
            val hostAvatar = resolveAvatarBitmapBlocking(
                userId = cleanHostId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = hostName,
                bgColorArgb = 0xFFE11D48.toInt(),
                expectedGeneration = gen
            )
            val streamBanner = createRichBannerBitmap(
                badgeLabel = "LIVE NOW • $viewerCount WATCHING",
                headline = streamTitle,
                subline = "Hosted by $hostName • $categoryTag",
                startColorArgb = 0xFF0F172A.toInt(),
                endColorArgb = 0xFFE11D48.toInt()
            )

            val watchIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.LIVE_STREAM.name)
                putExtra(EXTRA_STREAM_ID, streamId)
            }
            val watchPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                watchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_LIVE_STREAMS)
                .setSmallIcon(android.R.drawable.presence_video_online)
                .setLargeIcon(hostAvatar)
                .setColor(0xFFE11D48.toInt())
                .setSubText("LIVE • $viewerCount watching")
                .setContentTitle("$hostName is live: $streamTitle")
                .setContentText("Tap to join the live campus broadcast ($viewerCount students watching)")
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(streamBanner)
                        .setBigContentTitle("$hostName is LIVE on Campus")
                        .setSummaryText("$streamTitle • $viewerCount students watching")
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(watchPendingIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    android.R.drawable.ic_media_play,
                    "Watch Live",
                    watchPendingIntent
                )

            notifySafely(context, notificationId, builder.build())
        }
    }

    /**
     * 5b. MARKETPLACE LISTING MATCHED TO SEARCH INTERESTS (`BigTextStyle`)
     * Tap opens Campus Market focused on the listed item.
     */
    fun showMarketListingNotification(
        context: Context,
        itemId: String,
        title: String,
        sellerName: String,
        priceLabel: String,
        category: String = "",
        isUpdate: Boolean = false,
        sellerUserId: String = "",
        sellerAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context)) return
        ensureChannelsCreated(context)

        val notificationId = 4500 + (itemId.hashCode().let { if (it < 0) -it else it } % 900)
        val cleanSellerId = sellerUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(sellerAvatarUrl)
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanSellerId, cleanAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            val avatar = resolveAvatarBitmapBlocking(
                userId = cleanSellerId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = sellerName.takeIf { it.isNotBlank() } ?: "M",
                bgColorArgb = 0xFF007AFF.toInt(),
                expectedGeneration = gen
            )
            val headline = if (isUpdate) "Market update for you" else "New listing matches your searches"
            val body = buildString {
                append(title)
                if (priceLabel.isNotBlank()) append(" · ").append(priceLabel)
                if (category.isNotBlank()) append(" · ").append(category)
                if (sellerName.isNotBlank()) append(" · by ").append(sellerName)
            }

            val openIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.MARKET_LISTING.name)
                putExtra(EXTRA_ITEM_ID, itemId)
                putExtra(EXTRA_PEER_NAME, sellerName)
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_SAFEPAY_MARKET)
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setLargeIcon(avatar)
                .setColor(0xFF007AFF.toInt())
                .setSubText(if (isUpdate) "Market update" else "Campus Market")
                .setContentTitle(headline)
                .setContentText(body)
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(body)
                        .setBigContentTitle(headline)
                        .setSummaryText(if (category.isNotBlank()) category else "Tap to browse listing")
                )
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openPendingIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .addAction(
                    android.R.drawable.ic_menu_view,
                    "View listing",
                    openPendingIntent
                )

            notifySafely(context, notificationId, builder.build())
        }
    }

    /**
     * 6. ACADEMIC & GUILD UPDATES DIGEST NOTIFICATION (`InboxStyle`)
     */
    fun showCampusUpdateNotification(
        context: Context,
        updateId: String,
        guildName: String,
        headline: String,
        digestLines: List<String>,
        actorUserId: String = "",
        actorAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context)) return
        ensureChannelsCreated(context)

        val notificationId = 6000 + (updateId.hashCode().let { if (it < 0) -it else it } % 900)
        val cleanActorId = actorUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(actorAvatarUrl)
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanActorId, cleanAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            val guildAvatar = resolveAvatarBitmapBlocking(
                userId = cleanActorId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = guildName,
                bgColorArgb = 0xFF5865F2.toInt(),
                expectedGeneration = gen
            )

            val openGuildIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.CAMPUS_UPDATE.name)
                putExtra(EXTRA_CHANNEL_ID, updateId)
            }
            val openGuildPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openGuildIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val inboxStyle = NotificationCompat.InboxStyle()
                .setBigContentTitle(guildName)
                .setSummaryText("${digestLines.size} new academic updates")
            digestLines.forEach { line -> inboxStyle.addLine(line) }

            val builder = NotificationCompat.Builder(context, CHANNEL_CAMPUS_UPDATES)
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setLargeIcon(guildAvatar)
                .setColor(0xFF5865F2.toInt())
                .setSubText(guildName)
                .setContentTitle(headline)
                .setContentText(digestLines.firstOrNull() ?: headline)
                .setStyle(inboxStyle)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openGuildPendingIntent)
                .setAutoCancel(true)
                .addAction(
                    android.R.drawable.ic_menu_agenda,
                    "Open Channels",
                    openGuildPendingIntent
                )

            notifySafely(context, notificationId, builder.build())
        }
    }

    /**
     * Friend request from a server member — opens Notifications so the user can Accept / Decline.
     */
    fun showFriendRequestNotification(
        context: Context,
        peerUserId: String,
        peerName: String,
        serverId: String? = null,
        body: String? = null,
        peerAvatarUrl: String? = null
    ) {
        if (!canPostNotifications(context) || !peerName.isRealProfileDisplayName()) return
        ensureChannelsCreated(context)

        val notificationId = 7100 + (peerUserId.hashCode().let { if (it < 0) -it else it } % 800)
        val cleanPeerId = peerUserId.trim()
        val cleanAvatarUrl = sanitizeHttpAvatarUrl(peerAvatarUrl)
        val gen = sessionGeneration.get()
        val needsFetch = needsBackgroundAvatarFetch(cleanPeerId, cleanAvatarUrl)

        dispatchForNotificationPost(needsFetch, gen) {
            val avatar = resolveAvatarBitmapBlocking(
                userId = cleanPeerId,
                avatarUrl = cleanAvatarUrl,
                fallbackName = peerName,
                bgColorArgb = 0xFF22C55E.toInt(),
                expectedGeneration = gen
            )
            val openIntent = createMainActivityIntent(context).apply {
                putExtra(EXTRA_PUSH_TYPE, CampusPushType.FRIEND_REQUEST.name)
                putExtra(EXTRA_PEER_USER_ID, peerUserId)
                putExtra(EXTRA_PEER_NAME, peerName)
                if (!serverId.isNullOrBlank()) putExtra(EXTRA_SERVER_ID, serverId)
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_CAMPUS_UPDATES)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setLargeIcon(avatar)
                .setColor(0xFF22C55E.toInt())
                .setContentTitle("Friend request")
                .setContentText(body ?: "$peerName sent you a friend request")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(body ?: "$peerName wants to connect on Campus")
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setContentIntent(contentPendingIntent)
                .setAutoCancel(true)

            notifySafely(context, notificationId, builder.build())
        }
    }

    fun emitDeepLinkFromIntent(intent: Intent?) {
        val dataUri = intent?.data
        if (dataUri != null) {
            if (dataUri.scheme.equals("patriarch", ignoreCase = true) &&
                dataUri.host.equals("map", ignoreCase = true) &&
                dataUri.path?.startsWith("/share") == true
            ) {
                val token = dataUri.getQueryParameter("tok")?.trim().orEmpty()
                if (token.isNotBlank()) {
                    _deepLinkFlow.tryEmit(CampusNotificationDeepLink.OpenSharedLocation(token))
                    return
                }
            }
            val isInviteUri =
                (dataUri.scheme.equals("patriarch", ignoreCase = true) &&
                    dataUri.host.equals("invite", ignoreCase = true)) ||
                (dataUri.scheme.equals("https", ignoreCase = true) &&
                    (dataUri.host.equals("campus.app", ignoreCase = true) ||
                        dataUri.host.equals("modified-silo-476908-b3.web.app", ignoreCase = true)) &&
                    dataUri.path?.startsWith("/invite") == true)
            if (isInviteUri) {
                val code = dataUri.lastPathSegment?.trim()?.uppercase().orEmpty()
                if (code.isNotBlank() && code != "INVITE") {
                    _deepLinkFlow.tryEmit(CampusNotificationDeepLink.OpenServerInvite(code))
                    return
                }
            }
        }
        val typeStr = intent?.getStringExtra(EXTRA_PUSH_TYPE) ?: return
        val type = runCatching { CampusPushType.valueOf(typeStr) }.getOrNull() ?: return

        val deepLink = when (type) {
            CampusPushType.DIRECT_MESSAGE -> {
                val threadId = intent.getStringExtra(EXTRA_THREAD_ID)?.takeIf { it.isNotBlank() } ?: return
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty()
                CampusNotificationDeepLink.OpenDirectChat(threadId = threadId, peerName = peerName)
            }
            CampusPushType.INCOMING_CALL -> {
                val peerId = intent.getStringExtra(EXTRA_THREAD_ID)?.takeIf { it.isNotBlank() } ?: return
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty()
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO_CALL, true)
                val sessionId = intent.getStringExtra(EXTRA_CALL_SESSION_ID)
                val peerAvatarUrl = intent.getStringExtra(EXTRA_PEER_AVATAR_URL)
                val autoAccept = intent.getBooleanExtra(EXTRA_AUTO_ACCEPT_CALL, false)
                CampusNotificationDeepLink.OpenIncomingCall(
                    peerId = peerId,
                    peerName = peerName,
                    isVideo = isVideo,
                    callSessionId = sessionId,
                    peerAvatarUrl = peerAvatarUrl,
                    autoAccept = autoAccept
                )
            }
            CampusPushType.CALL_CANCELLED -> return
            CampusPushType.FLASH_MEET -> {
                if (!intent.hasExtra(EXTRA_LATITUDE) || !intent.hasExtra(EXTRA_LONGITUDE)) return
                val lat = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0)
                val lng = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0)
                val title = intent.getStringExtra(EXTRA_MEET_TITLE).orEmpty().ifBlank { "Flash Meet" }
                CampusNotificationDeepLink.OpenFlashMeetOnMap(latitude = lat, longitude = lng, title = title)
            }
            CampusPushType.SAFEPAY_ORDER -> {
                val itemId = intent.getStringExtra(EXTRA_ITEM_ID)
                val orderRef = intent.getStringExtra(EXTRA_ORDER_REF)
                CampusNotificationDeepLink.OpenSafePayMarketplace(itemId = itemId, orderRef = orderRef)
            }
            CampusPushType.LIVE_STREAM -> {
                val streamId = intent.getStringExtra(EXTRA_STREAM_ID)
                CampusNotificationDeepLink.OpenLiveStream(streamId = streamId)
            }
            CampusPushType.MARKET_LISTING -> {
                val itemId = intent.getStringExtra(EXTRA_ITEM_ID)
                CampusNotificationDeepLink.OpenSafePayMarketplace(itemId = itemId, orderRef = null)
            }
            CampusPushType.CAMPUS_UPDATE -> {
                val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID)
                CampusNotificationDeepLink.OpenGuildChannels(channelId = channelId)
            }
            CampusPushType.FRIEND_REQUEST -> {
                val peerId = intent.getStringExtra(EXTRA_PEER_USER_ID)
                    ?: intent.getStringExtra(EXTRA_THREAD_ID)
                    ?: "unknown_peer"
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME).orEmpty()
                val serverId = intent.getStringExtra(EXTRA_SERVER_ID)
                CampusNotificationDeepLink.OpenFriendRequest(
                    peerId = peerId,
                    peerName = peerName,
                    serverId = serverId
                )
            }
        }
        _deepLinkFlow.tryEmit(deepLink)
    }

    private fun createMainActivityIntent(context: Context): Intent {
        return Intent().apply {
            setClassName(context.packageName, "com.campus.network.MainActivity")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!isPushEnabled(context)) return false
        return hasNotificationPermission(context)
    }

    private fun notifySafely(context: Context, id: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    internal fun sanitizeHttpAvatarUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.startsWith("avatar_", ignoreCase = true)) return null
        return trimmed.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
    }

    internal fun buildAvatarPhotoCacheKey(userId: String?, avatarUrl: String?): String? {
        val uid = userId?.trim()?.lowercase(Locale.US).orEmpty()
        if (uid.isBlank()) return null
        val cleanUrl = sanitizeHttpAvatarUrl(avatarUrl) ?: return null
        return "photo|$uid|$cleanUrl"
    }

    private fun getCachedPhotoBitmap(userId: String?, avatarUrl: String?): Bitmap? {
        val cacheKey = buildAvatarPhotoCacheKey(userId, avatarUrl) ?: return null
        return synchronized(avatarBitmapCache) {
            avatarBitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }
        }
    }

    private fun needsBackgroundAvatarFetch(userId: String?, avatarUrl: String?): Boolean {
        if (buildAvatarPhotoCacheKey(userId, avatarUrl) == null) return false
        return getCachedPhotoBitmap(userId, avatarUrl) == null
    }

    private fun dispatchForNotificationPost(
        needsFetch: Boolean,
        expectedGeneration: Long,
        postAction: () -> Unit
    ) {
        if (!needsFetch || Looper.myLooper() != Looper.getMainLooper()) {
            postAction()
        } else {
            notificationIoScope.launch {
                if (sessionGeneration.get() == expectedGeneration) {
                    postAction()
                }
            }
        }
    }

    private fun resolveAvatarBitmapBlocking(
        userId: String?,
        avatarUrl: String?,
        fallbackName: String,
        bgColorArgb: Int,
        expectedGeneration: Long
    ): Bitmap {
        return loadCircularPhotoBitmapBlocking(userId, avatarUrl, expectedGeneration)
            ?: createCircularAvatarBitmap(fallbackName, bgColorArgb)
    }

    private fun loadCircularPhotoBitmapBlocking(
        userId: String?,
        avatarUrl: String?,
        expectedGeneration: Long
    ): Bitmap? {
        val cacheKey = buildAvatarPhotoCacheKey(userId, avatarUrl) ?: return null
        getCachedPhotoBitmap(userId, avatarUrl)?.let { return it }

        if (Looper.myLooper() == Looper.getMainLooper()) return null
        if (sessionGeneration.get() != expectedGeneration) return null

        val cleanUrl = sanitizeHttpAvatarUrl(avatarUrl) ?: return null
        val bytes = runCatching {
            val request = Request.Builder().url(cleanUrl).get().build()
            avatarHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body ?: return@runCatching null
                val len = body.contentLength()
                if (len > MAX_AVATAR_BYTES) return@runCatching null
                body.bytes().takeIf { it.isNotEmpty() && it.size <= MAX_AVATAR_BYTES }
            }
        }.getOrNull() ?: return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) >= AVATAR_SIZE_PX * 2 &&
            (bounds.outHeight / sampleSize) >= AVATAR_SIZE_PX * 2
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions) ?: return null

        val cropSize = minOf(decoded.width, decoded.height)
        val cropX = (decoded.width - cropSize) / 2
        val cropY = (decoded.height - cropSize) / 2
        val square = if (cropX == 0 && cropY == 0 && decoded.width == decoded.height) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, cropX, cropY, cropSize, cropSize).also {
                decoded.recycle()
            }
        }

        val scaled = if (square.width == AVATAR_SIZE_PX && square.height == AVATAR_SIZE_PX) {
            square
        } else {
            Bitmap.createScaledBitmap(square, AVATAR_SIZE_PX, AVATAR_SIZE_PX, true).also {
                square.recycle()
            }
        }

        val circular = Bitmap.createBitmap(AVATAR_SIZE_PX, AVATAR_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(circular)
        val shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.shader = shader
        }
        val radius = AVATAR_SIZE_PX / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        scaled.recycle()

        if (sessionGeneration.get() == expectedGeneration) {
            synchronized(avatarBitmapCache) {
                avatarBitmapCache.put(cacheKey, circular)
            }
        }
        return circular
    }

    private fun createCircularAvatarBitmap(name: String, bgColorArgb: Int): Bitmap {
        val cacheKey = "initials|${name.trim().lowercase(Locale.US)}|$bgColorArgb"
        synchronized(avatarBitmapCache) {
            avatarBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return cached
            }
        }

        val sizePx = AVATAR_SIZE_PX
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bgColorArgb
            style = Paint.Style.FILL
        }
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, circlePaint)

        val initials = name
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "P" }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fontMetrics = textPaint.fontMetrics
        val baselineY = (sizePx / 2f) - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(initials, sizePx / 2f, baselineY, textPaint)

        synchronized(avatarBitmapCache) {
            avatarBitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    private fun createRichBannerBitmap(
        badgeLabel: String,
        headline: String,
        subline: String,
        startColorArgb: Int,
        endColorArgb: Int
    ): Bitmap {
        val cacheKey = "${badgeLabel}_${headline}_${subline}_${startColorArgb}_$endColorArgb"
        synchronized(bannerBitmapCache) {
            bannerBitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return cached
            }
        }

        val width = 800
        val height = 360
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                startColorArgb, endColorArgb,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 28f, 28f, bgPaint)

        // Badge pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x33FFFFFF
        }
        canvas.drawRoundRect(RectF(40f, 38f, 440f, 92f), 27f, 27f, pillPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(badgeLabel.take(30), 62f, 73f, badgeTextPaint)

        val headlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(headline.take(32), 40f, 185f, headlinePaint)

        val sublinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2E8F0.toInt()
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        canvas.drawText(subline.take(46), 40f, 248f, sublinePaint)

        synchronized(bannerBitmapCache) {
            bannerBitmapCache.put(cacheKey, bitmap)
        }
        return bitmap
    }
}
