package com.applock.pixel.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType

@Entity(
    tableName = "challenge_sessions",
    indices = [Index(value = ["startedAt"])]
)
data class ChallengeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val challengeType: String,
    val startedAt: Long,
    val completedAt: Long,
    val mathSolvedCount: Int? = null,
    val mathErrorsCount: Int? = null
) {
    fun toRecord(): ChallengeSessionRecord {
        val type = runCatching { ChallengeType.valueOf(challengeType) }
            .getOrDefault(ChallengeType.MATH)
        return ChallengeSessionRecord(
            id = id,
            packageName = packageName,
            appLabel = appLabel,
            challengeType = type,
            startedAt = startedAt,
            completedAt = completedAt,
            mathSolvedCount = mathSolvedCount,
            mathErrorsCount = mathErrorsCount
        )
    }

    companion object {
        fun fromRecord(record: ChallengeSessionRecord): ChallengeSessionEntity =
            ChallengeSessionEntity(
                id = record.id,
                packageName = record.packageName,
                appLabel = record.appLabel,
                challengeType = record.challengeType.name,
                startedAt = record.startedAt,
                completedAt = record.completedAt,
                mathSolvedCount = record.mathSolvedCount,
                mathErrorsCount = record.mathErrorsCount
            )
    }
}
