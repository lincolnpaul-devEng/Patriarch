package com.campus.network.core.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.campus.network.core.security.SecurityPreferencesStore
import com.campus.network.core.security.SecurityReminderPolicy
import com.campus.network.core.security.UserSecurityState
import com.campus.network.core.ui.accessibility.accessibleError
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.theme.AlertRed
import com.campus.network.core.ui.theme.AppSansFontFamily
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.BrandGold
import com.campus.network.core.ui.theme.BrandGreen
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.core.ui.theme.DarkTextPrimary
import com.campus.network.core.ui.theme.DarkTextSecondary
import com.campus.network.core.ui.theme.FocusRingDark
import com.campus.network.core.ui.theme.FocusRingLight
import com.campus.network.core.ui.theme.SurfaceWhite
import com.campus.network.core.ui.theme.TextPrimary
import com.campus.network.core.ui.theme.TextSecondary
import com.campus.network.core.ui.theme.TextWhite

private enum class SecurityUpgradeStage {
    OVERVIEW,
    PHONE_UNLOCK,
    PIN_CREATE,
    PIN_CONFIRM
}

@Immutable
private data class SecuritySheetPalette(
    val isDark: Boolean,
    val sheetBg: Color,
    val closeBg: Color,
    val closeIcon: Color,
    val headlineInk: Color,
    val rowInk: Color,
    val mutedInk: Color,
    val divider: Color,
    val pendingDot: Color,
    val pendingLine: Color,
    val primaryAccent: Color,
    val ctaBg: Color,
    val ctaText: Color,
    val shieldFill: Color,
    val shieldGlyph: Color,
    val completedBadge: Color,
    val focusRing: Color,
    val slotBg: Color,
    val slotBorder: Color
)

@Composable
private fun rememberSecuritySheetPalette(isDarkMode: Boolean): SecuritySheetPalette =
    remember(isDarkMode) {
        if (isDarkMode) {
            SecuritySheetPalette(
                isDark = true,
                sheetBg = Color(0xFF161229),
                closeBg = Color(0xFF211A3B),
                closeIcon = DarkTextPrimary,
                headlineInk = DarkTextPrimary,
                rowInk = DarkTextPrimary,
                mutedInk = DarkTextSecondary,
                divider = Color(0xFF272044),
                pendingDot = Color(0xFF473D6B),
                pendingLine = Color(0xFF332B52),
                primaryAccent = HomescreenPurple,
                ctaBg = HomescreenPurple,
                ctaText = HomescreenInk,
                shieldFill = HomescreenPurple,
                shieldGlyph = Color(0xFF161229),
                completedBadge = Color(0xFF4ADE80),
                focusRing = FocusRingDark,
                slotBg = Color(0xFF211A3B),
                slotBorder = Color(0xFF3E316B)
            )
        } else {
            SecuritySheetPalette(
                isDark = false,
                sheetBg = SurfaceWhite,
                closeBg = SurfaceWhite,
                closeIcon = Color(0xFF1A1A1A),
                headlineInk = TextPrimary,
                rowInk = Color(0xFF14181F),
                mutedInk = TextSecondary,
                divider = Color(0xFFECEEF2),
                pendingDot = Color(0xFFBDBDBD),
                pendingLine = Color(0xFFCFCFCF),
                primaryAccent = BrandBluePrimary,
                ctaBg = BrandBluePrimary,
                ctaText = TextWhite,
                shieldFill = BrandBluePrimary,
                shieldGlyph = Color.White,
                completedBadge = BrandGreen,
                focusRing = FocusRingLight,
                slotBg = Color(0xFFF8FAFC),
                slotBorder = Color(0xFFCBD5E1)
            )
        }
    }

/**
 * Patriarch-themed Security Upgrade reminder and setup bottom sheet.
 * Preserves the exact visual hierarchy, vertical stepper spacing, and above-sheet
 * floating circular close button from the reference design while keeping `AppSansFontFamily`.
 */
@Composable
fun SecurityUpgradeBottomSheet(
    userId: String,
    securityState: UserSecurityState,
    onDismiss: () -> Unit,
    onCompleted: (String) -> Unit
) {
    val context = LocalContext.current
    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val palette = rememberSecuritySheetPalette(isDarkMode)

    var stage by remember { mutableStateOf(SecurityUpgradeStage.OVERVIEW) }
    var deviceLockStatusError by remember { mutableStateOf<String?>(null) }
    var pinDraft by remember { mutableStateOf("") }
    var pinConfirmDraft by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            SecurityPreferencesStore.setPhoneUnlockEnabled(context, userId, true)
            deviceLockStatusError = null
            if (!securityState.isPinSet) {
                pinDraft = ""
                pinConfirmDraft = ""
                pinError = null
                stage = SecurityUpgradeStage.PIN_CREATE
            } else {
                onCompleted("Phone unlock verification enabled")
            }
        } else {
            deviceLockStatusError = "Verification was cancelled. Confirm your screen lock to continue."
            stage = SecurityUpgradeStage.PHONE_UNLOCK
        }
    }

    fun triggerPhoneUnlockPrompt() {
        val keyguardManager =
            context.applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager != null && keyguardManager.isDeviceSecure) {
            @Suppress("DEPRECATION")
            val credentialIntent = keyguardManager.createConfirmDeviceCredentialIntent(
                "Verify phone unlock",
                "Confirm your screen lock for faster Patriarch verification"
            )
            if (credentialIntent != null) {
                deviceLockStatusError = null
                deviceCredentialLauncher.launch(credentialIntent)
                return
            }
        }
        deviceLockStatusError =
            "No screen lock is set on this device yet. Enable a PIN, pattern, or biometric lock in device settings."
        stage = SecurityUpgradeStage.PHONE_UNLOCK
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                // Floating circular X button positioned outside & above the top-right sheet edge.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 14.dp, bottom = 12.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget(minWidth = 48.dp, minHeight = 48.dp)
                            .accessibleFocusIndicator(
                                focusedColor = palette.focusRing,
                                shape = CircleShape
                            )
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Close security upgrade",
                                onClick = onDismiss
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = palette.closeBg,
                            shadowElevation = 4.dp,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close security upgrade",
                                    tint = palette.closeIcon,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Sheet Card (consumes clicks so tapping inside sheet does not dismiss).
                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = palette.sheetBg,
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessiblePane("Security upgrade")
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        when (stage) {
                            SecurityUpgradeStage.OVERVIEW -> {
                                SecurityOverviewContent(
                                    palette = palette,
                                    securityState = securityState,
                                    onContinue = {
                                        when {
                                            !securityState.isPhoneUnlockEnabled -> triggerPhoneUnlockPrompt()
                                            else -> {
                                                pinDraft = ""
                                                pinConfirmDraft = ""
                                                pinError = null
                                                stage = SecurityUpgradeStage.PIN_CREATE
                                            }
                                        }
                                    }
                                )
                            }

                            SecurityUpgradeStage.PHONE_UNLOCK -> {
                                PhoneUnlockStepContent(
                                    palette = palette,
                                    isDeviceSecure = SecurityPreferencesStore.isDeviceLockSecure(context),
                                    errorMessage = deviceLockStatusError,
                                    onBack = { stage = SecurityUpgradeStage.OVERVIEW },
                                    onVerifyNow = { triggerPhoneUnlockPrompt() },
                                    onOpenDeviceSecurity = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    },
                                    onContinueToPin = {
                                        pinDraft = ""
                                        pinConfirmDraft = ""
                                        pinError = null
                                        stage = SecurityUpgradeStage.PIN_CREATE
                                    }
                                )
                            }

                            SecurityUpgradeStage.PIN_CREATE -> {
                                PinEntryStepContent(
                                    palette = palette,
                                    title = "Set your Patriarch PIN",
                                    subtitle = "Create a 6-digit PIN to protect wallet and marketplace actions.",
                                    ctaLabel = "Continue",
                                    pinValue = pinDraft,
                                    errorMessage = pinError,
                                    onPinChange = { updated ->
                                        pinDraft = updated
                                        pinError = null
                                    },
                                    onBack = { stage = SecurityUpgradeStage.OVERVIEW },
                                    onSubmit = {
                                        if (!SecurityReminderPolicy.isValidPin(pinDraft)) {
                                            pinError = "Enter a 6-digit numeric PIN."
                                        } else {
                                            pinConfirmDraft = ""
                                            pinError = null
                                            stage = SecurityUpgradeStage.PIN_CONFIRM
                                        }
                                    }
                                )
                            }

                            SecurityUpgradeStage.PIN_CONFIRM -> {
                                PinEntryStepContent(
                                    palette = palette,
                                    title = "Confirm your Patriarch PIN",
                                    subtitle = "Re-enter your 6-digit PIN to complete your security upgrade.",
                                    ctaLabel = "Save PIN",
                                    pinValue = pinConfirmDraft,
                                    errorMessage = pinError,
                                    onPinChange = { updated ->
                                        pinConfirmDraft = updated
                                        pinError = null
                                    },
                                    onBack = {
                                        pinConfirmDraft = ""
                                        pinError = null
                                        stage = SecurityUpgradeStage.PIN_CREATE
                                    },
                                    onSubmit = {
                                        if (pinConfirmDraft != pinDraft) {
                                            pinError = "PINs do not match. Please try again."
                                            pinConfirmDraft = ""
                                        } else if (SecurityPreferencesStore.savePin(context, userId, pinDraft)) {
                                            pinDraft = ""
                                            pinConfirmDraft = ""
                                            pinError = null
                                            onCompleted("Security upgrade saved")
                                        } else {
                                            pinError = "Unable to save PIN. Please check the 6 digits."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityOverviewContent(
    palette: SecuritySheetPalette,
    securityState: UserSecurityState,
    onContinue: () -> Unit
) {
    Text(
        text = "A small step, a big\nsecurity upgrade",
        fontFamily = AppSansFontFamily,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.4).sp,
        color = palette.headlineInk,
        modifier = Modifier.accessibleHeading()
    )

    Spacer(modifier = Modifier.height(24.dp))

    Row(modifier = Modifier.fillMaxWidth()) {
        // Left vertical stepper track: 22dp check node + 46dp vertical bar + 22dp check node
        Column(
            modifier = Modifier
                .width(24.dp)
                .padding(top = 4.dp)
                .decorativeMedia(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StepperCheckCircle(
                completed = securityState.isPhoneUnlockEnabled,
                palette = palette
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(46.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(
                        if (securityState.isPhoneUnlockEnabled) palette.primaryAccent
                        else palette.pendingLine
                    )
            )
            Spacer(modifier = Modifier.height(6.dp))
            StepperCheckCircle(
                completed = securityState.isPinSet,
                palette = palette
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Use your phone unlock for faster verification",
                        fontFamily = AppSansFontFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.rowInk
                    )
                    if (securityState.isPhoneUnlockEnabled) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Enabled",
                            fontFamily = AppSansFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.completedBadge
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                SecurityFingerprintShieldIcon(
                    shieldColor = palette.shieldFill,
                    glyphColor = palette.shieldGlyph,
                    modifier = Modifier.size(34.dp)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 15.dp),
                thickness = 1.dp,
                color = palette.divider
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 36.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Set your Patriarch PIN",
                        fontFamily = AppSansFontFamily,
                        fontSize = 15.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.rowInk
                    )
                    if (securityState.isPinSet) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "PIN active",
                            fontFamily = AppSansFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.completedBadge
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                SecurityGoldPadlockIcon(
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(28.dp))

    val ctaText = when {
        !securityState.isPhoneUnlockEnabled -> "Ok, continue"
        !securityState.isPinSet -> "Set Patriarch PIN"
        else -> "Update Patriarch PIN"
    }

    Button(
        onClick = onContinue,
        shape = RoundedCornerShape(25.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ctaBg,
            contentColor = palette.ctaText
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .accessibleFocusIndicator(
                focusedColor = palette.focusRing,
                shape = RoundedCornerShape(25.dp)
            )
    ) {
        Text(
            text = ctaText,
            fontFamily = AppSansFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PhoneUnlockStepContent(
    palette: SecuritySheetPalette,
    isDeviceSecure: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onVerifyNow: () -> Unit,
    onOpenDeviceSecurity: () -> Unit,
    onContinueToPin: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StepBackButton(palette = palette, onClick = onBack)
        Text(
            text = "Phone unlock verification",
            fontFamily = AppSansFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = palette.headlineInk,
            modifier = Modifier.accessibleHeading()
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    Text(
        text = if (isDeviceSecure) {
            "Confirm your device PIN, pattern, or biometrics once to enable quick verification."
        } else {
            "Set a screen lock in your phone settings to use phone unlock, or continue directly to set your Patriarch PIN."
        },
        fontFamily = AppSansFontFamily,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        color = palette.mutedInk
    )

    if (!errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = errorMessage,
            fontFamily = AppSansFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = AlertRed,
            modifier = Modifier.accessibleError(errorMessage)
        )
    }

    Spacer(modifier = Modifier.height(22.dp))

    Button(
        onClick = if (isDeviceSecure) onVerifyNow else onOpenDeviceSecurity,
        shape = RoundedCornerShape(25.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ctaBg,
            contentColor = palette.ctaText
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text(
            text = if (isDeviceSecure) "Verify with phone lock" else "Open device security settings",
            fontFamily = AppSansFontFamily,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        TextButton(onClick = onContinueToPin) {
            Text(
                text = "Set Patriarch PIN instead",
                fontFamily = AppSansFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.primaryAccent
            )
        }
    }
}

@Composable
private fun PinEntryStepContent(
    palette: SecuritySheetPalette,
    title: String,
    subtitle: String,
    ctaLabel: String,
    pinValue: String,
    errorMessage: String?,
    onPinChange: (String) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(title) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StepBackButton(palette = palette, onClick = onBack)
        Text(
            text = title,
            fontFamily = AppSansFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = palette.headlineInk,
            modifier = Modifier.accessibleHeading()
        )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = subtitle,
        fontFamily = AppSansFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = palette.mutedInk
    )

    Spacer(modifier = Modifier.height(20.dp))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                focusRequester.requestFocus()
                keyboardController?.show()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .semantics {
                    contentDescription = "6-digit PIN entry, ${pinValue.length} of 6 digits entered"
                }
        ) {
            repeat(SecurityReminderPolicy.PIN_LENGTH) { index ->
                val filled = index < pinValue.length
                val active = index == pinValue.length.coerceAtMost(SecurityReminderPolicy.PIN_LENGTH - 1)
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.slotBg)
                        .border(
                            width = if (active) 2.dp else 1.dp,
                            color = when {
                                !errorMessage.isNullOrBlank() -> AlertRed
                                active -> palette.primaryAccent
                                else -> palette.slotBorder
                            },
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (filled) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(palette.headlineInk)
                        )
                    }
                }
            }
        }

        // Hidden numeric input overlays the row so tapping brings up numeric PIN keyboard safely.
        BasicTextField(
            value = pinValue,
            onValueChange = { raw ->
                val filtered = raw.filter { it in '0'..'9' }.take(SecurityReminderPolicy.PIN_LENGTH)
                onPinChange(filtered)
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            visualTransformation = PasswordVisualTransformation(),
            textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .alpha(0.01f)
                .focusRequester(focusRequester)
        )
    }

    if (!errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = errorMessage,
            fontFamily = AppSansFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = AlertRed,
            modifier = Modifier.accessibleError(errorMessage)
        )
    }

    Spacer(modifier = Modifier.height(22.dp))

    Button(
        onClick = onSubmit,
        enabled = pinValue.length == SecurityReminderPolicy.PIN_LENGTH,
        shape = RoundedCornerShape(25.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ctaBg,
            contentColor = palette.ctaText
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text(
            text = ctaLabel,
            fontFamily = AppSansFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StepBackButton(
    palette: SecuritySheetPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .accessibleTouchTarget(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = palette.headlineInk,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun StepperCheckCircle(
    completed: Boolean,
    palette: SecuritySheetPalette
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (completed) palette.primaryAccent else palette.pendingDot),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = if (completed && palette.isDark) HomescreenInk else Color.White,
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Vector shield with crisp concentric fingerprint ridges tinted in Patriarch theme accent.
 */
@Composable
private fun SecurityFingerprintShieldIcon(
    shieldColor: Color,
    glyphColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.decorativeMedia()) {
        val w = size.width
        val h = size.height

        val shieldPath = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.21f)
            lineTo(w * 0.86f, h * 0.48f)
            cubicTo(w * 0.86f, h * 0.72f, w * 0.69f, h * 0.86f, w * 0.50f, h * 0.94f)
            cubicTo(w * 0.31f, h * 0.86f, w * 0.14f, h * 0.72f, w * 0.14f, h * 0.48f)
            lineTo(w * 0.14f, h * 0.21f)
            close()
        }
        drawPath(path = shieldPath, color = shieldColor)

        val strokeWidth = w * 0.055f
        val fpStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Outer top fingerprint arc
        drawArc(
            color = glyphColor,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.27f, h * 0.30f),
            size = Size(w * 0.46f, h * 0.38f),
            style = fpStroke
        )
        // Middle fingerprint arc + side curves
        drawArc(
            color = glyphColor,
            startAngle = 190f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(w * 0.33f, h * 0.37f),
            size = Size(w * 0.34f, h * 0.34f),
            style = fpStroke
        )
        // Inner arch
        drawArc(
            color = glyphColor,
            startAngle = 190f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(w * 0.40f, h * 0.44f),
            size = Size(w * 0.20f, h * 0.24f),
            style = fpStroke
        )
        // Center ridge vertical stroke
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.50f, h * 0.50f),
            end = Offset(w * 0.50f, h * 0.67f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Vector gold padlock matching the reference icon silhouette using Patriarch Heritage Gold.
 */
@Composable
private fun SecurityGoldPadlockIcon(
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.decorativeMedia()) {
        val w = size.width
        val h = size.height

        // Metallic silver shackle
        val shackleStroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        drawArc(
            color = Color(0xFFB0B8C1),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.14f),
            size = Size(w * 0.40f, h * 0.38f),
            style = shackleStroke
        )
        drawLine(
            color = Color(0xFFB0B8C1),
            start = Offset(w * 0.30f, h * 0.33f),
            end = Offset(w * 0.30f, h * 0.45f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFB0B8C1),
            start = Offset(w * 0.70f, h * 0.33f),
            end = Offset(w * 0.70f, h * 0.45f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )

        // Padlock body (Patriarch BrandGold base + bright upper face)
        drawRoundRect(
            color = BrandGold,
            topLeft = Offset(w * 0.19f, h * 0.42f),
            size = Size(w * 0.62f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawRoundRect(
            color = Color(0xFFFACC15),
            topLeft = Offset(w * 0.21f, h * 0.44f),
            size = Size(w * 0.58f, h * 0.38f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
        )

        // Keyhole
        val keyholeInk = Color(0xFF855800)
        drawCircle(
            color = keyholeInk,
            radius = w * 0.055f,
            center = Offset(w * 0.50f, h * 0.61f)
        )
        drawLine(
            color = keyholeInk,
            start = Offset(w * 0.50f, h * 0.63f),
            end = Offset(w * 0.50f, h * 0.73f),
            strokeWidth = w * 0.065f,
            cap = StrokeCap.Round
        )
    }
}
