package com.campus.network.ui.auth

import com.campus.network.core.ui.components.HomescreenOrange
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Patterns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.BuildConfig
import com.campus.network.R
import com.campus.network.core.network.DeviceAccountLimitExceededException
import com.campus.network.core.network.SupabaseGoogleAuthClient
import com.campus.network.core.security.DeviceAccountLimitPolicy
import com.campus.network.core.security.DeviceAccountLimitStore
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.theme.BrandBlueAuth
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

private val BrandAuthBlue = BrandBlueAuth

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Auth Screen incorporating SocialPulse's Google Sign-In / Sign-Up + Supabase Email/Password Auth flow:
 * - Native Google Sign-In (`GoogleSignIn` configured with `BuildConfig.GOOGLE_CLIENT_ID_WEB`
 *   exchanging `idToken` via `supabase.auth.signInWithIdToken({ provider: 'google', token })`).
 * - Unified Log In (`activeTab = 0`) and Sign Up (`activeTab = 1`) flow with Google button on both tabs,
 *   `"or"` divider, Email/Password fields, loading indicator, friendly error messages, and one-tap tab switching.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    studentProfileRepository: com.campus.network.core.data.StudentProfileRepository? = null,
    onLoginSuccess: suspend (email: String, fullName: String?, avatarUrl: String?) -> Unit,
    onNavigateToVerify: (target: String, isPhone: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val authClient = remember(context) { SupabaseGoogleAuthClient(context) }

    var showAuthSheet by rememberSaveable { mutableStateOf(false) }
    // 0 = Log In, 1 = Sign Up (Register) - matching SocialPulse app/auth/flow.tsx
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var isAwaitingGooglePicker by remember { mutableStateOf(false) }
    var loadingMessage by remember { mutableStateOf("Connecting to Patriarch...") }
    var statusBannerMessage by remember { mutableStateOf<String?>(null) }
    var isStatusError by remember { mutableStateOf(false) }
    var deviceAccountCount by remember {
        mutableIntStateOf(DeviceAccountLimitStore.effectiveAccountCount(context))
    }
    var isDeviceFlagged by remember {
        mutableStateOf(DeviceAccountLimitStore.isDeviceFlagged(context))
    }

    LaunchedEffect(Unit) {
        val (count, flagged) = authClient.refreshDeviceAccountStatus()
        deviceAccountCount = count
        isDeviceFlagged = flagged
    }

    fun refreshLocalDeviceBannerState() {
        deviceAccountCount = DeviceAccountLimitStore.effectiveAccountCount(context)
        isDeviceFlagged = DeviceAccountLimitStore.isDeviceFlagged(context)
    }

    // Form States (non-sensitive inputs preserved across process/activity recreation)
    var loginEmail by rememberSaveable { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var regFullName by rememberSaveable { mutableStateOf("") }
    var regEmail by rememberSaveable { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun showFeedback(message: String, isError: Boolean = false) {
        statusBannerMessage = message
        isStatusError = isError
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    fun attemptOpenSignUp() {
        if (isLoading) return
        if (deviceAccountCount < DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE) {
            activeTab = 1
            statusBannerMessage = null
            showAuthSheet = true
            return
        }
        coroutineScope.launch {
            val decision = authClient.checkDeviceAccountEligibility(
                email = null,
                attemptType = "signup"
            )
            refreshLocalDeviceBannerState()
            if (decision.allowed) {
                activeTab = 1
                statusBannerMessage = null
                showAuthSheet = true
            } else {
                isDeviceFlagged = true
                if (activeTab == 1) activeTab = 0
                showFeedback(
                    decision.message.ifBlank {
                        "This device has reached the maximum of 2 accounts. Adding or signing up for a new account is flagged and blocked."
                    },
                    isError = true
                )
            }
        }
    }

    fun handleGoogleAccountAuthenticated(account: GoogleSignInAccount) {
        coroutineScope.launch {
            try {
                isLoading = true
                loadingMessage = "Authenticating with Google..."
                statusBannerMessage = null
                val idToken = account.idToken
                val rawEmail = account.email ?: ""
                val displayName = account.displayName ?: ""
                val photoUrl = account.photoUrl?.toString()

                if (rawEmail.isBlank()) {
                    isLoading = false
                    showFeedback("Unable to retrieve Google account email.", isError = true)
                    return@launch
                }

                val cleanEmail = rawEmail.trim().lowercase()
                val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@").replace(".", " ") }

                val result = if (!idToken.isNullOrBlank()) {
                    authClient.signInWithGoogleIdToken(
                        idToken = idToken,
                        fallbackEmail = cleanEmail,
                        fallbackName = cleanName,
                        fallbackAvatarUrl = photoUrl
                    )
                } else {
                    Result.failure(IllegalStateException("Google ID token unavailable. Check the Google OAuth client configuration."))
                }

                result.onSuccess { sessionUser ->
                    refreshLocalDeviceBannerState()
                    val finalEmail = sessionUser.email.ifBlank { cleanEmail }.lowercase()
                    val finalName = sessionUser.fullName ?: cleanName
                    val finalAvatar = sessionUser.avatarUrl ?: photoUrl

                    loadingMessage = "Opening campus dashboard..."
                    runCatching {
                        onLoginSuccess(
                            finalEmail,
                            finalName,
                            finalAvatar
                        )
                    }.onFailure { err ->
                        isLoading = false
                        showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(err), isError = true)
                    }
                }.onFailure { err ->
                    isLoading = false
                    refreshLocalDeviceBannerState()
                    if (err is DeviceAccountLimitExceededException ||
                        err.message?.contains("maximum", ignoreCase = true) == true
                    ) {
                        runCatching {
                            val clearGso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).build()
                            GoogleSignIn.getClient(context, clearGso).signOut()
                        }
                    }
                    showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(err), isError = true)
                }
            } catch (e: Throwable) {
                isLoading = false
                showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
            }
        }
    }

    // Primary Native Google Sign-In Launcher configured with SocialPulse's GOOGLE_CLIENT_ID_WEB
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isAwaitingGooglePicker = false
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            if (account != null) {
                handleGoogleAccountAuthenticated(account)
            } else {
                isLoading = false
                showFeedback("Could not read Google account details. Please try again.", isError = true)
            }
        } catch (e: ApiException) {
            isLoading = false
            val isUserCancelled = e.statusCode == 12501 ||
                e.statusCode == 16 ||
                (result.data == null && result.resultCode == Activity.RESULT_CANCELED)
            if (!isUserCancelled) {
                showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
            }
        } catch (e: Throwable) {
            isLoading = false
            showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
        }
    }

    fun launchGoogleSignIn() {
        if (isLoading) return
        val availability = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (availability != ConnectionResult.SUCCESS) {
            showFeedback(
                "Google Play Services is required for Google Sign-In on this device. Please update Google Play Services or use Email instead.",
                isError = true
            )
            return
        }

        // Dismiss the bottom sheet before launching Play Services SignInHubActivity so we never
        // stack 4 windows on low-RAM devices.
        showAuthSheet = false
        isLoading = true
        isAwaitingGooglePicker = true
        loadingMessage = "Opening Google Sign-In..."
        statusBannerMessage = null

        try {
            val hostActivity = context.findActivity()
            if (hostActivity != null && (hostActivity.isFinishing || hostActivity.isDestroyed)) {
                isLoading = false
                isAwaitingGooglePicker = false
                return
            }
            val webClientId = BuildConfig.GOOGLE_CLIENT_ID_WEB
            val gsoBuilder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestProfile()
            if (webClientId.isNotBlank()) {
                gsoBuilder.requestIdToken(webClientId)
            }
            val googleSignInClient = GoogleSignIn.getClient(hostActivity ?: context, gsoBuilder.build())
            googleSignInClient.signOut()
                .addOnCompleteListener {
                    try {
                        val currentActivity = context.findActivity()
                        if (currentActivity != null && (currentActivity.isFinishing || currentActivity.isDestroyed)) {
                            isLoading = false
                            isAwaitingGooglePicker = false
                            return@addOnCompleteListener
                        }
                        googleSignInLauncher.launch(googleSignInClient.signInIntent)
                    } catch (launchErr: Throwable) {
                        isLoading = false
                        isAwaitingGooglePicker = false
                        showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(launchErr), isError = true)
                    }
                }
                .addOnFailureListener { signOutErr ->
                    isLoading = false
                    isAwaitingGooglePicker = false
                    showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(signOutErr), isError = true)
                }
        } catch (e: Throwable) {
            isLoading = false
            isAwaitingGooglePicker = false
            showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
        }
    }

    fun handleEmailLogin() {
        if (isLoading) return
        val cleanEmail = loginEmail.trim().lowercase()
        if (cleanEmail.isBlank() || loginPassword.isBlank()) {
            showFeedback("Please enter both your email address and password.", isError = true)
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            showFeedback("Please enter a valid email address.", isError = true)
            return
        }
        coroutineScope.launch {
            try {
                isLoading = true
                loadingMessage = "Verifying student account..."
                statusBannerMessage = null

                val exists = studentProfileRepository?.validateUserExistsInDatabase(cleanEmail)?.getOrDefault(false) ?: true
                if (!exists) {
                    isLoading = false
                    showFeedback("No registered account found for $cleanEmail. Please select Sign Up to register.", isError = true)
                    return@launch
                }

                loadingMessage = "Logging in to Patriarch..."
                val result = authClient.signInWithPassword(
                    email = cleanEmail,
                    password = loginPassword
                )
                result.onSuccess { user ->
                    refreshLocalDeviceBannerState()
                    loadingMessage = "Opening campus dashboard..."
                    runCatching {
                        onLoginSuccess(user.email.lowercase(), user.fullName, user.avatarUrl)
                    }.onFailure { err ->
                        isLoading = false
                        showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(err), isError = true)
                    }
                }.onFailure { err ->
                    isLoading = false
                    refreshLocalDeviceBannerState()
                    val friendly = SupabaseGoogleAuthClient.getFriendlyErrorMessage(err)
                    if (err.message?.contains("Email not confirmed", ignoreCase = true) == true) {
                        showAuthSheet = false
                        onNavigateToVerify(cleanEmail, false)
                    } else {
                        showFeedback(friendly, isError = true)
                    }
                }
            } catch (e: Throwable) {
                isLoading = false
                showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
            }
        }
    }

    fun handleEmailRegister() {
        if (isLoading) return
        val cleanName = regFullName.trim()
        val cleanEmail = regEmail.trim().lowercase()
        if (cleanName.isBlank() || cleanEmail.isBlank() || regPassword.isBlank()) {
            showFeedback("Please complete your name, email address, and password.", isError = true)
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            showFeedback("Please enter a valid email address.", isError = true)
            return
        }
        if (regPassword.length < 6) {
            showFeedback("Your password is too short. Please use at least 6 characters.", isError = true)
            return
        }
        coroutineScope.launch {
            try {
                isLoading = true
                loadingMessage = "Checking email availability..."
                statusBannerMessage = null

                val exists = studentProfileRepository?.validateUserExistsInDatabase(cleanEmail)?.getOrDefault(false) ?: false
                if (exists) {
                    isLoading = false
                    showFeedback("An account with $cleanEmail already exists. Please select Log In.", isError = true)
                    return@launch
                }

                loadingMessage = "Creating your account..."
                val result = authClient.signUpWithEmail(
                    fullName = cleanName,
                    email = cleanEmail,
                    password = regPassword
                )
                result.onSuccess { user ->
                    val finalEmail = user.email.ifBlank { cleanEmail }.lowercase()
                    val finalName = user.fullName ?: cleanName
                    // Dispatch real 6-digit verification code to student email via Resend
                    val otpResult = authClient.sendOtp(
                        email = finalEmail,
                        fullName = finalName
                    )
                    if (otpResult.isFailure) {
                        isLoading = false
                        showFeedback(
                            SupabaseGoogleAuthClient.getFriendlyErrorMessage(otpResult.exceptionOrNull()),
                            isError = true
                        )
                        return@onSuccess
                    }
                    isLoading = false
                    showAuthSheet = false
                    onNavigateToVerify(finalEmail, false)
                }.onFailure { err ->
                    isLoading = false
                    refreshLocalDeviceBannerState()
                    showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(err), isError = true)
                }
            } catch (e: Throwable) {
                isLoading = false
                showFeedback(SupabaseGoogleAuthClient.getFriendlyErrorMessage(e), isError = true)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BrandAuthBlue)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(0.9f))

            // Brand Logo & Name
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo_transparent),
                    contentDescription = "Patriarch Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(104.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Patriarch",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Action Buttons Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (deviceAccountCount >= DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE || isDeviceFlagged) {
                    Surface(
                        color = Color(0xFFFEF2F2),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleLiveRegion(assertive = true)
                    ) {
                        Text(
                            text = if (deviceAccountCount >= DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE) {
                                "Device limit reached (2/2 accounts). Only your 2 existing accounts can log in; new accounts or extra logins will be flagged and blocked."
                            } else {
                                "Sorry, not more than two accounts not allowed."
                            },
                            color = Color(0xFF991B1B),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (statusBannerMessage != null && !showAuthSheet) {
                    Surface(
                        color = if (isStatusError) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleLiveRegion(assertive = isStatusError)
                    ) {
                        Text(
                            text = statusBannerMessage.orEmpty(),
                            color = if (isStatusError) Color(0xFF991B1B) else Color(0xFF065F46),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // 1. Solid White "Continue with Google" Pill Button
                Button(
                    onClick = { launchGoogleSignIn() },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0F172A)
                    ),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isAwaitingGooglePicker) {
                            CircularProgressIndicator(
                                color = BrandAuthBlue,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            GoogleLogoCanvas(modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (isAwaitingGooglePicker) "Opening Google..." else "Continue with Google",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0F172A)
                        )
                    }
                }

                // 2. Solid White/Translucent "Log in" Pill Button
                Button(
                    onClick = {
                        activeTab = 0
                        statusBannerMessage = null
                        showAuthSheet = true
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.92f),
                        contentColor = BrandAuthBlue
                    ),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "Log in with Email",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandAuthBlue
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3. "Join the Patriarch program ->" Link (Opens Sign Up tab)
                Row(
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .accessibleFocusIndicator(focusedColor = Color.White, shape = CircleShape)
                        .clickable(
                            enabled = !isLoading,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Create a new Patriarch account"
                        ) {
                            attemptOpenSignUp()
                        }
                        .padding(vertical = 12.dp, horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Join the Patriarch\u00AE program",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1.1f))

            // Footer Link: "Privacy policy"
            Text(
                text = "Privacy policy",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .accessibleTouchTarget(minHeight = 48.dp)
                    .accessibleFocusIndicator(focusedColor = Color.White, shape = CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "View privacy policy notice"
                    ) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Privacy policy: Your data is secure with Patriarch.")
                        }
                    }
                    .padding(vertical = 14.dp, horizontal = 24.dp)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) { data ->
            com.campus.network.core.ui.components.CampusSuccessSnackBanner(
                message = data.visuals.message,
                onDismiss = { data.dismiss() }
            )
        }

        // Unified Auth Modal Sheet (Log In <-> Sign Up)
        if (showAuthSheet) {
            ModalBottomSheet(
                onDismissRequest = {
                    if (!isLoading) {
                        showAuthSheet = false
                    }
                },
                sheetState = sheetState,
                containerColor = HomescreenOrange,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                val loginEmailFocus = remember { FocusRequester() }
                val loginPwFocus = remember { FocusRequester() }
                val regNameFocus = remember { FocusRequester() }
                val regEmailFocus = remember { FocusRequester() }
                val regPwFocus = remember { FocusRequester() }

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    },
                    label = "AuthTabTransition"
                ) { tab ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessiblePane(if (tab == 0) "Log in" else "Create account")
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                onClick = { if (!isLoading) showAuthSheet = false },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .accessibleTouchTarget()
                                    .accessibleFocusIndicator(shape = CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close authentication sheet",
                                    tint = Color(0xFF0B0612)
                                )
                            }
                        }

                        // Header with accessible high contrast on HomescreenOrange
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (tab == 0) "Hi There!" else "Welcome!",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0B0612),
                                letterSpacing = (-0.8).sp,
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (tab == 0) {
                                    "Log in to manage your Campus account."
                                } else {
                                    "Create your verified campus account today."
                                },
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0B0612),
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (deviceAccountCount >= DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE || isDeviceFlagged) {
                            Surface(
                                color = Color(0xFFFEF2F2),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .accessibleLiveRegion(assertive = true)
                            ) {
                                Text(
                                    text = if (deviceAccountCount >= DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE) {
                                        "Device limit reached (2/2 accounts). Only your 2 existing accounts can log in; new accounts or extra logins will be flagged and blocked."
                                    } else {
                                        "Sorry, not more than two accounts not allowed."
                                    },
                                    color = Color(0xFF991B1B),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        // Status / Error Banner inside Sheet (Assertive Live Region)
                        statusBannerMessage?.let { msg ->
                            Surface(
                                color = if (isStatusError) Color(0xFFFEE2E2) else Color(0xFFDCFCE7),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp)
                                    .accessibleLiveRegion(assertive = isStatusError)
                            ) {
                                Text(
                                    text = msg,
                                    color = if (isStatusError) Color(0xFF991B1B) else Color(0xFF065F46),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }

                        // Social Sign-In / Sign-Up Button (Google)
                        OutlinedButton(
                            onClick = { launchGoogleSignIn() },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .accessibleFocusIndicator(shape = RoundedCornerShape(28.dp)),
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(1.5.dp, Color(0xFF0B0612)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0B0612)
                            )
                        ) {
                            GoogleLogoCanvas(modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (tab == 0) "Sign in with Google" else "Sign up with Google",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0B0612)
                            )
                        }

                        // "or" Divider Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = Color(0xFF0B0612).copy(alpha = 0.35f)
                            )
                            Text(
                                text = "or",
                                color = Color(0xFF0B0612),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = Color(0xFF0B0612).copy(alpha = 0.35f)
                            )
                        }

                        val authFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color(0xFF0B0612),
                            unfocusedBorderColor = Color(0xFF475569),
                            focusedTextColor = Color(0xFF0B0612),
                            unfocusedTextColor = Color(0xFF0B0612),
                            focusedLabelColor = Color(0xFF0B0612),
                            unfocusedLabelColor = Color(0xFF334155)
                        )

                        if (tab == 0) {
                            // LOGIN VIEW
                            OutlinedTextField(
                                value = loginEmail,
                                onValueChange = {
                                    loginEmail = it
                                    statusBannerMessage = null
                                },
                                label = { Text("Email address", fontWeight = FontWeight.SemiBold) },
                                placeholder = { Text("student@university.edu", color = Color(0xFF475569)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Email,
                                        contentDescription = null,
                                        tint = Color(0xFF334155)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { loginPwFocus.requestFocus() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(loginEmailFocus),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = authFieldColors
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = loginPassword,
                                onValueChange = {
                                    loginPassword = it
                                    statusBannerMessage = null
                                },
                                label = { Text("Password", fontWeight = FontWeight.SemiBold) },
                                placeholder = { Text("Enter your password", color = Color(0xFF475569)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFF334155)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.accessibleTouchTarget()
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                            tint = Color(0xFF334155)
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { handleEmailLogin() }
                                ),
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(loginPwFocus),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = authFieldColors
                            )

                            Spacer(modifier = Modifier.height(22.dp))

                            Button(
                                onClick = {
                                    if (loginEmail.isBlank()) {
                                        loginEmailFocus.requestFocus()
                                    } else if (loginPassword.isBlank()) {
                                        loginPwFocus.requestFocus()
                                    }
                                    handleEmailLogin()
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .accessibleFocusIndicator(focusedColor = Color.White, shape = RoundedCornerShape(28.dp)),
                                shape = RoundedCornerShape(28.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandAuthBlue)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text(
                                        text = "Log In",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "New here? ",
                                        color = Color(0xFF334155),
                                        fontSize = 15.sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .accessibleTouchTarget(minHeight = 48.dp)
                                            .clickable(role = Role.Button, onClickLabel = "Switch to Sign Up") {
                                                attemptOpenSignUp()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Sign Up",
                                            color = BrandAuthBlue,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            // REGISTER VIEW
                            OutlinedTextField(
                                value = regFullName,
                                onValueChange = {
                                    regFullName = it
                                    statusBannerMessage = null
                                },
                                label = { Text("Full Name", fontWeight = FontWeight.SemiBold) },
                                placeholder = { Text("e.g. Jordan Patel", color = Color(0xFF475569)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = Color(0xFF334155)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { regEmailFocus.requestFocus() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(regNameFocus),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = authFieldColors
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = regEmail,
                                onValueChange = {
                                    regEmail = it
                                    statusBannerMessage = null
                                },
                                label = { Text("Campus Email address", fontWeight = FontWeight.SemiBold) },
                                placeholder = { Text("student@university.edu", color = Color(0xFF475569)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Email,
                                        contentDescription = null,
                                        tint = Color(0xFF334155)
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { regPwFocus.requestFocus() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(regEmailFocus),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = authFieldColors
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = regPassword,
                                onValueChange = {
                                    regPassword = it
                                    statusBannerMessage = null
                                },
                                label = { Text("Password (6+ characters)", fontWeight = FontWeight.SemiBold) },
                                placeholder = { Text("Create a strong password", color = Color(0xFF475569)) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFF334155)
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.accessibleTouchTarget()
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                            tint = Color(0xFF334155)
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { handleEmailRegister() }
                                ),
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(regPwFocus),
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = authFieldColors
                            )

                            Spacer(modifier = Modifier.height(22.dp))

                            Button(
                                onClick = {
                                    when {
                                        regFullName.isBlank() -> regNameFocus.requestFocus()
                                        regEmail.isBlank() -> regEmailFocus.requestFocus()
                                        regPassword.length < 6 -> regPwFocus.requestFocus()
                                    }
                                    handleEmailRegister()
                                },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .accessibleFocusIndicator(focusedColor = Color.White, shape = RoundedCornerShape(28.dp)),
                                shape = RoundedCornerShape(28.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandAuthBlue)
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text(
                                        text = "Create Account",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Have an account? ",
                                        color = Color(0xFF334155),
                                        fontSize = 15.sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .accessibleTouchTarget(minHeight = 48.dp)
                                            .clickable(role = Role.Button, onClickLabel = "Switch to Log In") {
                                                statusBannerMessage = null
                                                activeTab = 0
                                            }
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Log In",
                                            color = BrandAuthBlue,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    if (isLoading && !isAwaitingGooglePicker) {
        Dialog(
            onDismissRequest = { /* non-dismissible */ },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = BrandAuthBlue,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = loadingMessage,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }
    }
}

/**
 * Custom multi-color Google "G" emblem drawn in Compose Canvas.
 */
@Composable
private fun GoogleLogoCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val diameter = size.minDimension - strokeWidth
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(diameter, diameter)

        // Red top arc
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Yellow left arc
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 75f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Green bottom arc
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 95f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue right arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 55f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
        )
        // Blue horizontal bar of the "G"
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, size.height * 0.50f),
            end = Offset(size.width * 0.92f, size.height * 0.50f),
            strokeWidth = strokeWidth * 0.95f,
            cap = StrokeCap.Butt
        )
    }
}
