package com.campus.network.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectMessageIsolationTest {

    @Test
    fun directMessageParticipantRejectsSubstringCollisions() {
        val channel = directMessageChannelId("mike@uni.ac.ke", "alice@uni.ac.ke")

        assertTrue(isDirectMessageParticipant(channel, "mike@uni.ac.ke"))
        assertTrue(isDirectMessageParticipant(channel, "ALICE@UNI.AC.KE"))
        assertFalse(isDirectMessageParticipant(channel, "jmike@uni.ac.ke"))
        assertFalse(isDirectMessageParticipant(channel, "ike@uni.ac.ke"))
        assertFalse(isDirectMessageParticipant(channel, "alice"))
        assertFalse(isDirectMessageParticipant(channel, ""))

        assertEquals("alice@uni.ac.ke", directMessagePeerId(channel, "mike@uni.ac.ke"))
        assertEquals("mike@uni.ac.ke", directMessagePeerId(channel, "alice@uni.ac.ke"))
        assertNull(directMessagePeerId(channel, "jmike@uni.ac.ke"))
    }

    @Test
    fun directMessageParticipantRejectsNumericPrefixSuffixCollisions() {
        val channel = directMessageChannelId("123", "456")

        assertTrue(isDirectMessageParticipant(channel, "123"))
        assertTrue(isDirectMessageParticipant(channel, "456"))
        assertFalse(isDirectMessageParticipant(channel, "12"))
        assertFalse(isDirectMessageParticipant(channel, "23"))
        assertFalse(isDirectMessageParticipant(channel, "56"))
        assertNull(directMessagePeerId(channel, "12"))
    }
}
