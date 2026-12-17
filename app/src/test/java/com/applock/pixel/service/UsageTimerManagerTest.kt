package com.applock.pixel.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTimerManagerTest {

    @Test
    fun `accumulates foreground time and triggers at limit`() {
        val timer = UsageTimerManager()
        val pkg = "com.google.android.youtube"

        timer.onForegroundAppChanged(pkg, 0L)
        assertFalse(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 60_000L))
        assertEquals(60_000L, timer.getAccumulatedMs(pkg))

        assertTrue(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 120_000L))
    }

    @Test
    fun `pauses when switching away or screen off and resets after challenge`() {
        val timer = UsageTimerManager()
        val pkg = "com.zhiliaoapp.musically"

        timer.onForegroundAppChanged(pkg, 0L)
        assertFalse(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 90_000L))

        // Screen off pauses accumulation
        timer.onScreenOff(90_000L)
        timer.onForegroundAppChanged(pkg, 200_000L)
        assertFalse(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 210_000L))
        assertEquals(100_000L, timer.getAccumulatedMs(pkg))

        // Reach 120_000ms
        assertTrue(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 230_000L))

        // Reset after challenge
        timer.resetTimer(pkg, 230_000L)
        assertEquals(0L, timer.getAccumulatedMs(pkg))
        assertFalse(timer.tickAndCheckLimit(pkg, limitMinutes = 2, nowMs = 240_000L))
    }
}
