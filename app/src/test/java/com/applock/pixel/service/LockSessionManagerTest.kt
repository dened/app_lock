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
    fun `screen off pauses global timer and clears instant unlocks, screen on resumes timer`() {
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
        assertTrue(session.usageTimer.isTimerRunning())
        nowMs += 10_000L
        assertEquals(30_000L, session.usageTimer.getAccumulatedMs(nowMs = nowMs))

        session.onChallengeCompleted()
        assertFalse(session.usageTimer.isTimerStarted())
        assertEquals(0L, session.usageTimer.getAccumulatedMs())
    }
}
