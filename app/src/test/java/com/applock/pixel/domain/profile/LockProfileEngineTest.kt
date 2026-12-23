package com.applock.pixel.domain.profile

import com.applock.pixel.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LockProfileEngineTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    @Test
    fun `scenario progresses through stages and repeats until hard lock`() {
        val profile = ProfilePresets.softStart(nowMillis = 1_000L)
        var state = LockProfileEngine.resetState(profile.id, nowMillis = 1_000L, zoneId = utc)

        // Stage 0: 15 min x1
        assertEquals(15, LockProfileEngine.currentStage(profile, state)?.intervalMinutes)
        assertFalse(LockProfileEngine.shouldTriggerChallenge(profile, state.copy(accumulatedUsageMillis = 14 * 60_000L)))
        assertTrue(LockProfileEngine.shouldTriggerChallenge(profile, state.copy(accumulatedUsageMillis = 15 * 60_000L)))

        state = LockProfileEngine.onChallengeCompleted(profile, state.copy(pendingGameType = ChallengeType.MEMORY), 2_000L, utc)
        assertEquals(1, state.currentStageIndex)
        assertEquals(0, state.currentRepeatIndex)
        assertEquals(0L, state.accumulatedUsageMillis)
        assertNull(state.pendingGameType)
        assertFalse(state.isHardLocked)

        // Stage 1: 10 min x1
        assertEquals(10, LockProfileEngine.currentStage(profile, state)?.intervalMinutes)
        state = LockProfileEngine.onChallengeCompleted(profile, state, 3_000L, utc)
        assertEquals(2, state.currentStageIndex)
        assertEquals(0, state.currentRepeatIndex)

        // Stage 2: 3 min x5
        repeat(4) { expectedRepeat ->
            assertEquals(expectedRepeat, state.currentRepeatIndex)
            assertFalse(state.isHardLocked)
            state = LockProfileEngine.onChallengeCompleted(profile, state, 4_000L + expectedRepeat, utc)
        }
        assertEquals(4, state.currentRepeatIndex)
        assertFalse(state.isHardLocked)

        // 5th completion triggers hard lock
        state = LockProfileEngine.onChallengeCompleted(profile, state, 10_000L, utc)
        assertTrue(state.isHardLocked)
        assertNull(LockProfileEngine.currentStage(profile, state))

        // Parent unlock resets strictly to zero
        val reset = LockProfileEngine.onParentUnlocked(profile, 20_000L, utc)
        assertEquals(0, reset.currentStageIndex)
        assertEquals(0, reset.currentRepeatIndex)
        assertEquals(0L, reset.accumulatedUsageMillis)
        assertNull(reset.pendingGameType)
        assertFalse(reset.isHardLocked)
    }

    @Test
    fun `simple infinite stage never hard locks`() {
        val profile = ProfilePresets.createDefaultProfile(nowMillis = 1_000L)
        var state = LockProfileEngine.resetState(profile.id, nowMillis = 1_000L, zoneId = utc)

        repeat(20) { i ->
            state = LockProfileEngine.onChallengeCompleted(profile, state, 2_000L + i, utc)
            assertFalse(state.isHardLocked)
            assertEquals(0, state.currentStageIndex)
            assertEquals(0, state.currentRepeatIndex)
        }
        assertNull(LockProfileEngine.calculateTotalDurationMinutes(profile))
    }

    @Test
    fun `calculateTotalDurationMinutes sums interval times repeats`() {
        val profile = ProfilePresets.softStart(nowMillis = 1_000L)
        // 15*1 + 10*1 + 3*5 = 40
        assertEquals(40, LockProfileEngine.calculateTotalDurationMinutes(profile))
    }

    @Test
    fun `daily reset policy resets on next effective day`() {
        val profile = ProfilePresets.softStart().copy(resetPolicy = ResetPolicy.Daily(resetHour = 4))
        val day1Evening = LocalDateTime.of(2026, 12, 23, 23, 0).atZone(utc).toInstant().toEpochMilli()
        val day2Early = LocalDateTime.of(2026, 12, 24, 3, 0).atZone(utc).toInstant().toEpochMilli()
        val day2AfterReset = LocalDateTime.of(2026, 12, 24, 4, 1).atZone(utc).toInstant().toEpochMilli()

        val initial = LockProfileEngine.resetState(profile.id, day1Evening, utc, resetHour = 4)
            .copy(currentStageIndex = 2, isHardLocked = true)

        val stillLocked = LockProfileEngine.evaluateReset(profile, initial, day2Early, utc)
        assertTrue(stillLocked.isHardLocked)
        assertEquals(2, stillLocked.currentStageIndex)

        val reset = LockProfileEngine.evaluateReset(profile, initial, day2AfterReset, utc)
        assertFalse(reset.isHardLocked)
        assertEquals(0, reset.currentStageIndex)
    }

    @Test
    fun `cooldown reset policy resets after breakMinutes`() {
        val profile = ProfilePresets.softStart().copy(resetPolicy = ResetPolicy.Cooldown(breakMinutes = 30))
        val state = ActiveLockState(
            profileId = profile.id,
            currentStageIndex = 1,
            accumulatedUsageMillis = 120_000L,
            lastUpdatedMillis = 1_000_000L
        )

        val beforeBreak = LockProfileEngine.evaluateReset(profile, state, 1_000_000L + 29 * 60_000L, utc)
        assertEquals(1, beforeBreak.currentStageIndex)

        val afterBreak = LockProfileEngine.evaluateReset(profile, state, 1_000_000L + 30 * 60_000L, utc)
        assertEquals(0, afterBreak.currentStageIndex)
        assertEquals(0L, afterBreak.accumulatedUsageMillis)
    }

    @Test
    fun `manual reset policy never auto resets`() {
        val profile = ProfilePresets.softStart().copy(resetPolicy = ResetPolicy.Manual)
        val state = ActiveLockState(
            profileId = profile.id,
            currentStageIndex = 2,
            isHardLocked = true,
            lastUpdatedMillis = 1_000L
        )
        val evaluated = LockProfileEngine.evaluateReset(profile, state, 999_999_999_999L, utc)
        assertTrue(evaluated.isHardLocked)
        assertEquals(2, evaluated.currentStageIndex)
    }
}
