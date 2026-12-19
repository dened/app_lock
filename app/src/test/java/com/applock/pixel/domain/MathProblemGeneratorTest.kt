package com.applock.pixel.domain

import com.applock.pixel.data.MathChallengeSettings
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

    @Test
    fun `default settings generate only ADDITION problems`() {
        val settings = MathChallengeSettings()
        val random = Random(11)
        repeat(100) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            assertEquals(MathProblemType.ADDITION, problem.type)
            assertValidProblem(problem, maxAddend = 7, addendCount = 2)
        }
    }

    @Test
    fun `addition respects per-slot number options and addend count`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.ADDITION),
            additionAddendCount = 3,
            additionAddendOptions = listOf(
                setOf(1),
                setOf(2, 3, 4),
                setOf(5, 6),
                setOf(1..7).flatten().toSet(),
                setOf(1..7).flatten().toSet()
            )
        )
        val random = Random(22)
        repeat(100) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            assertEquals(MathProblemType.ADDITION, problem.type)
            val parts = problem.expressionText.substringBefore("=").split("+").map { it.trim().toInt() }
            assertEquals(3, parts.size)
            assertEquals(1, parts[0])
            assertTrue(parts[1] in setOf(2, 3, 4))
            assertTrue(parts[2] in setOf(5, 6))
            assertEquals(parts.sum(), problem.correctAnswer)
        }
    }

    @Test
    fun `addition with identical single-element slots does not violate constraint`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.ADDITION),
            additionAddendCount = 2,
            additionAddendOptions = listOf(
                setOf(2),
                setOf(2),
                (1..7).toSet(),
                (1..7).toSet(),
                (1..7).toSet()
            )
        )
        val problem = MathProblemGenerator.generate(settings = settings, random = Random(33))
        assertEquals(MathProblemType.ADDITION, problem.type)
        assertEquals("2 + 2 = ?", problem.expressionText)
        assertEquals(4, problem.correctAnswer)
    }

    @Test
    fun `doubling respects max number and addend count`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.DOUBLING),
            doublingMaxNumber = 6,
            doublingAddendCount = 3
        )
        val random = Random(44)
        repeat(100) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            assertEquals(MathProblemType.DOUBLING, problem.type)
            val parts = problem.expressionText.substringBefore("=").split("+").map { it.trim().toInt() }
            assertEquals(3, parts.size)
            assertTrue(parts.all { it == parts[0] && it in 1..6 })
            assertEquals(parts.sum(), problem.correctAnswer)
        }
    }

    @Test
    fun `missing addend respects per-slot options, addend count, and question mark positions`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.MISSING_ADDEND),
            missingAddendCount = 3,
            missingAddendOptions = listOf(
                setOf(1, 2),
                setOf(3, 4),
                setOf(5),
                (1..7).toSet(),
                (1..7).toSet()
            ),
            missingAddendPositions = setOf(1) // only second addend hidden
        )
        val random = Random(55)
        repeat(100) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            assertEquals(MathProblemType.MISSING_ADDEND, problem.type)
            val (lhs, rhs) = problem.expressionText.split("=").map { it.trim() }
            val parts = lhs.split("+").map { it.trim() }
            assertEquals(3, parts.size)
            assertEquals("?", parts[1])
            assertTrue(parts[0].toInt() in setOf(1, 2))
            assertTrue(problem.correctAnswer in setOf(3, 4))
            assertEquals(5, parts[2].toInt())
            assertEquals(rhs.toInt(), parts[0].toInt() + problem.correctAnswer + parts[2].toInt())
        }
    }

    @Test
    fun `two enabled types only produce problems of those types`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING),
            additionAddendCount = 2,
            doublingAddendCount = 2,
            doublingMaxNumber = 7
        )
        val random = Random(77)
        val seenTypes = mutableSetOf<MathProblemType>()
        repeat(200) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            seenTypes.add(problem.type)
            assertTrue(problem.type in setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING))
            assertNotEquals(MathProblemType.MISSING_ADDEND, problem.type)
        }
        assertEquals(setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING), seenTypes)
    }

    @Test
    fun `generateAdaptive respects enabledTypes and previousFactKey`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.DOUBLING, MathProblemType.MISSING_ADDEND),
            doublingMaxNumber = 5,
            doublingAddendCount = 2,
            missingAddendCount = 2,
            missingAddendOptions = List(MathChallengeSettings.MAX_ADDENDS) { (1..5).toSet() },
            missingAddendPositions = setOf(0, 1)
        )
        val random = Random(88)
        var previousKey: String? = null
        repeat(40) {
            val problem = MathProblemGenerator.generateAdaptive(
                settings = settings,
                progress = emptyMap(),
                previousFactKey = previousKey,
                random = random
            )
            assertTrue(problem.type in settings.enabledTypes)
            assertNotEquals(MathProblemType.ADDITION, problem.type)
            if (previousKey != null) {
                assertNotEquals(previousKey, problem.progressKey)
            }
            previousKey = problem.progressKey
        }
    }

    @Test
    fun `missing addend with multiple allowed positions only hides those positions`() {
        val settings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.MISSING_ADDEND),
            missingAddendCount = 3,
            missingAddendOptions = List(MathChallengeSettings.MAX_ADDENDS) { (1..6).toSet() },
            missingAddendPositions = setOf(0, 2) // never index 1
        )
        val random = Random(66)
        val hiddenIndices = mutableSetOf<Int>()
        repeat(150) {
            val problem = MathProblemGenerator.generate(settings = settings, random = random)
            assertEquals(MathProblemType.MISSING_ADDEND, problem.type)
            val (lhs, rhs) = problem.expressionText.split("=").map { it.trim() }
            val parts = lhs.split("+").map { it.trim() }
            assertEquals(3, parts.size)
            val hiddenIndex = parts.indexOf("?")
            assertTrue("Expected hidden index in {0, 2}, got $hiddenIndex", hiddenIndex in setOf(0, 2))
            assertNotEquals(1, hiddenIndex)
            hiddenIndices.add(hiddenIndex)
            val knownSum = parts.filter { it != "?" }.sumOf { it.toInt() }
            assertEquals(rhs.toInt(), knownSum + problem.correctAnswer)
        }
        assertEquals(setOf(0, 2), hiddenIndices)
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
                assertEquals(addendCount, parts.size)
                assertTrue(parts.all { it == parts[0] && it in 1..maxAddend })
                assertEquals(parts.sum(), problem.correctAnswer)
            }
            MathProblemType.MISSING_ADDEND -> {
                val (lhs, rhs) = problem.expressionText.split("=").map { it.trim() }
                val total = rhs.toInt()
                val parts = lhs.split("+").map { it.trim() }
                assertEquals(addendCount, parts.size)
                assertEquals(1, parts.count { it == "?" })
                val known = parts.filter { it != "?" }.map { it.toInt() }
                assertTrue(known.all { it in 1..maxAddend })
                assertTrue(problem.correctAnswer in 1..maxAddend)
                assertEquals(total, known.sum() + problem.correctAnswer)
            }
        }
    }
}
