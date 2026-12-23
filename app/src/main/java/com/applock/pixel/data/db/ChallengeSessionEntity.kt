package com.applock.pixel.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathSessionProblemRecord
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
    val mathErrorsCount: Int? = null,
    val memoryFlipsCount: Int? = null,
    val memoryIdealFlips: Int? = null,
    val mathProblemsJson: String? = null,
    val isUnlocked: Boolean = true,
    val abandonedCount: Int = 0,
    val tasksCount: Int = 0,
    val difficultySnapshotJson: String? = null
) {
    fun toRecord(): ChallengeSessionRecord {
        val type = runCatching { ChallengeType.valueOf(challengeType) }
            .getOrDefault(ChallengeType.MATH)
        val mathProblems = mathProblemsJson
            ?.takeIf { it.isNotBlank() }
            ?.let { raw ->
                runCatching {
                    json.decodeFromString<List<MathSessionProblemRecord>>(raw)
                }.getOrDefault(emptyList())
            }
            ?: emptyList()
        return ChallengeSessionRecord(
            id = id,
            packageName = packageName,
            appLabel = appLabel,
            challengeType = type,
            startedAt = startedAt,
            completedAt = completedAt,
            mathSolvedCount = mathSolvedCount,
            mathErrorsCount = mathErrorsCount,
            memoryFlipsCount = memoryFlipsCount,
            memoryIdealFlips = memoryIdealFlips,
            mathProblems = mathProblems,
            isUnlocked = isUnlocked,
            abandonedCount = abandonedCount,
            tasksCount = tasksCount,
            difficultySnapshotJson = difficultySnapshotJson
        )
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun fromRecord(record: ChallengeSessionRecord): ChallengeSessionEntity =
            ChallengeSessionEntity(
                id = record.id,
                packageName = record.packageName,
                appLabel = record.appLabel,
                challengeType = record.challengeType.name,
                startedAt = record.startedAt,
                completedAt = record.completedAt,
                mathSolvedCount = record.mathSolvedCount,
                mathErrorsCount = record.mathErrorsCount,
                memoryFlipsCount = record.memoryFlipsCount,
                memoryIdealFlips = record.memoryIdealFlips,
                mathProblemsJson = if (record.mathProblems.isNotEmpty()) {
                    json.encodeToString(record.mathProblems)
                } else {
                    null
                },
                isUnlocked = record.isUnlocked,
                abandonedCount = record.abandonedCount,
                tasksCount = record.tasksCount,
                difficultySnapshotJson = record.difficultySnapshotJson
            )
    }
}
