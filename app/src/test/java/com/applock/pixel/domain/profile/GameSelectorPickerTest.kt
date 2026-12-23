package com.applock.pixel.domain.profile

import com.applock.pixel.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class GameSelectorPickerTest {

    @Test
    fun `fixed returns exact playable type and falls back if unavailable`() {
        assertEquals(
            ChallengeType.MEMORY,
            GameSelectorPicker.pick(
                selector = GameSelector.Fixed(ChallengeType.MEMORY),
                playableTypes = listOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
        assertEquals(
            ChallengeType.MATH,
            GameSelectorPicker.pick(
                selector = GameSelector.Fixed(ChallengeType.WHAT_CHANGED),
                playableTypes = listOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
    }

    @Test
    fun `weighted respects weights deterministically`() {
        val selector = GameSelector.Weighted(
            mapOf(
                ChallengeType.MEMORY to 70,
                ChallengeType.MATH to 30
            )
        )
        val playable = listOf(ChallengeType.MATH, ChallengeType.MEMORY)
        var memoryCount = 0
        val random = Random(42)
        val totalRuns = 1000
        repeat(totalRuns) {
            if (GameSelectorPicker.pick(selector, playable, random) == ChallengeType.MEMORY) {
                memoryCount++
            }
        }
        // Expect roughly 700 out of 1000
        assert(memoryCount in 620..780) { "Expected ~700 memory picks, got $memoryCount" }
    }

    @Test
    fun `weighted with zero total falls back safely`() {
        assertEquals(
            ChallengeType.MATH,
            GameSelectorPicker.pick(
                selector = GameSelector.Weighted(
                    mapOf(ChallengeType.MATH to 0, ChallengeType.MEMORY to 0)
                ),
                playableTypes = listOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
    }

    @Test
    fun `normalizeToPercent always sums to 100`() {
        val playable = listOf(ChallengeType.MATH, ChallengeType.MEMORY)
        val updated = GameSelectorPicker.normalizeToPercent(
            rawWeights = mapOf(ChallengeType.MATH to 50, ChallengeType.MEMORY to 50),
            changedType = ChallengeType.MEMORY,
            newPercent = 70,
            playableTypes = playable
        )
        assertEquals(70, updated[ChallengeType.MEMORY])
        assertEquals(30, updated[ChallengeType.MATH])
        assertEquals(100, updated.values.sum())
    }
}
