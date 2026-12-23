package com.applock.pixel.domain

/**
 * Outcome of evaluating a game's recent non-abandoned task history at its current difficulty level.
 */
enum class DifficultyAdjustment {
    INCREASE,
    KEEP,
    DECREASE
}

/**
 * Minimal pure-Kotlin snapshot of a completed or abandoned task used by [AdaptiveDifficultyEngine].
 */
data class TaskOutcome(
    val isCorrect: Boolean,
    val isAbandoned: Boolean = false,
    val isGuess: Boolean = false,
    val createdAt: Long = 0L
)

/**
 * Result of evaluating whether to adjust difficulty and whether to suggest simplification to a parent.
 * Star count is never changed automatically by this engine.
 */
data class AdaptiveDifficultyDecision(
    val currentLevel: Int,
    val nextLevel: Int,
    val adjustment: DifficultyAdjustment,
    val evaluatedCount: Int,
    val correctCount: Int,
    val abandonedOrGuessCount: Int,
    val shouldSuggestSimplify: Boolean
) {
    val levelChanged: Boolean
        get() = nextLevel != currentLevel
}

/**
 * Unified adaptive difficulty rule across mini-games:
 * - Window: last [WINDOW_SIZE] (10) non-abandoned tasks at the current level after the last level change.
 * - >= 8 correct -> increase level by 1 (clamped to [maxLevel]).
 * - 5..7 correct -> keep current level.
 * - <= 4 correct -> decrease level by 1 (clamped to [minLevel]).
 * - Changes at most 1 level step (one parameter) per evaluation.
 * - Parent suggestion: share of abandoned or guess tasks > 30% -> shouldSuggestSimplify = true.
 */
object AdaptiveDifficultyEngine {
    const val WINDOW_SIZE = 10
    const val INCREASE_THRESHOLD = 8
    const val DECREASE_THRESHOLD = 4
    const val SUGGEST_SIMPLIFY_RATIO_THRESHOLD = 0.30

    fun evaluate(
        currentLevel: Int,
        minLevel: Int,
        maxLevel: Int,
        recentTasks: List<TaskOutcome>,
        difficultyChangedAt: Long = 0L
    ): AdaptiveDifficultyDecision {
        require(minLevel <= maxLevel) { "minLevel ($minLevel) must be <= maxLevel ($maxLevel)" }
        val clampedCurrent = currentLevel.coerceIn(minLevel, maxLevel)

        val relevantTasks = if (difficultyChangedAt > 0L) {
            recentTasks.filter { it.createdAt >= difficultyChangedAt }
        } else {
            recentTasks
        }

        val completedWindow = relevantTasks
            .filterNot { it.isAbandoned }
            .takeLast(WINDOW_SIZE)

        val correctCount = completedWindow.count { it.isCorrect }

        val adjustment = if (completedWindow.size < WINDOW_SIZE) {
            DifficultyAdjustment.KEEP
        } else {
            when {
                correctCount >= INCREASE_THRESHOLD -> DifficultyAdjustment.INCREASE
                correctCount <= DECREASE_THRESHOLD -> DifficultyAdjustment.DECREASE
                else -> DifficultyAdjustment.KEEP
            }
        }

        val nextLevel = when (adjustment) {
            DifficultyAdjustment.INCREASE -> (clampedCurrent + 1).coerceAtMost(maxLevel)
            DifficultyAdjustment.DECREASE -> (clampedCurrent - 1).coerceAtLeast(minLevel)
            DifficultyAdjustment.KEEP -> clampedCurrent
        }

        val suggestionWindow = relevantTasks.takeLast(WINDOW_SIZE)
        val abandonedOrGuessCount = suggestionWindow.count { it.isAbandoned || it.isGuess }
        val shouldSuggestSimplify = suggestionWindow.isNotEmpty() &&
            abandonedOrGuessCount.toDouble() / suggestionWindow.size.toDouble() > SUGGEST_SIMPLIFY_RATIO_THRESHOLD

        return AdaptiveDifficultyDecision(
            currentLevel = clampedCurrent,
            nextLevel = nextLevel,
            adjustment = adjustment,
            evaluatedCount = completedWindow.size,
            correctCount = correctCount,
            abandonedOrGuessCount = abandonedOrGuessCount,
            shouldSuggestSimplify = shouldSuggestSimplify
        )
    }
}
