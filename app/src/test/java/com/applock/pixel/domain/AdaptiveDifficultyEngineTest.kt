package com.applock.pixel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveDifficultyEngineTest {

    private fun outcomes(
        correct: Int,
        wrong: Int,
        startAt: Long = 1000L
    ): List<TaskOutcome> {
        val list = mutableListOf<TaskOutcome>()
        repeat(correct) { i ->
            list.add(TaskOutcome(isCorrect = true, createdAt = startAt + i))
        }
        repeat(wrong) { i ->
            list.add(TaskOutcome(isCorrect = false, createdAt = startAt + correct + i))
        }
        return list
    }

    @Test
    fun `window smaller than 10 keeps current level`() {
        val decision = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 2,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = outcomes(correct = 9, wrong = 0)
        )
        assertEquals(DifficultyAdjustment.KEEP, decision.adjustment)
        assertEquals(2, decision.nextLevel)
        assertFalse(decision.levelChanged)
        assertEquals(9, decision.evaluatedCount)
    }

    @Test
    fun `8 to 10 correct increases level by 1`() {
        for (correct in 8..10) {
            val decision = AdaptiveDifficultyEngine.evaluate(
                currentLevel = 2,
                minLevel = 1,
                maxLevel = 5,
                recentTasks = outcomes(correct = correct, wrong = 10 - correct)
            )
            assertEquals("correct=$correct", DifficultyAdjustment.INCREASE, decision.adjustment)
            assertEquals("correct=$correct", 3, decision.nextLevel)
            assertTrue("correct=$correct", decision.levelChanged)
        }
    }

    @Test
    fun `5 to 7 correct keeps level`() {
        for (correct in 5..7) {
            val decision = AdaptiveDifficultyEngine.evaluate(
                currentLevel = 2,
                minLevel = 1,
                maxLevel = 5,
                recentTasks = outcomes(correct = correct, wrong = 10 - correct)
            )
            assertEquals("correct=$correct", DifficultyAdjustment.KEEP, decision.adjustment)
            assertEquals("correct=$correct", 2, decision.nextLevel)
            assertFalse("correct=$correct", decision.levelChanged)
        }
    }

    @Test
    fun `0 to 4 correct decreases level by 1`() {
        for (correct in 0..4) {
            val decision = AdaptiveDifficultyEngine.evaluate(
                currentLevel = 3,
                minLevel = 1,
                maxLevel = 5,
                recentTasks = outcomes(correct = correct, wrong = 10 - correct)
            )
            assertEquals("correct=$correct", DifficultyAdjustment.DECREASE, decision.adjustment)
            assertEquals("correct=$correct", 2, decision.nextLevel)
            assertTrue("correct=$correct", decision.levelChanged)
        }
    }

    @Test
    fun `respects minLevel and maxLevel bounds`() {
        val atMax = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 5,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = outcomes(correct = 10, wrong = 0)
        )
        assertEquals(5, atMax.nextLevel)
        assertFalse(atMax.levelChanged)

        val atMin = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 1,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = outcomes(correct = 0, wrong = 10)
        )
        assertEquals(1, atMin.nextLevel)
        assertFalse(atMin.levelChanged)
    }

    @Test
    fun `abandoned tasks do not count toward the 10-task completion window`() {
        val tasks = outcomes(correct = 8, wrong = 0, startAt = 100L) +
            listOf(
                TaskOutcome(isCorrect = false, isAbandoned = true, createdAt = 200L),
                TaskOutcome(isCorrect = false, isAbandoned = true, createdAt = 201L)
            )
        val decision = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 2,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = tasks
        )
        assertEquals(8, decision.evaluatedCount)
        assertEquals(DifficultyAdjustment.KEEP, decision.adjustment)
    }

    @Test
    fun `resets window after difficultyChangedAt`() {
        val oldPerfect = outcomes(correct = 10, wrong = 0, startAt = 100L)
        val newTasks = outcomes(correct = 2, wrong = 1, startAt = 5000L)
        val decision = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 3,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = oldPerfect + newTasks,
            difficultyChangedAt = 5000L
        )
        assertEquals(3, decision.evaluatedCount)
        assertEquals(2, decision.correctCount)
        assertEquals(DifficultyAdjustment.KEEP, decision.adjustment)
    }

    @Test
    fun `suggests simplify when abandoned or guess ratio exceeds 30 percent`() {
        val threeOfTen = (1..7).map { TaskOutcome(isCorrect = true, createdAt = it.toLong()) } +
            (8..10).map { TaskOutcome(isCorrect = false, isGuess = true, createdAt = it.toLong()) }
        val notSuggested = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 2,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = threeOfTen
        )
        assertFalse("30% exactly should not suggest simplify", notSuggested.shouldSuggestSimplify)

        val fourOfTen = (1..6).map { TaskOutcome(isCorrect = true, createdAt = it.toLong()) } +
            (7..8).map { TaskOutcome(isCorrect = false, isGuess = true, createdAt = it.toLong()) } +
            (9..10).map { TaskOutcome(isCorrect = false, isAbandoned = true, createdAt = it.toLong()) }
        val suggested = AdaptiveDifficultyEngine.evaluate(
            currentLevel = 2,
            minLevel = 1,
            maxLevel = 5,
            recentTasks = fourOfTen
        )
        assertTrue("40% should suggest simplify", suggested.shouldSuggestSimplify)
        assertEquals(4, suggested.abandonedOrGuessCount)
    }
}
