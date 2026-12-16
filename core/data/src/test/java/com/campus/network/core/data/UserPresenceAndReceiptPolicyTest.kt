package com.campus.network.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserPresenceAndReceiptPolicyTest {

    @Test
    fun `computeEffectiveOnlineStatus honors ttl and hidden or offline flags`() {
        val now = 1_700_000_000_000L
        assertTrue(computeEffectiveOnlineStatus(isOnlineFlag = true, lastSeenEpochMs = now - 30_000L, nowEpochMs = now))
        assertTrue(computeEffectiveOnlineStatus(isOnlineFlag = true, lastSeenEpochMs = now - 75_000L, nowEpochMs = now))
        assertFalse(computeEffectiveOnlineStatus(isOnlineFlag = true, lastSeenEpochMs = now - 76_000L, nowEpochMs = now))
        assertFalse(computeEffectiveOnlineStatus(isOnlineFlag = false, lastSeenEpochMs = now - 1_000L, nowEpochMs = now))
        assertFalse(computeEffectiveOnlineStatus(isOnlineFlag = true, lastSeenEpochMs = 0L, nowEpochMs = now))
    }

    @Test
    fun `formatPresenceSubtitle formats online, relative last seen, and offline cleanly`() {
        val now = 1_700_000_000_000L
        assertEquals("Online", formatPresenceSubtitle(isOnline = true, lastSeenEpochMs = now - 5_000L, nowEpochMs = now))
        assertEquals("Offline", formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = 0L, nowEpochMs = now))
        assertEquals("Last seen just now", formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = now - 25_000L, nowEpochMs = now))
        assertEquals("Last seen 12m ago", formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = now - (12 * 60_000L), nowEpochMs = now))
        assertEquals("Last seen 3h ago", formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = now - (3 * 3_600_000L), nowEpochMs = now))
        assertEquals("Last seen yesterday", formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = now - (30 * 3_600_000L), nowEpochMs = now))
        val older = formatPresenceSubtitle(isOnline = false, lastSeenEpochMs = now - (5 * 86_400_000L), nowEpochMs = now)
        assertTrue(older.startsWith("Last seen "))
        assertFalse(older.contains("ago"))
    }
}
