package com.applock.pixel.service

import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.service.ForegroundPackageTracker.Companion.BARD_PACKAGE
import com.applock.pixel.service.ForegroundPackageTracker.Companion.GOOGLE_QUICK_SEARCH_PACKAGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundPackageTrackerTest {

    private val selfPkg = "com.applock.pixel"
    private val bardTimedSettings = AppLockSettings(
        timedLockedApps = mapOf(
            BARD_PACKAGE to TimedAppRule(
                packageName = BARD_PACKAGE,
                intervalMinutes = 1,
                challengeTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
    )

    @Test
    fun `keeps Gemini session across obfuscated googlequicksearchbox dialogs and system overlays`() {
        val tracker = ForegroundPackageTracker(selfPkg)

        // 1. User taps Gemini icon
        val launch = tracker.onWindowStateChanged(
            BARD_PACKAGE,
            "com.google.android.apps.bard.shellapp.BardEntryPointActivity",
            bardTimedSettings
        )
        assertEquals(ForegroundPackageTracker.Resolution.App(BARD_PACKAGE, changed = true), launch)

        // 2. Gemini delegates to googlequicksearchbox (even with obfuscated class "vk" or FrameLayout)
        val delegated = tracker.onWindowStateChanged(GOOGLE_QUICK_SEARCH_PACKAGE, "vk", bardTimedSettings)
        assertEquals(ForegroundPackageTracker.Resolution.App(BARD_PACKAGE, changed = false), delegated)
        assertEquals(BARD_PACKAGE, tracker.currentForegroundPackage)

        // 3. Volume dialog, notification shade, permission dialog, and IME all keep session intact
        assertEquals(
            ForegroundPackageTracker.Resolution.IgnoreOverlay,
            tracker.onWindowStateChanged(
                "com.android.systemui",
                "com.android.systemui.volume.VolumeDialogImpl\$CustomDialog",
                bardTimedSettings
            )
        )
        assertEquals(
            ForegroundPackageTracker.Resolution.IgnoreOverlay,
            tracker.onWindowStateChanged(
                "com.android.systemui",
                "android.widget.FrameLayout",
                bardTimedSettings
            )
        )
        assertEquals(
            ForegroundPackageTracker.Resolution.IgnoreOverlay,
            tracker.onWindowStateChanged(
                "com.google.android.permissioncontroller",
                "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity",
                bardTimedSettings
            )
        )
        assertEquals(
            ForegroundPackageTracker.Resolution.IgnoreOverlay,
            tracker.onWindowStateChanged(
                "com.google.android.inputmethod.latin",
                "android.inputmethodservice.SoftInputWindow",
                bardTimedSettings
            )
        )
        assertEquals(BARD_PACKAGE, tracker.currentForegroundPackage)
    }

    @Test
    fun `resumes Gemini session after LockActivity finishes even on obfuscated window`() {
        val tracker = ForegroundPackageTracker(selfPkg)

        tracker.onWindowStateChanged(
            GOOGLE_QUICK_SEARCH_PACKAGE,
            "com.google.android.apps.search.assistant.surfaces.voice.robin.main.MainActivity",
            bardTimedSettings
        )
        assertEquals(BARD_PACKAGE, tracker.currentForegroundPackage)

        // LockActivity appears
        val selfRes = tracker.onWindowStateChanged(selfPkg, "com.applock.pixel.ui.lock.LockActivity", bardTimedSettings)
        assertEquals(ForegroundPackageTracker.Resolution.SelfInForeground, selfRes)

        // User solves challenge -> returns to Gemini with non-robin className
        val resumed = tracker.onWindowStateChanged(
            GOOGLE_QUICK_SEARCH_PACKAGE,
            "android.widget.FrameLayout",
            bardTimedSettings
        )
        assertEquals(ForegroundPackageTracker.Resolution.App(BARD_PACKAGE, changed = true), resumed)
    }

    @Test
    fun `does not map regular Google Search to Gemini after leaving to launcher`() {
        val tracker = ForegroundPackageTracker(selfPkg)

        tracker.onWindowStateChanged(BARD_PACKAGE, "BardEntryPointActivity", bardTimedSettings)
        val launcherRes = tracker.onWindowStateChanged(
            "com.google.android.apps.nexuslauncher",
            "com.google.android.apps.nexuslauncher.NexusLauncherActivity",
            bardTimedSettings
        )
        assertTrue(launcherRes is ForegroundPackageTracker.Resolution.Launcher)

        val googleSearch = tracker.onWindowStateChanged(
            GOOGLE_QUICK_SEARCH_PACKAGE,
            "com.google.android.apps.search.googleapp.activity.GoogleAppActivity",
            bardTimedSettings
        )
        assertEquals(
            ForegroundPackageTracker.Resolution.App(GOOGLE_QUICK_SEARCH_PACKAGE, changed = true),
            googleSearch
        )
        assertFalse(tracker.currentForegroundPackage == BARD_PACKAGE)
    }

    @Test
    fun `screen off clears state and keyguard systemui stays ignored`() {
        val tracker = ForegroundPackageTracker(selfPkg)
        tracker.onWindowStateChanged(BARD_PACKAGE, "BardEntryPointActivity", bardTimedSettings)

        tracker.onScreenOff()
        assertNull(tracker.currentForegroundPackage)

        val keyguard = tracker.onWindowStateChanged(
            "com.android.systemui",
            "android.widget.FrameLayout",
            bardTimedSettings
        )
        assertEquals(ForegroundPackageTracker.Resolution.IgnoreOverlay, keyguard)
        assertNull(tracker.currentForegroundPackage)
    }

    @Test
    fun `maps assistant voice surface to bard when locked and ignores when unlocked`() {
        val tracker = ForegroundPackageTracker(selfPkg)
        val voiceClass = "com.google.android.apps.search.assistant.surfaces.voice.ui.VoiceActivity"

        // Not locked -> stays googlequicksearchbox
        assertEquals(
            ForegroundPackageTracker.Resolution.App(GOOGLE_QUICK_SEARCH_PACKAGE, changed = true),
            tracker.onWindowStateChanged(
                GOOGLE_QUICK_SEARCH_PACKAGE,
                voiceClass,
                AppLockSettings(instantUnlockedPackages = setOf(BARD_PACKAGE))
            )
        )

        // Locked -> maps to bard
        assertEquals(
            ForegroundPackageTracker.Resolution.App(BARD_PACKAGE, changed = true),
            tracker.onWindowStateChanged(GOOGLE_QUICK_SEARCH_PACKAGE, voiceClass, bardTimedSettings)
        )
    }

    @Test
    fun `does not map assistant voice surface to bard when lockingEnabled is false`() {
        val tracker = ForegroundPackageTracker(selfPkg)
        val voiceClass = "com.google.android.apps.search.assistant.surfaces.voice.ui.VoiceActivity"
        val disabledSettings = bardTimedSettings.copy(lockingEnabled = false)

        assertEquals(
            ForegroundPackageTracker.Resolution.App(GOOGLE_QUICK_SEARCH_PACKAGE, changed = true),
            tracker.onWindowStateChanged(GOOGLE_QUICK_SEARCH_PACKAGE, voiceClass, disabledSettings)
        )
    }
}
