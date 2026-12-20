package com.applock.pixel.data

import kotlinx.serialization.Serializable

@Serializable
data class MathFactProgress(
    val attempts: Int = 0,
    val errors: Int = 0,
    val correctFirstTry: Int = 0,
    val successStreak: Int = 0,
    val lastSolvedAt: Long? = null,
    val nextReviewAt: Long? = null,
    val shownCount: Int = 0,
    val solvedCount: Int = 0,
    val recentResults: List<Boolean> = emptyList()
) {
    /**
     * Процент правильных ответов за последние 5 попыток (null, если попыток ещё не было).
     */
    val lastFiveAccuracyPercent: Int?
        get() = if (recentResults.isEmpty()) {
            null
        } else {
            (recentResults.count { it } * 100) / recentResults.size
        }
}

object MathFactProgressUpdater {
    const val DAY_IN_MILLIS = 24 * 60 * 60 * 1000L
    const val ERROR_REVIEW_DELAY = 10 * 60 * 1000L
    const val RECENT_RESULTS_LIMIT = 5

    fun recordShown(current: MathFactProgress): MathFactProgress {
        return current.copy(shownCount = current.shownCount + 1)
    }

    fun recordAttempt(
        current: MathFactProgress,
        isCorrect: Boolean,
        firstTry: Boolean,
        now: Long
    ): MathFactProgress {
        val updatedRecent = (current.recentResults + isCorrect).takeLast(RECENT_RESULTS_LIMIT)

        return when {
            // Правильный ответ с первой попытки.
            isCorrect && firstTry -> {
                val newStreak = current.successStreak + 1
                val reviewDays = when (newStreak) {
                    1 -> 1L
                    2 -> 3L
                    3 -> 7L
                    else -> 14L
                }

                current.copy(
                    attempts = current.attempts + 1,
                    solvedCount = current.solvedCount + 1,
                    correctFirstTry = current.correctFirstTry + 1,
                    successStreak = newStreak,
                    lastSolvedAt = now,
                    nextReviewAt = now + reviewDays * DAY_IN_MILLIS,
                    recentResults = updatedRecent
                )
            }

            // Правильный ответ, но до этого были ошибки.
            isCorrect -> {
                current.copy(
                    attempts = current.attempts + 1,
                    solvedCount = current.solvedCount + 1,
                    successStreak = 0,
                    lastSolvedAt = now,
                    nextReviewAt = now + ERROR_REVIEW_DELAY,
                    recentResults = updatedRecent
                )
            }

            // Неправильный ответ.
            else -> {
                current.copy(
                    attempts = current.attempts + 1,
                    errors = current.errors + 1,
                    successStreak = 0,
                    nextReviewAt = now + ERROR_REVIEW_DELAY,
                    recentResults = updatedRecent
                )
            }
        }
    }

    fun encodeRecentResults(results: List<Boolean>): String {
        return results
            .takeLast(RECENT_RESULTS_LIMIT)
            .joinToString(",") { if (it) "1" else "0" }
    }

    fun decodeRecentResults(csv: String): List<Boolean> {
        if (csv.isBlank()) return emptyList()
        return csv.split(",")
            .mapNotNull { token ->
                when (token.trim()) {
                    "1" -> true
                    "0" -> false
                    else -> null
                }
            }
            .takeLast(RECENT_RESULTS_LIMIT)
    }
}
