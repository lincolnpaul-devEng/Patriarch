package com.campus.network.core.ui.components

import android.content.Context
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.ui.R
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// =====================================================================
// Mood check-in prompt: shown after a real session on Map / Live screens
// =====================================================================

enum class MoodSource { MAP, LIVE_ROOM, GO_LIVE, LIVE_FEED, PROFILE }

data class MoodSnapshot(
    val score: Float,
    val label: String,
    val timestampEpochMs: Long
)

/**
 * Queues the "What's your vibe today?" check-in when a user finishes a meaningful session.
 * Scoped per signed-in user, opt-outable, and backed by reactive StateFlows.
 */
object MoodCheckIn {
    private const val PREFS = "campus_mood_check_in"
    private const val KEY_AUTO_PROMPT_ENABLED = "auto_prompt_enabled"
    private const val MAX_HISTORY = 30

    var cooldownMs: Long = 6L * 60 * 60 * 1000

    private var activeUserKey: String = ""

    private val _pending = MutableStateFlow<MoodSource?>(null)
    val pending: StateFlow<MoodSource?> = _pending.asStateFlow()

    private val _latestMood = MutableStateFlow<MoodSnapshot?>(null)
    val latestMood: StateFlow<MoodSnapshot?> = _latestMood.asStateFlow()

    private val _recentHistory = MutableStateFlow<List<MoodSnapshot>>(emptyList())
    val recentHistory: StateFlow<List<MoodSnapshot>> = _recentHistory.asStateFlow()

    private val _autoPromptEnabled = MutableStateFlow(true)
    val autoPromptEnabled: StateFlow<Boolean> = _autoPromptEnabled.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun sanitizeUserKey(userId: String): String =
        userId.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9._-]"), "_")

    private fun lastShownKey(uid: String) = "last_shown_$uid"
    private fun historyKey(uid: String) = "history_$uid"

    fun setActiveUser(context: Context, userId: String) {
        val clean = sanitizeUserKey(userId)
        activeUserKey = clean
        _autoPromptEnabled.value = isAutoPromptEnabled(context)
        if (clean.isBlank()) {
            _latestMood.value = null
            _recentHistory.value = emptyList()
            _pending.value = null
            return
        }
        val history = readHistory(context, clean)
        _recentHistory.value = history
        _latestMood.value = history.lastOrNull()
    }

    fun clearActiveUser() {
        activeUserKey = ""
        _pending.value = null
        _latestMood.value = null
        _recentHistory.value = emptyList()
    }

    fun isAutoPromptEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_PROMPT_ENABLED, true)

    fun setAutoPromptEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_PROMPT_ENABLED, enabled).apply()
        _autoPromptEnabled.value = enabled
        if (!enabled) {
            _pending.value = null
        }
    }

    fun hydrateFromRemote(context: Context, userId: String, snapshots: List<MoodSnapshot>) {
        val clean = sanitizeUserKey(userId)
        if (clean.isBlank()) return
        val ordered = snapshots
            .sortedBy { it.timestampEpochMs }
            .takeLast(MAX_HISTORY)
        writeHistory(context, clean, ordered)
        if (activeUserKey == clean || activeUserKey.isBlank()) {
            activeUserKey = clean
            _recentHistory.value = ordered
            _latestMood.value = ordered.lastOrNull()
        }
    }

    fun request(context: Context, source: MoodSource, force: Boolean = false) {
        val uid = activeUserKey
        if (uid.isBlank() || _pending.value != null) return
        if (!force && !isAutoPromptEnabled(context)) return
        if (!force) {
            val last = prefs(context).getLong(lastShownKey(uid), 0L)
            if (System.currentTimeMillis() - last < cooldownMs) return
        }
        _pending.value = source
    }

    fun openNow(source: MoodSource = MoodSource.PROFILE) {
        _pending.value = source
    }

    fun labelForMood(mood: Float): String {
        val m = mood.coerceIn(0f, 1f)
        return when {
            m < 0.25f -> "Not great"
            m < 0.50f -> "Hanging in"
            m < 0.75f -> "Good vibes"
            else -> "Amazing"
        }
    }

    fun getLatestMood(context: Context): Float? {
        _latestMood.value?.score?.let { return it }
        val uid = activeUserKey.ifBlank { return null }
        return readHistory(context, uid).lastOrNull()?.score
    }

    fun getLatestMoodLabel(context: Context): String {
        val mood = getLatestMood(context) ?: return "Tap to check in"
        return labelForMood(mood)
    }

    fun getMascotDrawableForMood(mood: Float?): Int {
        val m = (mood ?: 0.5f).coerceIn(0f, 1f)
        val idx = (m * (MascotFrames.size - 1)).roundToInt().coerceIn(0, MascotFrames.size - 1)
        return MascotFrames[idx]
    }

    internal fun markShown(context: Context) {
        val uid = activeUserKey.ifBlank { return }
        prefs(context).edit().putLong(lastShownKey(uid), System.currentTimeMillis()).apply()
    }

    internal fun dismiss() {
        _pending.value = null
    }

    /** Stored per active user as "epochMs|SOURCE|value" lines, chronological (newest last). */
    internal fun record(context: Context, source: MoodSource, value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        val nowMs = System.currentTimeMillis()
        val snap = MoodSnapshot(
            score = clamped,
            label = labelForMood(clamped),
            timestampEpochMs = nowMs
        )
        val uid = activeUserKey
        if (uid.isNotBlank()) {
            val existing = readHistory(context, uid)
            val updated = (existing + snap).takeLast(MAX_HISTORY)
            writeHistory(context, uid, updated, sourceTag = source.name)
            _recentHistory.value = updated
        } else {
            _recentHistory.value = (_recentHistory.value + snap).takeLast(MAX_HISTORY)
        }
        _latestMood.value = snap
    }

    private fun readHistory(context: Context, uid: String): List<MoodSnapshot> {
        val lines = prefs(context).getString(historyKey(uid), "").orEmpty().lines().filter { it.isNotBlank() }
        return lines.mapNotNull { line ->
            val parts = line.split("|")
            val ts = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val score = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 1f) ?: return@mapNotNull null
            MoodSnapshot(
                score = score,
                label = labelForMood(score),
                timestampEpochMs = ts
            )
        }.sortedBy { it.timestampEpochMs }.takeLast(MAX_HISTORY)
    }

    private fun writeHistory(
        context: Context,
        uid: String,
        snapshots: List<MoodSnapshot>,
        sourceTag: String = "SYNC"
    ) {
        val encoded = snapshots.takeLast(MAX_HISTORY).joinToString("\n") { s ->
            "${s.timestampEpochMs}|$sourceTag|${String.format(Locale.US, "%.2f", s.score)}"
        }
        prefs(context).edit().putString(historyKey(uid), encoded).apply()
    }
}

/**
 * Requests a mood check-in when the user leaves a screen they actually used.
 * [isActive] lets pager pages report entry/exit without leaving composition.
 */
@Composable
fun MoodSessionTracker(
    source: MoodSource,
    isActive: Boolean = true,
    minDwellMs: Long = 30_000L
) {
    val context = LocalContext.current
    DisposableEffect(isActive) {
        val start = SystemClock.elapsedRealtime()
        onDispose {
            if (isActive && SystemClock.elapsedRealtime() - start >= minDwellMs) {
                MoodCheckIn.request(context, source)
            }
        }
    }
}

/**
 * App-level host. [canPresent] is false while the user is inside an immersive or unauthenticated screen.
 * [onSaveMood] must confirm with the remote database before dismissing cleanly.
 */
@Composable
fun MoodCheckInOverlay(
    canPresent: Boolean,
    modifier: Modifier = Modifier,
    onSaveMood: suspend (source: MoodSource, score: Float, label: String) -> Result<Unit> = { _, _, _ ->
        Result.success(Unit)
    }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pending by MoodCheckIn.pending.collectAsState()
    var visible by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pending, canPresent) {
        if (pending != null && canPresent && !visible) {
            delay(450L) // let the exit transition settle first
            MoodCheckIn.markShown(context)
            saveError = null
            isSaving = false
            visible = true
        } else if (pending == null && visible) {
            visible = false
        }
    }

    val latestSnapshot by MoodCheckIn.latestMood.collectAsState()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 3 },
        exit = fadeOut(tween(200)) + slideOutVertically(tween(320)) { it / 3 },
        modifier = modifier.fillMaxSize()
    ) {
        MoodVibeCheckScreen(
            initialValue = latestSnapshot?.score ?: 0.5f,
            isSaving = isSaving,
            errorMessage = saveError,
            onClearError = { saveError = null },
            onNext = { value ->
                if (isSaving) return@MoodVibeCheckScreen
                val src = pending ?: MoodSource.PROFILE
                val label = MoodCheckIn.labelForMood(value)
                saveError = null
                isSaving = true
                scope.launch {
                    val result = onSaveMood(src, value, label)
                    isSaving = false
                    result.onSuccess {
                        MoodCheckIn.record(context, src, value)
                        visible = false
                        MoodCheckIn.dismiss()
                    }.onFailure {
                        saveError = "Couldn't save your vibe — check your connection and tap to retry"
                    }
                }
            },
            onDismiss = {
                if (!isSaving) {
                    saveError = null
                    visible = false
                    MoodCheckIn.dismiss()
                }
            }
        )
    }
}

// =====================================================================
// Screen: 1:1 with the "Mood Tracker App UI Animation" reference
// =====================================================================

internal val MascotOpenFrames = listOf(
    R.drawable.mood_mascot_00, R.drawable.mood_mascot_01, R.drawable.mood_mascot_02,
    R.drawable.mood_mascot_03, R.drawable.mood_mascot_04, R.drawable.mood_mascot_05,
    R.drawable.mood_mascot_06, R.drawable.mood_mascot_07, R.drawable.mood_mascot_08,
    R.drawable.mood_mascot_09, R.drawable.mood_mascot_10, R.drawable.mood_mascot_11,
    R.drawable.mood_mascot_12
)

internal val MascotBlinkFrames = listOf(
    R.drawable.mood_mascot_blink_00, R.drawable.mood_mascot_blink_01, R.drawable.mood_mascot_blink_02,
    R.drawable.mood_mascot_blink_03, R.drawable.mood_mascot_blink_04, R.drawable.mood_mascot_blink_05,
    R.drawable.mood_mascot_blink_06, R.drawable.mood_mascot_blink_07, R.drawable.mood_mascot_blink_08,
    R.drawable.mood_mascot_blink_09, R.drawable.mood_mascot_blink_10, R.drawable.mood_mascot_blink_11,
    R.drawable.mood_mascot_blink_12
)

internal val MascotFrames = MascotOpenFrames

// Slider fill colours sampled from the video track (red -> orange -> sand -> lime)
private val TrackGradient = listOf(
    Color(0xFFEC4B3B), Color(0xFFEF7F4E), Color(0xFFE9C46F), Color(0xFFC9CC6A), Color(0xFFA9C463)
)

// Screen backgrounds sampled from the video: warm blush (Not great) -> sand -> sage (Amazing)
private val BgStops = listOf(
    0f to Color(0xFFD6BDB1),
    0.5f to Color(0xFFD4CBB2),
    1f to Color(0xFFC3CCAE)
)

private fun sampleStops(stops: List<Pair<Float, Color>>, t: Float): Color {
    val v = t.coerceIn(0f, 1f)
    for (i in 0 until stops.size - 1) {
        val (t0, c0) = stops[i]
        val (t1, c1) = stops[i + 1]
        if (v <= t1) return lerp(c0, c1, (v - t0) / (t1 - t0))
    }
    return stops.last().second
}

private fun trackColorAt(t: Float): Color =
    sampleStops(TrackGradient.mapIndexed { i, c -> i / (TrackGradient.size - 1f) to c }, t)

private val Ink = Color(0xFF1B1B1B)
private val Muted = Color(0xFF3E3833)
private val AppSans = FontFamily.SansSerif

@Composable
fun MoodVibeCheckScreen(
    onNext: (Float) -> Unit,
    onDismiss: () -> Unit,
    initialValue: Float = 0f,
    isSaving: Boolean = false,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !isSaving, onBack = onDismiss)
    var value by remember(initialValue) { mutableFloatStateOf(initialValue.coerceIn(0f, 1f)) }
    val bg = sampleStops(BgStops, value)
    val currentMoodLabel = MoodCheckIn.labelForMood(value)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(lerp(bg, Color.White, 0.18f), bg, lerp(bg, Color.White, 0.08f))))
            .accessiblePane("Mood Check-In")
    ) {
        // Accessible top dismiss button (48dp target around visual pill)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 10.dp, end = 12.dp)
                .accessibleTouchTarget()
                .accessibleFocusIndicator(shape = CircleShape)
                .clickable(
                    enabled = !isSaving,
                    role = Role.Button,
                    onClickLabel = "Dismiss mood check-in",
                    onClick = onDismiss
                )
                .semantics { contentDescription = "Dismiss mood check-in" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Ink.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = Ink,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.75f))
            Text(
                text = "What\u2019s your vibe today?",
                color = Ink,
                fontFamily = AppSans,
                fontWeight = FontWeight.Medium,
                fontSize = 27.sp,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Current mood: $currentMoodLabel · Drag slider or tap a step",
                color = Muted,
                fontFamily = AppSans,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(0.55f))

            InteractiveMoodMascot(
                value = value,
                onValueChange = {
                    if (!isSaving) {
                        value = it
                        onClearError()
                    }
                },
                modifier = Modifier.size(280.dp)
            )

            Spacer(Modifier.weight(0.9f))

            MoodSlider(
                value = value,
                onValueChange = {
                    if (!isSaving) {
                        value = it
                        onClearError()
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = !isSaving,
                            role = Role.Button,
                            onClickLabel = "Decrease mood intensity"
                        ) {
                            value = (value - 0.25f).coerceIn(0f, 1f)
                            onClearError()
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Not great", color = Ink, fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                }
                Box(
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = !isSaving,
                            role = Role.Button,
                            onClickLabel = "Increase mood intensity"
                        ) {
                            value = (value + 0.25f).coerceIn(0f, 1f)
                            onClearError()
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Amazing", color = Ink, fontFamily = AppSans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget()
                        .accessibleLiveRegion(assertive = true)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF991B1B))
                        .clickable(
                            enabled = !isSaving,
                            role = Role.Button,
                            onClickLabel = "Retry saving vibe"
                        ) { onNext(value) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$errorMessage (Tap to retry)",
                        color = Color.White,
                        fontFamily = AppSans,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.height(28.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .accessibleFocusIndicator(shape = RoundedCornerShape(30.dp))
                    .clip(RoundedCornerShape(30.dp))
                    .background(if (isSaving) Color.Black.copy(alpha = 0.78f) else Color.Black)
                    .clickable(
                        enabled = !isSaving,
                        role = Role.Button,
                        onClickLabel = if (isSaving) "Saving vibe" else "Save vibe: $currentMoodLabel"
                    ) { onNext(value) }
                    .semantics {
                        contentDescription = if (isSaving) "Saving vibe" else "Save vibe ($currentMoodLabel)"
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text("Save Vibe", color = Color.White, fontFamily = AppSans, fontWeight = FontWeight.Medium, fontSize = 17.sp)
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

/**
 * Fur mascot rendered from the rigged Blender asset (13 baked mood poses, cross-faded).
 * Interactive: breathes, tilts toward your drag, squishes when tapped, and can be dragged
 * sideways to change mood directly.
 */
@Composable
private fun InteractiveMoodMascot(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reducedMotion = rememberReducedMotionEnabled()

    val breath = if (reducedMotion) {
        0.5f
    } else {
        val anim by rememberInfiniteTransition(label = "breath").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "breathPhase"
        )
        anim
    }
    val squashY = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    val lookX = remember { Animatable(0f) }

    val pos = value.coerceIn(0f, 1f) * (MascotFrames.size - 1)
    val i0 = pos.toInt().coerceIn(0, MascotFrames.size - 1)
    val i1 = (i0 + 1).coerceAtMost(MascotFrames.size - 1)
    val blend = pos - i0
    val nearest = pos.roundToInt()

    // Haptic tick + tiny pop whenever the mascot moves to a new pose
    var lastFrame by remember { mutableStateOf(nearest) }
    LaunchedEffect(nearest, reducedMotion) {
        if (nearest != lastFrame) {
            lastFrame = nearest
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (!reducedMotion) {
                squashY.snapTo(0.97f)
                squashY.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
            }
        }
    }

    // Lifelike autonomous blinking engine (skipped when reduced motion is enabled)
    val blinkAnim = remember { Animatable(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            blinkAnim.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            val waitMs = kotlin.random.Random.nextLong(2400L, 4600L)
            delay(waitMs)
            blinkAnim.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
            delay(30L)
            blinkAnim.animateTo(0f, tween(100, easing = FastOutSlowInEasing))

            // 30% chance of double blink
            if (kotlin.random.Random.nextFloat() < 0.30f) {
                delay(110L)
                blinkAnim.animateTo(1f, tween(65, easing = FastOutSlowInEasing))
                delay(25L)
                blinkAnim.animateTo(0f, tween(90, easing = FastOutSlowInEasing))
            }
        }
    }

    val openPainters = MascotOpenFrames.map { painterResource(it) }
    val blinkPainters = MascotBlinkFrames.map { painterResource(it) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        squashY.animateTo(0.84f, tween(90))
                        squashY.animateTo(1f, spring(dampingRatio = 0.32f, stiffness = Spring.StiffnessMediumLow))
                    }
                    scope.launch {
                        blinkAnim.animateTo(1f, tween(60, easing = FastOutSlowInEasing))
                        delay(35L)
                        blinkAnim.animateTo(0f, tween(100, easing = FastOutSlowInEasing))
                    }
                })
            }
            .pointerInput(Unit) {
                val widthPx = size.width.toFloat()
                var current = 0f
                detectDragGestures(
                    onDragStart = { current = pos / (MascotFrames.size - 1) },
                    onDragEnd = {
                        scope.launch { tilt.animateTo(0f, spring(dampingRatio = 0.4f)) }
                        scope.launch { lookX.animateTo(0f, spring(dampingRatio = 0.5f)) }
                    },
                    onDragCancel = {
                        scope.launch { tilt.animateTo(0f, spring(dampingRatio = 0.4f)) }
                        scope.launch { lookX.animateTo(0f, spring(dampingRatio = 0.5f)) }
                    }
                ) { change, drag ->
                    change.consume()
                    current = (current + drag.x / (widthPx * 1.4f)).coerceIn(0f, 1f)
                    onValueChange(current)
                    scope.launch { tilt.snapTo((tilt.value + drag.x * 0.06f).coerceIn(-9f, 9f)) }
                    scope.launch { lookX.snapTo((lookX.value + drag.x * 0.25f).coerceIn(-18f, 18f)) }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Soft contact shadow on the "floor"
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width * 0.62f * (1f + 0.02f * breath)
            val h = size.height * 0.07f
            val center = Offset(size.width / 2f + lookX.value * density.density * 0.4f, size.height * 0.80f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent),
                    center = center,
                    radius = w / 2f
                ),
                topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
                size = Size(w, h)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = with(density) { (lookX.value * 0.6f).toDp() })
                .graphicsLayer {
                    val b = 1f + 0.025f * breath
                    scaleX = b * (2f - squashY.value).coerceAtMost(1.12f)
                    scaleY = b * squashY.value
                    rotationZ = tilt.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.82f)
                }
        ) {
            val blinkVal = blinkAnim.value
            val openAlpha = (1f - blinkVal).coerceIn(0f, 1f)

            // Open eyes layer (interpolates smoothly with mood slider)
            if (openAlpha > 0.01f) {
                Image(
                    painter = openPainters[i0],
                    contentDescription = "Mood mascot showing ${MoodCheckIn.labelForMood(value)}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = openAlpha }
                )
                if (i1 != i0 && blend > 0.01f) {
                    Image(
                        painter = openPainters[i1],
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = blend * openAlpha }
                    )
                }
            }

            // Blinking eyelids layer (matches current mood color and closes/opens autonomously)
            if (blinkVal > 0.01f) {
                Image(
                    painter = blinkPainters[i0],
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = blinkVal }
                )
                if (i1 != i0 && blend > 0.01f) {
                    Image(
                        painter = blinkPainters[i1],
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = blend * blinkVal }
                    )
                }
            }
        }
    }
}

@Composable
private fun MoodSlider(value: Float, onValueChange: (Float) -> Unit) {
    val density = LocalDensity.current
    val trackHeight = 54.dp
    val thumbW = 62.dp
    val thumbH = 42.dp
    val inset = 6.dp
    val thumbColor = trackColorAt(value)
    val moodLabel = MoodCheckIn.labelForMood(value)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .accessibleFocusIndicator(shape = RoundedCornerShape(trackHeight / 2))
            .clip(RoundedCornerShape(trackHeight / 2))
            .background(Color.White.copy(alpha = 0.42f))
            .border(1.5.dp, Color(0xFF475569), RoundedCornerShape(trackHeight / 2))
            .semantics {
                contentDescription = "Mood level slider"
                stateDescription = "$moodLabel (${(value * 100).roundToInt()}%)"
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f, 4)
                setProgress { target ->
                    val clamped = target.coerceIn(0f, 1f)
                    onValueChange(clamped)
                    true
                }
            }
    ) {
        val maxTrackWidth = maxWidth
        val travelPx = with(density) { (maxTrackWidth - thumbW - inset * 2).toPx() }
        val thumbX = with(density) { (travelPx * value).toDp() } + inset

        fun setFromX(x: Float) {
            val start = with(density) { (inset + thumbW / 2).toPx() }
            onValueChange(((x - start) / travelPx).coerceIn(0f, 1f))
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(travelPx) { detectTapGestures { setFromX(it.x) } }
                .pointerInput(travelPx) {
                    detectHorizontalDragGestures(onDragStart = { setFromX(it.x) }) { change, _ ->
                        change.consume()
                        setFromX(change.position.x)
                    }
                }
        ) {
            // Gradient fill from the left edge smoothly into the thumb
            val fillWidth = (thumbX + thumbW / 2 + 10.dp).coerceAtMost(maxTrackWidth)
            Box(
                Modifier
                    .width(fillWidth)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(trackHeight / 2))
                    .background(
                        Brush.horizontalGradient(
                            colors = TrackGradient.take(
                                (1 + (value * (TrackGradient.size - 1)).roundToInt()).coerceIn(2, TrackGradient.size)
                            )
                        )
                    )
            )
            // Thumb: white pill with a rim that matches the current mood colour
            Box(
                Modifier
                    .offset(x = thumbX, y = (trackHeight - thumbH) / 2)
                    .size(thumbW, thumbH)
                    .clip(RoundedCornerShape(thumbH / 2))
                    .background(thumbColor)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(thumbH / 2))
                    .background(Color.White)
            )
        }
    }
}

private fun formatRelativeMoodTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - epochMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 2L -> "Just now"
        mins < 60L -> "${mins}m ago"
        mins < 24L * 60L -> "${mins / 60L}h ago"
        else -> "${mins / (24L * 60L)}d ago"
    }
}

/**
 * Profile / Home card showing today's vibe, recent mood trail, and quick access to check in.
 */
@Composable
fun TodayVibeCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = { MoodCheckIn.openNow(MoodSource.PROFILE) }
) {
    val latestSnapshot by MoodCheckIn.latestMood.collectAsState()
    val history by MoodCheckIn.recentHistory.collectAsState()

    val latestScore = latestSnapshot?.score
    val latestLabel = latestSnapshot?.let { snap ->
        val rel = formatRelativeMoodTime(snap.timestampEpochMs)
        if (rel.isNotBlank()) "${snap.label} · $rel" else snap.label
    }
    val trail = remember(history) { history.takeLast(7) }

    val mascotRes = MoodCheckIn.getMascotDrawableForMood(latestScore ?: 0.9f)
    val moodColor = trackColorAt(latestScore ?: 0.9f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF16181D))
            .border(1.dp, Color(0xFF333846), RoundedCornerShape(18.dp))
            .accessibleTouchTarget()
            .accessibleFocusIndicator(focusedColor = Color(0xFFFDE047), shape = RoundedCornerShape(18.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = if (latestScore != null) "Update mood check-in" else "Start mood check-in"
            ) { onClick() }
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mascot avatar preview
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF21252F))
                    .border(1.5.dp, moodColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(mascotRes),
                    contentDescription = "Mascot mood",
                    modifier = Modifier.size(46.dp),
                    contentScale = ContentScale.Fit
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Today's Vibe",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(moodColor)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = latestLabel ?: "How are you feeling right now?",
                    color = Color(0xFF9EA3AE),
                    fontSize = 13.sp
                )
                if (trail.size > 1) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        trail.forEachIndexed { idx, item ->
                            val isNewest = idx == trail.lastIndex
                            Box(
                                modifier = Modifier
                                    .size(if (isNewest) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(trackColorAt(item.score))
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF232732))
                    .border(1.dp, Color(0xFF333846), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (latestScore != null) "Update" else "Check in",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
