package com.campus.network

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.emoji2.bundled.BundledEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.memory.MemoryCache
import com.campus.network.core.data.DeltaSyncManager
import com.campus.network.core.data.SyncWatermarkStore
import com.campus.network.core.network.StreamChatEngine
import com.campus.network.core.network.SupabaseSdkClientProvider
import com.campus.network.core.network.SupabaseSessionStore
import com.campus.network.core.network.call.CallMediaProviderRegistry
import com.campus.network.core.network.call.LiveStreamMediaManager
import com.campus.network.core.network.call.LiveStreamMediaRegistry
import com.campus.network.core.network.call.StreamVideoCallMediaProvider
import com.campus.network.notifications.CampusDeltaSyncWorker
import com.campus.network.notifications.CampusNotificationPollManager
import com.campus.network.notifications.SyncRetryWorker
import com.mapbox.common.MapboxOptions
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@HiltAndroidApp
class CampusApplication : Application(), ImageLoaderFactory {

    private val applicationScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** True on rooted/emulated/sideloaded devices; escrow release and live location should be restricted. */
    var isElevatedRiskDevice: Boolean = false
        private set

    lateinit var container: AppContainer
        private set

    var streamChatEngine: StreamChatEngine? = null
        private set

    private val streamChatLock = Any()
    @Volatile
    private var streamChatInitStarted = false

    fun ensureStreamChatInitialized() {
        if (streamChatInitStarted || BuildConfig.STREAM_API_KEY.isBlank()) return
        synchronized(streamChatLock) {
            if (streamChatInitStarted) return
            streamChatInitStarted = true
        }
        applicationScope.launch {
            runCatching {
                val engine = StreamChatEngine(this@CampusApplication)
                engine.initialize(apiKey = BuildConfig.STREAM_API_KEY)
                streamChatEngine = engine
            }.onFailure {
                synchronized(streamChatLock) {
                    streamChatInitStarted = false
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.12)
                    .build()
            }
            .allowRgb565(true)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .respectCacheHeaders(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        SupabaseSessionStore.initialize(this)

        // 0. Fast runtime integrity checks synchronously; blocking socket/process checks off main thread.
        val integrity = com.campus.network.core.security.RuntimeIntegrityGuard.evaluate(
            context = this,
            expectedSignatureSha256 = BuildConfig.EXPECTED_SIGNATURE_SHA256,
            includeBlockingChecks = false
        )
        isElevatedRiskDevice = integrity.isElevatedRisk
        if (!BuildConfig.DEBUG && integrity.isCritical) {
            android.os.Process.killProcess(android.os.Process.myPid())
            return
        }
        applicationScope.launch {
            val fullIntegrity = com.campus.network.core.security.RuntimeIntegrityGuard.evaluate(
                context = this@CampusApplication,
                expectedSignatureSha256 = BuildConfig.EXPECTED_SIGNATURE_SHA256,
                includeBlockingChecks = true
            )
            isElevatedRiskDevice = fullIntegrity.isElevatedRisk
            if (!BuildConfig.DEBUG && fullIntegrity.isCritical) {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }

        // 1. Initialize Bundled Google Unicode Emoji Font (Supports all ~3,700+ emojis offline)
        EmojiCompat.init(BundledEmojiCompatConfig(this))

        // 1b. Initialize Rive native runtime for animated network error views
        runCatching {
            app.rive.runtime.kotlin.core.Rive.init(this)
        }

        // 2. Initialize AppContainer (owns Room Local Cache + app-scoped repositories)
        container = DefaultAppContainer(this)

        // 2b. Set Mapbox runtime access token only; MapboxNavigationApp is initialized lazily in MapScreen
        // when the user starts walking navigation, keeping 24 MB+ native navigation libs out of cold-start RAM.
        if (BuildConfig.MAPBOX_ACCESS_TOKEN.isNotBlank()) {
            runCatching {
                MapboxOptions.accessToken = BuildConfig.MAPBOX_ACCESS_TOKEN
            }
        }

        // 3. Initialize sync watermark store + schedule periodic delta sync worker
        SyncWatermarkStore.initialize(this)
        CampusDeltaSyncWorker.schedule(this)

        // 4. Schedule periodic sync retry worker for FAILED items
        SyncRetryWorker.schedule(this)

        // 4. Start Hybrid Polling + FCM System Notification Engine
        com.campus.network.core.ui.notifications.CampusSystemNotificationCenter.activeIncomingCallStopHandler =
            { ctx, sessionId ->
                com.campus.network.call.IncomingCallService.stopRinging(ctx, sessionId)
            }
        CampusNotificationPollManager.start(this)

        // 5. Register connectivity observer: trigger immediate delta sync when back online
        registerConnectivityObserver(this)

        // 6. Defer Stream Chat SDK initialization until an authenticated session exists
        if (SupabaseSessionStore.accessToken() != null) {
            ensureStreamChatInitialized()
        }

        // 7. Stream Video peer A/V & Live Room broadcasts — same API key + stream-token edge function as Chat
        if (BuildConfig.STREAM_API_KEY.isNotBlank()) {
            CallMediaProviderRegistry.install(
                StreamVideoCallMediaProvider(
                    appContext = this,
                    apiKey = BuildConfig.STREAM_API_KEY,
                    tokenFetcher = { userId ->
                        SupabaseSdkClientProvider.fetchStreamToken(userId = userId)
                    },
                    callPreparer = { userId, callId ->
                        SupabaseSdkClientProvider.prepareStreamCall(userId = userId, callId = callId)
                    }
                )
            )
            LiveStreamMediaRegistry.install(
                LiveStreamMediaManager(
                    appContext = this,
                    apiKey = BuildConfig.STREAM_API_KEY,
                    tokenFetcher = { userId ->
                        SupabaseSdkClientProvider.fetchStreamToken(userId = userId)
                    }
                )
            )
        }
    }

    private fun registerConnectivityObserver(context: Context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                val caps = cm.getNetworkCapabilities(network) ?: return
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                ) {
                    // Device came back online — trigger immediate delta sync only while signed in
                    if (SupabaseSessionStore.accessToken() != null) {
                        applicationScope.launch {
                            runCatching {
                                DeltaSyncManager.get(context).syncAll()
                            }
                        }
                        container.liveStreamRealtimeCoordinator.reconnectIfActive()
                        SyncRetryWorker.runNow(context)
                    }
                }
            }
        }
        cm.registerDefaultNetworkCallback(callback)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW || level >= TRIM_MEMORY_UI_HIDDEN) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
