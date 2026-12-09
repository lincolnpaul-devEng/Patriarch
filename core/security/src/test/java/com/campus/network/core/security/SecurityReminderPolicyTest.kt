package com.campus.network.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityReminderPolicyTest {

    @Test
    fun shouldShowReminder_returnsFalse_whenUserIdBlank() {
        val state = UserSecurityState(isPhoneUnlockEnabled = false, isPinSet = false)
        assertFalse(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "   ",
                state = state,
                dismissedThisSession = false,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun shouldShowReminder_returnsTrue_whenNeitherSettingConfigured() {
        val state = UserSecurityState(isPhoneUnlockEnabled = false, isPinSet = false)
        assertTrue(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = state,
                dismissedThisSession = false,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun shouldShowReminder_returnsTrue_whenOnlyOneSettingConfigured() {
        assertTrue(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = UserSecurityState(isPhoneUnlockEnabled = true, isPinSet = false),
                dismissedThisSession = false,
                nowMs = 1_000_000L
            )
        )
        assertTrue(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = UserSecurityState(isPhoneUnlockEnabled = false, isPinSet = true),
                dismissedThisSession = false,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun shouldShowReminder_returnsFalse_whenFullyConfigured() {
        val state = UserSecurityState(isPhoneUnlockEnabled = true, isPinSet = true)
        assertFalse(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = state,
                dismissedThisSession = false,
                nowMs = 1_000_000L
            )
        )
    }

    @Test
    fun shouldShowReminder_respectsSessionAnd24HourCooldown() {
        val now = 10_000_000L
        val dismissedRecently = UserSecurityState(
            isPhoneUnlockEnabled = false,
            isPinSet = false,
            lastDismissedAtMs = now - (60L * 60L * 1000L) // 1 hour ago
        )
        assertFalse(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = dismissedRecently,
                dismissedThisSession = false,
                nowMs = now
            )
        )
        assertFalse(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = UserSecurityState(),
                dismissedThisSession = true,
                nowMs = now
            )
        )
        val dismissedYesterday = UserSecurityState(
            isPhoneUnlockEnabled = false,
            isPinSet = false,
            lastDismissedAtMs = now - SecurityReminderPolicy.REMINDER_COOLDOWN_MS - 1L
        )
        assertTrue(
            SecurityReminderPolicy.shouldShowReminder(
                userId = "student-123",
                state = dismissedYesterday,
                dismissedThisSession = false,
                nowMs = now
            )
        )
    }

    @Test
    fun isValidPin_requiresExactSixDigits() {
        assertTrue(SecurityReminderPolicy.isValidPin("048291"))
        assertFalse(SecurityReminderPolicy.isValidPin("12345"))
        assertFalse(SecurityReminderPolicy.isValidPin("1234567"))
        assertFalse(SecurityReminderPolicy.isValidPin("12a456"))
        assertFalse(SecurityReminderPolicy.isValidPin(""))
    }

    @Test
    fun pinHashingAndVerification_validatesMatchingPinWithSaltedPbkdf2() {
        val samplePin = "258049"
        val salt1 = SecurityReminderPolicy.generateSalt()
        val salt2 = SecurityReminderPolicy.generateSalt()
        val salt1Encoded = SecurityReminderPolicy.encodeSalt(salt1)
        val hash1 = SecurityReminderPolicy.hashPin(samplePin, salt1)
        val hash2 = SecurityReminderPolicy.hashPin(samplePin, salt2)

        assertNotEquals(hash1, hash2)
        assertTrue(SecurityReminderPolicy.verifyPin(samplePin, salt1Encoded, hash1))
        assertFalse(SecurityReminderPolicy.verifyPin("999999", salt1Encoded, hash1))
        assertFalse(SecurityReminderPolicy.verifyPin("12345", salt1Encoded, hash1))
    }

    @Test
    fun userKeyPrefix_normalizesCaseAndWhitespace() {
        assertEquals(
            SecurityReminderPolicy.userKeyPrefix("  Student@Campus.EDU "),
            SecurityReminderPolicy.userKeyPrefix("student@campus.edu")
        )
    }
}
