package com.campus.network.core.network

import android.content.Context
import com.campus.network.core.security.DeviceAccountDecision
import com.campus.network.core.security.DeviceAccountLimitPolicy
import com.campus.network.core.security.DeviceAccountLimitStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class DeviceAccountLimitExceededException(
    message: String,
    val accountCount: Int = DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE,
    val flagged: Boolean = true
) : SecurityException(message)

data class AuthenticatedSessionUser(
    val userId: String,
    val email: String,
    val fullName: String?,
    val avatarUrl: String?,
    val accessToken: String?,
    val refreshToken: String? = null,
    val requiresEmailConfirmation: Boolean = false
)

/**
 * GoTrue returns HTTP 200 with an empty `identities` array when email enumeration protection
 * masks an already-registered signup attempt instead of returning 422.
 */
internal fun isObfuscatedDuplicateSignupResponse(body: String): Boolean {
    return runCatching {
        val root = JSONObject(body)
        val userObj = root.optJSONObject("user") ?: root
        val identities = userObj.optJSONArray("identities") ?: return@runCatching false
        identities.length() == 0
    }.getOrDefault(false)
}

class SupabaseGoogleAuthClient(
    context: Context,
    private val supabaseClient: SupabaseSdkClientProvider = SupabaseSdkClientProvider(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        SupabaseSessionStore.initialize(context)
    }

    val googleWebClientId: String
        get() = BuildConfig.GOOGLE_CLIENT_ID_WEB

    val googleAndroidClientId: String
        get() = BuildConfig.GOOGLE_CLIENT_ID_ANDROID

    private val supabaseUrl: String = BuildConfig.SUPABASE_URL
    private val supabaseKey: String = BuildConfig.SUPABASE_ANON_KEY

    private suspend fun invokeSupabaseRest(
        method: String,
        path: String,
        body: String? = null,
        authBearer: String = supabaseKey
    ): String = withContext(ioDispatcher) {
        val cleanPath = path.removePrefix("/")
        val url = URL("$supabaseUrl/$cleanPath")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            doInput = true
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("apikey", supabaseKey)
            setRequestProperty("Authorization", "Bearer $authBearer")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                outputStream.use { it.write(bytes) }
            }
        }
        val responseCode = connection.responseCode
        val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
        val responseBody = stream?.use { it.readBytes() }?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()
        if (responseCode !in 200..299) {
            throw IllegalStateException(extractSupabaseError(responseBody).ifBlank { "HTTP $responseCode" })
        }
        responseBody
    }

    suspend fun refreshDeviceAccountStatus(): Pair<Int, Boolean> = withContext(ioDispatcher) {
        runCatching {
            val deviceHash = DeviceAccountLimitStore.getDeviceHash(appContext)
            val payload = JSONObject().put("p_device_hash", deviceHash).toString()
            val response = invokeSupabaseRest("POST", "rest/v1/rpc/get_device_account_status", payload)
            val json = JSONObject(response)
            val count = json.optInt("account_count", 0)
            val flagged = json.optBoolean("flagged", false)
            DeviceAccountLimitStore.syncServerState(appContext, count, flagged)
        }
        DeviceAccountLimitStore.effectiveAccountCount(appContext) to DeviceAccountLimitStore.isDeviceFlagged(appContext)
    }

    suspend fun checkDeviceAccountEligibility(
        email: String? = null,
        attemptType: String = "signup"
    ): DeviceAccountDecision = withContext(ioDispatcher) {
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val cleanType = attemptType.trim().lowercase().ifBlank { "signup" }
        val localDecision = DeviceAccountLimitStore.checkLocalEligibility(
            context = appContext,
            candidateEmail = cleanEmail,
            isNewSignup = cleanType == "signup"
        )
        val deviceHash = DeviceAccountLimitStore.getDeviceHash(appContext)
        val payload = JSONObject().apply {
            put("p_device_hash", deviceHash)
            if (cleanEmail != null) put("p_email", cleanEmail) else put("p_email", JSONObject.NULL)
            put("p_attempt_type", cleanType)
        }.toString()

        val serverJson = runCatching {
            val response = invokeSupabaseRest("POST", "rest/v1/rpc/check_device_account_eligibility", payload)
            JSONObject(response)
        }.getOrNull()

        if (serverJson != null) {
            val serverAllowed = serverJson.optBoolean("allowed", true)
            val serverAlreadyBound = serverJson.optBoolean("already_bound", false)
            val serverFlagged = serverJson.optBoolean("flagged", false)
            val serverCount = serverJson.optInt("account_count", 0)
            val serverMessage = serverJson.optString("message", "").trim()
            DeviceAccountLimitStore.syncServerState(appContext, serverCount, serverFlagged)

            if (!serverAllowed) {
                DeviceAccountLimitStore.recordLocalFlag(appContext, cleanEmail, cleanType)
                return@withContext DeviceAccountDecision(
                    allowed = false,
                    alreadyBound = false,
                    flagged = true,
                    accountCount = maxOf(serverCount, localDecision.accountCount),
                    message = serverMessage.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE }
                )
            }
            if (!serverAlreadyBound && !localDecision.allowed) {
                DeviceAccountLimitStore.recordLocalFlag(appContext, cleanEmail, cleanType)
                runCatching {
                    val flagBody = JSONObject().apply {
                        put("p_device_hash", deviceHash)
                        if (cleanEmail != null) put("p_email", cleanEmail) else put("p_email", JSONObject.NULL)
                        put("p_attempt_type", cleanType)
                        put("p_reason", "MAX_ACCOUNTS_PER_DEVICE_EXCEEDED")
                    }.toString()
                    invokeSupabaseRest("POST", "rest/v1/rpc/flag_device_account_attempt", flagBody)
                }
                return@withContext localDecision.copy(
                    flagged = true,
                    accountCount = maxOf(serverCount, localDecision.accountCount)
                )
            }
            return@withContext DeviceAccountDecision(
                allowed = true,
                alreadyBound = serverAlreadyBound,
                flagged = false,
                accountCount = maxOf(serverCount, localDecision.accountCount)
            )
        }

        if (!localDecision.allowed) {
            DeviceAccountLimitStore.recordLocalFlag(appContext, cleanEmail, cleanType)
        }
        localDecision
    }

    suspend fun flagDeviceAccountAttempt(
        email: String?,
        attemptType: String,
        reason: String = "MAX_ACCOUNTS_PER_DEVICE_EXCEEDED"
    ) = withContext(ioDispatcher) {
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val cleanType = attemptType.trim().lowercase().ifBlank { "add_profile" }
        DeviceAccountLimitStore.recordLocalFlag(appContext, cleanEmail, cleanType)
        runCatching {
            val deviceHash = DeviceAccountLimitStore.getDeviceHash(appContext)
            val payload = JSONObject().apply {
                put("p_device_hash", deviceHash)
                if (cleanEmail != null) put("p_email", cleanEmail) else put("p_email", JSONObject.NULL)
                put("p_attempt_type", cleanType)
                put("p_reason", reason)
            }.toString()
            val bearer = SupabaseSessionStore.accessToken() ?: supabaseKey
            invokeSupabaseRest(
                method = "POST",
                path = "rest/v1/rpc/flag_device_account_attempt",
                body = payload,
                authBearer = bearer
            )
        }
        Unit
    }

    private suspend fun enforceAndRegisterDeviceAccount(
        user: AuthenticatedSessionUser,
        attemptType: String
    ) {
        val cleanType = attemptType.trim().lowercase().ifBlank { "login" }
        val localDecision = DeviceAccountLimitStore.checkLocalEligibility(
            context = appContext,
            candidateUserId = user.userId,
            candidateEmail = user.email,
            isNewSignup = false
        )
        val deviceHash = DeviceAccountLimitStore.getDeviceHash(appContext)
        val payload = JSONObject().apply {
            put("p_device_hash", deviceHash)
            put("p_attempt_type", cleanType)
        }.toString()

        val serverJson = if (!user.accessToken.isNullOrBlank()) {
            runCatching {
                val response = invokeSupabaseRest(
                    method = "POST",
                    path = "rest/v1/rpc/register_device_account_login",
                    body = payload,
                    authBearer = user.accessToken
                )
                JSONObject(response)
            }.getOrNull()
        } else {
            null
        }

        if (serverJson != null) {
            val serverAllowed = serverJson.optBoolean("allowed", true)
            val serverAlreadyBound = serverJson.optBoolean("already_bound", false)
            val serverFlagged = serverJson.optBoolean("flagged", false)
            val serverCount = serverJson.optInt("account_count", 0)
            val serverMessage = serverJson.optString("message", "").trim()
            DeviceAccountLimitStore.syncServerState(appContext, serverCount, serverFlagged)

            if (!serverAllowed) {
                DeviceAccountLimitStore.recordLocalFlag(appContext, user.email, cleanType)
                signOutAndAwait()
                throw DeviceAccountLimitExceededException(
                    message = serverMessage.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                    accountCount = serverCount,
                    flagged = true
                )
            }
            if (!serverAlreadyBound && !localDecision.allowed) {
                flagDeviceAccountAttempt(user.email, cleanType)
                signOutAndAwait()
                throw DeviceAccountLimitExceededException(
                    message = localDecision.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                    accountCount = localDecision.accountCount,
                    flagged = true
                )
            }
            DeviceAccountLimitStore.recordBoundAccount(appContext, user.userId, user.email)
            return
        }

        if (!localDecision.allowed) {
            DeviceAccountLimitStore.recordLocalFlag(appContext, user.email, cleanType)
            signOutAndAwait()
            throw DeviceAccountLimitExceededException(
                message = localDecision.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                accountCount = localDecision.accountCount,
                flagged = true
            )
        }
        DeviceAccountLimitStore.recordBoundAccount(appContext, user.userId, user.email)
    }

    suspend fun ensureCurrentSessionRegisteredOnDevice() = withContext(ioDispatcher) {
        val saved = getSavedSession() ?: return@withContext
        val deviceHash = DeviceAccountLimitStore.getDeviceHash(appContext)
        val payload = JSONObject().apply {
            put("p_device_hash", deviceHash)
            put("p_attempt_type", "session_restore")
        }.toString()
        val serverJson = runCatching {
            val bearer = saved.accessToken ?: supabaseKey
            val response = invokeSupabaseRest(
                method = "POST",
                path = "rest/v1/rpc/register_device_account_login",
                body = payload,
                authBearer = bearer
            )
            JSONObject(response)
        }.getOrNull()
        if (serverJson != null) {
            val serverCount = serverJson.optInt("account_count", 0)
            val serverFlagged = serverJson.optBoolean("flagged", false)
            DeviceAccountLimitStore.syncServerState(appContext, serverCount, serverFlagged)
        }
        DeviceAccountLimitStore.recordBoundAccount(appContext, saved.userId, saved.email)
        Unit
    }

    suspend fun signInWithGoogleIdToken(
        idToken: String,
        fallbackEmail: String? = null,
        fallbackName: String? = null,
        fallbackAvatarUrl: String? = null
    ): Result<AuthenticatedSessionUser> = withContext(ioDispatcher) {
        runCatching {
            if (!fallbackEmail.isNullOrBlank()) {
                val eligibility = checkDeviceAccountEligibility(
                    email = fallbackEmail,
                    attemptType = "google_login"
                )
                if (!eligibility.allowed) {
                    throw DeviceAccountLimitExceededException(
                        message = eligibility.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                        accountCount = eligibility.accountCount,
                        flagged = true
                    )
                }
            }
            val payload = JSONObject().apply {
                put("provider", "google")
                put("id_token", idToken)
            }.toString()
            val response = invokeSupabaseRest("POST", "auth/v1/token?grant_type=id_token", payload)
            val user = parseAuthResponse(response, fallbackEmail, fallbackName, fallbackAvatarUrl)
            enforceAndRegisterDeviceAccount(user, "google_login")
            saveSession(response, user)
            user
        }
    }

    suspend fun signInWithIdToken(
        idToken: String,
        fallbackEmail: String? = null,
        fallbackName: String? = null,
        fallbackAvatarUrl: String? = null
    ): Result<AuthenticatedSessionUser> = signInWithGoogleIdToken(
        idToken = idToken,
        fallbackEmail = fallbackEmail,
        fallbackName = fallbackName,
        fallbackAvatarUrl = fallbackAvatarUrl
    )

    suspend fun signInWithGoogleAccountProfile(
        email: String,
        fullName: String?,
        avatarUrl: String?,
        googleId: String?
    ): Result<AuthenticatedSessionUser> = withContext(ioDispatcher) {
        runCatching {
            // Fabricated local-only sessions are no longer supported: the caller must
            // complete a real Supabase Auth exchange (ID token / password / OTP).
            error("A real Supabase session is required; Google-account profile fallback was removed")
        }
    }

    suspend fun signInWithPassword(
        email: String,
        password: String
    ): Result<AuthenticatedSessionUser> = withContext(ioDispatcher) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val eligibility = checkDeviceAccountEligibility(
                email = cleanEmail,
                attemptType = "login"
            )
            if (!eligibility.allowed) {
                throw DeviceAccountLimitExceededException(
                    message = eligibility.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                    accountCount = eligibility.accountCount,
                    flagged = true
                )
            }
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }.toString()
            val response = invokeSupabaseRest("POST", "auth/v1/token?grant_type=password", payload)
            val user = parseAuthResponse(response, email.trim(), null, null)
            enforceAndRegisterDeviceAccount(user, "login")
            saveSession(response, user)
            user
        }
    }

    suspend fun signUpWithEmail(
        fullName: String,
        email: String,
        password: String
    ): Result<AuthenticatedSessionUser> = withContext(ioDispatcher) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val eligibility = checkDeviceAccountEligibility(
                email = cleanEmail,
                attemptType = "signup"
            )
            if (!eligibility.allowed) {
                throw DeviceAccountLimitExceededException(
                    message = eligibility.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                    accountCount = eligibility.accountCount,
                    flagged = true
                )
            }
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("password", password)
                put("data", JSONObject().apply {
                    put("full_name", fullName.trim())
                })
            }.toString()
            val response = invokeSupabaseRest("POST", "auth/v1/signup", payload)
            if (isObfuscatedDuplicateSignupResponse(response)) {
                throw IllegalStateException("User already registered")
            }
            val user = parseAuthResponse(response, cleanEmail, fullName.trim(), null)
            if (!user.accessToken.isNullOrBlank()) {
                enforceAndRegisterDeviceAccount(user, "signup")
            }
            saveSession(response, user)
            user
        }
    }

    suspend fun sendOtp(
        email: String,
        fullName: String? = null,
        createUser: Boolean = false
    ): Result<Boolean> = withContext(ioDispatcher) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            if (createUser) {
                val eligibility = checkDeviceAccountEligibility(
                    email = cleanEmail,
                    attemptType = "signup"
                )
                if (!eligibility.allowed) {
                    throw DeviceAccountLimitExceededException(
                        message = eligibility.message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE },
                        accountCount = eligibility.accountCount,
                        flagged = true
                    )
                }
            }
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("create_user", createUser)
                if (!fullName.isNullOrBlank()) {
                    put("data", JSONObject().apply { put("full_name", fullName.trim()) })
                }
            }.toString()
            invokeSupabaseRest("POST", "auth/v1/otp", payload)
            true
        }
    }

    suspend fun verifyOtp(
        email: String,
        token: String,
        type: String = "signup"
    ): Result<AuthenticatedSessionUser> = withContext(ioDispatcher) {
        runCatching {
            val cleanEmail = email.trim().lowercase()
            val payload = JSONObject().apply {
                put("email", cleanEmail)
                put("token", token.trim())
                put("type", type)
            }.toString()
            val response = invokeSupabaseRest("POST", "auth/v1/verify", payload)
            val user = parseAuthResponse(response, cleanEmail, null, null)
            enforceAndRegisterDeviceAccount(user, "otp_verify")
            saveSession(response, user)
            user
        }
    }

    suspend fun resendOtp(
        email: String,
        type: String = "signup",
        fullName: String? = null
    ): Result<Boolean> = sendOtp(email = email, fullName = fullName, createUser = false)

    fun getSavedSession(): AuthenticatedSessionUser? {
        val s = SupabaseSessionStore.session() ?: return null
        val token = s.optString("access_token")
        if (token.isNullOrBlank()) return null
        return AuthenticatedSessionUser(
            userId = s.optString("user_id"),
            email = s.optString("email"),
            fullName = s.optString("full_name").takeIf { it.isNotBlank() },
            avatarUrl = s.optString("avatar_url").takeIf { it.isNotBlank() },
            accessToken = token,
            refreshToken = s.optString("refresh_token").takeIf { it.isNotBlank() },
            requiresEmailConfirmation = false
        )
    }

    fun hasSeenIntroOnboarding(): Boolean {
        return prefs.getBoolean(KEY_HAS_SEEN_INTRO, false)
    }

    fun setHasSeenIntroOnboarding(hasSeen: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_SEEN_INTRO, hasSeen).apply()
    }

    fun isSurveyCompleted(email: String): Boolean {
        val key = surveyCompletedKey(email.trim().lowercase())
        return prefs.getBoolean(key, false) || prefs.getBoolean(KEY_SURVEY_COMPLETED_GLOBAL, false)
    }

    fun setSurveyCompleted(email: String, completed: Boolean) {
        val key = surveyCompletedKey(email.trim().lowercase())
        prefs.edit()
            .putBoolean(key, completed)
            .putBoolean(KEY_SURVEY_COMPLETED_GLOBAL, completed)
            .apply()
    }

    fun signOut() {
        SupabaseSessionStore.clear()
        clearLocalAuthPrefs()
    }

    suspend fun signOutAndAwait() {
        SupabaseSessionStore.clearAndAwait()
        clearLocalAuthPrefs()
    }

    private fun clearLocalAuthPrefs() {
        val hadSeenIntro = hasSeenIntroOnboarding()
        prefs.edit()
            .remove(KEY_RAW_SESSION)
            .remove(KEY_USER_ID)
            .remove(KEY_EMAIL)
            .remove(KEY_FULL_NAME)
            .remove(KEY_AVATAR_URL)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .commit()
        setHasSeenIntroOnboarding(hadSeenIntro)
    }

    private suspend fun saveSession(rawJson: String, user: AuthenticatedSessionUser) {
        SupabaseSessionStore.save(user)
        // Bring the SDK Auth plugin in lock-step so PostgREST attaches the fresh JWT.
        if (!user.accessToken.isNullOrBlank()) {
            runCatching {
                SupabaseSdkClientProvider.syncSession(
                    accessToken = user.accessToken,
                    refreshToken = user.refreshToken
                )
            }
        }
    }

    private fun parseAuthResponse(
        body: String,
        fallbackEmail: String?,
        fallbackName: String?,
        fallbackAvatarUrl: String?
    ): AuthenticatedSessionUser {
        val json = JSONObject(body)
        val accessToken = json.optString("access_token").takeIf { it.isNotBlank() }
        val refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() }
        val userObj = json.optJSONObject("user") ?: json

        val userId = userObj.optString("id").ifBlank { "user_${System.currentTimeMillis()}" }
        val email = userObj.optString("email").ifBlank { fallbackEmail ?: "" }
        val metadata = userObj.optJSONObject("user_metadata")
        val fullName = metadata?.optString("full_name")?.takeIf { it.isNotBlank() }
            ?: metadata?.optString("name")?.takeIf { it.isNotBlank() }
            ?: fallbackName
        val avatarUrl = metadata?.optString("avatar_url")?.takeIf { it.isNotBlank() }
            ?: metadata?.optString("picture")?.takeIf { it.isNotBlank() }
            ?: fallbackAvatarUrl

        val requiresConfirmation = accessToken == null && userObj.has("id")
        return AuthenticatedSessionUser(
            userId = userId,
            email = email,
            fullName = fullName,
            avatarUrl = avatarUrl,
            accessToken = accessToken,
            refreshToken = refreshToken,
            requiresEmailConfirmation = requiresConfirmation
        )
    }

    private fun extractSupabaseError(body: String): String {
        return runCatching {
            val json = JSONObject(body)
            json.optString("msg")
                .ifBlank { json.optString("error_description") }
                .ifBlank { json.optString("message") }
                .ifBlank { json.optString("error") }
                .ifBlank { body }
        }.getOrDefault(body)
    }

    companion object {
        private const val PREFS_NAME = "socialpulse-auth-token"
        private const val KEY_RAW_SESSION = "raw_session"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_EMAIL = "email"
        private const val KEY_FULL_NAME = "full_name"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_HAS_SEEN_INTRO = "has_seen_intro_onboarding"
        private const val KEY_SURVEY_COMPLETED_GLOBAL = "has_completed_survey"

        private fun surveyCompletedKey(email: String) = "survey_completed_$email"

        fun getFriendlyErrorMessage(error: Throwable?): String {
            if (error == null) return "An unexpected error occurred. Please try again."
            val message = error.message ?: error.toString()

            if (error is DeviceAccountLimitExceededException ||
                message.contains("maximum limit of 2 accounts", ignoreCase = true) ||
                message.contains("maximum of 2 accounts", ignoreCase = true) ||
                message.contains("MAX_ACCOUNTS_PER_DEVICE", ignoreCase = true)
            ) {
                return message.ifBlank { DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE }
            }

            if (message.contains("Invalid login credentials", ignoreCase = true)) {
                return "Incorrect email or password. Please try again."
            }
            if (message.contains("User already registered", ignoreCase = true) ||
                message.contains("duplicate key", ignoreCase = true) ||
                message.contains("23505") ||
                message.contains("already exists", ignoreCase = true)
            ) {
                return "An account with this email already exists. Please log in instead."
            }
            if (message.contains("Password should be at least", ignoreCase = true)) {
                return "Your password is too short. Please use at least 6 characters."
            }
            if (message.contains("Email not confirmed", ignoreCase = true)) {
                return "Please check your inbox and verify your email address."
            }
            if (message.contains("Unable to validate email address", ignoreCase = true) ||
                message.contains("invalid format", ignoreCase = true)
            ) {
                return "Please enter a valid email address."
            }
            if (message.contains("rate limit", ignoreCase = true) ||
                message.contains("Too many requests", ignoreCase = true)
            ) {
                return "Too many attempts. Please wait a moment before trying again."
            }
            if (message.contains("Network request failed", ignoreCase = true) ||
                message.contains("Unable to resolve host", ignoreCase = true) ||
                message.contains("Failed to connect", ignoreCase = true) ||
                message.contains("timeout", ignoreCase = true)
            ) {
                return "Connection failed. Please check your internet and try again."
            }
            if (message.contains("SIGN_IN_CANCELLED", ignoreCase = true) ||
                message.contains("12501", ignoreCase = true)
            ) {
                return "Google sign-in was cancelled."
            }
            if (message.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                Regex("""\b10:""").containsMatchIn(message)
            ) {
                return "Google Sign-In configuration error (code 10). Register this build's SHA-1 fingerprint in Google Cloud Console."
            }
            if (message.contains("SIGN_IN_FAILED", ignoreCase = true) ||
                message.contains("12500", ignoreCase = true)
            ) {
                return "Google Sign-In failed (code 12500). Verify Google Play Services and OAuth consent settings, then try again."
            }
            if (message.contains("NETWORK_ERROR", ignoreCase = true) ||
                Regex("""\b7:""").containsMatchIn(message)
            ) {
                return "Connection failed. Please check your internet and try again."
            }
            return message.ifBlank { "Something went wrong. Please try again later." }
        }
    }
}
