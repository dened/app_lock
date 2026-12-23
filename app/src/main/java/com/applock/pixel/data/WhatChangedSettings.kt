package com.applock.pixel.data

import com.applock.pixel.domain.WhatChangedTaskType
import kotlinx.serialization.Serializable

@Serializable
data class WhatChangedSettings(
    val itemCount: Int = DEFAULT_ITEM_COUNT,
    val enabledTypes: Set<WhatChangedTaskType> = DEFAULT_ENABLED_TYPES,
    val memorizeSeconds: Int = DEFAULT_MEMORIZE_SECONDS,
    val requiredStars: Int = DEFAULT_REQUIRED_STARS,
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS
) {
    fun sanitized(): WhatChangedSettings = copy(
        itemCount = itemCount.coerceIn(MIN_ITEM_COUNT, MAX_ITEM_COUNT),
        enabledTypes = enabledTypes.ifEmpty { DEFAULT_ENABLED_TYPES },
        memorizeSeconds = memorizeSeconds.coerceIn(MIN_MEMORIZE_SECONDS, MAX_MEMORIZE_SECONDS),
        requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
        guessThresholdMs = guessThresholdMs.coerceAtLeast(0L)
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

        val DEFAULT_ENABLED_TYPES: Set<WhatChangedTaskType> = setOf(WhatChangedTaskType.MISSING)
    }
}
