package com.applock.pixel.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSessionManagerTest {

    @Test
    fun `resetSession clears unlocked instant apps and global timer`() {
        var nowMs = 1_000L
        val session = LockSessionManager(elapsedRealtimeProvider = { nowMs })

        session.markInstantUnlocked("com.example.instant")
        assertTrue(session.isInstantUnlocked("com.example.instant"))

        session.usageTimer.startIfNeeded(nowMs)
        nowMs += 30_000L
        assertFalse(session.usageTimer.tickAndCheckLimit(limitMinutes = 1, nowMs = nowMs))
        assertEquals(30_000L, session.usageTimer.getAccumulatedMs())

        session.resetSession()

        assertFalse(session.isInstantUnlocked("com.example.instant"))
        assertFalse(session.usageTimer.isTimerStarted())
        assertEquals(0L, session.usageTimer.getAccumulatedMs())
    }

    @Test
    fun `screen off pauses global timer and clears instant unlocks, screen on stays paused`() {
        var nowMs = 1_000L
        val session = LockSessionManager(elapsedRealtimeProvider = { nowMs })

        session.markInstantUnlocked("com.example.instant")
        session.usageTimer.startIfNeeded(nowMs)
        nowMs += 20_000L

        session.onScreenOff()
        assertFalse(session.isInstantUnlocked("com.example.instant"))
        assertFalse(session.usageTimer.isTimerRunning())
        assertEquals(20_000L, session.usageTimer.getAccumulatedMs())

        nowMs += 60_000L
        session.onScreenOn()
        assertFalse(session.usageTimer.isTimerRunning())
        assertEquals(20_000L, session.usageTimer.getAccumulatedMs(nowMs = nowMs))

        // Resumes only on explicit startIfNeeded (opening waiting-list app)
        session.usageTimer.startIfNeeded(nowMs)
        nowMs += 10_000L
        assertEquals(30_000L, session.usageTimer.getAccumulatedMs(nowMs = nowMs))

        session.onChallengeCompleted()
        assertFalse(session.usageTimer.isTimerStarted())
        assertEquals(0L, session.usageTimer.getAccumulatedMs())
    }

    @Test
    fun `instant unlock stays active across app switches for 5 minutes then expires`() {
        var nowMs = 10_000L
        val session = LockSessionManager(elapsedRealtimeProvider = { nowMs })

        session.markInstantUnlocked("com.example.bank")
        assertTrue(session.isInstantUnlocked("com.example.bank"))

        // Switching to another window/app inside 5 min does NOT relock
        nowMs += 60_000L
        session.onActivePackageChanged("com.android.systemui")
        session.onActivePackageChanged("com.google.android.apps.messaging")
        assertTrue(session.isInstantUnlocked("com.example.bank"))

        // Just before 5 min boundary
        nowMs = 10_000L + LockSessionManager.INSTANT_UNLOCK_TIMEOUT_MS - 1L
        assertTrue(session.isInstantUnlocked("com.example.bank"))

        // At 5 min boundary it expires
        nowMs = 10_000L + LockSessionManager.INSTANT_UNLOCK_TIMEOUT_MS
        assertFalse(session.isInstantUnlocked("com.example.bank"))
    }

    @Test
    fun `screen off immediately clears instant unlock even before 5 min timeout`() {
        var nowMs = 10_000L
        val session = LockSessionManager(elapsedRealtimeProvider = { nowMs })

        session.markInstantUnlocked("com.example.bank")
        nowMs += 30_000L
        assertTrue(session.isInstantUnlocked("com.example.bank"))

        session.onScreenOff()
        assertFalse(session.isInstantUnlocked("com.example.bank"))
    }
}
