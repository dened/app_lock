package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.FinalAction
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteProfileMapperTest {

    @Test
    fun roundTripPreservesStagesSelectorsAndResetPolicies() {
        val original = LockProfile(
            id = "prof_1",
            name = "Планшет вечер",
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
                    intervalMinutes = 5,
                    repeatCount = LockStage.INFINITE_REPEAT,
                    gameSelector = GameSelector.Weighted(
                        mapOf(
                            ChallengeType.MATH to 70,
                            ChallengeType.WHAT_SOUNDED to 30
                        )
                    )
                )
            ),
            finalAction = FinalAction.PARENT_LOCK,
            resetPolicy = ResetPolicy.Cooldown(breakMinutes = 20),
            isActive = true,
            createdAtMillis = 1000L,
            updatedAtMillis = 2000L
        )

        val map = RemoteProfileMapper.toMap(original)
        val restored = RemoteProfileMapper.fromMap(
            data = map,
            fallbackId = "fallback",
            activeProfileId = "prof_1"
        )

        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun fromMapSetsIsActiveBasedOnActiveProfileId() {
        val profile = LockProfile(
            id = "prof_2",
            name = "Будни",
            mode = ProfileMode.SIMPLE,
            stages = listOf(
                LockStage(
                    id = "s0",
                    orderIndex = 0,
                    intervalMinutes = 10,
                    repeatCount = 2,
                    gameSelector = GameSelector.Fixed(ChallengeType.MATH)
                )
            ),
            resetPolicy = ResetPolicy.Daily(resetHour = 6),
            isActive = true
        )

        val map = RemoteProfileMapper.toMap(profile)
        val inactiveRestored = RemoteProfileMapper.fromMap(
            data = map,
            fallbackId = "prof_2",
            activeProfileId = "other_profile"
        )
        val activeRestored = RemoteProfileMapper.fromMap(
            data = map,
            fallbackId = "prof_2",
            activeProfileId = "prof_2"
        )

        assertFalse(inactiveRestored!!.isActive)
        assertTrue(activeRestored!!.isActive)
        assertEquals(ResetPolicy.Daily(resetHour = 6), activeRestored.resetPolicy)
    }

    @Test
    fun fromMapClampsInvalidValuesAndHandlesManualReset() {
        val raw = mapOf(
            "name" to "  ",
            "mode" to "SCENARIO",
            "resetPolicy" to mapOf("type" to "manual"),
            "stages" to listOf(
                mapOf(
                    "intervalMinutes" to 999,
                    "repeatCount" to 0,
                    "gameSelector" to mapOf(
                        "type" to "weighted",
                        "weights" to emptyMap<String, Int>()
                    )
                )
            )
        )

        val restored = RemoteProfileMapper.fromMap(
            data = raw,
            fallbackId = "doc_id",
            activeProfileId = null
        )!!

        assertEquals("doc_id", restored.id)
        assertEquals("Профиль", restored.name)
        assertEquals(ResetPolicy.Manual, restored.resetPolicy)
        assertEquals(1, restored.stages.size)
        assertEquals(LockStage.MAX_INTERVAL_MINUTES, restored.stages[0].intervalMinutes)
        assertEquals(LockStage.INFINITE_REPEAT, restored.stages[0].repeatCount)
        assertEquals(GameSelector.Fixed(ChallengeType.MATH), restored.stages[0].gameSelector)
    }
}
