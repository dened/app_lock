package com.applock.pixel.data

import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MemoryGameState
import kotlinx.serialization.Serializable

/**
 * Persisted state of an active, uncompleted timed-lock challenge for a specific package.
 * Ensures that killing the lock screen or target app does not re-roll the challenge mode or problem.
 */
@Serializable
data class PendingChallenge(
    val packageName: String,
    val challengeType: ChallengeType,
    val mathProblem: MathProblem? = null,
    val mathSolvedCount: Int = 0,
    val mathMaxAddend: Int? = null,
    val mathAddendCount: Int? = null,
    val mathSettings: MathChallengeSettings? = null,
    val sessionStartedAt: Long? = null,
    val mathSessionSolvedCount: Int = 0,
    val mathSessionErrorsCount: Int = 0,
    val mathSessionProblems: List<MathSessionProblemRecord> = emptyList(),
    val memoryGame: MemoryGameState? = null,
    val statePayloadJson: String? = null
) {
    /**
     * Returns the saved math problem and solved count only if they match the current difficulty settings.
     */
    fun matchingMathState(maxAddend: Int, addendCount: Int): Pair<MathProblem, Int>? {
        if (challengeType != ChallengeType.MATH) return null
        val savedProblem = mathProblem ?: return null
        if (mathMaxAddend != maxAddend || mathAddendCount != addendCount) return null
        return savedProblem to mathSolvedCount
    }

    /**
     * Returns the saved math problem and solved count only if they match the current [MathChallengeSettings].
     */
    fun matchingMathState(settings: MathChallengeSettings): Pair<MathProblem, Int>? {
        if (challengeType != ChallengeType.MATH) return null
        val savedProblem = mathProblem ?: return null
        val savedSettings = mathSettings ?: return null
        if (savedSettings.sanitized() != settings.sanitized()) return null
        return savedProblem to mathSolvedCount
    }

    /**
     * Returns the saved memory board only if it belongs to the current grid settings.
     * Boards from an older grid size must never be rendered with mismatched columns/rows.
     */
    fun matchingMemoryState(columns: Int, rows: Int): MemoryGameState? {
        if (challengeType != ChallengeType.MEMORY) return null
        val savedGame = memoryGame ?: return null
        val safeColumns = columns.coerceIn(
            MemoryGameState.MIN_COLUMNS,
            MemoryGameState.MAX_COLUMNS
        )
        val safeRows = rows.coerceIn(MemoryGameState.MIN_ROWS, MemoryGameState.MAX_ROWS)
        if (savedGame.columns != safeColumns || savedGame.rows != safeRows) return null
        if (savedGame.cards.size != safeColumns * safeRows) return null
        return savedGame
    }
}

object PendingChallengeResolver {

    /**
     * Returns the existing pending [ChallengeType] if it is still allowed by [allowedTypes],
     * otherwise selects a new one from [allowedTypes] (defaulting to [ChallengeType.MATH]).
     */
    fun resolveChallengeType(
        existing: PendingChallenge?,
        allowedTypes: Set<ChallengeType>,
        picker: (Set<ChallengeType>) -> ChallengeType = { it.randomOrNull() ?: ChallengeType.MATH }
    ): Pair<ChallengeType, Boolean> {
        if (existing != null && existing.challengeType in allowedTypes) {
            return existing.challengeType to false
        }
        return picker(allowedTypes) to true
    }
}
