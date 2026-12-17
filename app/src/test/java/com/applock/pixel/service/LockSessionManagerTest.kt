package com.applock.pixel.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSessionManagerTest {

    @Test
    fun `resetSession clears unlocked instant apps and accumulated timers`() {
        var nowMs = 1_000L
        val session = LockSessionManager(elapsedRealtimeProvider = { nowMs })

        session.markInstantUnlocked("com.example.instant")
        assertTrue(session.isInstantUnlocked("com.example.instant"))

        session.usageTimer.onForegroundAppChanged("com.example.timed", nowMs)
        nowMs += 30_000L
        assertFalse(session.usageTimer.tickAndCheckLimit("com.example.timed", 1, nowMs))
        assertEquals(30_000L, session.usageTimer.getAccumulatedMs("com.example.timed"))

        session.resetSession()

        assertFalse(session.isInstantUnlocked("com.example.instant"))
        assertEquals(0L, session.usageTimer.getAccumulatedMs("com.example.timed"))
    }
}
