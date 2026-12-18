
package com.applock.pixel.data

import kotlinx.serialization.Serializable

@Serializable
data class MathFactProgress(
    val attempts: Int = 0,
    val errors: Int = 0,
    val correctFirstTry: Int = 0,
    val successStreak: Int = 0,
    val lastSolvedAt: Long? = null,
    val nextReviewAt: Long? = null
)
