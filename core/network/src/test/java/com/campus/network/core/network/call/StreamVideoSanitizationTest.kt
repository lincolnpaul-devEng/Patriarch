package com.campus.network.core.network.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamVideoSanitizationTest {

    private val streamUserIdRegex = Regex("^[a-z0-9_\\-@]+$")

    @Test
    fun `sanitizeUserId normalizes student ids and emails to GetStream charset`() {
        assertEquals(
            "sct221-0098_2022",
            StreamVideoCallMediaProvider.sanitizeUserId("SCT221-0098/2022")
        )
        assertEquals(
            "lincoln_paul_students_jkuat_ac_ke",
            StreamVideoCallMediaProvider.sanitizeUserId("Lincoln.Paul_students.jkuat.ac.ke")
        )
        assertEquals(
            "lincoln_paul@students_jkuat_ac_ke",
            StreamVideoCallMediaProvider.sanitizeUserId("  Lincoln.Paul@Students.JKUAT.ac.ke  ")
        )
        assertEquals(
            "anon",
            StreamVideoCallMediaProvider.sanitizeUserId("   ///...   ")
        )
    }

    @Test
    fun `sanitizeUserId output matches Stream allowed character set for noisy inputs`() {
        val samples = listOf(
            "AB/12.34+56",
            "User Name With Spaces!",
            "CIT-223-0045/2021",
            "a".repeat(300)
        )
        for (sample in samples) {
            val sanitized = StreamVideoCallMediaProvider.sanitizeUserId(sample)
            assertTrue("Expected non-empty for $sample", sanitized.isNotEmpty())
            assertTrue("Exceeded 255 chars for $sample", sanitized.length <= 255)
            assertTrue("Illegal chars in '$sanitized'", streamUserIdRegex.matches(sanitized))
        }
    }

    @Test
    fun `sanitizeCallId enforces lowercase alphanumeric underscore hyphen`() {
        assertEquals("call_abc-123", StreamVideoCallMediaProvider.sanitizeCallId("call_ABC-123"))
        assertEquals("dm-123-456", StreamVideoCallMediaProvider.sanitizeCallId("dm/123:456"))
        assertEquals("campus-call", StreamVideoCallMediaProvider.sanitizeCallId("   "))
        assertEquals(64, StreamVideoCallMediaProvider.sanitizeCallId("call_" + "x".repeat(80)).length)
    }
}
