package com.applock.pixel.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "challenge_task_records",
    indices = [
        Index(value = ["challengeType", "createdAt"]),
        Index(value = ["challengeType", "difficultyLevel", "createdAt"]),
        Index(value = ["sessionId"])
    ]
)
data class ChallengeTaskRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long = 0,
    val challengeType: String,
    val taskType: String? = null,
    val difficultyLevel: Int? = null,
    val difficultyParamsJson: String? = null,
    val isCorrect: Boolean,
    val firstTry: Boolean,
    val isAbandoned: Boolean = false,
    val isGuess: Boolean = false,
    val firstTapMs: Long? = null,
    val responseMs: Long? = null,
    val replayCount: Int = 0,
    val confusionExpected: String? = null,
    val confusionSelected: String? = null,
    val createdAt: Long
)
