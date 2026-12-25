package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeSessionRecord

/**
 * Maps [ChallengeSessionRecord] to a compact Firestore-friendly map for web statistics.
 */
object RemoteStatsMapper {

    fun sessionDocId(record: ChallengeSessionRecord): String {
        return "${record.startedAt}_${record.completedAt}_${record.challengeType.name}"
    }

    fun toMap(record: ChallengeSessionRecord): Map<String, Any?> {
        val durationMs = (record.completedAt - record.startedAt).coerceAtLeast(0L)
        return mapOf(
            "packageName" to record.packageName,
            "appLabel" to record.appLabel,
            "challengeType" to record.challengeType.name,
            "startedAt" to record.startedAt,
            "completedAt" to record.completedAt,
            "durationMs" to durationMs,
            "isUnlocked" to record.isUnlocked,
            "abandonedCount" to record.abandonedCount,
            "tasksCount" to record.tasksCount,
            "mathSolvedCount" to record.mathSolvedCount,
            "mathErrorsCount" to record.mathErrorsCount,
            "memoryFlipsCount" to record.memoryFlipsCount,
            "memoryIdealFlips" to record.memoryIdealFlips
        )
    }
}
