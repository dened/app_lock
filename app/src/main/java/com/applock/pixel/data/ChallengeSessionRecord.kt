package com.applock.pixel.data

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
    val mathErrorsCount: Int? = null
) {
    val durationMillis: Long
        get() = (completedAt - startedAt).coerceAtLeast(0L)
}
