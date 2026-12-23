package com.applock.pixel.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageTimerManagerTest {

    @Test
    fun `global timer runs continuously after start and triggers at limit`() {
        val timer = UsageTimerManager()

        assertFalse(timer.isTimerStarted())
        assertFalse(timer.isTimerRunning())

        timer.startIfNeeded(0L)
        assertTrue(timer.isTimerStarted())
        assertTrue(timer.isTimerRunning())

        assertFalse(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 60_000L))
        assertEquals(60_000L, timer.getAccumulatedMs())

        // Calling startIfNeeded again does not reset elapsed time
        timer.startIfNeeded(90_000L)
        assertEquals(90_000L, timer.getAccumulatedMs())

        // Individual app limits are checked against the same shared timer
        assertTrue(timer.tickAndCheckLimit(limitMinutes = 1, nowMs = 90_000L))
        assertFalse(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 90_000L))
        assertTrue(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 120_000L))
    }

    @Test
    fun `pauses on screen off without resetting and resumes on screen on`() {
        val timer = UsageTimerManager()

        timer.startIfNeeded(0L)
        assertFalse(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 90_000L))
        assertEquals(90_000L, timer.getAccumulatedMs())

        // Screen off pauses without resetting
        timer.onScreenOff(90_000L)
        assertTrue(timer.isTimerStarted())
        assertFalse(timer.isTimerRunning())
        assertEquals(90_000L, timer.getAccumulatedMs(nowMs = 200_000L))

        // Screen on resumes from 90_000ms
        timer.onScreenOn(200_000L)
        assertTrue(timer.isTimerRunning())
        assertFalse(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 210_000L))
        assertEquals(100_000L, timer.getAccumulatedMs())

        // Reach 120_000ms
        assertTrue(timer.tickAndCheckLimit(limitMinutes = 2, nowMs = 230_000L))

        // Reset after challenge
        timer.resetTimer(230_000L)
        assertFalse(timer.isTimerStarted())
        assertFalse(timer.isTimerRunning())
        assertEquals(0L, timer.getAccumulatedMs())
    }

    @Test
    fun `screen on does not start timer if it was never started`() {
        val timer = UsageTimerManager()

        timer.onScreenOff(1_000L)
        timer.onScreenOn(5_000L)

        assertFalse(timer.isTimerStarted())
        assertFalse(timer.isTimerRunning())
        assertEquals(0L, timer.getAccumulatedMs(nowMs = 65_000L))
    }
}
