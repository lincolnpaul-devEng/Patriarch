package com.campus.network.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class CampusFeedbackFormatterTest {

    @Test
    fun serializerErrorSanitizesToFriendlyErrorMessage() {
        val raw = "Could not accept friend request: Serializer for class 'Any' is not found.\n" +
            "Please ensure that class is marked as '@Serializable' and that the serialization compiler plugin is applied."

        assertEquals(CampusSnackTone.ERROR, CampusFeedbackFormatter.detectTone(raw))
        assertEquals(
            "Could not accept friend request. Please try again in a moment.",
            CampusFeedbackFormatter.sanitizeMessage(raw)
        )
    }

    @Test
    fun networkExceptionSanitizesToConnectionGuidance() {
        val sanitized = CampusFeedbackFormatter.formatError(
            actionPrefix = "Could not save profile",
            error = IllegalStateException("java.net.UnknownHostException: Unable to resolve host \"example.supabase.co\"")
        )
        assertEquals(CampusSnackTone.ERROR, CampusFeedbackFormatter.detectTone(sanitized))
        assertEquals(
            "Could not save profile. Please check your internet connection and try again.",
            sanitized
        )
    }

    @Test
    fun authOrRlsErrorSanitizesToSignInGuidance() {
        val raw = "PostgrestHttpException: new row violates row-level security policy (42501)"
        assertEquals(CampusSnackTone.ERROR, CampusFeedbackFormatter.detectTone("Could not update: $raw"))
        assertEquals(
            "Please sign in again and try once more.",
            CampusFeedbackFormatter.sanitizeMessage(raw)
        )
    }

    @Test
    fun gentleNoticesAndSuccessMessagesPreserveToneAndText() {
        val infoMsg = "Sign in to accept friend requests"
        assertEquals(CampusSnackTone.INFO, CampusFeedbackFormatter.detectTone(infoMsg))
        assertEquals(infoMsg, CampusFeedbackFormatter.sanitizeMessage(infoMsg))

        val successMsg = "Profile saved"
        assertEquals(CampusSnackTone.SUCCESS, CampusFeedbackFormatter.detectTone(successMsg))
        assertEquals(successMsg, CampusFeedbackFormatter.sanitizeMessage(successMsg))

        val friendSuccess = "You are now friends with Lincoln Paul"
        assertEquals(CampusSnackTone.SUCCESS, CampusFeedbackFormatter.detectTone(friendSuccess))
        assertEquals(friendSuccess, CampusFeedbackFormatter.sanitizeMessage(friendSuccess))
    }
}
