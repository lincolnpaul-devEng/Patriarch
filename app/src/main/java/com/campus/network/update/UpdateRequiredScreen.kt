package com.campus.network.update

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.campus.network.core.ui.accessibility.accessibleError
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.theme.AppSansFontFamily
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val UpdateBgWhite = Color(0xFFFFFFFF)
private val UpdateCircleBackdrop = Color(0xFFF3F4F7)
private val UpdatePhoneFrame = Color(0xFF3B3E45)
private val UpdatePhoneBezelDetail = Color(0xFF9CA3AF)
private val UpdateMiniBannerRed = Color(0xFFF05A52)
private val UpdatePlaceholderGray = Color(0xFFC9CDD4)
private val UpdateSealGreen = Color(0xFF3BB673)
private val UpdateTitleInk = Color(0xFF1F232A)
private val UpdateBodyGray = Color(0xFF6B7280)
private val UpdateCtaCrimson = Color(0xFFC62839)

/**
 * Full-screen mandatory "Update Required" gate matching the reference visual design 1:1.
 * Automatically triggered when the hosted cloud `version.json` advertises a newer version,
 * downloads the release APK with live progress, and invokes Android's package installer.
 */
@Composable
fun UpdateRequiredScreen(
    remoteVersion: RemoteAppVersion,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var awaitingInstallPermission by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Mandatory update gate cannot be backed out of.
    BackHandler(enabled = true) { }

    // Keep dark status-bar icons crisp over pure white background.
    DisposableEffect(view) {
        var ctx: Context = view.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (controller != null && prevLightStatus != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
            }
        }
    }

    // Resume APK installation automatically once user returns from "Allow from this source".
    DisposableEffect(lifecycleOwner, awaitingInstallPermission, downloadedApk) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingInstallPermission) {
                val apkFile = downloadedApk
                if (apkFile != null && context.packageManager.canRequestPackageInstalls()) {
                    awaitingInstallPermission = false
                    val result = AppUpdateManager.launchApkInstaller(context, apkFile)
                    if (result == ApkInstallLaunchResult.FAILED) {
                        errorMessage = "Could not open installer. Try downloading in your browser."
                    } else {
                        errorMessage = null
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun startUpgradeFlow() {
        val existingApk = downloadedApk
        if (existingApk != null && existingApk.exists()) {
            when (AppUpdateManager.launchApkInstaller(context, existingApk)) {
                ApkInstallLaunchResult.LAUNCHED_INSTALLER -> {
                    errorMessage = null
                    return
                }
                ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                    awaitingInstallPermission = true
                    errorMessage = "Allow app installs from this source, then return to finish updating."
                    return
                }
                ApkInstallLaunchResult.FAILED -> {
                    // Fall through to clean re-download
                    downloadedApk = null
                }
            }
        }

        if (isDownloading) return
        scope.launch {
            isDownloading = true
            downloadProgress = 0
            errorMessage = null
            val downloadResult = AppUpdateManager.downloadApk(
                context = context,
                remote = remoteVersion,
                onProgress = { pct -> downloadProgress = pct }
            )
            isDownloading = false

            downloadResult.fold(
                onSuccess = { file ->
                    downloadedApk = file
                    when (AppUpdateManager.launchApkInstaller(context, file)) {
                        ApkInstallLaunchResult.LAUNCHED_INSTALLER -> {
                            errorMessage = null
                        }
                        ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                            awaitingInstallPermission = true
                            errorMessage =
                                "Allow installs from this source in Settings to install v${remoteVersion.versionName}."
                        }
                        ApkInstallLaunchResult.FAILED -> {
                            errorMessage = "Could not start installer. Tap below to download via browser."
                        }
                    }
                },
                onFailure = {
                    errorMessage = "Download failed. Check your connection and tap Upgrade Now again."
                }
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(UpdateBgWhite)
            .accessiblePane("Update Required")
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(0.42f))

        // Exact centered illustration: soft gray circle + miniature phone mockup + scalloped green NEW seal
        UpdatePhoneIllustration()

        Spacer(modifier = Modifier.height(34.dp))

        Text(
            text = "Update Required",
            fontFamily = AppSansFontFamily,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = UpdateTitleInk,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .accessibleHeading()
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Please update our app for an\nimproved experience! This version\nis no longer supported.",
            fontFamily = AppSansFontFamily,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Normal,
            color = UpdateBodyGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 36.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage.orEmpty(),
                fontFamily = AppSansFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = UpdateCtaCrimson,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 28.dp, vertical = 6.dp)
                    .accessibleError(errorMessage)
            )
            TextButton(
                onClick = { AppUpdateManager.openDownloadInBrowser(context, remoteVersion.apkUrl) }
            ) {
                Text(
                    text = "Download in browser instead",
                    fontFamily = AppSansFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = UpdateTitleInk
                )
            }
        }

        // Exact bottom full-width crisp rectangular crimson CTA button
        Surface(
            shape = RoundedCornerShape(3.dp),
            color = UpdateCtaCrimson,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 26.dp)
                .height(52.dp)
                .accessibleTouchTarget(minHeight = 52.dp)
                .accessibleFocusIndicator(shape = RoundedCornerShape(3.dp))
                .clickable(
                    enabled = !isDownloading,
                    role = Role.Button,
                    onClickLabel = "Upgrade app now",
                    onClick = { startUpgradeFlow() }
                )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Text(
                    text = if (isDownloading) {
                        if (downloadProgress > 0) "Downloading… $downloadProgress%" else "Downloading…"
                    } else {
                        "Upgrade Now"
                    },
                    fontFamily = AppSansFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )

                if (isDownloading) {
                    val progressFraction = (downloadProgress.coerceIn(0, 100)) / 100f
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(progressFraction.coerceAtLeast(0.06f))
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdatePhoneIllustration() {
    Box(
        modifier = Modifier
            .size(182.dp)
            .decorativeMedia(),
        contentAlignment = Alignment.Center
    ) {
        // Clipped circular gray backdrop containing the upright miniature phone mockup
        Box(
            modifier = Modifier
                .size(168.dp)
                .clip(CircleShape)
                .background(UpdateCircleBackdrop),
            contentAlignment = Alignment.BottomCenter
        ) {
            // Upright miniature smartphone body
            Column(
                modifier = Modifier
                    .width(96.dp)
                    .height(142.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(UpdatePhoneFrame)
                    .padding(start = 5.5.dp, end = 5.5.dp, top = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top camera dot + speaker grille bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(3.5.dp)
                            .clip(CircleShape)
                            .background(UpdatePhoneBezelDetail)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 22.dp, height = 2.8.dp)
                            .clip(CircleShape)
                            .background(UpdatePhoneBezelDetail)
                    )
                    Spacer(modifier = Modifier.width(9.dp))
                }

                Spacer(modifier = Modifier.height(5.dp))

                // Miniature white inner phone screen
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp))
                        .background(Color.White),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Coral-red hero header inside miniature phone screen
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(29.dp)
                            .background(UpdateMiniBannerRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.56f)
                                .height(5.5.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }

                    Spacer(modifier = Modifier.height(15.dp))

                    // Skeleton text lines
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.60f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(UpdatePlaceholderGray)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(UpdatePlaceholderGray)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Bottom-left mini red pill + pagination dots
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 16.dp, height = 7.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(UpdateMiniBannerRed)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.5.dp)) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .size(3.5.dp)
                                        .clip(CircleShape)
                                        .background(UpdatePlaceholderGray)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }
            }
        }

        // Scalloped emerald green "NEW" seal overlapping lower-right edge of circle
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-4).dp, y = (-20).dp)
                .size(54.dp),
            contentAlignment = Alignment.Center
        ) {
            ScallopedNewBadgeCanvas(
                color = UpdateSealGreen,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "NEW",
                fontFamily = AppSansFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ScallopedNewBadgeCanvas(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val outerR = size.minDimension * 0.48f
        val innerR = size.minDimension * 0.415f
        val lobes = 12
        val step = (2.0 * PI / lobes)

        val path = Path().apply {
            for (i in 0 until lobes) {
                val aStart = i * step - step * 0.5
                val aMid = i * step
                val aEnd = i * step + step * 0.5
                val x0 = cx + (innerR * cos(aStart)).toFloat()
                val y0 = cy + (innerR * sin(aStart)).toFloat()
                val xc = cx + (outerR * 1.10f * cos(aMid)).toFloat()
                val yc = cy + (outerR * 1.10f * sin(aMid)).toFloat()
                val x1 = cx + (innerR * cos(aEnd)).toFloat()
                val y1 = cy + (innerR * sin(aEnd)).toFloat()
                if (i == 0) moveTo(x0, y0)
                quadraticTo(xc, yc, x1, y1)
            }
            close()
        }
        drawPath(path = path, color = color)
    }
}
