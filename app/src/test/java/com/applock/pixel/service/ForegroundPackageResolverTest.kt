package com.applock.pixel.service

import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundPackageResolverTest {

    private val selfPkg = "com.applock.pixel"
    private val bardTimedSettings = AppLockSettings(
        timedLockedApps = mapOf(
            ForegroundPackageResolver.BARD_PACKAGE to TimedAppRule(
                packageName = ForegroundPackageResolver.BARD_PACKAGE,
                intervalMinutes = 1,
                challengeTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
    )

    @Test
    fun `keeps bard package when googlequicksearchbox emits dialog or unknown window during active bard session`() {
        val resolved = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE,
            className = "android.app.Dialog",
            currentForegroundPackage = ForegroundPackageResolver.BARD_PACKAGE,
            lastNonSelfPackage = ForegroundPackageResolver.BARD_PACKAGE,
            selfPackage = selfPkg,
            settings = bardTimedSettings
        )

        assertEquals(ForegroundPackageResolver.BARD_PACKAGE, resolved)
    }

    @Test
    fun `keeps bard package when returning from LockActivity to googlequicksearchbox`() {
        val resolved = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE,
            className = "android.widget.FrameLayout",
            currentForegroundPackage = selfPkg,
            lastNonSelfPackage = ForegroundPackageResolver.BARD_PACKAGE,
            selfPackage = selfPkg,
            settings = bardTimedSettings
        )

        assertEquals(ForegroundPackageResolver.BARD_PACKAGE, resolved)
    }

    @Test
    fun `maps gemini voice surface activity to bard package from recents`() {
        val resolved = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE,
            className = "com.google.android.apps.search.assistant.surfaces.voice.ui.VoiceActivity",
            currentForegroundPackage = "com.google.android.apps.nexuslauncher",
            lastNonSelfPackage = "com.google.android.apps.nexuslauncher",
            selfPackage = selfPkg,
            settings = bardTimedSettings
        )

        assertEquals(ForegroundPackageResolver.BARD_PACKAGE, resolved)
    }

    @Test
    fun `does not map regular google search activity to bard package`() {
        val resolved = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE,
            className = "com.google.android.googlequicksearchbox.SearchActivity",
            currentForegroundPackage = "com.google.android.apps.nexuslauncher",
            lastNonSelfPackage = "com.google.android.apps.nexuslauncher",
            selfPackage = selfPkg,
            settings = bardTimedSettings
        )

        assertEquals(ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE, resolved)
    }

    @Test
    fun `does not map when bard is not locked`() {
        val resolved = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE,
            className = "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity",
            currentForegroundPackage = ForegroundPackageResolver.BARD_PACKAGE,
            lastNonSelfPackage = ForegroundPackageResolver.BARD_PACKAGE,
            selfPackage = selfPkg,
            settings = AppLockSettings()
        )

        assertEquals(ForegroundPackageResolver.GOOGLE_QUICK_SEARCH_PACKAGE, resolved)
    }
}
