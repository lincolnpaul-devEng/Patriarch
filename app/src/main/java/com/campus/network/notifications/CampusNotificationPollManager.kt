package com.campus.network.notifications

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.campus.network.BuildConfig
import com.campus.network.call.IncomingCallCoordinator
import com.campus.network.call.IncomingCallService
import com.campus.network.core.data.CallSignalingRepository
import com.campus.network.core.data.SupabaseProfileNameResolver
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.ui.notifications.CampusSystemNotificationCenter
import com.campus.network.core.model.isRealProfileDisplayName
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Hybrid Polling + FCM Notification Manager.
 *
 * Engineering Best Practices:
 * 1. Lifecycle-aware foreground polling loop (active only while the app is in the foreground)
 *    paired with a Doze-safe `PeriodicWorkRequest` (`CampusNotificationSyncWorker`) via `WorkManager`
 *    when the app moves to the background.
 * 2. Connectivity gate (`NET_CAPABILITY_INTERNET` + `NET_CAPABILITY_VALIDATED`) so zero network
 *    or CPU cycles are wasted when the device is offline.
 * 3. Incremental delta querying (`created_at=gt.<watermark>`), HTTP `If-None-Match` ETag support,
 *    and adaptive exponential backoff with jitter (`45s -> 90s -> 180s` when idle, resetting to `45s` on activity).
 */
object CampusNotificationPollManager {

    private const val WORK_NAME = "campus_background_notification_poll_work"
    private const val PREFS_POLL = "campus_notification_poll_state"
    private const val KEY_INITIAL_BATCH_POSTED = "initial_batch_posted_v1"
    private const val KEY_LAST_CYCLE_INDEX = "last_poll_cycle_index"
    private const val KEY_LAST_CREATED_AT = "last_supabase_created_at"
    private const val KEY_LAST_ETAG = "last_supabase_etag"
    private const val KEY_RECIPIENT_USER_ID = "recipient_user_id"
    private const val KEY_RECIPIENT_USER_EMAIL = "recipient_user_email"

    private const val BASE_INTERVAL_MS = 45_000L
    private const val MAX_BACKOFF_INTERVAL_MS = 180_000L

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var foregroundPollJob: Job? = null
    @Volatile
    private var currentPollIntervalMs: Long = BASE_INTERVAL_MS

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun start(context: Context) {
        val appContext = context.applicationContext
        CampusSystemNotificationCenter.ensureChannelsCreated(appContext)

        // 1. Fetch & persist Firebase Cloud Messaging token if Google Play Services is available
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    CampusSystemNotificationCenter.saveFcmToken(appContext, token)
                    val activeUserId = CampusSystemNotificationCenter.getActiveUserId(appContext)
                    if (!activeUserId.isNullOrBlank()) {
                        scope.launch {
                            runCatching {
                                SupabaseSdkClientProvider.ensureSessionLoaded()
                                CallSignalingRepository().registerPushToken(activeUserId, token)
                            }
                        }
                    }
                }
            }
        }

        // 2. Schedule Periodic Background Polling Worker via WorkManager
        scheduleBackgroundWork(appContext)

        // 3. Start Adaptive Foreground Polling Loop
        resumeForegroundPolling(appContext, isInitialStart = true)
    }

    /**
     * Resumes the fast foreground polling coroutine when the user brings the app to the foreground.
     */
    fun resumeForegroundPolling(context: Context, isInitialStart: Boolean = false) {
        val appContext = context.applicationContext
        if (foregroundPollJob?.isActive == true) return
        currentPollIntervalMs = BASE_INTERVAL_MS

        foregroundPollJob = scope.launch {
            // Brief startup delay so MainActivity UI & POST_NOTIFICATIONS permission check settle
            delay(1_800L)
            pollOnce(appContext, isStartup = true)

            while (isActive) {
                val jitterMs = Random.nextLong(0L, 3_000L)
                delay(currentPollIntervalMs + jitterMs)
                val hadNewEvents = pollOnce(appContext, isStartup = false)
                currentPollIntervalMs = if (hadNewEvents) {
                    BASE_INTERVAL_MS
                } else {
                    (currentPollIntervalMs * 2L).coerceAtMost(MAX_BACKOFF_INTERVAL_MS)
                }
            }
        }
    }

    /**
     * Pauses the fast foreground polling coroutine when the app moves to the background,
     * handing off background sync exclusively to WorkManager (`CampusNotificationSyncWorker`).
     */
    fun pauseForegroundPolling() {
        foregroundPollJob?.cancel()
        foregroundPollJob = null
    }

    private fun scheduleBackgroundWork(context: Context) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicWork = PeriodicWorkRequestBuilder<CampusNotificationSyncWorker>(
                15, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                periodicWork
            )
        }
    }

    private fun isNetworkValidated(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun pollOnce(context: Context, isStartup: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!CampusSystemNotificationCenter.isPushEnabled(context)) return@withContext false
        if (!CampusSystemNotificationCenter.hasNotificationPermission(context)) return@withContext false

        // Poll Supabase REST notifications table when validated network connectivity is available
        if (isNetworkValidated(context)) {
            return@withContext pollSupabaseNotificationsTable(context)
        }

        false
    }

    /**
     * Polls campus notifications on demand from backend REST endpoint.
     */
    fun triggerNextPolledNotification(context: Context) {
        scope.launch {
            pollOnce(context, isStartup = false)
        }
    }

    private suspend fun pollSupabaseNotificationsTable(context: Context): Boolean {
        val supabaseUrl = BuildConfig.SUPABASE_URL
        val supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        if (supabaseUrl.isBlank() || supabaseKey.isBlank()) return false

        val jwt = runCatching {
            com.campus.network.core.network.SupabaseSessionStore.validAccessToken(
                supabaseUrl = supabaseUrl,
                anonKey = supabaseKey
            )
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return false

        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_POLL, Context.MODE_PRIVATE)
            val lastSeenId = prefs.getString("last_supabase_notif_id", null)
            val lastCreatedAt = prefs.getString(KEY_LAST_CREATED_AT, null)
            val lastEtag = prefs.getString(KEY_LAST_ETAG, null)
            val recipientId = CampusSystemNotificationCenter.getActiveUserId(context)
                ?: prefs.getString(KEY_RECIPIENT_USER_ID, null)?.takeIf { it.isNotBlank() }
            val recipientEmail = prefs.getString(KEY_RECIPIENT_USER_EMAIL, null)?.takeIf { it.isNotBlank() }
            val authUserId = com.campus.network.core.network.SupabaseSessionStore.session()
                ?.optString("user_id")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            val candidateRecipientIds = listOfNotNull(
                recipientId?.trim()?.takeIf { it.isNotBlank() },
                recipientEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
                authUserId
            ).distinctBy { it.lowercase() }

            val recipientFilter = when (candidateRecipientIds.size) {
                0 -> return false // Do not poll when not logged in
                1 -> "&recipient_user_id=eq.${URLEncoder.encode(candidateRecipientIds.first(), "UTF-8")}"
                else -> {
                    val joined = candidateRecipientIds.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
                    "&recipient_user_id=in.($joined)"
                }
            }

            val deltaFilter = if (!lastCreatedAt.isNullOrBlank()) {
                "&created_at=gt.${URLEncoder.encode(lastCreatedAt, "UTF-8")}"
            } else {
                ""
            }

            val requestBuilder = Request.Builder()
                .url(
                    "$supabaseUrl/rest/v1/campus_notifications?select=*" +
                        "&order=created_at.desc&limit=8$recipientFilter$deltaFilter"
                )
                .addHeader("apikey", supabaseKey)
                .addHeader("Authorization", "Bearer $jwt")
                .get()

            if (!lastEtag.isNullOrBlank()) {
                requestBuilder.addHeader("If-None-Match", lastEtag)
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 304 || !response.isSuccessful) return false
                val responseEtag = response.header("ETag")
                val bodyStr = response.body?.string() ?: return false
                val jsonArray = JSONArray(bodyStr)
                if (jsonArray.length() == 0) return false

                val actorIdsToResolve = buildList {
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.optJSONObject(i) ?: continue
                        val rowId = obj.optString("id")
                        if (rowId.isBlank() || rowId == lastSeenId) continue
                        val actorId = obj.optString("actor_user_id", "").trim()
                        if (actorId.isNotBlank()) add(actorId)
                    }
                }.distinctBy { it.lowercase() }
                val actorProfiles = if (actorIdsToResolve.isNotEmpty()) {
                    runCatching {
                        com.campus.network.core.data.SupabaseProfileNameResolver(
                            com.campus.network.core.network.SupabaseSdkClientProvider.defaultClient
                        ).resolveByExactUserIds(actorIdsToResolve)
                    }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                }

                var postedAny = false
                for (i in 0 until jsonArray.length()) {
                    val newestObj = jsonArray.getJSONObject(i)
                    val id = newestObj.optString("id")
                    val createdAt = newestObj.optString("created_at")
                    if (id.isBlank() || id == lastSeenId) continue
                    if (i == 0) {
                        prefs.edit().apply {
                            putString("last_supabase_notif_id", id)
                            if (createdAt.isNotBlank()) putString(KEY_LAST_CREATED_AT, createdAt)
                            if (!responseEtag.isNullOrBlank()) putString(KEY_LAST_ETAG, responseEtag)
                            apply()
                        }
                    }
                    val title = newestObj.optString("title", "Campus Alert")
                    val message = newestObj.optString("body", newestObj.optString("description", ""))
                    val type = newestObj.optString("type", "DIRECT_MESSAGE").uppercase()
                    val actorName = newestObj.optString("actor_name", "")
                    val actorUserId = newestObj.optString("actor_user_id", "").trim()
                    val resolvedActor = actorUserId.takeIf { it.isNotBlank() }?.let { actorProfiles[it.lowercase()] }
                    val actorAvatarUrl = resolvedActor?.avatarUrl
                    val effectiveActorName = resolvedActor?.name?.takeIf { it.isRealProfileDisplayName() } ?: actorName
                    if (type in setOf("FRIEND_REQUEST", "FRIEND_REQUEST_ACCEPTED", "DIRECT_MESSAGE") &&
                        !effectiveActorName.isRealProfileDisplayName()
                    ) {
                        continue
                    }

                    when (type) {
                        "FLASH_MEET" -> {
                            val payload = newestObj.optJSONObject("payload_json")
                            CampusSystemNotificationCenter.showFlashMeetNotification(
                                context = context,
                                meetId = payload?.optString("meet_id")?.takeIf { it.isNotBlank() } ?: id,
                                title = title,
                                locationName = payload?.optString("location")?.takeIf { it.isNotBlank() }
                                    ?: newestObj.optString("location", "Campus Quad"),
                                attendeeCount = payload?.optInt("attendees", 1)
                                    ?: newestObj.optInt("attendees", 1),
                                timeRemainingLabel = "Now",
                                latitude = payload?.optDouble("latitude", -1.3094)
                                    ?: newestObj.optDouble("latitude", -1.3094),
                                longitude = payload?.optDouble("longitude", 36.8122)
                                    ?: newestObj.optDouble("longitude", 36.8122)
                            )
                        }
                        "LIVE_STREAM" -> {
                            val payload = newestObj.optJSONObject("payload_json")
                            val streamId = payload?.optString("stream_id")?.takeIf { it.isNotBlank() }
                                ?: newestObj.optString("thread_id").takeIf { it.isNotBlank() }
                                ?: id
                            CampusSystemNotificationCenter.showLiveStreamNotification(
                                context = context,
                                streamId = streamId,
                                hostName = effectiveActorName.ifBlank { title },
                                streamTitle = payload?.optString("title")?.takeIf { it.isNotBlank() }
                                    ?: message.ifBlank { "Campus Live Stream" },
                                viewerCount = payload?.optInt("viewer_count", 1) ?: 1,
                                categoryTag = payload?.optString("category")?.takeIf { it.isNotBlank() }
                                    ?: "CAMPUS LIVE",
                                hostUserId = actorUserId,
                                hostAvatarUrl = actorAvatarUrl
                            )
                        }
                        "MARKET_LISTING", "SAFEPAY_ORDER" -> {
                            val payload = newestObj.optJSONObject("payload_json")
                            val itemId = payload?.optString("item_id")?.takeIf { it.isNotBlank() }
                                ?: newestObj.optString("thread_id").takeIf { it.isNotBlank() }
                                ?: id
                            val currency = payload?.optString("currency")?.takeIf { it.isNotBlank() } ?: "KES"
                            val price = payload?.optDouble("price", Double.NaN)
                            val priceLabel = if (price != null && !price.isNaN()) {
                                "$currency ${String.format("%.0f", price)}"
                            } else {
                                ""
                            }
                            CampusSystemNotificationCenter.showMarketListingNotification(
                                context = context,
                                itemId = itemId,
                                title = payload?.optString("title")?.takeIf { it.isNotBlank() }
                                    ?: message.ifBlank { "Campus listing" },
                                sellerName = effectiveActorName,
                                priceLabel = priceLabel,
                                category = payload?.optString("category").orEmpty(),
                                isUpdate = payload?.optBoolean("is_update", false) == true || type == "SAFEPAY_ORDER",
                                sellerUserId = actorUserId,
                                sellerAvatarUrl = actorAvatarUrl
                            )
                        }
                        "CHANNEL_MESSAGE", "CAMPUS_UPDATE" -> {
                            CampusSystemNotificationCenter.showCampusUpdateNotification(
                                context = context,
                                updateId = newestObj.optString("thread_id").takeIf { it.isNotBlank() } ?: id,
                                guildName = effectiveActorName.ifBlank { title },
                                headline = title,
                                digestLines = listOf(message.ifBlank { title }),
                                actorUserId = actorUserId,
                                actorAvatarUrl = actorAvatarUrl
                            )
                        }
                        "FRIEND_REQUEST" -> {
                            val peerUserId = actorUserId.ifBlank {
                                newestObj.optString("thread_id", "unknown_peer")
                            }
                            CampusSystemNotificationCenter.showFriendRequestNotification(
                                context = context,
                                peerUserId = peerUserId,
                                peerName = effectiveActorName,
                                serverId = newestObj.optString("server_id").ifBlank { null },
                                body = "$effectiveActorName sent you a friend request",
                                peerAvatarUrl = actorAvatarUrl
                            )
                        }
                        "FRIEND_REQUEST_ACCEPTED" -> {
                            val peerUserId = actorUserId.ifBlank {
                                newestObj.optString("thread_id", "unknown_peer")
                            }
                            CampusSystemNotificationCenter.showFriendRequestNotification(
                                context = context,
                                peerUserId = peerUserId,
                                peerName = effectiveActorName,
                                serverId = newestObj.optString("server_id").ifBlank { null },
                                body = "$effectiveActorName accepted your friend request",
                                peerAvatarUrl = actorAvatarUrl
                            )
                        }
                        else -> {
                            CampusSystemNotificationCenter.showDirectMessageNotification(
                                context = context,
                                threadId = newestObj.optString(
                                    "thread_id",
                                    actorUserId.ifBlank { "thread_unknown" }
                                ),
                                senderName = effectiveActorName.ifBlank { title },
                                messageText = message.ifBlank { "New campus message" },
                                senderUserId = actorUserId,
                                senderAvatarUrl = actorAvatarUrl
                            )
                        }
                    }
                    postedAny = true
                }
                postedAny
            }
        }.getOrDefault(false).also { postedNotif ->
            if (!CampusSystemNotificationCenter.isAppInForeground) {
                pollActiveIncomingCalls(context, supabaseUrl, supabaseKey, jwt)
            }
        }
    }

    private suspend fun pollActiveIncomingCalls(
        context: Context,
        supabaseUrl: String,
        supabaseKey: String,
        jwt: String
    ) {
        if (CampusSystemNotificationCenter.isAppInForeground) return
        val prefs = context.getSharedPreferences(PREFS_POLL, Context.MODE_PRIVATE)
        val recipientId = CampusSystemNotificationCenter.getActiveUserId(context)
            ?: prefs.getString(KEY_RECIPIENT_USER_ID, null)?.takeIf { it.isNotBlank() }
        val recipientEmail = prefs.getString(KEY_RECIPIENT_USER_EMAIL, null)?.takeIf { it.isNotBlank() }
        val authUserId = com.campus.network.core.network.SupabaseSessionStore.currentAuthUserId()
        val candidateIds = listOfNotNull(
            recipientId?.trim()?.takeIf { it.isNotBlank() },
            recipientEmail?.trim()?.lowercase()?.takeIf { it.isNotBlank() },
            authUserId
        ).distinctBy { it.lowercase() }
        if (candidateIds.isEmpty()) return

        val calleeFilter = if (candidateIds.size == 1) {
            "&callee_id=eq.${URLEncoder.encode(candidateIds.first(), "UTF-8")}"
        } else {
            val joined = candidateIds.joinToString(",") { URLEncoder.encode(it, "UTF-8") }
            "&callee_id=in.($joined)"
        }
        val req = Request.Builder()
            .url(
                "$supabaseUrl/rest/v1/campus_call_sessions?select=id,caller_id,caller_name,media_kind,created_at_epoch_ms" +
                    "&status=eq.RINGING$calleeFilter&order=created_at_epoch_ms.desc&limit=1"
            )
            .addHeader("apikey", supabaseKey)
            .addHeader("Authorization", "Bearer $jwt")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONArray(resp.body?.string() ?: return@use)
                if (arr.length() == 0) return@use
                val row = arr.getJSONObject(0)
                val sessionId = row.optString("id", "").trim()
                val callerId = row.optString("caller_id", "").trim()
                val createdAt = row.optLong("created_at_epoch_ms", 0L)
                if (sessionId.isBlank() || callerId.isBlank()) return@use
                if (IncomingCallCoordinator.isAlreadyRingingOrTerminated(sessionId)) return@use
                if (!IncomingCallCoordinator.isIncomingPushFresh(createdAt)) return@use

                val profile = runCatching {
                    SupabaseProfileNameResolver(SupabaseSdkClientProvider.defaultClient)
                        .resolveByExactUserIds(listOf(callerId))[callerId.lowercase()]
                }.getOrNull()
                val callerName = profile?.name?.takeIf { it.isRealProfileDisplayName() }
                    ?: row.optString("caller_name", "").takeIf { it.isRealProfileDisplayName() }
                    ?: "Campus Call"
                val isVideo = row.optString("media_kind", "AUDIO").equals("VIDEO", ignoreCase = true)

                IncomingCallService.startRingingSafely(
                    context = context,
                    sessionId = sessionId,
                    peerId = callerId,
                    callerName = callerName,
                    callerAvatarUrl = profile?.avatarUrl,
                    isVideo = isVideo
                )
            }
        }
    }

    fun getSavedRecipientEmail(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS_POLL, Context.MODE_PRIVATE)
            .getString(KEY_RECIPIENT_USER_EMAIL, null)
            ?.takeIf { it.isNotBlank() }

    /** Bind poll filter to the signed-in student so we only surface their inbox rows. */
    fun setRecipientUserId(context: Context, userId: String?, email: String? = null) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_POLL, Context.MODE_PRIVATE)
        val oldUserId = prefs.getString(KEY_RECIPIENT_USER_ID, null)
        val oldEmail = prefs.getString(KEY_RECIPIENT_USER_EMAIL, null)
        val newUserId = userId?.trim().orEmpty()
        val newEmail = email?.trim().orEmpty()
        val editor = prefs.edit()
            .putString(KEY_RECIPIENT_USER_ID, newUserId)
            .putString(KEY_RECIPIENT_USER_EMAIL, newEmail)
        if (oldUserId != newUserId || oldEmail != newEmail) {
            editor.remove("last_supabase_notif_id")
            editor.remove(KEY_LAST_CREATED_AT)
            editor.remove(KEY_LAST_ETAG)
        }
        editor.apply()
    }
}

class CampusNotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            CampusNotificationPollManager.pollOnce(applicationContext, isStartup = false)
            Result.success()
        }.getOrDefault(Result.retry())
    }
}
