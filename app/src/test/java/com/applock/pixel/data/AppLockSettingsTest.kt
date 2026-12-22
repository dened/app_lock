package com.applock.pixel.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockSettingsTest {

    @Test
    fun `regular app is instant locked by default`() {
        val settings = AppLockSettings()
        assertTrue(settings.isInstantLocked("com.example.game", selfPackageName = "com.applock.pixel"))
    }

    @Test
    fun `app in instantUnlockedPackages is not instant locked`() {
        val settings = AppLockSettings(instantUnlockedPackages = setOf("com.example.allowed"))
        assertFalse(settings.isInstantLocked("com.example.allowed", selfPackageName = "com.applock.pixel"))
        assertTrue(settings.isInstantLocked("com.example.other", selfPackageName = "com.applock.pixel"))
    }

    @Test
    fun `timed app takes priority over default instant lock`() {
        val settings = AppLockSettings(
            timedLockedApps = mapOf(
                "com.example.video" to TimedAppRule(
                    packageName = "com.example.video",
                    intervalMinutes = 15,
                    challengeTypes = setOf(ChallengeType.MATH)
                )
            )
        )
        assertFalse(settings.isInstantLocked("com.example.video", selfPackageName = "com.applock.pixel"))
    }

    @Test
    fun `self package is never instant locked`() {
        val settings = AppLockSettings()
        assertFalse(settings.isInstantLocked("com.applock.pixel", selfPackageName = "com.applock.pixel"))
    }

    @Test
    fun `system settings follows protectSystemSettings flag`() {
        assertTrue(
            AppLockSettings(protectSystemSettings = true)
                .isInstantLocked("com.android.settings", selfPackageName = "com.applock.pixel")
        )
        assertFalse(
            AppLockSettings(protectSystemSettings = false)
                .isInstantLocked("com.android.settings", selfPackageName = "com.applock.pixel")
        )
        assertFalse(
            AppLockSettings(
                protectSystemSettings = false,
                instantUnlockedPackages = emptySet()
            ).isInstantLocked("com.android.settings", selfPackageName = "com.applock.pixel")
        )
    }
}
