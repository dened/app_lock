package com.applock.pixel.data

import com.applock.pixel.domain.SoundCatalog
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
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS,
    val initialListenDelayMs: Long = DEFAULT_INITIAL_LISTEN_DELAY_MS,
    val soundGapMs: Long = DEFAULT_SOUND_GAP_MS,
    val correctDisplayMs: Long = DEFAULT_CORRECT_DISPLAY_MS,
    val wrongDisplayMs: Long = DEFAULT_WRONG_DISPLAY_MS,
    val useCustomDifficulty: Boolean = DEFAULT_USE_CUSTOM_DIFFICULTY,
    val customSoundCount: Int = DEFAULT_CUSTOM_SOUND_COUNT,
    val customChoiceCount: Int = DEFAULT_CUSTOM_CHOICE_COUNT,
    val customSameGroup: Boolean = DEFAULT_CUSTOM_SAME_GROUP,
    val enabledGroups: Set<String> = DEFAULT_ENABLED_GROUPS
) {
    fun sanitized(): WhatSoundedSettings {
        val safeMaxLevel = maxLevel.coerceIn(MIN_LEVEL, MAX_LEVEL)
        val validGroups = SoundCatalog.groups.toSet()
        val safeGroups = enabledGroups.filter { it in validGroups }.toSet()
            .ifEmpty { DEFAULT_ENABLED_GROUPS }
        val safeChoiceCount = customChoiceCount.coerceIn(MIN_CHOICE_COUNT, MAX_CHOICE_COUNT)
        val safeSoundCount = customSoundCount.coerceIn(MIN_SOUND_COUNT, safeChoiceCount.coerceAtMost(MAX_SOUND_COUNT))
        return copy(
            requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
            maxLevel = safeMaxLevel,
            currentLevel = currentLevel.coerceIn(MIN_LEVEL, safeMaxLevel),
            guessThresholdMs = guessThresholdMs.coerceIn(0L, MAX_GUESS_THRESHOLD_MS),
            initialListenDelayMs = initialListenDelayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS),
            soundGapMs = soundGapMs.coerceIn(MIN_GAP_MS, MAX_GAP_MS),
            correctDisplayMs = correctDisplayMs.coerceIn(MIN_DISPLAY_MS, MAX_DISPLAY_MS),
            wrongDisplayMs = wrongDisplayMs.coerceIn(MIN_WRONG_DISPLAY_MS, MAX_WRONG_DISPLAY_MS),
            customSoundCount = safeSoundCount,
            customChoiceCount = safeChoiceCount,
            enabledGroups = safeGroups
        )
    }

    fun toggleGroup(group: String): WhatSoundedSettings {
        val current = sanitized().enabledGroups
        val updated = if (group in current) {
            if (current.size <= 1) current else current - group
        } else {
            current + group
        }
        return sanitized().copy(enabledGroups = updated)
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
        const val MAX_GUESS_THRESHOLD_MS = 5000L

        const val MIN_DELAY_MS = 200L
        const val MAX_DELAY_MS = 3000L
        const val MIN_GAP_MS = 200L
        const val MAX_GAP_MS = 2000L
        const val MIN_DISPLAY_MS = 300L
        const val MAX_DISPLAY_MS = 3000L
        const val MIN_WRONG_DISPLAY_MS = 500L
        const val MAX_WRONG_DISPLAY_MS = 4000L

        const val DEFAULT_INITIAL_LISTEN_DELAY_MS = 1000L
        const val DEFAULT_SOUND_GAP_MS = 700L
        const val DEFAULT_CORRECT_DISPLAY_MS = 1200L
        const val DEFAULT_WRONG_DISPLAY_MS = 1500L

        const val DEFAULT_USE_CUSTOM_DIFFICULTY = false
        const val MIN_SOUND_COUNT = 1
        const val MAX_SOUND_COUNT = 3
        const val DEFAULT_CUSTOM_SOUND_COUNT = 1
        const val MIN_CHOICE_COUNT = 2
        const val MAX_CHOICE_COUNT = 6
        const val DEFAULT_CUSTOM_CHOICE_COUNT = 4
        const val DEFAULT_CUSTOM_SAME_GROUP = false

        val DEFAULT_ENABLED_GROUPS: Set<String> = SoundCatalog.groups.toSet()
    }
}
