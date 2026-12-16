package com.campus.network.core.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

data class BoundDeviceAccount(
    val userId: String,
    val email: String,
    val firstSeenAtMs: Long,
    val lastSeenAtMs: Long
)

data class DeviceAccountDecision(
    val allowed: Boolean,
    val alreadyBound: Boolean,
    val flagged: Boolean,
    val accountCount: Int,
    val maxAccounts: Int = DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE,
    val message: String = ""
)

/**
 * Pure JVM-testable policy enforcing a strict cap of 2 accounts per physical device.
 */
object DeviceAccountLimitPolicy {
    const val MAX_ACCOUNTS_PER_DEVICE = 2
    const val DEFAULT_BLOCKED_MESSAGE =
        "This device has reached the maximum limit of 2 accounts. This attempt has been flagged and blocked."

    fun hashDeviceIdentifier(rawDeviceId: String): String {
        val normalized = "patriarch_device_v1:${rawDeviceId.trim().lowercase()}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun evaluateAccountEligibility(
        boundAccounts: List<BoundDeviceAccount>,
        candidateUserId: String?,
        candidateEmail: String?,
        isNewSignup: Boolean = false
    ): DeviceAccountDecision {
        val cleanUid = candidateUserId?.trim().orEmpty()
        val cleanEmail = candidateEmail?.trim()?.lowercase().orEmpty()

        if (isNewSignup) {
            return if (boundAccounts.size < MAX_ACCOUNTS_PER_DEVICE) {
                DeviceAccountDecision(
                    allowed = true,
                    alreadyBound = false,
                    flagged = false,
                    accountCount = boundAccounts.size
                )
            } else {
                DeviceAccountDecision(
                    allowed = false,
                    alreadyBound = false,
                    flagged = true,
                    accountCount = boundAccounts.size,
                    message = DEFAULT_BLOCKED_MESSAGE
                )
            }
        }

        val alreadyBound = boundAccounts.any { account ->
            (cleanUid.isNotEmpty() && account.userId.trim().equals(cleanUid, ignoreCase = true)) ||
                (cleanEmail.isNotEmpty() && account.email.trim().equals(cleanEmail, ignoreCase = true))
        }

        return when {
            alreadyBound -> DeviceAccountDecision(
                allowed = true,
                alreadyBound = true,
                flagged = false,
                accountCount = boundAccounts.size
            )
            boundAccounts.size < MAX_ACCOUNTS_PER_DEVICE -> DeviceAccountDecision(
                allowed = true,
                alreadyBound = false,
                flagged = false,
                accountCount = boundAccounts.size
            )
            else -> DeviceAccountDecision(
                allowed = false,
                alreadyBound = false,
                flagged = true,
                accountCount = boundAccounts.size,
                message = DEFAULT_BLOCKED_MESSAGE
            )
        }
    }

    fun recordOrUpdateAccount(
        boundAccounts: List<BoundDeviceAccount>,
        userId: String,
        email: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<DeviceAccountDecision, List<BoundDeviceAccount>> {
        val cleanUid = userId.trim()
        val cleanEmail = email.trim().lowercase()
        val decision = evaluateAccountEligibility(
            boundAccounts = boundAccounts,
            candidateUserId = cleanUid,
            candidateEmail = cleanEmail,
            isNewSignup = false
        )
        if (!decision.allowed) {
            return decision to boundAccounts
        }
        if (cleanUid.isEmpty() && cleanEmail.isEmpty()) {
            return decision to boundAccounts
        }

        val existingIndex = boundAccounts.indexOfFirst { account ->
            (cleanUid.isNotEmpty() && account.userId.trim().equals(cleanUid, ignoreCase = true)) ||
                (cleanEmail.isNotEmpty() && account.email.trim().equals(cleanEmail, ignoreCase = true))
        }
        if (existingIndex >= 0) {
            val updated = boundAccounts.toMutableList()
            val prior = updated[existingIndex]
            updated[existingIndex] = prior.copy(
                userId = prior.userId.ifBlank { cleanUid },
                email = prior.email.ifBlank { cleanEmail },
                lastSeenAtMs = nowMs
            )
            return decision.copy(accountCount = updated.size) to updated
        }

        val updated = boundAccounts + BoundDeviceAccount(
            userId = cleanUid,
            email = cleanEmail,
            firstSeenAtMs = nowMs,
            lastSeenAtMs = nowMs
        )
        return decision.copy(accountCount = updated.size) to updated
    }
}

/**
 * Persistent encrypted store tracking accounts bound to this device and any flagged
 * attempts to exceed the 2-account limit. Never cleared on user logout.
 */
object DeviceAccountLimitStore {
    private const val PREFS_FILE = "campus_device_account_policy"
    private const val FALLBACK_PREFS_FILE = "campus_device_account_policy_fallback"

    private const val KEY_DEVICE_FALLBACK_UUID = "device_fallback_uuid"
    private const val KEY_BOUND_ACCOUNTS = "bound_accounts_v1"
    private const val KEY_SERVER_ACCOUNT_COUNT = "server_account_count"
    private const val KEY_IS_FLAGGED = "is_device_flagged"
    private const val KEY_FLAG_COUNT = "device_flag_count"
    private const val KEY_LAST_FLAG_EMAIL = "last_flag_email"
    private const val KEY_LAST_FLAG_TYPE = "last_flag_type"
    private const val KEY_LAST_FLAG_AT_MS = "last_flag_at_ms"

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    fun initializeForTesting(testPrefs: SharedPreferences?) {
        cachedPrefs = testPrefs
    }

    @SuppressLint("HardwareIds")
    fun getDeviceHash(context: Context): String {
        val appContext = context.applicationContext
        val androidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()
        val rawId = if (androidId.isNotBlank() && !androidId.equals("9774d56d682e549c", ignoreCase = true)) {
            androidId
        } else {
            val prefs = openPrefs(appContext)
            val existing = prefs.getString(KEY_DEVICE_FALLBACK_UUID, null)?.trim().orEmpty()
            if (existing.isNotBlank()) {
                existing
            } else {
                val generated = UUID.randomUUID().toString()
                prefs.edit().putString(KEY_DEVICE_FALLBACK_UUID, generated).commit()
                generated
            }
        }
        return DeviceAccountLimitPolicy.hashDeviceIdentifier(rawId)
    }

    fun getBoundAccounts(context: Context): List<BoundDeviceAccount> =
        getBoundAccounts(openPrefs(context.applicationContext))

    internal fun getBoundAccounts(prefs: SharedPreferences): List<BoundDeviceAccount> =
        synchronized(this) {
            decodeAccounts(prefs.getString(KEY_BOUND_ACCOUNTS, null).orEmpty())
        }

    fun getServerAccountCount(context: Context): Int =
        getServerAccountCount(openPrefs(context.applicationContext))

    internal fun getServerAccountCount(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_SERVER_ACCOUNT_COUNT, 0).coerceAtLeast(0)

    fun effectiveAccountCount(context: Context): Int =
        effectiveAccountCount(openPrefs(context.applicationContext))

    internal fun effectiveAccountCount(prefs: SharedPreferences): Int =
        maxOf(getBoundAccounts(prefs).size, getServerAccountCount(prefs))

    fun isDeviceFlagged(context: Context): Boolean =
        isDeviceFlagged(openPrefs(context.applicationContext))

    internal fun isDeviceFlagged(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_IS_FLAGGED, false)

    fun getFlagCount(context: Context): Int =
        getFlagCount(openPrefs(context.applicationContext))

    internal fun getFlagCount(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_FLAG_COUNT, 0).coerceAtLeast(0)

    fun checkLocalEligibility(
        context: Context,
        candidateUserId: String? = null,
        candidateEmail: String? = null,
        isNewSignup: Boolean = false
    ): DeviceAccountDecision = checkLocalEligibility(
        prefs = openPrefs(context.applicationContext),
        candidateUserId = candidateUserId,
        candidateEmail = candidateEmail,
        isNewSignup = isNewSignup
    )

    internal fun checkLocalEligibility(
        prefs: SharedPreferences,
        candidateUserId: String? = null,
        candidateEmail: String? = null,
        isNewSignup: Boolean = false
    ): DeviceAccountDecision = synchronized(this) {
        val bound = getBoundAccounts(prefs)
        val serverCount = getServerAccountCount(prefs)
        val effectiveCount = maxOf(bound.size, serverCount)
        val decision = DeviceAccountLimitPolicy.evaluateAccountEligibility(
            boundAccounts = bound,
            candidateUserId = candidateUserId,
            candidateEmail = candidateEmail,
            isNewSignup = isNewSignup
        )
        if (decision.allowed && !decision.alreadyBound &&
            effectiveCount >= DeviceAccountLimitPolicy.MAX_ACCOUNTS_PER_DEVICE
        ) {
            return@synchronized DeviceAccountDecision(
                allowed = false,
                alreadyBound = false,
                flagged = true,
                accountCount = effectiveCount,
                message = DeviceAccountLimitPolicy.DEFAULT_BLOCKED_MESSAGE
            )
        }
        decision.copy(accountCount = maxOf(decision.accountCount, serverCount))
    }

    fun recordBoundAccount(
        context: Context,
        userId: String,
        email: String,
        nowMs: Long = System.currentTimeMillis()
    ): DeviceAccountDecision = recordBoundAccount(
        prefs = openPrefs(context.applicationContext),
        userId = userId,
        email = email,
        nowMs = nowMs
    )

    internal fun recordBoundAccount(
        prefs: SharedPreferences,
        userId: String,
        email: String,
        nowMs: Long = System.currentTimeMillis()
    ): DeviceAccountDecision = synchronized(this) {
        val current = decodeAccounts(prefs.getString(KEY_BOUND_ACCOUNTS, null).orEmpty())
        val (decision, updated) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = current,
            userId = userId,
            email = email,
            nowMs = nowMs
        )
        if (decision.allowed) {
            val serverCount = prefs.getInt(KEY_SERVER_ACCOUNT_COUNT, 0).coerceAtLeast(0)
            val newEffectiveCount = maxOf(updated.size, serverCount)
            prefs.edit()
                .putString(KEY_BOUND_ACCOUNTS, encodeAccounts(updated))
                .putInt(KEY_SERVER_ACCOUNT_COUNT, newEffectiveCount)
                .commit()
            decision.copy(accountCount = newEffectiveCount)
        } else {
            decision
        }
    }

    fun recordLocalFlag(
        context: Context,
        attemptedEmail: String?,
        attemptType: String,
        nowMs: Long = System.currentTimeMillis()
    ) = recordLocalFlag(
        prefs = openPrefs(context.applicationContext),
        attemptedEmail = attemptedEmail,
        attemptType = attemptType,
        nowMs = nowMs
    )

    internal fun recordLocalFlag(
        prefs: SharedPreferences,
        attemptedEmail: String?,
        attemptType: String,
        nowMs: Long = System.currentTimeMillis()
    ) = synchronized(this) {
        val currentFlags = prefs.getInt(KEY_FLAG_COUNT, 0).coerceAtLeast(0)
        prefs.edit()
            .putBoolean(KEY_IS_FLAGGED, true)
            .putInt(KEY_FLAG_COUNT, currentFlags + 1)
            .putString(KEY_LAST_FLAG_EMAIL, attemptedEmail?.trim()?.lowercase().orEmpty())
            .putString(KEY_LAST_FLAG_TYPE, attemptType.trim().lowercase())
            .putLong(KEY_LAST_FLAG_AT_MS, nowMs)
            .commit()
    }

    fun syncServerState(
        context: Context,
        serverCount: Int,
        isFlagged: Boolean
    ) = syncServerState(
        prefs = openPrefs(context.applicationContext),
        serverCount = serverCount,
        isFlagged = isFlagged
    )

    internal fun syncServerState(
        prefs: SharedPreferences,
        serverCount: Int,
        isFlagged: Boolean
    ) = synchronized(this) {
        val existingCount = prefs.getInt(KEY_SERVER_ACCOUNT_COUNT, 0).coerceAtLeast(0)
        val existingFlagged = prefs.getBoolean(KEY_IS_FLAGGED, false)
        prefs.edit()
            .putInt(KEY_SERVER_ACCOUNT_COUNT, maxOf(existingCount, serverCount.coerceAtLeast(0)))
            .putBoolean(KEY_IS_FLAGGED, existingFlagged || isFlagged)
            .commit()
    }

    private fun encodeAccounts(accounts: List<BoundDeviceAccount>): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return accounts.joinToString("\n") { acc ->
            val uid = encoder.encodeToString(acc.userId.toByteArray(Charsets.UTF_8))
            val email = encoder.encodeToString(acc.email.toByteArray(Charsets.UTF_8))
            "$uid|$email|${acc.firstSeenAtMs}|${acc.lastSeenAtMs}"
        }
    }

    private fun decodeAccounts(raw: String): List<BoundDeviceAccount> {
        if (raw.isBlank()) return emptyList()
        val decoder = Base64.getUrlDecoder()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split('|')
                if (parts.size < 4) return@mapNotNull null
                runCatching {
                    val uid = String(decoder.decode(parts[0]), Charsets.UTF_8)
                    val email = String(decoder.decode(parts[1]), Charsets.UTF_8)
                    val firstSeen = parts[2].toLong()
                    val lastSeen = parts[3].toLong()
                    BoundDeviceAccount(uid, email, firstSeen, lastSeen)
                }.getOrNull()
            }
            .toList()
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
