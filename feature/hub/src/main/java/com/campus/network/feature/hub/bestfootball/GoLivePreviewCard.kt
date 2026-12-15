package com.campus.network.feature.hub.bestfootball

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.feature.hub.R
import kotlin.math.PI
import kotlin.math.sin

private data class FloatingLikeParticleSpec(
    val phaseOffset: Float,
    val baseXFraction: Float,
    val driftAmplitudeDp: Float,
    val peakRadiusDp: Float,
    val tint: Color
)

private val GoLiveLikeParticles = listOf(
    FloatingLikeParticleSpec(0.00f, 0.80f, 5.5f, 7.6f, Color(0xFFFF2E54)),
    FloatingLikeParticleSpec(0.17f, 0.72f, -6.0f, 6.4f, Color(0xFFFF5C8D)),
    FloatingLikeParticleSpec(0.34f, 0.86f, 4.8f, 7.0f, Color(0xFFA969FE)),
    FloatingLikeParticleSpec(0.51f, 0.75f, -5.2f, 6.0f, Color(0xFFFACC15)),
    FloatingLikeParticleSpec(0.68f, 0.83f, 6.2f, 7.2f, Color(0xFFFF4D32)),
    FloatingLikeParticleSpec(0.84f, 0.77f, -4.5f, 6.6f, Color(0xFFF43F5E))
)

/**
 * Lightweight, muted looping video backdrop for the Home "GO LiVE" card.
 * Always keeps a first-frame WebP poster beneath the [TextureView] so there is
 * zero blank/black flash on initial composition or under Reduce Motion.
 */
@Composable
fun GoLiveCardVideoBackdrop(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = rememberReducedMotionEnabled()

    val mediaPlayerHolder = remember { mutableStateOf<MediaPlayer?>(null) }
    val surfaceHolder = remember { mutableStateOf<Surface?>(null) }
    val isPreparedHolder = remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, reducedMotion) {
        val observer = LifecycleEventObserver { _, event ->
            val player = mediaPlayerHolder.value ?: return@LifecycleEventObserver
            if (!isPreparedHolder.value) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!reducedMotion) {
                        runCatching { if (!player.isPlaying) player.start() }
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    runCatching { if (player.isPlaying) player.pause() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            isPreparedHolder.value = false
            mediaPlayerHolder.value?.let { player ->
                runCatching {
                    if (player.isPlaying) player.stop()
                }
                runCatching { player.release() }
            }
            mediaPlayerHolder.value = null
            surfaceHolder.value?.let { surface ->
                runCatching { surface.release() }
            }
            surfaceHolder.value = null
        }
    }

    Box(modifier = modifier) {
        Image(
            painter = painterResource(id = R.drawable.go_live_preview_poster),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .decorativeMedia()
        )

        if (!reducedMotion) {
            val videoUri = remember(context) {
                Uri.parse("android.resource://${context.packageName}/${R.raw.go_live_preview}")
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .decorativeMedia(),
                factory = { viewContext ->
                    TextureView(viewContext).apply {
                        isOpaque = false
                        var videoWidth = 240
                        var videoHeight = 366

                        fun syncCropMatrix() {
                            applyCenterCropTransform(this, videoWidth, videoHeight)
                        }

                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                runCatching {
                                    mediaPlayerHolder.value?.release()
                                    surfaceHolder.value?.release()

                                    val renderSurface = Surface(surfaceTexture)
                                    surfaceHolder.value = renderSurface
                                    isPreparedHolder.value = false

                                    val player = MediaPlayer().apply {
                                        setDataSource(viewContext, videoUri)
                                        setSurface(renderSurface)
                                        isLooping = true
                                        setVolume(0f, 0f)
                                        setOnVideoSizeChangedListener { _, vw, vh ->
                                            if (vw > 0 && vh > 0) {
                                                videoWidth = vw
                                                videoHeight = vh
                                                syncCropMatrix()
                                            }
                                        }
                                        setOnPreparedListener { preparedPlayer ->
                                            isPreparedHolder.value = true
                                            if (preparedPlayer.videoWidth > 0 && preparedPlayer.videoHeight > 0) {
                                                videoWidth = preparedPlayer.videoWidth
                                                videoHeight = preparedPlayer.videoHeight
                                            }
                                            syncCropMatrix()
                                            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                                runCatching { preparedPlayer.start() }
                                            }
                                        }
                                        setOnErrorListener { _, _, _ ->
                                            isPreparedHolder.value = false
                                            true
                                        }
                                        prepareAsync()
                                    }
                                    mediaPlayerHolder.value = player
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                syncCropMatrix()
                            }

                            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                                isPreparedHolder.value = false
                                mediaPlayerHolder.value?.let { player ->
                                    runCatching {
                                        if (player.isPlaying) player.stop()
                                    }
                                    runCatching { player.release() }
                                }
                                mediaPlayerHolder.value = null
                                surfaceHolder.value?.let { surface ->
                                    runCatching { surface.release() }
                                }
                                surfaceHolder.value = null
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                        }
                    }
                }
            )
        }
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int
) {
    val viewWidth = textureView.width.toFloat()
    val viewHeight = textureView.height.toFloat()
    if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0 || videoHeight <= 0) return

    val viewRatio = viewWidth / viewHeight
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()

    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewWidth * 0.5f, viewHeight * 0.5f)
    }
    textureView.setTransform(matrix)
}

/**
 * Lightweight GPU-drawn popping heart/like stream simulating live viewers liking the stream.
 */
@Composable
fun LiveStreamLikeOverlay(
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotionEnabled()

    val progress = if (reducedMotion) {
        0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "goLiveLikes")
        val animatedProgress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "goLiveLikeCycle"
        )
        animatedProgress
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .decorativeMedia()
    ) {
        val startY = size.height * 0.84f
        val endY = size.height * 0.30f
        val badgeCenter = Offset(size.width * 0.81f, size.height * 0.875f)

        val particlesToDraw = if (reducedMotion) GoLiveLikeParticles.take(2) else GoLiveLikeParticles
        particlesToDraw.forEachIndexed { idx, spec ->
            val t = (progress + spec.phaseOffset) % 1f
            val riseEase = 1f - (1f - t) * (1f - t) * 0.25f
            val cy = startY + (endY - startY) * riseEase

            val swayPx = sin((t * 2.0 * PI) + idx * 1.1).toFloat() * spec.driftAmplitudeDp * density
            val cx = size.width * spec.baseXFraction + swayPx

            // Pop-in scale with slight overshoot (0 -> 1.18 -> 0.94 -> 0.84)
            val popScale = when {
                t < 0.14f -> (t / 0.14f) * 1.18f
                t < 0.28f -> 1.18f - ((t - 0.14f) / 0.14f) * 0.24f
                else -> 0.94f - ((t - 0.28f) / 0.72f) * 0.10f
            }

            // Smooth fade-in and top-edge fade-out
            val particleAlpha = when {
                t < 0.10f -> (t / 0.10f)
                t > 0.72f -> ((1f - t) / 0.28f).coerceIn(0f, 1f)
                else -> 1f
            } * 0.95f

            if (particleAlpha > 0.02f && popScale > 0.05f) {
                val radiusPx = spec.peakRadiusDp * density * popScale
                drawGlossyHeart(
                    center = Offset(cx, cy),
                    radius = radiusPx,
                    fillColor = spec.tint.copy(alpha = particleAlpha),
                    highlightAlpha = particleAlpha * 0.55f
                )
            }
        }

        // Bottom-right compact live-like burst pill badge
        val beatPulse = if (reducedMotion) 1f else {
            val beat = (progress * 3f) % 1f
            1f + 0.15f * sin(beat * PI).toFloat()
        }
        val badgeRadius = 11.5f * density
        drawCircle(
            color = Color.Black.copy(alpha = 0.42f),
            radius = badgeRadius,
            center = badgeCenter
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.28f),
            radius = badgeRadius,
            center = badgeCenter,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f * density)
        )
        drawGlossyHeart(
            center = badgeCenter.copy(y = badgeCenter.y + 0.4f * density),
            radius = 5.8f * density * beatPulse,
            fillColor = Color(0xFFFF2E54),
            highlightAlpha = 0.45f
        )
    }
}

private fun DrawScope.drawGlossyHeart(
    center: Offset,
    radius: Float,
    fillColor: Color,
    highlightAlpha: Float
) {
    val w = radius * 2.1f
    val h = radius * 1.9f
    val top = center.y - h * 0.44f
    val left = center.x - w * 0.5f

    val path = Path().apply {
        moveTo(center.x, top + h * 0.28f)
        cubicTo(
            left + w * 0.35f, top - h * 0.05f,
            left - w * 0.02f, top + h * 0.08f,
            left + w * 0.04f, top + h * 0.44f
        )
        cubicTo(
            left + w * 0.10f, top + h * 0.72f,
            left + w * 0.36f, top + h * 0.88f,
            center.x, top + h
        )
        cubicTo(
            left + w * 0.64f, top + h * 0.88f,
            left + w * 0.90f, top + h * 0.72f,
            left + w * 0.96f, top + h * 0.44f
        )
        cubicTo(
            left + w * 1.02f, top + h * 0.08f,
            left + w * 0.65f, top - h * 0.05f,
            center.x, top + h * 0.28f
        )
        close()
    }
    drawPath(path = path, color = fillColor)

    if (highlightAlpha > 0.04f) {
        drawCircle(
            color = Color.White.copy(alpha = highlightAlpha),
            radius = radius * 0.20f,
            center = Offset(center.x - radius * 0.34f, center.y - radius * 0.22f)
        )
    }
}
