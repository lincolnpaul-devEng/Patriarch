package com.campus.network.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CallSignalingNameResolutionTest {

    @Test
    fun resolveCallParticipantName_prefersSupabaseProfileName() {
        val resolved = mapOf("user-123" to "Emmanuel Juma")
        val name = resolveCallParticipantName(
            resolvedMap = resolved,
            participantId = "USER-123",
            fallbackName = "Old Local Name",
            defaultLabel = "Campus Peer"
        )
        assertEquals("Emmanuel Juma", name)
    }

    @Test
    fun resolveCallParticipantName_fallsBackToValidLocalDisplayNameThenSafeDefault() {
        val fromFallback = resolveCallParticipantName(
            resolvedMap = emptyMap(),
            participantId = "user-456",
            fallbackName = "Lincoln Paul",
            defaultLabel = "Patriarch User"
        )
        assertEquals("Lincoln Paul", fromFallback)

        val defaultName = resolveCallParticipantName(
            resolvedMap = emptyMap(),
            participantId = "user-789",
            fallbackName = "   ",
            defaultLabel = "Campus Peer"
        )
        assertEquals("Campus Peer", defaultName)
    }

    @Test
    fun resolveCallParticipantName_returnsEmptyStringForBlankDefaultWhenUnresolved() {
        val unresolved = resolveCallParticipantName(
            resolvedMap = emptyMap(),
            participantId = "user-789",
            fallbackName = "Campus Peer",
            defaultLabel = ""
        )
        assertEquals("", unresolved)
    }
}
