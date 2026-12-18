package com.applock.pixel.domain

import com.applock.pixel.data.MathFactProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathProblemGeneratorTest {

    @Test
    fun `generated problems produce valid expressions and answers within bounds`() {
        val random = Random(42)
        repeat(150) {
            val problem = MathProblemGenerator.generate(
                maxAddend = 7,
                addendCount = 2,
                random = random
            )
            assertValidProblem(problem, maxAddend = 7, addendCount = 2)
        }
    }

    @Test
    fun `custom addend count and max addend are respected`() {
        val random = Random(123)
        repeat(150) {
            val problem = MathProblemGenerator.generate(
                maxAddend = 15,
                addendCount = 3,
                random = random
            )
            assertValidProblem(problem, maxAddend = 15, addendCount = 3)
        }
    }

    @Test
    fun `generateAdaptive never repeats previousFactKey when alternatives exist`() {
        val random = Random(7)
        var previousKey: String? = null
        repeat(30) {
            val problem = MathProblemGenerator.generateAdaptive(
                maxAddend = 7,
                addendCount = 2,
                progress = emptyMap(),
                previousFactKey = previousKey,
                random = random
            )
            assertValidProblem(problem, maxAddend = 7, addendCount = 2)
            if (previousKey != null) {
                assertNotEquals(previousKey, problem.progressKey)
            }
            previousKey = problem.progressKey
        }
    }

    @Test
    fun `generateAdaptive prioritizes overdue and error-prone facts over mastered ones`() {
        val now = System.currentTimeMillis()
        // Mark all small facts as mastered except one overdue/error-prone fact
        val progress = mutableMapOf<String, MathFactProgress>()
        for (a in 1..3) {
            for (b in a..3) {
                val key = if (a == b) {
                    "${MathProblemType.DOUBLING.name}:$a+$b"
                } else {
                    "${MathProblemType.ADDITION.name}:$a+$b"
                }
                progress[key] = MathFactProgress(
                    attempts = 10,
                    errors = 0,
                    correctFirstTry = 10,
                    successStreak = 5,
                    lastSolvedAt = now - 60_000L,
                    nextReviewAt = now + 86_400_000L
                )
            }
        }
        val targetKey = "${MathProblemType.ADDITION.name}:1+2"
        progress[targetKey] = MathFactProgress(
            attempts = 4,
            errors = 3,
            correctFirstTry = 1,
            successStreak = 0,
            lastSolvedAt = now - 72_000_000L,
            nextReviewAt = now - 3_600_000L
        )

        val random = Random(99)
        var targetPicked = 0
        repeat(20) {
            val problem = MathProblemGenerator.generateAdaptive(
                maxAddend = 3,
                addendCount = 2,
                progress = progress,
                random = random
            )
            if (problem.progressKey == targetKey) {
                targetPicked++
            }
        }
        assertTrue("Expected overdue/error fact to be picked frequently, got $targetPicked/20", targetPicked >= 3)
    }

    private fun assertValidProblem(
        problem: MathProblem,
        maxAddend: Int,
        addendCount: Int
    ) {
        assertTrue(problem.correctAnswer >= 1)
        when (problem.type) {
            MathProblemType.ADDITION -> {
                assertTrue(problem.expressionText.endsWith("= ?"))
                val parts = problem.expressionText.substringBefore("=").split("+").map { it.trim().toInt() }
                assertEquals(addendCount, parts.size)
                assertTrue(parts.all { it in 1..maxAddend })
                assertEquals(parts.sum(), problem.correctAnswer)
            }
            MathProblemType.DOUBLING -> {
                assertTrue(problem.expressionText.endsWith("= ?"))
                val parts = problem.expressionText.substringBefore("=").split("+").map { it.trim().toInt() }
                assertEquals(2, parts.size)
                assertEquals(parts[0], parts[1])
                assertTrue(parts[0] in 1..maxAddend)
                assertEquals(parts.sum(), problem.correctAnswer)
            }
            MathProblemType.MISSING_ADDEND -> {
                val (lhs, rhs) = problem.expressionText.split("=").map { it.trim() }
                val total = rhs.toInt()
                val parts = lhs.split("+").map { it.trim() }
                assertEquals(2, parts.size)
                assertTrue("?" in parts)
                val known = parts.first { it != "?" }.toInt()
                assertTrue(known in 1..maxAddend)
                assertTrue(problem.correctAnswer in 1..maxAddend)
                assertEquals(total, known + problem.correctAnswer)
            }
        }
    }
}
