package com.applock.pixel.data

import kotlinx.serialization.Serializable

/**
 * Запись об одном решённом примере в рамках математической сессии.
 */
@Serializable
data class MathSessionProblemRecord(
    val expressionText: String,
    val correctAnswer: Int,
    val solvedFirstTry: Boolean,
    val errorsCount: Int = 0
) {
    val formattedWithAnswer: String
        get() = expressionText.replace("?", correctAnswer.toString())
}

/**
 * Доменная модель завершённой сессии миниигры.
 */
data class ChallengeSessionRecord(
    val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val challengeType: ChallengeType,
    val startedAt: Long,
    val completedAt: Long,
    val mathSolvedCount: Int? = null,
    val mathErrorsCount: Int? = null,
    val memoryFlipsCount: Int? = null,
    val memoryIdealFlips: Int? = null,
    val mathProblems: List<MathSessionProblemRecord> = emptyList(),
    val isUnlocked: Boolean = true,
    val abandonedCount: Int = 0,
    val tasksCount: Int = 0,
    val difficultySnapshotJson: String? = null
) {
    val durationMillis: Long
        get() = (completedAt - startedAt).coerceAtLeast(0L)
}
