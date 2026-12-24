package com.applock.pixel.data

import com.applock.pixel.domain.AnimalCatalog
import kotlinx.serialization.Serializable

@Serializable
data class MusicalAnimalsSettings(
    val sequenceLength: Int = DEFAULT_SEQUENCE_LENGTH,
    val animalCount: Int = DEFAULT_ANIMAL_COUNT,
    val requiredStars: Int = DEFAULT_REQUIRED_STARS,
    val highlightOnShow: Boolean = DEFAULT_HIGHLIGHT_ON_SHOW,
    val guessThresholdMs: Long = DEFAULT_GUESS_THRESHOLD_MS,
    val initialShowDelayMs: Long = DEFAULT_INITIAL_SHOW_DELAY_MS,
    val showGapMs: Long = DEFAULT_SHOW_GAP_MS,
    val correctDisplayMs: Long = DEFAULT_CORRECT_DISPLAY_MS,
    val retryShowDelayMs: Long = DEFAULT_RETRY_SHOW_DELAY_MS,
    val wrongNewDisplayMs: Long = DEFAULT_WRONG_NEW_DISPLAY_MS,
    val celebrationDisplayMs: Long = DEFAULT_CELEBRATION_DISPLAY_MS,
    val maxConsecutiveSameAnimal: Int = DEFAULT_MAX_CONSECUTIVE_SAME_ANIMAL,
    val maxErrorsBeforeNewSequence: Int = DEFAULT_MAX_ERRORS_BEFORE_NEW_SEQUENCE,
    val enabledAnimalIds: Set<String> = DEFAULT_ENABLED_ANIMAL_IDS
) {
    fun sanitized(): MusicalAnimalsSettings {
        val validIds = AnimalCatalog.ids.toSet()
        val safeIds = enabledAnimalIds.filter { it in validIds }.toSet()
            .ifEmpty { DEFAULT_ENABLED_ANIMAL_IDS }
        val maxAnimalsForPool = safeIds.size.coerceIn(MIN_ANIMAL_COUNT, MAX_ANIMAL_COUNT)
        val effectiveIds = if (safeIds.size < MIN_ANIMAL_COUNT) DEFAULT_ENABLED_ANIMAL_IDS else safeIds
        val safeAnimalCount = animalCount.coerceIn(
            MIN_ANIMAL_COUNT,
            if (safeIds.size < MIN_ANIMAL_COUNT) MAX_ANIMAL_COUNT else maxAnimalsForPool
        )
        return copy(
            sequenceLength = sequenceLength.coerceIn(MIN_SEQUENCE_LENGTH, MAX_SEQUENCE_LENGTH),
            animalCount = safeAnimalCount,
            requiredStars = requiredStars.coerceIn(MIN_REQUIRED_STARS, MAX_REQUIRED_STARS),
            guessThresholdMs = guessThresholdMs.coerceIn(0L, MAX_GUESS_THRESHOLD_MS),
            initialShowDelayMs = initialShowDelayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS),
            showGapMs = showGapMs.coerceIn(MIN_GAP_MS, MAX_GAP_MS),
            correctDisplayMs = correctDisplayMs.coerceIn(MIN_DISPLAY_MS, MAX_DISPLAY_MS),
            retryShowDelayMs = retryShowDelayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS),
            wrongNewDisplayMs = wrongNewDisplayMs.coerceIn(MIN_DISPLAY_MS, MAX_DISPLAY_MS),
            celebrationDisplayMs = celebrationDisplayMs.coerceIn(MIN_CELEBRATION_MS, MAX_CELEBRATION_MS),
            maxConsecutiveSameAnimal = maxConsecutiveSameAnimal.coerceIn(MIN_CONSECUTIVE_SAME, MAX_CONSECUTIVE_SAME),
            maxErrorsBeforeNewSequence = maxErrorsBeforeNewSequence.coerceIn(MIN_ERRORS_BEFORE_NEW, MAX_ERRORS_BEFORE_NEW),
            enabledAnimalIds = effectiveIds
        )
    }

    fun toggleAnimal(animalId: String): MusicalAnimalsSettings {
        val safe = sanitized()
        val current = safe.enabledAnimalIds
        val updated = if (animalId in current) {
            if (current.size <= MIN_ANIMAL_COUNT) current else current - animalId
        } else {
            current + animalId
        }
        return safe.copy(
            enabledAnimalIds = updated,
            animalCount = safe.animalCount.coerceAtMost(updated.size)
        ).sanitized()
    }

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
        const val MAX_GUESS_THRESHOLD_MS = 5000L

        const val MIN_DELAY_MS = 200L
        const val MAX_DELAY_MS = 3000L
        const val MIN_GAP_MS = 200L
        const val MAX_GAP_MS = 2000L
        const val MIN_DISPLAY_MS = 300L
        const val MAX_DISPLAY_MS = 3000L
        const val MIN_CELEBRATION_MS = 500L
        const val MAX_CELEBRATION_MS = 4000L

        const val DEFAULT_INITIAL_SHOW_DELAY_MS = 1000L
        const val DEFAULT_SHOW_GAP_MS = 700L
        const val DEFAULT_CORRECT_DISPLAY_MS = 950L
        const val DEFAULT_RETRY_SHOW_DELAY_MS = 650L
        const val DEFAULT_WRONG_NEW_DISPLAY_MS = 950L
        const val DEFAULT_CELEBRATION_DISPLAY_MS = 1500L

        const val MIN_CONSECUTIVE_SAME = 1
        const val MAX_CONSECUTIVE_SAME = 4
        const val DEFAULT_MAX_CONSECUTIVE_SAME_ANIMAL = 2

        const val MIN_ERRORS_BEFORE_NEW = 1
        const val MAX_ERRORS_BEFORE_NEW = 5
        const val DEFAULT_MAX_ERRORS_BEFORE_NEW_SEQUENCE = 2

        val DEFAULT_ENABLED_ANIMAL_IDS: Set<String> = AnimalCatalog.ids.toSet()
    }
}
