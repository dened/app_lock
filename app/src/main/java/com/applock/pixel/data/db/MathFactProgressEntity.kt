package com.applock.pixel.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.applock.pixel.data.MathFactProgress
import com.applock.pixel.data.MathFactProgressUpdater

@Entity(tableName = "math_fact_progress")
data class MathFactProgressEntity(
    @PrimaryKey val factKey: String,
    val shownCount: Int = 0,
    val solvedCount: Int = 0,
    val attempts: Int = 0,
    val errors: Int = 0,
    val correctFirstTry: Int = 0,
    val successStreak: Int = 0,
    val lastSolvedAt: Long? = null,
    val nextReviewAt: Long? = null,
    val recentResultsCsv: String = ""
) {
    fun toModel(): MathFactProgress = MathFactProgress(
        attempts = attempts,
        errors = errors,
        correctFirstTry = correctFirstTry,
        successStreak = successStreak,
        lastSolvedAt = lastSolvedAt,
        nextReviewAt = nextReviewAt,
        shownCount = shownCount,
        solvedCount = solvedCount,
        recentResults = MathFactProgressUpdater.decodeRecentResults(recentResultsCsv)
    )

    companion object {
        fun fromModel(factKey: String, model: MathFactProgress): MathFactProgressEntity =
            MathFactProgressEntity(
                factKey = factKey,
                shownCount = model.shownCount,
                solvedCount = model.solvedCount,
                attempts = model.attempts,
                errors = model.errors,
                correctFirstTry = model.correctFirstTry,
                successStreak = model.successStreak,
                lastSolvedAt = model.lastSolvedAt,
                nextReviewAt = model.nextReviewAt,
                recentResultsCsv = MathFactProgressUpdater.encodeRecentResults(model.recentResults)
            )
    }
}
