package com.applock.pixel.data

import kotlinx.serialization.Serializable

@Serializable
data class MusicalAnimalsSettings(
    val sequenceLength: Int = DEFAULT_SEQUENCE_LENGTH,
    val animalCount: Int = DEFAULT_ANIMAL_COUNT,
    val requiredStars: Int = DEFAULT_REQUIRED_STARS,
    val highlightOnShow: Boolean = DEFAULT_HIGHLIGHT_ON_SHOW,
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS
) {
    fun sanitized(): MusicalAnimalsSettings = copy(
        sequenceLength = sequenceLength.coerceIn(MIN_SEQUENCE_LENGTH, MAX_SEQUENCE_LENGTH),
        animalCount = animalCount.coerceIn(MIN_ANIMAL_COUNT, MAX_ANIMAL_COUNT),
        requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
        guessThresholdMs = guessThresholdMs.coerceAtLeast(0L)
    )

    companion object {
        const val MIN_SEQUENCE_LENGTH = 2
        const val MAX_SEQUENCE_LENGTH = 6
        const val DEFAULT_SEQUENCE_LENGTH = 2

        const val MIN_ANIMAL_COUNT = 3
        const val MAX_ANIMAL_COUNT = 6
        const val DEFAULT_ANIMAL_COUNT = 4

        const val MIN_REQUIRED_STARS = 1
        const val MAX_REQUIRED_STARS = 10
        const val DEFAULT_REQUIRED_STARS = 3

        const val DEFAULT_HIGHLIGHT_ON_SHOW = true
        const val DEFAULT_GUESS_THRESHOLD_MS = 1000L
    }
}
