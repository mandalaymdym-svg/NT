package com.example

import com.example.data.AppReleaseConfig
import com.example.data.AppUpdateRequirement
import com.example.data.AppUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateStatusTest {

    @Test
    fun evaluate_nullConfigReturnsNone() {
        val status = AppUpdateStatus.evaluate(null, currentVersionCode = 1, currentVersionName = "1.0")
        assertEquals(AppUpdateRequirement.NONE, status.requirement)
    }

    @Test
    fun evaluate_versionBelowMinSupportedForcesUpdate() {
        val cfg = AppReleaseConfig(
            latestVersionCode = 3,
            minSupportedVersionCode = 2,
            latestVersionName = "1.2",
            message = "",
            downloadUrl = "https://example.com/app.apk",
            forceUpdate = false
        )
        val status = AppUpdateStatus.evaluate(cfg, currentVersionCode = 1, currentVersionName = "1.0")
        assertEquals(AppUpdateRequirement.REQUIRED, status.requirement)
        assertEquals("1.2", status.latestVersionName)
        assertTrue(status.message.contains("Update လုပ်ရန် လိုအပ်နေပါသည်"))
    }

    @Test
    fun evaluate_forceUpdateFlagBlocksOlderBuildEvenWhenMinMatches() {
        val cfg = AppReleaseConfig(
            latestVersionCode = 2,
            minSupportedVersionCode = 1,
            latestVersionName = "1.1",
            forceUpdate = true,
            downloadUrl = "https://example.com/latest.apk"
        )
        val status = AppUpdateStatus.evaluate(cfg, currentVersionCode = 1, currentVersionName = "1.0")
        assertEquals(AppUpdateRequirement.REQUIRED, status.requirement)
    }

    @Test
    fun evaluate_newerVersionWithoutForceReturnsOptional() {
        val cfg = AppReleaseConfig(
            latestVersionCode = 2,
            minSupportedVersionCode = 1,
            latestVersionName = "1.1",
            forceUpdate = false
        )
        val status = AppUpdateStatus.evaluate(cfg, currentVersionCode = 1, currentVersionName = "1.0")
        assertEquals(AppUpdateRequirement.OPTIONAL, status.requirement)
    }

    @Test
    fun evaluate_currentVersionUpToDateReturnsNone() {
        val cfg = AppReleaseConfig(
            latestVersionCode = 2,
            minSupportedVersionCode = 2,
            latestVersionName = "1.1",
            forceUpdate = true
        )
        val status = AppUpdateStatus.evaluate(cfg, currentVersionCode = 2, currentVersionName = "1.1")
        assertEquals(AppUpdateRequirement.NONE, status.requirement)
    }

    @Test
    fun sanitizeDownloadUrl_allowsOnlyHttpsWithHost() {
        assertEquals("https://example.com/app.apk", AppUpdateStatus.sanitizeDownloadUrl("  https://example.com/app.apk "))
        assertEquals("", AppUpdateStatus.sanitizeDownloadUrl("http://insecure.example.com/app.apk"))
        assertEquals("", AppUpdateStatus.sanitizeDownloadUrl("javascript:alert(1)"))
        assertEquals("", AppUpdateStatus.sanitizeDownloadUrl("https://"))
    }
}
