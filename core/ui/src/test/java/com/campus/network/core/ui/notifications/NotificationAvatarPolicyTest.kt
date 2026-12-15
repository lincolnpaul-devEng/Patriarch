package com.campus.network.core.ui.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationAvatarPolicyTest {

    @Test
    fun sanitizeHttpAvatarUrlRejectsNullBlankPresetsAndNonHttp() {
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl(null))
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("   "))
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("avatar_default"))
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("AVATAR_1"))
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("file:///sdcard/photo.jpg"))
        assertNull(CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("content://media/external/images/1"))
        assertEquals(
            "https://cdn.example.com/u1.jpg",
            CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("  https://cdn.example.com/u1.jpg  ")
        )
        assertEquals(
            "http://cdn.example.com/u1.jpg",
            CampusSystemNotificationCenter.sanitizeHttpAvatarUrl("http://cdn.example.com/u1.jpg")
        )
    }

    @Test
    fun buildAvatarPhotoCacheKeyRequiresSpecificUserIdAndIsolatesUsers() {
        assertNull(
            CampusSystemNotificationCenter.buildAvatarPhotoCacheKey(
                userId = null,
                avatarUrl = "https://cdn.example.com/a.jpg"
            )
        )
        assertNull(
            CampusSystemNotificationCenter.buildAvatarPhotoCacheKey(
                userId = "   ",
                avatarUrl = "https://cdn.example.com/a.jpg"
            )
        )
        assertNull(
            CampusSystemNotificationCenter.buildAvatarPhotoCacheKey(
                userId = "user_a",
                avatarUrl = "avatar_preset"
            )
        )

        val keyA = CampusSystemNotificationCenter.buildAvatarPhotoCacheKey(
            userId = "User_A",
            avatarUrl = "https://cdn.example.com/shared.jpg"
        )
        val keyB = CampusSystemNotificationCenter.buildAvatarPhotoCacheKey(
            userId = "User_B",
            avatarUrl = "https://cdn.example.com/shared.jpg"
        )
        assertEquals("photo|user_a|https://cdn.example.com/shared.jpg", keyA)
        assertEquals("photo|user_b|https://cdn.example.com/shared.jpg", keyB)
        assertNotEquals(keyA, keyB)
    }
}
