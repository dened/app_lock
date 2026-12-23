package com.applock.pixel.data

import kotlinx.serialization.Serializable

@Serializable
data class WhatSoundedSettings(
    val enabled: Boolean = DEFAULT_ENABLED,
    val requiredStars: Int = DEFAULT_REQUIRED_STARS,
    val maxLevel: Int = DEFAULT_MAX_LEVEL,
    val currentLevel: Int = DEFAULT_CURRENT_LEVEL,
    val autoDifficulty: Boolean = DEFAULT_AUTO_DIFFICULTY,
    val hintShown: Boolean = DEFAULT_HINT_SHOWN,
    val difficultyChangedAt: Long = 0L,
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS
) {
    fun sanitized(): WhatSoundedSettings {
        val safeMaxLevel = maxLevel.coerceIn(MIN_LEVEL, MAX_LEVEL)
        return copy(
            requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
            maxLevel = safeMaxLevel,
            currentLevel = currentLevel.coerceIn(MIN_LEVEL, safeMaxLevel),
            guessThresholdMs = guessThresholdMs.coerceAtLeast(0L)
        )
    }

    companion object {
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 5
        const val DEFAULT_CURRENT_LEVEL = 1
        const val DEFAULT_MAX_LEVEL = 5

        const val MIN_REQUIRED_STARS = 1
        const val MAX_REQUIRED_STARS = 10
        const val DEFAULT_REQUIRED_STARS = 3

        const val DEFAULT_ENABLED = true
        const val DEFAULT_AUTO_DIFFICULTY = true
        const val DEFAULT_HINT_SHOWN = false
        const val DEFAULT_GUESS_THRESHOLD_MS = 1000L
    }
}
