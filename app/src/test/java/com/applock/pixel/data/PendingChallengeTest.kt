package com.applock.pixel.data

import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.MemoryCard
import com.applock.pixel.domain.MemoryGameState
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

    @Test
    fun `roundtrips memory board and session fields through JSON`() {
        val game = MemoryGameState(
            cards = listOf(
                MemoryCard(id = 0, emoji = "🐶", isFaceUp = true),
                MemoryCard(id = 1, emoji = "🐶", isMatched = true),
                MemoryCard(id = 2, emoji = "🐱", isMatched = true),
                MemoryCard(id = 3, emoji = "🎁", isGift = true)
            ),
            columns = 2,
            rows = 2,
            firstSelectedIndex = 0,
            matchedPairs = 1,
            totalPairs = 2,
            hasGift = true,
            flipsCount = 5
        )
        val pending = PendingChallenge(
            packageName = "com.google.android.apps.bard",
            challengeType = ChallengeType.MEMORY,
            sessionStartedAt = 1_700_000_000_000L,
            memoryGame = game
        )

        val encoded = json.encodeToString(pending)
        val decoded = json.decodeFromString<PendingChallenge>(encoded)

        assertEquals(pending, decoded)
        assertEquals(game, decoded.matchingMemoryState(columns = 2, rows = 2))
        assertEquals(5, decoded.memoryGame?.flipsCount)
    }

    @Test
    fun `matchingMemoryState rejects missing board and changed grid settings`() {
        val game = MemoryGameState(
            cards = List(6) { index -> MemoryCard(id = index, emoji = "🐶") },
            columns = 2,
            rows = 3
        )
        val pending = PendingChallenge(
            packageName = "example",
            challengeType = ChallengeType.MEMORY,
            memoryGame = game
        )

        assertEquals(game, pending.matchingMemoryState(columns = 2, rows = 3))
        assertNull(pending.matchingMemoryState(columns = 3, rows = 2))
        assertNull(pending.matchingMemoryState(columns = 2, rows = 4))
        assertNull(pending.copy(challengeType = ChallengeType.MATH).matchingMemoryState(2, 3))
        assertNull(pending.copy(memoryGame = null).matchingMemoryState(2, 3))
        assertNull(pending.copy(memoryGame = game.copy(cards = game.cards.dropLast(1))).matchingMemoryState(2, 3))
    }

    @Test
    fun `roundtrips math session counters and problems together with pending problem`() {
        val problem = MathProblem(
            expressionText = "3 + 4 = ?",
            correctAnswer = 7,
            type = MathProblemType.ADDITION,
            factKey = "3+4"
        )
        val solvedProblems = listOf(
            MathSessionProblemRecord(
                expressionText = "2 + 2 = ?",
                correctAnswer = 4,
                solvedFirstTry = true,
                errorsCount = 0
            ),
            MathSessionProblemRecord(
                expressionText = "5 + ? = 8",
                correctAnswer = 3,
                solvedFirstTry = false,
                errorsCount = 2
            )
        )
        val pending = PendingChallenge(
            packageName = "example",
            challengeType = ChallengeType.MATH,
            mathProblem = problem,
            mathSolvedCount = 2,
            mathSettings = MathChallengeSettings(requiredCount = 4),
            sessionStartedAt = 1_700_000_000_000L,
            mathSessionSolvedCount = 2,
            mathSessionErrorsCount = 2,
            mathSessionProblems = solvedProblems
        )

        val decoded = json.decodeFromString<PendingChallenge>(json.encodeToString(pending))

        assertEquals(pending, decoded)
        assertEquals(problem to 2, decoded.matchingMathState(MathChallengeSettings(requiredCount = 4)))
        assertEquals(solvedProblems, decoded.mathSessionProblems)
        assertEquals("5 + 3 = 8", decoded.mathSessionProblems[1].formattedWithAnswer)
    }

    @Test
    fun `roundtrips generic statePayloadJson`() {
        val payload = """{"round":3,"score":2}"""
        val pending = PendingChallenge(
            packageName = "example",
            challengeType = ChallengeType.WHAT_CHANGED,
            statePayloadJson = payload
        )

        val decoded = json.decodeFromString<PendingChallenge>(json.encodeToString(pending))
        assertEquals(pending, decoded)
        assertEquals(payload, decoded.statePayloadJson)
    }
}
