package com.campus.network.core.security

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap

class DeviceAccountLimitPolicyTest {

    @Test
    fun hashDeviceIdentifier_isDeterministicNormalizedSha256() {
        val h1 = DeviceAccountLimitPolicy.hashDeviceIdentifier("  ABCDEF1234567890  ")
        val h2 = DeviceAccountLimitPolicy.hashDeviceIdentifier("abcdef1234567890")
        val h3 = DeviceAccountLimitPolicy.hashDeviceIdentifier("other-device-id")

        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun policy_allowsTwoAccountsAndReloginsThenFlagsAndBlocksThird() {
        var accounts = emptyList<BoundDeviceAccount>()

        val (d1, after1) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = accounts,
            userId = "uid-1",
            email = "Alice@ku.ac.ke",
            nowMs = 100L
        )
        assertTrue(d1.allowed)
        assertFalse(d1.flagged)
        assertEquals(1, d1.accountCount)
        accounts = after1

        val (d2, after2) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = accounts,
            userId = "uid-2",
            email = "bob@ku.ac.ke",
            nowMs = 200L
        )
        assertTrue(d2.allowed)
        assertFalse(d2.flagged)
        assertEquals(2, d2.accountCount)
        accounts = after2

        // Re-login to account 1 (case-insensitive email) and account 2 (by userId) must succeed unflagged
        val (relogin1, afterRelogin1) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = accounts,
            userId = "uid-1",
            email = "alice@ku.ac.ke",
            nowMs = 300L
        )
        assertTrue(relogin1.allowed)
        assertTrue(relogin1.alreadyBound)
        assertFalse(relogin1.flagged)
        assertEquals(2, relogin1.accountCount)
        accounts = afterRelogin1

        val (relogin2, afterRelogin2) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = accounts,
            userId = "UID-2",
            email = "bob@ku.ac.ke",
            nowMs = 400L
        )
        assertTrue(relogin2.allowed)
        assertTrue(relogin2.alreadyBound)
        assertFalse(relogin2.flagged)
        assertEquals(2, relogin2.accountCount)
        accounts = afterRelogin2

        // 3rd account login must be flagged and blocked
        val (d3, after3) = DeviceAccountLimitPolicy.recordOrUpdateAccount(
            boundAccounts = accounts,
            userId = "uid-3",
            email = "charlie@ku.ac.ke",
            nowMs = 500L
        )
        assertFalse(d3.allowed)
        assertFalse(d3.alreadyBound)
        assertTrue(d3.flagged)
        assertEquals(2, d3.accountCount)
        assertEquals(2, after3.size)

        // New signup once 2 accounts exist must also be flagged and blocked
        val signupDecision = DeviceAccountLimitPolicy.evaluateAccountEligibility(
            boundAccounts = accounts,
            candidateUserId = null,
            candidateEmail = "newstudent@ku.ac.ke",
            isNewSignup = true
        )
        assertFalse(signupDecision.allowed)
        assertTrue(signupDecision.flagged)
        assertEquals(2, signupDecision.accountCount)
    }

    @Test
    fun store_persistsAccountsFlagsAndServerStateRecovery() {
        val prefs = FakeSharedPreferences()
        DeviceAccountLimitStore.initializeForTesting(prefs)
        try {
            assertTrue(
                DeviceAccountLimitStore.recordBoundAccount(prefs, "u1", "one@ku.ac.ke", 10L).allowed
            )
            assertTrue(
                DeviceAccountLimitStore.recordBoundAccount(prefs, "u2", "two@ku.ac.ke", 20L).allowed
            )
            assertEquals(2, DeviceAccountLimitStore.effectiveAccountCount(prefs))

            val blockedThird = DeviceAccountLimitStore.checkLocalEligibility(
                prefs = prefs,
                candidateUserId = "u3",
                candidateEmail = "three@ku.ac.ke",
                isNewSignup = false
            )
            assertFalse(blockedThird.allowed)
            assertTrue(blockedThird.flagged)

            assertFalse(DeviceAccountLimitStore.isDeviceFlagged(prefs))
            assertEquals(0, DeviceAccountLimitStore.getFlagCount(prefs))

            DeviceAccountLimitStore.recordLocalFlag(prefs, "three@ku.ac.ke", "login", 30L)
            assertTrue(DeviceAccountLimitStore.isDeviceFlagged(prefs))
            assertEquals(1, DeviceAccountLimitStore.getFlagCount(prefs))

            // Simulate wiped local list but server reports 2 bound accounts (e.g. reinstall)
            val freshPrefs = FakeSharedPreferences()
            DeviceAccountLimitStore.syncServerState(freshPrefs, serverCount = 2, isFlagged = true)
            val postReinstallSignup = DeviceAccountLimitStore.checkLocalEligibility(
                prefs = freshPrefs,
                candidateUserId = null,
                candidateEmail = "fresh@ku.ac.ke",
                isNewSignup = true
            )
            assertFalse(postReinstallSignup.allowed)
            assertTrue(postReinstallSignup.flagged)
            assertEquals(2, postReinstallSignup.accountCount)
            assertTrue(DeviceAccountLimitStore.isDeviceFlagged(freshPrefs))
        } finally {
            DeviceAccountLimitStore.initializeForTesting(null)
        }
    }

    private class FakeSharedPreferences : SharedPreferences {
        private val storage = ConcurrentHashMap<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(storage)
        override fun getString(key: String?, defValue: String?): String? = (storage[key] as? String) ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            @Suppress("UNCHECKED_CAST") (storage[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (storage[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (storage[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (storage[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (storage[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = storage.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor(storage)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class FakeEditor(
            private val storage: ConcurrentHashMap<String, Any?>
        ) : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }
            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                if (clearAll) storage.clear()
                for ((k, v) in pending) {
                    if (v == null) storage.remove(k) else storage[k] = v
                }
                return true
            }
            override fun apply() {
                commit()
            }
        }
    }
}
