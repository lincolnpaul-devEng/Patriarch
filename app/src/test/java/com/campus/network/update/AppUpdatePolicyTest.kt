package com.campus.network.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePolicyTest {

    private val fallbackUrl = "https://modified-silo-476908-b3.web.app/campus.apk"

    @Test
    fun parseManifestJson_parsesValidManifestWithOptionalFields() {
        val raw = """
            {
              "versionCode": 2,
              "versionName": "1.1.0",
              "minSupportedVersionCode": 2,
              "forceUpdate": true,
              "apkUrl": "https://modified-silo-476908-b3.web.app/campus.apk",
              "sha256": "abc123"
            }
        """.trimIndent()
        val parsed = AppUpdatePolicy.parseManifestJson(raw, fallbackUrl)
        assertNotNull(parsed)
        assertEquals(2, parsed?.versionCode)
        assertEquals("1.1.0", parsed?.versionName)
        assertEquals(2, parsed?.minSupportedVersionCode)
        assertTrue(parsed?.forceUpdate == true)
        assertEquals(fallbackUrl, parsed?.apkUrl)
        assertEquals("abc123", parsed?.sha256)
    }

    @Test
    fun parseManifestJson_usesFallbackHttpsUrlOrRejectsCleartext() {
        val noUrl = """{"versionCode": 3, "versionName": "1.2.0"}"""
        val parsedFallback = AppUpdatePolicy.parseManifestJson(noUrl, fallbackUrl)
        assertEquals(fallbackUrl, parsedFallback?.apkUrl)

        val insecureUrl = """{"versionCode": 3, "versionName": "1.2.0", "apkUrl": "http://example.com/app.apk"}"""
        assertNull(AppUpdatePolicy.parseManifestJson(insecureUrl, fallbackUrl))

        assertNull(AppUpdatePolicy.parseManifestJson("not json", fallbackUrl))
    }

    @Test
    fun compareSemVer_handlesMultiDigitAndUnequalSegments() {
        assertTrue(AppUpdatePolicy.compareSemVer("1.0.10", "1.0.2") > 0)
        assertTrue(AppUpdatePolicy.compareSemVer("2.0.0", "1.9.9") > 0)
        assertEquals(0, AppUpdatePolicy.compareSemVer("1.0.0", "1.0"))
        assertTrue(AppUpdatePolicy.compareSemVer("1.0.0", "1.0.1") < 0)
    }

    @Test
    fun isUpdateRequired_triggersOnHigherVersionCodeMinSupportedOrVersionName() {
        val sameVersion = RemoteAppVersion(1, "1.0.0", 1, true, fallbackUrl)
        assertFalse(AppUpdatePolicy.isUpdateRequired(1, "1.0.0", sameVersion))

        val olderVersion = RemoteAppVersion(1, "0.9.9", 1, true, fallbackUrl)
        assertFalse(AppUpdatePolicy.isUpdateRequired(2, "1.0.0", olderVersion))

        val higherCode = RemoteAppVersion(2, "1.0.0", 1, true, fallbackUrl)
        assertTrue(AppUpdatePolicy.isUpdateRequired(1, "1.0.0", higherCode))

        val higherMinSupported = RemoteAppVersion(1, "1.0.0", 2, true, fallbackUrl)
        assertTrue(AppUpdatePolicy.isUpdateRequired(1, "1.0.0", higherMinSupported))

        val higherSemVer = RemoteAppVersion(1, "1.0.1", 1, true, fallbackUrl)
        assertTrue(AppUpdatePolicy.isUpdateRequired(1, "1.0.0", higherSemVer))
    }
}
