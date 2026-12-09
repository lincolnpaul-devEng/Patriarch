package com.campus.network.core.security

import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Per-user local security setup state for the Security Upgrade reminder and Settings view.
 */
data class UserSecurityState(
    val isPhoneUnlockEnabled: Boolean = false,
    val isPinSet: Boolean = false,
    val lastDismissedAtMs: Long = 0L
) {
    val isFullyConfigured: Boolean
        get() = isPhoneUnlockEnabled && isPinSet
}

/**
 * Pure JVM-testable policy, validation, and cryptographic PBKDF2 hashing helpers.
 */
object SecurityReminderPolicy {
    const val REMINDER_COOLDOWN_MS: Long = 24L * 60L * 60L * 1000L
    const val PIN_LENGTH: Int = 6
    private const val PBKDF2_ITERATIONS = 65_536
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16

    /**
     * Shows the reminder bottom sheet only for signed-in users who have NOT yet finished
     * configuring all expected security settings and have not snoozed within the cooldown window.
     */
    fun shouldShowReminder(
        userId: String,
        state: UserSecurityState,
        dismissedThisSession: Boolean,
        nowMs: Long
    ): Boolean {
        if (userId.isBlank()) return false
        if (state.isFullyConfigured) return false
        if (dismissedThisSession) return false
        if (state.lastDismissedAtMs > 0L && (nowMs - state.lastDismissedAtMs) < REMINDER_COOLDOWN_MS) {
            return false
        }
        return true
    }

    fun isValidPin(pin: String): Boolean =
        pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    fun generateSalt(): ByteArray =
        ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    fun encodeSalt(salt: ByteArray): String =
        Base64.getEncoder().encodeToString(salt)

    fun hashPin(pin: String, salt: ByteArray): String {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
            Base64.getEncoder().encodeToString(encoded)
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun verifyPin(pin: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (!isValidPin(pin) || saltBase64.isBlank() || expectedHashBase64.isBlank()) {
            return false
        }
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(saltBase64)
            val expectedBytes = decoder.decode(expectedHashBase64)
            val actualBase64 = hashPin(pin, salt)
            val actualBytes = decoder.decode(actualBase64)
            MessageDigest.isEqual(actualBytes, expectedBytes)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    /**
     * Hashes the stable user identifier so preference keys do not expose raw emails or UIDs.
     */
    fun userKeyPrefix(userId: String): String {
        val normalized = userId.trim().lowercase()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Encrypted per-user store for Phone Unlock verification and Patriarch PIN configuration.
 */
object SecurityPreferencesStore {
    private const val PREFS_FILE = "campus_user_security_prefs"
    private const val FALLBACK_PREFS_FILE = "campus_user_security_prefs_fallback"

    private const val SUFFIX_PHONE_UNLOCK = "_phone_unlock"
    private const val SUFFIX_PIN_SALT = "_pin_salt"
    private const val SUFFIX_PIN_HASH = "_pin_hash"
    private const val SUFFIX_LAST_DISMISSED_AT = "_last_dismissed_at"

    private val stateFlows = ConcurrentHashMap<String, MutableStateFlow<UserSecurityState>>()
    private val sessionDismissedByUser = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    fun observeState(context: Context, userId: String): StateFlow<UserSecurityState> {
        if (userId.isBlank()) {
            return MutableStateFlow(UserSecurityState()).asStateFlow()
        }
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        val flow = stateFlows.getOrPut(prefix) {
            MutableStateFlow(readState(context.applicationContext, prefix))
        }
        flow.value = readState(context.applicationContext, prefix)
        return flow.asStateFlow()
    }

    fun getState(context: Context, userId: String): UserSecurityState {
        if (userId.isBlank()) return UserSecurityState()
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        return readState(context.applicationContext, prefix)
    }

    fun isDismissedThisSession(userId: String): Boolean {
        if (userId.isBlank()) return true
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        return sessionDismissedByUser[prefix] == true
    }

    fun setPhoneUnlockEnabled(context: Context, userId: String, enabled: Boolean) {
        if (userId.isBlank()) return
        val appContext = context.applicationContext
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        openPrefs(appContext).edit()
            .putBoolean("$prefix$SUFFIX_PHONE_UNLOCK", enabled)
            .apply()
        emitUpdatedState(appContext, prefix)
    }

    fun savePin(context: Context, userId: String, pin: String): Boolean {
        if (userId.isBlank() || !SecurityReminderPolicy.isValidPin(pin)) return false
        val appContext = context.applicationContext
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        val salt = SecurityReminderPolicy.generateSalt()
        val saltEncoded = SecurityReminderPolicy.encodeSalt(salt)
        val hashEncoded = SecurityReminderPolicy.hashPin(pin, salt)
        openPrefs(appContext).edit()
            .putString("$prefix$SUFFIX_PIN_SALT", saltEncoded)
            .putString("$prefix$SUFFIX_PIN_HASH", hashEncoded)
            .apply()
        emitUpdatedState(appContext, prefix)
        return true
    }

    fun verifyStoredPin(context: Context, userId: String, pin: String): Boolean {
        if (userId.isBlank()) return false
        val appContext = context.applicationContext
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        val prefs = openPrefs(appContext)
        val salt = prefs.getString("$prefix$SUFFIX_PIN_SALT", null).orEmpty()
        val hash = prefs.getString("$prefix$SUFFIX_PIN_HASH", null).orEmpty()
        return SecurityReminderPolicy.verifyPin(pin, salt, hash)
    }

    fun recordReminderDismissed(
        context: Context,
        userId: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (userId.isBlank()) return
        val appContext = context.applicationContext
        val prefix = SecurityReminderPolicy.userKeyPrefix(userId)
        sessionDismissedByUser[prefix] = true
        openPrefs(appContext).edit()
            .putLong("$prefix$SUFFIX_LAST_DISMISSED_AT", nowMs)
            .apply()
        emitUpdatedState(appContext, prefix)
    }

    fun isDeviceLockSecure(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return manager?.isDeviceSecure == true
    }

    private fun readState(appContext: Context, prefix: String): UserSecurityState {
        val prefs = openPrefs(appContext)
        val phoneUnlock = prefs.getBoolean("$prefix$SUFFIX_PHONE_UNLOCK", false)
        val pinHash = prefs.getString("$prefix$SUFFIX_PIN_HASH", null)
        val lastDismissed = prefs.getLong("$prefix$SUFFIX_LAST_DISMISSED_AT", 0L)
        return UserSecurityState(
            isPhoneUnlockEnabled = phoneUnlock,
            isPinSet = !pinHash.isNullOrBlank(),
            lastDismissedAtMs = lastDismissed
        )
    }

    private fun emitUpdatedState(appContext: Context, prefix: String) {
        val updated = readState(appContext, prefix)
        stateFlows[prefix]?.value = updated
    }

    private fun openPrefs(appContext: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        synchronized(this) {
            cachedPrefs?.let { return it }
            val created = try {
                createEncryptedPrefs(appContext)
            } catch (_: GeneralSecurityException) {
                recoverEncryptedPrefs(appContext)
            } catch (_: IOException) {
                recoverEncryptedPrefs(appContext)
            }
            cachedPrefs = created
            return created
        }
    }

    private fun recoverEncryptedPrefs(appContext: Context): SharedPreferences {
        runCatching { appContext.deleteSharedPreferences(PREFS_FILE) }
        return try {
            createEncryptedPrefs(appContext)
        } catch (_: Exception) {
            appContext.getSharedPreferences(FALLBACK_PREFS_FILE, Context.MODE_PRIVATE)
        }
    }

    private fun createEncryptedPrefs(appContext: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
