package com.campus.network.core.data

import com.campus.network.core.model.ServerMemberRole
import com.campus.network.core.model.ServerMemberSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerManagementPolicyTest {

    @Test
    fun extractInviteCode_parsesRawCodesCustomSchemeAndHttpsUrls() {
        assertEquals("", ServerRepository.extractInviteCode("   "))
        assertEquals("STUDY-AB12", ServerRepository.extractInviteCode("study-ab12"))
        assertEquals(
            "CS-9910",
            ServerRepository.extractInviteCode("patriarch://invite/cs-9910?ref=share")
        )
        assertEquals(
            "CAMPUS-2026",
            ServerRepository.extractInviteCode("https://campus.app/invite/campus-2026/#top")
        )
        assertEquals(
            "DEVS-42",
            ServerRepository.extractInviteCode("https://modified-silo-476908-b3.web.app/invite/devs-42/")
        )
    }

    @Test
    fun boostProgression_computesCorrectLevelAndNextTarget() {
        assertEquals(0, ServerRepository.boostLevelForCount(0))
        assertEquals(0, ServerRepository.boostLevelForCount(1))
        assertEquals(1, ServerRepository.boostLevelForCount(2))
        assertEquals(1, ServerRepository.boostLevelForCount(6))
        assertEquals(2, ServerRepository.boostLevelForCount(7))
        assertEquals(2, ServerRepository.boostLevelForCount(13))
        assertEquals(3, ServerRepository.boostLevelForCount(14))

        assertEquals(2, ServerRepository.nextBoostTargetForCount(0))
        assertEquals(7, ServerRepository.nextBoostTargetForCount(2))
        assertEquals(14, ServerRepository.nextBoostTargetForCount(7))
        assertEquals(14, ServerRepository.nextBoostTargetForCount(14))
    }

    @Test
    fun serverMemberRole_containsContributorAndStandardHierarchy() {
        val roles = ServerMemberRole.entries
        assertTrue(roles.contains(ServerMemberRole.OWNER))
        assertTrue(roles.contains(ServerMemberRole.ADMIN))
        assertTrue(roles.contains(ServerMemberRole.MODERATOR))
        assertTrue(roles.contains(ServerMemberRole.CONTRIBUTOR))
        assertTrue(roles.contains(ServerMemberRole.MEMBER))
        assertTrue(
            ServerMemberRole.OWNER.ordinal < ServerMemberRole.ADMIN.ordinal &&
                ServerMemberRole.ADMIN.ordinal < ServerMemberRole.MODERATOR.ordinal &&
                ServerMemberRole.MODERATOR.ordinal < ServerMemberRole.CONTRIBUTOR.ordinal &&
                ServerMemberRole.CONTRIBUTOR.ordinal < ServerMemberRole.MEMBER.ordinal
        )
    }

    @Test
    fun serverMemberSettings_defaultsAreSafeAndIsolatedPerServer() {
        val defaults = ServerMemberSettings(serverId = "srv_1")
        assertEquals("All Messages", defaults.notificationLevel)
        assertEquals(true, defaults.allowDirectMessages)
        assertEquals(true, defaults.allowMessageRequests)
        assertEquals(false, defaults.hideMutedChannels)
        assertEquals(true, defaults.showAllChannels)
        assertTrue(defaults.mutedChannelIds.isEmpty())
        assertTrue(defaults.completedGuideSteps.isEmpty())
        assertTrue(defaults.selectedTags.isEmpty())
    }
}
