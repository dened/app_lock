package com.applock.pixel.data

import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MathProblemType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingChallengeTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `resolveChallengeType preserves existing MATH mode when both modes are allowed`() {
        val existing = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MATH
        )
        val (resolved, changed) = PendingChallengeResolver.resolveChallengeType(
            existing = existing,
            allowedTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY),
            picker = { ChallengeType.MEMORY }
        )

        assertEquals(ChallengeType.MATH, resolved)
        assertFalse(changed)
    }

    @Test
    fun `resolveChallengeType picks new mode when existing is null or disallowed`() {
        val (resolvedNew, changedNew) = PendingChallengeResolver.resolveChallengeType(
            existing = null,
            allowedTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY),
            picker = { ChallengeType.MATH }
        )
        assertEquals(ChallengeType.MATH, resolvedNew)
        assertTrue(changedNew)

        val disallowed = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MATH
        )
        val (resolvedReplaced, changedReplaced) = PendingChallengeResolver.resolveChallengeType(
            existing = disallowed,
            allowedTypes = setOf(ChallengeType.MEMORY),
            picker = { ChallengeType.MEMORY }
        )
        assertEquals(ChallengeType.MEMORY, resolvedReplaced)
        assertTrue(changedReplaced)
    }

    @Test
    fun `matchingMathState returns saved problem only when settings match`() {
        val problem = MathProblem(
            expressionText = "3 + 4 = ?",
            correctAnswer = 7,
            type = MathProblemType.ADDITION,
            factKey = "3+4"
        )
        val pending = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MATH,
            mathProblem = problem,
            mathSolvedCount = 1,
            mathMaxAddend = 7,
            mathAddendCount = 2
        )

        assertEquals(problem to 1, pending.matchingMathState(maxAddend = 7, addendCount = 2))
        assertNull(pending.matchingMathState(maxAddend = 10, addendCount = 2))
        assertNull(pending.matchingMathState(maxAddend = 7, addendCount = 3))
    }

    @Test
    fun `matchingMathState with MathChallengeSettings invalidates on config change`() {
        val problem = MathProblem(
            expressionText = "1 + 4 = ?",
            correctAnswer = 5,
            type = MathProblemType.ADDITION,
            factKey = "1+4"
        )
        val baseSettings = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.ADDITION),
            additionAddendCount = 2
        )
        val pending = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MATH,
            mathProblem = problem,
            mathSolvedCount = 1,
            mathSettings = baseSettings
        )

        assertEquals(problem to 1, pending.matchingMathState(baseSettings))
        assertNull(pending.matchingMathState(baseSettings.copy(additionAddendCount = 3)))
        assertNull(pending.matchingMathState(baseSettings.copy(enabledTypes = setOf(MathProblemType.DOUBLING))))
        assertNull(pending.matchingMathState(baseSettings.copy(requiredCount = 5)))
        assertNull(pending.matchingMathState(baseSettings.withAdditionSlot(0, setOf(1, 2))))
    }

    @Test
    fun `matchingMathState with MathChallengeSettings returns null when saved mathSettings is null`() {
        val problem = MathProblem(
            expressionText = "3 + 4 = ?",
            correctAnswer = 7,
            type = MathProblemType.ADDITION,
            factKey = "3+4"
        )
        val legacyPending = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MATH,
            mathProblem = problem,
            mathSolvedCount = 1,
            mathMaxAddend = 7,
            mathAddendCount = 2,
            mathSettings = null
        )

        assertNull(legacyPending.matchingMathState(MathChallengeSettings()))
    }

    @Test
    fun `roundtrips pending challenges map with mathSettings through JSON`() {
        val problem = MathProblem(
            expressionText = "2 + ? = 5",
            correctAnswer = 3,
            type = MathProblemType.MISSING_ADDEND,
            factKey = "2+3"
        )
        val settings = MathChallengeSettings(
            requiredCount = 4,
            enabledTypes = setOf(MathProblemType.MISSING_ADDEND),
            missingAddendCount = 3,
            missingAddendPositions = setOf(0, 2)
        )
        val map = mapOf(
            "com.google.android.apps.bard" to PendingChallenge(
                packageName = "com.google.android.apps.bard",
                challengeType = ChallengeType.MATH,
                mathProblem = problem,
                mathSolvedCount = 2,
                mathSettings = settings
            )
        )

        val encoded = json.encodeToString(map)
        val decoded = json.decodeFromString<Map<String, PendingChallenge>>(encoded)

        assertEquals(map, decoded)
    }

    @Test
    fun `roundtrips pending challenges map through JSON`() {
        val problem = MathProblem(
            expressionText = "2 + ? = 5",
            correctAnswer = 3,
            type = MathProblemType.MISSING_ADDEND,
            factKey = "2+3"
        )
        val map = mapOf(
            "com.google.android.apps.bard" to PendingChallenge(
                packageName = "com.google.android.apps.bard",
                challengeType = ChallengeType.MATH,
                mathProblem = problem,
                mathSolvedCount = 2,
                mathMaxAddend = 7,
                mathAddendCount = 2
            )
        )

        val encoded = json.encodeToString(map)
        val decoded = json.decodeFromString<Map<String, PendingChallenge>>(encoded)

        assertEquals(map, decoded)
    }
}
