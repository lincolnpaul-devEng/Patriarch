package com.campus.network.feature.hub.socialfeed

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.campus.network.core.data.formatFeedAudioDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class FeedPendingAudio(
    val uri: Uri,
    val durationSec: Int,
    val label: String
)

internal class FeedVoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    var isRecording: Boolean = false
        private set

    fun start(): Result<File> = runCatching {
        cancel()
        val file = File(context.cacheDir, "feed_voice_${System.currentTimeMillis()}.m4a")
        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        instance.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44_100)
            setAudioEncodingBitRate(64_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = instance
        outputFile = file
        startedAtMs = System.currentTimeMillis()
        isRecording = true
        file
    }.onFailure {
        cancel()
    }

    fun stopAndGetUri(): Pair<Uri, Int>? {
        val activeRecorder = recorder
        val file = outputFile
        val elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        recorder = null
        outputFile = null
        isRecording = false

        runCatching { activeRecorder?.stop() }
        runCatching { activeRecorder?.reset() }
        runCatching { activeRecorder?.release() }

        return if (file != null && file.exists() && file.length() > 0L) {
            Uri.fromFile(file) to elapsedSec
        } else {
            runCatching { file?.delete() }
            null
        }
    }

    fun cancel() {
        val activeRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        isRecording = false
        runCatching { activeRecorder?.stop() }
        runCatching { activeRecorder?.reset() }
        runCatching { activeRecorder?.release() }
        runCatching { file?.delete() }
    }
}

@Stable
internal class FeedAudioPlaybackController {
    private var mediaPlayer: MediaPlayer? = null
    private var currentKey: String? = null

    var playingKey by mutableStateOf<String?>(null)
        private set

    var isPreparingKey by mutableStateOf<String?>(null)
        private set

    var progress by mutableFloatStateOf(0f)
        private set

    var positionSec by mutableIntStateOf(0)
        private set

    var durationSec by mutableIntStateOf(0)
        private set

    fun togglePlay(
        context: Context,
        key: String,
        source: String,
        fallbackDurationSec: Int?
    ) {
        if (playingKey == key || isPreparingKey == key) {
            stop()
            return
        }
        stop()

        val uri = runCatching { Uri.parse(source) }.getOrNull() ?: return
        currentKey = key
        isPreparingKey = key
        durationSec = (fallbackDurationSec ?: 0).coerceAtLeast(0)
        positionSec = 0
        progress = 0f

        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            player.setDataSource(context.applicationContext, uri)
            player.setOnPreparedListener { mp ->
                if (currentKey != key || mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnPreparedListener
                }
                val detectedSec = (mp.duration / 1000).coerceAtLeast(0)
                durationSec = if (detectedSec > 0) detectedSec else (fallbackDurationSec ?: 0).coerceAtLeast(0)
                isPreparingKey = null
                playingKey = key
                mp.start()
            }
            player.setOnCompletionListener {
                if (currentKey == key) {
                    stop()
                }
            }
            player.setOnErrorListener { _, _, _ ->
                if (currentKey == key) {
                    stop()
                }
                true
            }
            player.prepareAsync()
        }.onFailure {
            stop()
        }
    }

    fun syncProgress() {
        val player = mediaPlayer ?: return
        if (playingKey == null) return
        runCatching {
            if (!player.isPlaying) return
            val totalMs = player.duration.coerceAtLeast(1)
            val currentMs = player.currentPosition.coerceIn(0, totalMs)
            progress = (currentMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            positionSec = currentMs / 1000
            if (durationSec <= 0) {
                durationSec = (totalMs / 1000).coerceAtLeast(0)
            }
        }
    }

    fun stop() {
        val oldPlayer = mediaPlayer
        mediaPlayer = null
        currentKey = null
        playingKey = null
        isPreparingKey = null
        progress = 0f
        positionSec = 0
        durationSec = 0
        runCatching {
            if (oldPlayer?.isPlaying == true) {
                oldPlayer.stop()
            }
        }
        runCatching { oldPlayer?.reset() }
        runCatching { oldPlayer?.release() }
    }

    fun release() {
        stop()
    }
}

@Composable
internal fun rememberFeedAudioPlaybackController(): FeedAudioPlaybackController {
    val controller = remember { FeedAudioPlaybackController() }
    LaunchedEffect(controller.playingKey) {
        while (controller.playingKey != null) {
            controller.syncProgress()
            delay(150L)
        }
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}

@Composable
internal fun FeedAudioPlayerCard(
    audioKey: String,
    audioUrl: String,
    durationSec: Int?,
    label: String?,
    controller: FeedAudioPlaybackController,
    palette: SocialFeedPalette,
    compact: Boolean = false,
    onRemove: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPlaying = controller.playingKey == audioKey
    val isPreparing = controller.isPreparingKey == audioKey
    val fraction = if (isPlaying) controller.progress.coerceIn(0f, 1f) else 0f
    val totalDisplay = formatFeedAudioDuration(
        if (isPlaying && controller.durationSec > 0) controller.durationSec else durationSec
    )
    val timeText = if (isPlaying) {
        "${formatFeedAudioDuration(controller.positionSec)} / $totalDisplay"
    } else {
        totalDisplay
    }

    Surface(
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        color = palette.pillBg,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 7.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 32.dp else 38.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (isPlaying) "Pause audio" else "Play audio"
                    }
                    .clickable {
                        controller.togglePlay(
                            context = context,
                            key = audioKey,
                            source = audioUrl,
                            fallbackDurationSec = durationSec
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isPreparing) {
                    CircularProgressIndicator(
                        color = palette.onAccent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(if (compact) 18.dp else 21.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label?.takeIf { it.isNotBlank() } ?: "Audio clip",
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.cardTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = timeText,
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.cardTextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.charRingTrack)
                ) {
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.accent)
                        )
                    }
                }
            }

            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(palette.mediaDismissScrim)
                        .semantics {
                            role = Role.Button
                            contentDescription = "Remove audio attachment"
                        }
                        .clickable { onRemove() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = palette.onMediaDismiss,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun FeedAudioCaptureTray(
    palette: SocialFeedPalette,
    onAudioReady: (FeedPendingAudio) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val recorder = remember(context) { FeedVoiceRecorder(context.applicationContext) }

    var isRecording by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var statusError by remember { mutableStateOf<String?>(null) }

    fun beginRecording() {
        statusError = null
        recorder.start()
            .onSuccess {
                elapsedSec = 0
                isRecording = true
            }
            .onFailure {
                isRecording = false
                statusError = "Could not start microphone recording."
            }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginRecording()
        } else {
            statusError = "Microphone permission is required to record voice audio."
        }
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            statusError = null
            coroutineScope.launch {
                val resolved = extractAudioMetadata(context, uri)
                onAudioReady(resolved)
            }
        }
    }

    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        while (isRecording) {
            delay(1_000L)
            elapsedSec += 1
            if (elapsedSec >= 120) {
                isRecording = false
                val recorded = recorder.stopAndGetUri()
                if (recorded != null) {
                    onAudioReady(
                        FeedPendingAudio(
                            uri = recorded.first,
                            durationSec = recorded.second,
                            label = "Voice note"
                        )
                    )
                }
            }
        }
    }

    DisposableEffect(recorder) {
        onDispose { recorder.cancel() }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = palette.pillBg,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isRecording) "Recording voice • ${formatFeedAudioDuration(elapsedSec)}" else "Add audio or voice note",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isRecording) palette.error else palette.cardTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.cardBg)
                        .clickable {
                            recorder.cancel()
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close audio recorder",
                        tint = palette.cardTextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (!statusError.isNullOrBlank()) {
                Text(
                    text = statusError.orEmpty(),
                    fontSize = 12.5.sp,
                    color = palette.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecording) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.accent,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable {
                                isRecording = false
                                val recorded = recorder.stopAndGetUri()
                                if (recorded != null) {
                                    onAudioReady(
                                        FeedPendingAudio(
                                            uri = recorded.first,
                                            durationSec = recorded.second,
                                            label = "Voice note"
                                        )
                                    )
                                } else {
                                    statusError = "Recording was empty. Try again."
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Stop, null, tint = palette.onAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Attach voice",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.onAccent
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardBg,
                        border = BorderStroke(0.5.dp, palette.cardBorder),
                        modifier = Modifier
                            .height(44.dp)
                            .clickable {
                                isRecording = false
                                recorder.cancel()
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.cardTextPrimary
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.accent,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    beginRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Mic, null, tint = palette.onAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Record voice",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.onAccent
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardBg,
                        border = BorderStroke(0.5.dp, palette.cardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clickable { audioFilePicker.launch("audio/*") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.LibraryMusic, null, tint = palette.cardTextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pick audio",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.cardTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun extractAudioMetadata(context: Context, uri: Uri): FeedPendingAudio =
    withContext(Dispatchers.IO) {
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Audio clip"

        val retriever = MediaMetadataRetriever()
        val durationSec = try {
            retriever.setDataSource(context, uri)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).toInt().coerceAtLeast(0)
        } catch (_: Exception) {
            0
        } finally {
            runCatching { retriever.release() }
        }

        FeedPendingAudio(
            uri = uri,
            durationSec = durationSec,
            label = displayName
        )
    }
