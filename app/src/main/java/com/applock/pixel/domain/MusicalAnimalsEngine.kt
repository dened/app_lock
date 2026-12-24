package com.applock.pixel.domain

import com.applock.pixel.data.MusicalAnimalsSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
enum class MusicalAnimalsPhase {
    SHOWING,
    INPUT,
    CORRECT,
    RETRY_SHOW,
    WRONG_NEW,
    CELEBRATION
}

@Serializable
data class MusicalAnimalsGameState(
    val sequenceLength: Int,
    val animalCount: Int,
    val requiredStars: Int,
    val highlightOnShow: Boolean,
    val boardAnimalIds: List<String>,
    val currentSequence: List<String>,
    val previousSequence: List<String>? = null,
    val enteredSequence: List<String> = emptyList(),
    val earnedStars: Int = 0,
    val errorsOnCurrentSequence: Int = 0,
    val replayCountOnCurrentSequence: Int = 0,
    val phase: MusicalAnimalsPhase = MusicalAnimalsPhase.SHOWING
) {
    val isCompleted: Boolean
        get() = earnedStars >= requiredStars
}

data class MusicalAnimalsTapResult(
    val state: MusicalAnimalsGameState,
    val isIgnored: Boolean = false,
    val isCorrectStep: Boolean = false,
    val sequenceCompleted: Boolean = false,
    val mistakeMade: Boolean = false,
    val taskFinished: Boolean = false,
    val taskSucceeded: Boolean = false,
    val expectedAnimalId: String? = null,
    val selectedAnimalId: String? = null
)

object MusicalAnimalsEngine {

    const val INITIAL_SHOW_DELAY_MS = 1000L
    const val SHOW_GAP_MS = 700L
    const val CORRECT_DISPLAY_MS = 950L
    const val RETRY_SHOW_DELAY_MS = 650L
    const val WRONG_NEW_DISPLAY_MS = 950L
    const val CELEBRATION_DISPLAY_MS = 1500L

    const val MAX_CONSECUTIVE_SAME_ANIMAL = 2
    const val MAX_ERRORS_BEFORE_NEW_SEQUENCE = 2

    val DEFAULT_ANIMAL_IDS: List<String> = listOf(
        "dog",
        "cat",
        "cow",
        "frog",
        "rooster",
        "sheep"
    )

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun createNewGame(
        settings: MusicalAnimalsSettings,
        allAnimalIds: List<String> = settings.sanitized().enabledAnimalIds.toList(),
        random: Random = Random.Default
    ): MusicalAnimalsGameState {
        val safe = settings.sanitized()
        require(allAnimalIds.size >= safe.animalCount) {
            "Need at least ${safe.animalCount} animals, got ${allAnimalIds.size}"
        }
        val boardIds = allAnimalIds.distinct().shuffled(random).take(safe.animalCount)
        val firstSequence = generateSequence(
            boardAnimalIds = boardIds,
            length = safe.sequenceLength,
            previousSequence = null,
            maxConsecutiveSame = safe.maxConsecutiveSameAnimal,
            random = random
        )
        return MusicalAnimalsGameState(
            sequenceLength = safe.sequenceLength,
            animalCount = safe.animalCount,
            requiredStars = safe.requiredStars,
            highlightOnShow = safe.highlightOnShow,
            boardAnimalIds = boardIds,
            currentSequence = firstSequence,
            previousSequence = null,
            enteredSequence = emptyList(),
            earnedStars = 0,
            errorsOnCurrentSequence = 0,
            replayCountOnCurrentSequence = 0,
            phase = MusicalAnimalsPhase.SHOWING
        )
    }

    fun generateSequence(
        boardAnimalIds: List<String>,
        length: Int,
        previousSequence: List<String>? = null,
        maxConsecutiveSame: Int = MAX_CONSECUTIVE_SAME_ANIMAL,
        random: Random = Random.Default
    ): List<String> {
        val safeMaxConsecutive = maxConsecutiveSame.coerceIn(
            MusicalAnimalsSettings.MIN_CONSECUTIVE_SAME,
            MusicalAnimalsSettings.MAX_CONSECUTIVE_SAME
        )
        val safeLength = length.coerceIn(
            MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH,
            MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH
        )
        require(boardAnimalIds.size >= MusicalAnimalsSettings.MIN_ANIMAL_COUNT) {
            "Board must have at least ${MusicalAnimalsSettings.MIN_ANIMAL_COUNT} animals"
        }

        repeat(64) {
            val candidate = buildConstrainedSequence(boardAnimalIds, safeLength, safeMaxConsecutive, random)
            if (candidate != previousSequence) {
                return candidate
            }
        }

        // Deterministic fallback if random generation collided every time
        val fallback = buildConstrainedSequence(boardAnimalIds, safeLength, safeMaxConsecutive, random).toMutableList()
        if (fallback == previousSequence) {
            val lastIndex = fallback.lastIndex
            val banned = buildSet {
                add(fallback[lastIndex])
                if (lastIndex >= safeMaxConsecutive - 1) {
                    val prev = fallback[lastIndex - 1]
                    if (lastIndex >= safeMaxConsecutive && fallback[lastIndex - safeMaxConsecutive] == prev) {
                        add(prev)
                    }
                }
            }
            val replacement = boardAnimalIds.firstOrNull { it !in banned }
                ?: boardAnimalIds.first { it != fallback[lastIndex] }
            fallback[lastIndex] = replacement
        }
        return fallback
    }

    private fun buildConstrainedSequence(
        boardAnimalIds: List<String>,
        length: Int,
        maxConsecutiveSame: Int,
        random: Random
    ): List<String> {
        val result = ArrayList<String>(length)
        for (i in 0 until length) {
            val blocked = if (
                result.size >= maxConsecutiveSame &&
                result.takeLast(maxConsecutiveSame).all { it == result.last() }
            ) {
                result.last()
            } else {
                null
            }
            val allowed = if (blocked != null) {
                boardAnimalIds.filter { it != blocked }.ifEmpty { boardAnimalIds }
            } else {
                boardAnimalIds
            }
            result.add(allowed[random.nextInt(allowed.size)])
        }
        return result
    }

    fun matchesSettings(
        state: MusicalAnimalsGameState,
        settings: MusicalAnimalsSettings
    ): Boolean {
        val safe = settings.sanitized()
        return state.sequenceLength == safe.sequenceLength &&
            state.animalCount == safe.animalCount &&
            state.requiredStars == safe.requiredStars &&
            state.highlightOnShow == safe.highlightOnShow &&
            state.boardAnimalIds.size == safe.animalCount &&
            state.currentSequence.size == safe.sequenceLength
    }

    fun onShowFinished(state: MusicalAnimalsGameState): MusicalAnimalsGameState {
        if (state.phase != MusicalAnimalsPhase.SHOWING) return state
        return state.copy(phase = MusicalAnimalsPhase.INPUT)
    }

    fun onAnimalTapped(
        state: MusicalAnimalsGameState,
        animalId: String,
        maxErrorsBeforeNewSequence: Int = MAX_ERRORS_BEFORE_NEW_SEQUENCE
    ): MusicalAnimalsTapResult {
        if (state.phase != MusicalAnimalsPhase.INPUT) {
            return MusicalAnimalsTapResult(state = state, isIgnored = true)
        }
        if (animalId !in state.boardAnimalIds) {
            return MusicalAnimalsTapResult(state = state, isIgnored = true)
        }

        val expectedIndex = state.enteredSequence.size
        val expectedAnimalId = state.currentSequence.getOrNull(expectedIndex)
            ?: return MusicalAnimalsTapResult(state = state, isIgnored = true)

        if (animalId == expectedAnimalId) {
            val updatedEntered = state.enteredSequence + animalId
            if (updatedEntered.size >= state.currentSequence.size) {
                val updatedStars = (state.earnedStars + 1).coerceAtMost(state.requiredStars)
                val nextPhase = if (updatedStars >= state.requiredStars) {
                    MusicalAnimalsPhase.CELEBRATION
                } else {
                    MusicalAnimalsPhase.CORRECT
                }
                return MusicalAnimalsTapResult(
                    state = state.copy(
                        enteredSequence = updatedEntered,
                        earnedStars = updatedStars,
                        phase = nextPhase
                    ),
                    isCorrectStep = true,
                    sequenceCompleted = true,
                    taskFinished = true,
                    taskSucceeded = true,
                    expectedAnimalId = expectedAnimalId,
                    selectedAnimalId = animalId
                )
            }
            return MusicalAnimalsTapResult(
                state = state.copy(enteredSequence = updatedEntered),
                isCorrectStep = true,
                expectedAnimalId = expectedAnimalId,
                selectedAnimalId = animalId
            )
        }

        // Wrong tap immediately ends the current input attempt. Earned stars are never deducted.
        val updatedErrors = state.errorsOnCurrentSequence + 1
        return if (updatedErrors < maxErrorsBeforeNewSequence.coerceAtLeast(1)) {
            MusicalAnimalsTapResult(
                state = state.copy(
                    enteredSequence = emptyList(),
                    errorsOnCurrentSequence = updatedErrors,
                    phase = MusicalAnimalsPhase.RETRY_SHOW
                ),
                mistakeMade = true,
                taskFinished = false,
                expectedAnimalId = expectedAnimalId,
                selectedAnimalId = animalId
            )
        } else {
            MusicalAnimalsTapResult(
                state = state.copy(
                    enteredSequence = emptyList(),
                    errorsOnCurrentSequence = updatedErrors,
                    phase = MusicalAnimalsPhase.WRONG_NEW
                ),
                mistakeMade = true,
                taskFinished = true,
                taskSucceeded = false,
                expectedAnimalId = expectedAnimalId,
                selectedAnimalId = animalId
            )
        }
    }

    fun onReplayRequested(state: MusicalAnimalsGameState): MusicalAnimalsGameState {
        if (state.phase != MusicalAnimalsPhase.INPUT) return state
        return state.copy(
            enteredSequence = emptyList(),
            replayCountOnCurrentSequence = state.replayCountOnCurrentSequence + 1,
            phase = MusicalAnimalsPhase.SHOWING
        )
    }

    fun onRetryShowReady(state: MusicalAnimalsGameState): MusicalAnimalsGameState {
        if (state.phase != MusicalAnimalsPhase.RETRY_SHOW) return state
        return state.copy(
            enteredSequence = emptyList(),
            phase = MusicalAnimalsPhase.SHOWING
        )
    }

    fun onAdvanceToNextSequence(
        state: MusicalAnimalsGameState,
        maxConsecutiveSame: Int = MAX_CONSECUTIVE_SAME_ANIMAL,
        random: Random = Random.Default
    ): MusicalAnimalsGameState {
        if (state.isCompleted) return state
        if (state.phase != MusicalAnimalsPhase.CORRECT && state.phase != MusicalAnimalsPhase.WRONG_NEW) {
            return state
        }
        val nextSequence = generateSequence(
            boardAnimalIds = state.boardAnimalIds,
            length = state.sequenceLength,
            previousSequence = state.currentSequence,
            maxConsecutiveSame = maxConsecutiveSame,
            random = random
        )
        return state.copy(
            previousSequence = state.currentSequence,
            currentSequence = nextSequence,
            enteredSequence = emptyList(),
            errorsOnCurrentSequence = 0,
            replayCountOnCurrentSequence = 0,
            phase = MusicalAnimalsPhase.SHOWING
        )
    }

    fun encodeState(state: MusicalAnimalsGameState): String =
        json.encodeToString(state)

    fun decodeState(raw: String?): MusicalAnimalsGameState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<MusicalAnimalsGameState>(raw)
        }.getOrNull()
    }

    fun difficultyParamsJson(state: MusicalAnimalsGameState): String =
        """{"sequenceLength":${state.sequenceLength},"animalCount":${state.animalCount},"requiredStars":${state.requiredStars},"highlightOnShow":${state.highlightOnShow}}"""
}
