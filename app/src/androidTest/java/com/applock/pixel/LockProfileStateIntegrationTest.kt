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
import com.applock.pixel.domain.profile.ResetPolicy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class LockProfileStateIntegrationTest {

    private lateinit var database: AppLockDatabase
    private var fakeNowMillis: Long = 0L
    private val utc: ZoneId = ZoneId.of("UTC")

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppLockDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeNowMillis = LocalDateTime.of(2026, 12, 23, 12, 0).atZone(utc).toInstant().toEpochMilli()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun createRepository(): LockProfileRepository = LockProfileRepository(
        dao = database.lockProfileDao(),
        clock = { fakeNowMillis },
        zoneIdProvider = { utc },
        random = Random(123)
    )

    @Test
    fun createsDefaultProfileOnEmptyDatabase() = runTest {
        val repo = createRepository()
        val (profile, state) = repo.getActiveProfileAndState()

        assertTrue(profile.isActive)
        assertEquals(ProfileMode.SIMPLE, profile.mode)
        assertEquals(1, profile.stages.size)
        assertEquals(LockStage.INFINITE_REPEAT, profile.stages.first().repeatCount)
        assertEquals(profile.id, state.profileId)
        assertEquals(0, state.currentStageIndex)
        assertFalse(state.isHardLocked)
    }

    @Test
    fun savesMultiStageWeightedProfileAndPersistsAcrossScenarioToHardLockAndReset() = runTest {
        val repo = createRepository()
        val profile = LockProfile(
            id = "custom_scenario",
            name = "Тестовый сценарий",
            mode = ProfileMode.SCENARIO,
            stages = listOf(
                LockStage(
                    id = "s0",
                    orderIndex = 0,
                    intervalMinutes = 15,
                    repeatCount = 1,
                    gameSelector = GameSelector.Fixed(ChallengeType.MEMORY)
                ),
                LockStage(
                    id = "s1",
                    orderIndex = 1,
                    intervalMinutes = 10,
                    repeatCount = 2,
                    gameSelector = GameSelector.Weighted(
                        mapOf(ChallengeType.MEMORY to 70, ChallengeType.MATH to 30)
                    )
                )
            ),
            resetPolicy = ResetPolicy.Daily(resetHour = 0)
        )

        repo.saveProfile(profile, activate = true)
        val loaded = repo.activeProfileFlow.first()
        assertNotNull(loaded)
        assertEquals("custom_scenario", loaded?.id)
        assertEquals(2, loaded?.stages?.size)
        assertTrue(loaded?.stages?.get(1)?.gameSelector is GameSelector.Weighted)

        // Stage 0 usage persisted and pending game locked
        repo.persistAccumulatedUsage(15 * 60_000L)
        val firstPick = repo.getOrPickPendingGameType()
        assertEquals(ChallengeType.MEMORY, firstPick)
        // Re-requesting returns the exact same pending game (no re-roll)
        assertEquals(ChallengeType.MEMORY, repo.getOrPickPendingGameType())

        // Complete stage 0 -> moves to stage 1, repeat 0
        val afterStage0 = repo.completeActiveChallenge()
        assertEquals(1, afterStage0.currentStageIndex)
        assertEquals(0, afterStage0.currentRepeatIndex)
        assertEquals(0L, afterStage0.accumulatedUsageMillis)
        assertNull(afterStage0.pendingGameType)
        assertFalse(afterStage0.isHardLocked)

        // Stage 1 repeat 0
        val stage1Pick1 = repo.getOrPickPendingGameType()
        assertEquals(stage1Pick1, repo.getOrPickPendingGameType())
        val afterStage1Rep0 = repo.completeActiveChallenge()
        assertEquals(1, afterStage1Rep0.currentStageIndex)
        assertEquals(1, afterStage1Rep0.currentRepeatIndex)
        assertFalse(afterStage1Rep0.isHardLocked)

        // Stage 1 repeat 1 -> triggers hard lock
        val afterStage1Rep1 = repo.completeActiveChallenge()
        assertTrue(afterStage1Rep1.isHardLocked)

        // Parent unlock resets strictly to zero
        val afterParentUnlock = repo.resetActiveLockState()
        assertFalse(afterParentUnlock.isHardLocked)
        assertEquals(0, afterParentUnlock.currentStageIndex)
        assertEquals(0, afterParentUnlock.currentRepeatIndex)
        assertEquals(0L, afterParentUnlock.accumulatedUsageMillis)
        assertNull(afterParentUnlock.pendingGameType)
    }

    @Test
    fun switchingActiveProfileAtomicallyResetsState() = runTest {
        val repo = createRepository()
        val p1 = LockProfile(
            id = "p1",
            name = "Первый",
            mode = ProfileMode.SCENARIO,
            stages = listOf(
                LockStage("p1_0", 0, 5, 1, GameSelector.Fixed(ChallengeType.MATH)),
                LockStage("p1_1", 1, 5, 1, GameSelector.Fixed(ChallengeType.MEMORY))
            )
        )
        val p2 = LockProfile(
            id = "p2",
            name = "Второй",
            mode = ProfileMode.SIMPLE,
            stages = listOf(
                LockStage("p2_0", 0, 20, LockStage.INFINITE_REPEAT, GameSelector.Fixed(ChallengeType.MATH))
            )
        )
        repo.saveProfile(p1, activate = true)
        repo.saveProfile(p2, activate = false)

        repo.persistAccumulatedUsage(120_000L)
        repo.completeActiveChallenge() // stage 1

        assertTrue(repo.setActiveProfile("p2"))
        val (active, state) = repo.getActiveProfileAndState()
        assertEquals("p2", active.id)
        assertEquals("p2", state.profileId)
        assertEquals(0, state.currentStageIndex)
        assertEquals(0L, state.accumulatedUsageMillis)
        assertFalse(state.isHardLocked)
    }

    @Test
    fun cooldownResetPolicyResetsStoredStateAfterBreak() = runTest {
        val repo = createRepository()
        val profile = LockProfile(
            id = "cooldown_profile",
            name = "Перерыв",
            mode = ProfileMode.SCENARIO,
            stages = listOf(
                LockStage("c0", 0, 5, 1, GameSelector.Fixed(ChallengeType.MATH)),
                LockStage("c1", 1, 5, 1, GameSelector.Fixed(ChallengeType.MEMORY))
            ),
            resetPolicy = ResetPolicy.Cooldown(breakMinutes = 30)
        )
        repo.saveProfile(profile, activate = true)
        repo.completeActiveChallenge()
        repo.persistAccumulatedUsage(60_000L)

        // Advance 29 minutes: still on stage 1
        fakeNowMillis += 29 * 60_000L
        val beforeReset = repo.getActiveProfileAndState(applyReset = true).second
        assertEquals(1, beforeReset.currentStageIndex)
        assertEquals(60_000L, beforeReset.accumulatedUsageMillis)

        // Advance 1 more minute (30 total): resets to stage 0
        fakeNowMillis += 1 * 60_000L
        val afterReset = repo.getActiveProfileAndState(applyReset = true).second
        assertEquals(0, afterReset.currentStageIndex)
        assertEquals(0L, afterReset.accumulatedUsageMillis)
    }
}
