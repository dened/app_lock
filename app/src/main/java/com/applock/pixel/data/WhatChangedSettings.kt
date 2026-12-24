package com.applock.pixel.data

import com.applock.pixel.domain.EmojiCategory
import com.applock.pixel.domain.WhatChangedTaskType
import kotlinx.serialization.Serializable

@Serializable
data class WhatChangedSettings(
    val itemCount: Int = DEFAULT_ITEM_COUNT,
    val enabledTypes: Set<WhatChangedTaskType> = DEFAULT_ENABLED_TYPES,
    val memorizeSeconds: Int = DEFAULT_MEMORIZE_SECONDS,
    val requiredStars: Int = DEFAULT_REQUIRED_STARS,
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS,
    val missingOptionsCount: Int = DEFAULT_MISSING_OPTIONS_COUNT,
    val curtainDurationMs: Long = DEFAULT_CURTAIN_DURATION_MS,
    val correctDisplayMs: Long = DEFAULT_CORRECT_DISPLAY_MS,
    val wrongDisplayMs: Long = DEFAULT_WRONG_DISPLAY_MS,
    val avoidSameTypeStreak: Boolean = DEFAULT_AVOID_SAME_TYPE_STREAK,
    val enabledCategories: Set<EmojiCategory> = DEFAULT_ENABLED_CATEGORIES
) {
    fun sanitized(): WhatChangedSettings = copy(
        itemCount = itemCount.coerceIn(MIN_ITEM_COUNT, MAX_ITEM_COUNT),
        enabledTypes = enabledTypes.ifEmpty { DEFAULT_ENABLED_TYPES },
        memorizeSeconds = memorizeSeconds.coerceIn(MIN_MEMORIZE_SECONDS, MAX_MEMORIZE_SECONDS),
        requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
        guessThresholdMs = guessThresholdMs.coerceIn(0L, MAX_GUESS_THRESHOLD_MS),
        missingOptionsCount = missingOptionsCount.coerceIn(MIN_MISSING_OPTIONS_COUNT, MAX_MISSING_OPTIONS_COUNT),
        curtainDurationMs = curtainDurationMs.coerceIn(MIN_CURTAIN_DURATION_MS, MAX_CURTAIN_DURATION_MS),
        correctDisplayMs = correctDisplayMs.coerceIn(MIN_CORRECT_DISPLAY_MS, MAX_CORRECT_DISPLAY_MS),
        wrongDisplayMs = wrongDisplayMs.coerceIn(MIN_WRONG_DISPLAY_MS, MAX_WRONG_DISPLAY_MS),
        enabledCategories = enabledCategories.ifEmpty { DEFAULT_ENABLED_CATEGORIES }
    )

    fun toggleTaskType(type: WhatChangedTaskType): WhatChangedSettings {
        val current = sanitized().enabledTypes
        val updated = if (type in current) {
            if (current.size <= 1) current else current - type
        } else {
            current + type
        }
        return sanitized().copy(enabledTypes = updated)
    }

    fun toggleCategory(category: EmojiCategory): WhatChangedSettings {
        val current = sanitized().enabledCategories
        val updated = if (category in current) {
            if (current.size <= 1) current else current - category
        } else {
            current + category
        }
        return sanitized().copy(enabledCategories = updated)
    }

    companion object {
        const val MIN_ITEM_COUNT = 3
        const val MAX_ITEM_COUNT = 6
        const val DEFAULT_ITEM_COUNT = 3

        const val MIN_MEMORIZE_SECONDS = 2
        const val MAX_MEMORIZE_SECONDS = 8
        const val DEFAULT_MEMORIZE_SECONDS = 4

        const val MIN_REQUIRED_STARS = 1
        const val MAX_REQUIRED_STARS = 10
        const val DEFAULT_REQUIRED_STARS = 3

        const val DEFAULT_GUESS_THRESHOLD_MS = 1000L
        const val MAX_GUESS_THRESHOLD_MS = 5000L

        const val MIN_MISSING_OPTIONS_COUNT = 2
        const val MAX_MISSING_OPTIONS_COUNT = 6
        const val DEFAULT_MISSING_OPTIONS_COUNT = 3

        const val MIN_CURTAIN_DURATION_MS = 300L
        const val MAX_CURTAIN_DURATION_MS = 4000L
        const val DEFAULT_CURTAIN_DURATION_MS = 1500L

        const val MIN_CORRECT_DISPLAY_MS = 300L
        const val MAX_CORRECT_DISPLAY_MS = 3000L
        const val DEFAULT_CORRECT_DISPLAY_MS = 900L

        const val MIN_WRONG_DISPLAY_MS = 500L
        const val MAX_WRONG_DISPLAY_MS = 5000L
        const val DEFAULT_WRONG_DISPLAY_MS = 2500L

        const val DEFAULT_AVOID_SAME_TYPE_STREAK = true

        val DEFAULT_ENABLED_TYPES: Set<WhatChangedTaskType> = setOf(WhatChangedTaskType.MISSING)
        val DEFAULT_ENABLED_CATEGORIES: Set<EmojiCategory> = EmojiCategory.entries.toSet()
    }
}
