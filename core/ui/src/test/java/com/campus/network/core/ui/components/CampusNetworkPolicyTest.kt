package com.campus.network.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusNetworkPolicyTest {

    @Test
    fun evaluateCapabilities_requiresInternetValidatedAndNotSuspended() {
        val (onlineValid, slowValid) = CampusNetworkPolicy.evaluateCapabilities(
            hasInternet = true,
            isValidated = true,
            isNotSuspended = true,
            downstreamKbps = 12_000
        )
        assertTrue(onlineValid)
        assertFalse(slowValid)

        val (captivePortalOnline, _) = CampusNetworkPolicy.evaluateCapabilities(
            hasInternet = true,
            isValidated = false,
            isNotSuspended = true,
            downstreamKbps = 12_000
        )
        assertFalse(captivePortalOnline)

        val (suspendedOnline, _) = CampusNetworkPolicy.evaluateCapabilities(
            hasInternet = true,
            isValidated = true,
            isNotSuspended = false,
            downstreamKbps = 12_000
        )
        assertFalse(suspendedOnline)

        val (slowOnline, isSlow) = CampusNetworkPolicy.evaluateCapabilities(
            hasInternet = true,
            isValidated = true,
            isNotSuspended = true,
            downstreamKbps = 900
        )
        assertTrue(slowOnline)
        assertTrue(isSlow)
    }

    @Test
    fun friendlyNetworkErrorMessage_hidesTechnicalDetails() {
        val dns = CampusNetworkPolicy.friendlyNetworkErrorMessage("Unable to resolve host db.supabase.co")
        assertTrue(dns.contains("No internet connection"))
        assertFalse(dns.contains("supabase", ignoreCase = true))

        val generic = CampusNetworkPolicy.friendlyNetworkErrorMessage("Unexpected 502 gateway response")
        assertEquals("Sorry about that. There was an error loading content.", generic)
    }
}
