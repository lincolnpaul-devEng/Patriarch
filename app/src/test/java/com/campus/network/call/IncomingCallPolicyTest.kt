package com.campus.network.call

import com.campus.network.core.ui.notifications.CampusNotificationDeepLink
import com.campus.network.core.ui.notifications.CampusPushType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncomingCallPolicyTest {

    @Test
    fun isIncomingPushFresh_enforcesWindowAndRejectsStaleOrZeroTimestamps() {
        val now = 1_760_000_000_000L
        assertFalse(IncomingCallCoordinator.isIncomingPushFresh(0L, nowEpochMs = now))
        assertFalse(IncomingCallCoordinator.isIncomingPushFresh(-100L, nowEpochMs = now))
        assertTrue(IncomingCallCoordinator.isIncomingPushFresh(now - 5_000L, nowEpochMs = now))
        assertTrue(IncomingCallCoordinator.isIncomingPushFresh(now - 50_000L, nowEpochMs = now))
        assertFalse(IncomingCallCoordinator.isIncomingPushFresh(now - 50_001L, nowEpochMs = now))
        // Slight clock skew ahead of local device clock is tolerated
        assertTrue(IncomingCallCoordinator.isIncomingPushFresh(now + 60_000L, nowEpochMs = now))
    }

    @Test
    fun isPushIntendedForActiveUser_validatesCalleeAgainstActiveSessionIds() {
        assertTrue(
            IncomingCallCoordinator.isPushIntendedForActiveUser(
                calleeId = "STU-1024",
                activeUserId = "stu-1024",
                activeEmail = "lincoln@campus.edu",
                authUserId = "auth-uuid-1"
            )
        )
        assertTrue(
            IncomingCallCoordinator.isPushIntendedForActiveUser(
                calleeId = "LINCOLN@CAMPUS.EDU",
                activeUserId = "stu-1024",
                activeEmail = "lincoln@campus.edu",
                authUserId = null
            )
        )
        assertFalse(
            IncomingCallCoordinator.isPushIntendedForActiveUser(
                calleeId = "other-student",
                activeUserId = "stu-1024",
                activeEmail = "lincoln@campus.edu",
                authUserId = "auth-uuid-1"
            )
        )
        assertFalse(
            IncomingCallCoordinator.isPushIntendedForActiveUser(
                calleeId = "stu-1024",
                activeUserId = null,
                activeEmail = "",
                authUserId = null
            )
        )
    }

    @Test
    fun shouldLaunchLockScreenRinging_triggersWhenBackgroundedLockedOrScreenOff() {
        assertFalse(
            IncomingCallCoordinator.shouldLaunchLockScreenRinging(
                isAppInForeground = true,
                isScreenInteractive = true,
                isKeyguardLocked = false
            )
        )
        assertTrue(
            IncomingCallCoordinator.shouldLaunchLockScreenRinging(
                isAppInForeground = false,
                isScreenInteractive = true,
                isKeyguardLocked = false
            )
        )
        assertTrue(
            IncomingCallCoordinator.shouldLaunchLockScreenRinging(
                isAppInForeground = true,
                isScreenInteractive = false,
                isKeyguardLocked = true
            )
        )
    }

    @Test
    fun pushTypeAndDeepLink_supportCallCancelledAndAutoAcceptDefaults() {
        assertTrue(CampusPushType.entries.contains(CampusPushType.CALL_CANCELLED))

        val plainLink = CampusNotificationDeepLink.OpenIncomingCall(
            peerId = "peer_1",
            peerName = "Faith Wangari",
            isVideo = true,
            callSessionId = "call_1"
        )
        assertFalse(plainLink.autoAccept)
        assertEquals(null, plainLink.peerAvatarUrl)

        val autoAcceptLink = CampusNotificationDeepLink.OpenIncomingCall(
            peerId = "peer_1",
            peerName = "Faith Wangari",
            isVideo = true,
            callSessionId = "call_1",
            peerAvatarUrl = "https://cdn.example.com/avatar.jpg",
            autoAccept = true
        )
        assertTrue(autoAcceptLink.autoAccept)
        assertEquals("https://cdn.example.com/avatar.jpg", autoAcceptLink.peerAvatarUrl)
    }
}
