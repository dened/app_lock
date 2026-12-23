package com.applock.pixel

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.LockProfileRepository
import com.applock.pixel.data.db.AppLockDatabase
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.service.LockSessionManager
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TimerBehaviorIntegrationTest {

    private lateinit var database: AppLockDatabase
    private lateinit var profileRepository: LockProfileRepository
    private var nowElapsedMs: Long = 10_000L
    private var nowWallMs: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        profileRepository = LockProfileRepository(
            dao = database.lockProfileDao(),
            clock = { nowWallMs }
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun singleTimerContinuesAcrossMinimizeAndSwitchingWaitingListApps() = runTest {
        val session = LockSessionManager(elapsedRealtimeProvider = { nowElapsedMs })

        // Launch waiting app A
        session.usageTimer.startIfNeeded(nowElapsedMs)
        nowElapsedMs += 3 * 60_000L
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 10, nowMs = nowElapsedMs))

        // Minimize to launcher (screen stays ON): timer keeps ticking
        session.onActivePackageChanged("com.google.android.apps.nexuslauncher")
        nowElapsedMs += 2 * 60_000L

        // Open waiting app B: elapsed time from A + launcher is preserved (5 min)
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 10, nowMs = nowElapsedMs))
        assertEquals(5 * 60_000L, session.usageTimer.getAccumulatedMs())

        // Open forbidden/instant-locked app briefly: timer does NOT reset
        session.onActivePackageChanged("com.example.forbidden")
        nowElapsedMs += 60_000L
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 10, nowMs = nowElapsedMs))
        assertEquals(6 * 60_000L, session.usageTimer.getAccumulatedMs())

        // Persist and restore after simulated service restart
        profileRepository.persistAccumulatedUsage(session.usageTimer.getAccumulatedMs())
        val restoredSession = LockSessionManager(elapsedRealtimeProvider = { nowElapsedMs })
        val persistedState = profileRepository.getActiveProfileAndState(applyReset = false).second
        restoredSession.usageTimer.restoreAccumulatedMs(persistedState.accumulatedUsageMillis)
        assertFalse(restoredSession.usageTimer.isTimerRunning())
        assertEquals(6 * 60_000L, restoredSession.usageTimer.getAccumulatedMs())
    }

    @Test
    fun screenOffPausesTimerAndScreenOnDoesNotResumeUntilWaitingAppOpens() = runTest {
        val session = LockSessionManager(elapsedRealtimeProvider = { nowElapsedMs })
        profileRepository.saveProfile(
            LockProfile(
                id = "timer_test",
                name = "Таймер",
                mode = ProfileMode.SCENARIO,
                stages = listOf(LockStage("s0", 0, 5, 1, GameSelector.Fixed(ChallengeType.MATH)))
            ),
            activate = true
        )

        // Play for 2 minutes
        session.usageTimer.startIfNeeded(nowElapsedMs)
        nowElapsedMs += 2 * 60_000L
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 5, nowMs = nowElapsedMs))

        // Screen OFF pauses timer and saves accumulated time
        session.onScreenOff()
        profileRepository.persistAccumulatedUsage(session.usageTimer.getAccumulatedMs())
        assertFalse(session.usageTimer.isTimerRunning())
        assertEquals(2 * 60_000L, session.usageTimer.getAccumulatedMs())

        // Screen turns ON and child does nothing for 10 minutes
        nowElapsedMs += 10 * 60_000L
        session.onScreenOn()
        assertFalse(session.usageTimer.isTimerRunning())
        assertEquals(2 * 60_000L, session.usageTimer.getAccumulatedMs(nowMs = nowElapsedMs))

        // Still on lockscreen / launcher 5 more minutes
        nowElapsedMs += 5 * 60_000L
        assertEquals(2 * 60_000L, session.usageTimer.getAccumulatedMs(nowMs = nowElapsedMs))

        // Reopen waiting-list app -> resumes from 2 minutes
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 5, nowMs = nowElapsedMs))
        nowElapsedMs += 3 * 60_000L
        assertTrue(session.usageTimer.tickAndCheckLimit(limitMinutes = 5, nowMs = nowElapsedMs))
    }

    @Test
    fun parentUnlockTimeoutKeepsInstantAppUnlockedForFiveMinutesAcrossWindows() = runTest {
        val session = LockSessionManager(elapsedRealtimeProvider = { nowElapsedMs })

        session.markInstantUnlocked("com.example.settings")
        assertTrue(session.isInstantUnlocked("com.example.settings"))

        // Switch through child windows / permission dialogs for 4 minutes
        nowElapsedMs += 2 * 60_000L
        session.onActivePackageChanged("com.android.permissioncontroller")
        assertTrue(session.isInstantUnlocked("com.example.settings"))

        nowElapsedMs += 2 * 60_000L
        session.onActivePackageChanged("com.android.chrome")
        assertTrue(session.isInstantUnlocked("com.example.settings"))

        // At 5 minutes it locks back automatically
        nowElapsedMs += 60_000L
        assertFalse(session.isInstantUnlocked("com.example.settings"))

        // Re-unlock and turn screen off -> immediately relocks
        session.markInstantUnlocked("com.example.settings")
        assertTrue(session.isInstantUnlocked("com.example.settings"))
        session.onScreenOff()
        assertFalse(session.isInstantUnlocked("com.example.settings"))
    }
}
