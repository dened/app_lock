package com.applock.pixel.data.db

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathSessionProblemRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeSessionEntityTest {

    @Test
    fun `roundtrips memory flips and ideal flips`() {
        val record = ChallengeSessionRecord(
            id = 1L,
            packageName = "com.example.app",
            appLabel = "Example",
            challengeType = ChallengeType.MEMORY,
            startedAt = 1000L,
            completedAt = 5000L,
            memoryFlipsCount = 18,
            memoryIdealFlips = 16
        )

        val entity = ChallengeSessionEntity.fromRecord(record)
        assertNull(entity.mathProblemsJson)
        assertEquals(record, entity.toRecord())
    }

    @Test
    fun `roundtrips math problems through JSON`() {
        val problems = listOf(
            MathSessionProblemRecord("3 + 4 = ?", 7, solvedFirstTry = true, errorsCount = 0),
            MathSessionProblemRecord("? + 2 = 6", 4, solvedFirstTry = false, errorsCount = 1)
        )
        val record = ChallengeSessionRecord(
            id = 2L,
            packageName = "com.example.app",
            appLabel = "Example",
            challengeType = ChallengeType.MATH,
            startedAt = 2000L,
            completedAt = 9000L,
            mathSolvedCount = 2,
            mathErrorsCount = 1,
            mathProblems = problems
        )

        val entity = ChallengeSessionEntity.fromRecord(record)
        val decoded = entity.toRecord()
        assertEquals(record, decoded)
        assertEquals("3 + 4 = 7", decoded.mathProblems[0].formattedWithAnswer)
        assertEquals("4 + 2 = 6", decoded.mathProblems[1].formattedWithAnswer)
    }

    @Test
    fun `toRecord safely handles null or malformed mathProblemsJson`() {
        val baseEntity = ChallengeSessionEntity(
            id = 3L,
            packageName = "com.example.app",
            appLabel = "Example",
            challengeType = ChallengeType.MATH.name,
            startedAt = 1000L,
            completedAt = 2000L,
            mathProblemsJson = "{not valid json"
        )

        assertTrue(baseEntity.toRecord().mathProblems.isEmpty())
        assertTrue(baseEntity.copy(mathProblemsJson = null).toRecord().mathProblems.isEmpty())
    }

    @Test
    fun `roundtrips v3 session fields`() {
        val record = ChallengeSessionRecord(
            id = 4L,
            packageName = "com.example.app",
            appLabel = "Example",
            challengeType = ChallengeType.WHAT_CHANGED,
            startedAt = 1000L,
            completedAt = 4000L,
            isUnlocked = false,
            abandonedCount = 2,
            tasksCount = 5,
            difficultySnapshotJson = """{"level":2}"""
        )

        val entity = ChallengeSessionEntity.fromRecord(record)
        assertEquals(record, entity.toRecord())
    }
}
