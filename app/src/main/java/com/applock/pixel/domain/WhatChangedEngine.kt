package com.applock.pixel.domain

import com.applock.pixel.data.WhatChangedSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
enum class WhatChangedTaskType {
    MISSING,
    SWAPPED,
    REPLACED
}

@Serializable
enum class WhatChangedPhase {
    MEMORIZE,
    CURTAIN,
    ANSWER,
    CORRECT,
    WRONG
}

@Serializable
data class WhatChangedTask(
    val type: WhatChangedTaskType,
    val originalItems: List<String>,
    val originalIds: List<String>,
    val changedItems: List<String>,
    val missingIndex: Int? = null,
    val missingAnswerEmoji: String? = null,
    val missingAnswerId: String? = null,
    val missingOptions: List<String> = emptyList(),
    val missingOptionIds: List<String> = emptyList(),
    val swappedIndices: List<Int> = emptyList(),
    val replacedIndex: Int? = null,
    val replacedFromEmoji: String? = null,
    val replacedToEmoji: String? = null,
    val replacedFromId: String? = null,
    val replacedToId: String? = null
)

@Serializable
data class WhatChangedGameState(
    val itemCount: Int,
    val enabledTypes: Set<WhatChangedTaskType>,
    val memorizeSeconds: Int,
    val requiredStars: Int,
    val earnedStars: Int = 0,
    val phase: WhatChangedPhase = WhatChangedPhase.MEMORIZE,
    val currentTask: WhatChangedTask,
    val selectedIndices: Set<Int> = emptySet(),
    val selectedOption: String? = null,
    val recentTypes: List<WhatChangedTaskType> = emptyList(),
    val lastAnswerCorrect: Boolean? = null
) {
    val isCompleted: Boolean
        get() = earnedStars >= requiredStars
}

data class WhatChangedAnswerResult(
    val state: WhatChangedGameState,
    val answered: Boolean,
    val isCorrect: Boolean = false,
    val expected: String? = null,
    val selected: String? = null
)

object WhatChangedEngine {

    const val MISSING_PLACEHOLDER = "❔"
    const val CURTAIN_DURATION_MS = 1500L
    const val CORRECT_DISPLAY_MS = 900L
    const val WRONG_DISPLAY_MS = 2500L
    const val MISSING_OPTIONS_COUNT = 3

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun pickDistinctItems(
        count: Int,
        catalog: List<EmojiItem> = EmojiCatalog.items,
        excludedIds: Set<String> = emptySet(),
        excludedVisualGroups: Set<String> = emptySet(),
        random: Random = Random.Default
    ): List<EmojiItem> {
        val shuffled = catalog
            .filter { it.id !in excludedIds }
            .filter { it.visualGroup == null || it.visualGroup !in excludedVisualGroups }
            .shuffled(random)

        val picked = mutableListOf<EmojiItem>()
        val usedIds = excludedIds.toMutableSet()
        val usedGroups = excludedVisualGroups.toMutableSet()

        for (candidate in shuffled) {
            if (picked.size >= count) break
            if (candidate.id in usedIds) continue
            val group = candidate.visualGroup
            if (group != null && group in usedGroups) continue

            picked += candidate
            usedIds += candidate.id
            if (group != null) usedGroups += group
        }

        require(picked.size == count) {
            "Not enough visually distinct emojis to pick $count items (found ${picked.size})"
        }
        return picked
    }

    fun pickNextTaskType(
        enabledTypes: Set<WhatChangedTaskType>,
        recentTypes: List<WhatChangedTaskType> = emptyList(),
        random: Random = Random.Default,
        avoidSameTypeStreak: Boolean = true
    ): WhatChangedTaskType {
        val allowed = enabledTypes.ifEmpty { WhatChangedSettings.DEFAULT_ENABLED_TYPES }
        if (allowed.size == 1) return allowed.first()

        val lastTwo = recentTypes.takeLast(2)
        val blockedType = if (avoidSameTypeStreak && lastTwo.size == 2 && lastTwo[0] == lastTwo[1]) {
            lastTwo[0]
        } else {
            null
        }

        val candidates = if (blockedType != null && blockedType in allowed && allowed.size > 1) {
            allowed.filter { it != blockedType }
        } else {
            allowed.toList()
        }
        return candidates[random.nextInt(candidates.size)]
    }

    fun generateTask(
        itemCount: Int,
        type: WhatChangedTaskType,
        random: Random = Random.Default,
        missingOptionsCount: Int = MISSING_OPTIONS_COUNT,
        enabledCategories: Set<EmojiCategory> = EmojiCategory.entries.toSet()
    ): WhatChangedTask {
        val safeCount = itemCount.coerceIn(
            WhatChangedSettings.MIN_ITEM_COUNT,
            WhatChangedSettings.MAX_ITEM_COUNT
        )
        val safeMissingOptionsCount = missingOptionsCount.coerceIn(
            WhatChangedSettings.MIN_MISSING_OPTIONS_COUNT,
            WhatChangedSettings.MAX_MISSING_OPTIONS_COUNT
        )
        val filteredCatalog = EmojiCatalog.items.filter { it.category in enabledCategories }
        val neededDistinct = when (type) {
            WhatChangedTaskType.MISSING -> safeCount + safeMissingOptionsCount - 1
            WhatChangedTaskType.REPLACED -> safeCount + 1
            WhatChangedTaskType.SWAPPED -> safeCount
        }
        val catalog = if (distinctGroupCapacity(filteredCatalog) >= neededDistinct) {
            filteredCatalog
        } else {
            EmojiCatalog.items
        }
        val original = pickDistinctItems(count = safeCount, catalog = catalog, random = random)
        val originalEmojis = original.map { it.emoji }
        val originalIds = original.map { it.id }
        val usedIds = originalIds.toSet()
        val usedGroups = original.mapNotNull { it.visualGroup }.toSet()

        return when (type) {
            WhatChangedTaskType.MISSING -> {
                val missingIdx = random.nextInt(safeCount)
                val answerItem = original[missingIdx]
                val distractors = pickDistinctItems(
                    count = safeMissingOptionsCount - 1,
                    catalog = catalog,
                    excludedIds = usedIds,
                    excludedVisualGroups = usedGroups,
                    random = random
                )
                val options = (listOf(answerItem) + distractors).shuffled(random)
                val changed = originalEmojis.toMutableList().apply {
                    this[missingIdx] = MISSING_PLACEHOLDER
                }
                WhatChangedTask(
                    type = type,
                    originalItems = originalEmojis,
                    originalIds = originalIds,
                    changedItems = changed,
                    missingIndex = missingIdx,
                    missingAnswerEmoji = answerItem.emoji,
                    missingAnswerId = answerItem.id,
                    missingOptions = options.map { it.emoji },
                    missingOptionIds = options.map { it.id }
                )
            }

            WhatChangedTaskType.SWAPPED -> {
                val firstIdx = random.nextInt(safeCount)
                var secondIdx = random.nextInt(safeCount - 1)
                if (secondIdx >= firstIdx) secondIdx += 1
                val low = minOf(firstIdx, secondIdx)
                val high = maxOf(firstIdx, secondIdx)
                val changed = originalEmojis.toMutableList().apply {
                    val tmp = this[low]
                    this[low] = this[high]
                    this[high] = tmp
                }
                WhatChangedTask(
                    type = type,
                    originalItems = originalEmojis,
                    originalIds = originalIds,
                    changedItems = changed,
                    swappedIndices = listOf(low, high)
                )
            }

            WhatChangedTaskType.REPLACED -> {
                val replacedIdx = random.nextInt(safeCount)
                val fromItem = original[replacedIdx]
                val replacement = pickDistinctItems(
                    count = 1,
                    catalog = catalog,
                    excludedIds = usedIds,
                    excludedVisualGroups = usedGroups,
                    random = random
                ).first()
                val changed = originalEmojis.toMutableList().apply {
                    this[replacedIdx] = replacement.emoji
                }
                WhatChangedTask(
                    type = type,
                    originalItems = originalEmojis,
                    originalIds = originalIds,
                    changedItems = changed,
                    replacedIndex = replacedIdx,
                    replacedFromEmoji = fromItem.emoji,
                    replacedToEmoji = replacement.emoji,
                    replacedFromId = fromItem.id,
                    replacedToId = replacement.id
                )
            }
        }
    }

    fun createNewGame(
        settings: WhatChangedSettings,
        random: Random = Random.Default
    ): WhatChangedGameState {
        val safe = settings.sanitized()
        val taskType = pickNextTaskType(
            enabledTypes = safe.enabledTypes,
            recentTypes = emptyList(),
            random = random,
            avoidSameTypeStreak = safe.avoidSameTypeStreak
        )
        val task = generateTask(
            itemCount = safe.itemCount,
            type = taskType,
            random = random,
            missingOptionsCount = safe.missingOptionsCount,
            enabledCategories = safe.enabledCategories
        )
        return WhatChangedGameState(
            itemCount = safe.itemCount,
            enabledTypes = safe.enabledTypes,
            memorizeSeconds = safe.memorizeSeconds,
            requiredStars = safe.requiredStars,
            earnedStars = 0,
            phase = WhatChangedPhase.MEMORIZE,
            currentTask = task,
            selectedIndices = emptySet(),
            selectedOption = null,
            recentTypes = listOf(task.type),
            lastAnswerCorrect = null
        )
    }

    fun matchesSettings(
        state: WhatChangedGameState,
        settings: WhatChangedSettings
    ): Boolean {
        val safe = settings.sanitized()
        return state.itemCount == safe.itemCount &&
            state.enabledTypes == safe.enabledTypes &&
            state.memorizeSeconds == safe.memorizeSeconds &&
            state.requiredStars == safe.requiredStars
    }

    fun advanceToCurtain(state: WhatChangedGameState): WhatChangedGameState {
        if (state.phase != WhatChangedPhase.MEMORIZE) return state
        return state.copy(phase = WhatChangedPhase.CURTAIN)
    }

    fun advanceToAnswer(state: WhatChangedGameState): WhatChangedGameState {
        if (state.phase != WhatChangedPhase.CURTAIN && state.phase != WhatChangedPhase.MEMORIZE) {
            return state
        }
        return state.copy(phase = WhatChangedPhase.ANSWER)
    }

    fun selectMissingOption(
        state: WhatChangedGameState,
        optionEmoji: String
    ): WhatChangedAnswerResult {
        if (state.phase != WhatChangedPhase.ANSWER || state.currentTask.type != WhatChangedTaskType.MISSING) {
            return WhatChangedAnswerResult(state = state, answered = false)
        }
        val expectedEmoji = state.currentTask.missingAnswerEmoji
        val isCorrect = optionEmoji == expectedEmoji
        val optionIndex = state.currentTask.missingOptions.indexOf(optionEmoji)
        val selectedId = if (optionIndex >= 0) {
            state.currentTask.missingOptionIds.getOrNull(optionIndex) ?: optionEmoji
        } else {
            optionEmoji
        }
        val updatedState = state.copy(
            earnedStars = if (isCorrect) (state.earnedStars + 1).coerceAtMost(state.requiredStars) else state.earnedStars,
            phase = if (isCorrect) WhatChangedPhase.CORRECT else WhatChangedPhase.WRONG,
            selectedOption = optionEmoji,
            lastAnswerCorrect = isCorrect
        )
        return WhatChangedAnswerResult(
            state = updatedState,
            answered = true,
            isCorrect = isCorrect,
            expected = state.currentTask.missingAnswerId ?: expectedEmoji,
            selected = selectedId
        )
    }

    fun toggleSwappedIndex(
        state: WhatChangedGameState,
        index: Int
    ): WhatChangedAnswerResult {
        if (state.phase != WhatChangedPhase.ANSWER || state.currentTask.type != WhatChangedTaskType.SWAPPED) {
            return WhatChangedAnswerResult(state = state, answered = false)
        }
        if (index !in state.currentTask.changedItems.indices) {
            return WhatChangedAnswerResult(state = state, answered = false)
        }
        val updatedSelection = if (index in state.selectedIndices) {
            state.selectedIndices - index
        } else {
            state.selectedIndices + index
        }
        if (updatedSelection.size < 2) {
            return WhatChangedAnswerResult(
                state = state.copy(selectedIndices = updatedSelection),
                answered = false
            )
        }
        val expectedSet = state.currentTask.swappedIndices.toSet()
        val isCorrect = updatedSelection == expectedSet
        val expectedLabel = state.currentTask.swappedIndices.sorted().joinToString(",")
        val selectedLabel = updatedSelection.sorted().joinToString(",")
        val updatedState = state.copy(
            earnedStars = if (isCorrect) (state.earnedStars + 1).coerceAtMost(state.requiredStars) else state.earnedStars,
            phase = if (isCorrect) WhatChangedPhase.CORRECT else WhatChangedPhase.WRONG,
            selectedIndices = updatedSelection,
            lastAnswerCorrect = isCorrect
        )
        return WhatChangedAnswerResult(
            state = updatedState,
            answered = true,
            isCorrect = isCorrect,
            expected = expectedLabel,
            selected = selectedLabel
        )
    }

    fun selectReplacedIndex(
        state: WhatChangedGameState,
        index: Int
    ): WhatChangedAnswerResult {
        if (state.phase != WhatChangedPhase.ANSWER || state.currentTask.type != WhatChangedTaskType.REPLACED) {
            return WhatChangedAnswerResult(state = state, answered = false)
        }
        if (index !in state.currentTask.changedItems.indices) {
            return WhatChangedAnswerResult(state = state, answered = false)
        }
        val expectedIndex = state.currentTask.replacedIndex
        val isCorrect = index == expectedIndex
        val updatedState = state.copy(
            earnedStars = if (isCorrect) (state.earnedStars + 1).coerceAtMost(state.requiredStars) else state.earnedStars,
            phase = if (isCorrect) WhatChangedPhase.CORRECT else WhatChangedPhase.WRONG,
            selectedIndices = setOf(index),
            lastAnswerCorrect = isCorrect
        )
        return WhatChangedAnswerResult(
            state = updatedState,
            answered = true,
            isCorrect = isCorrect,
            expected = state.currentTask.replacedToId ?: expectedIndex?.toString(),
            selected = if (index == expectedIndex) {
                state.currentTask.replacedToId ?: index.toString()
            } else {
                state.currentTask.originalIds.getOrNull(index) ?: index.toString()
            }
        )
    }

    fun nextTask(
        state: WhatChangedGameState,
        random: Random = Random.Default,
        settings: WhatChangedSettings? = null
    ): WhatChangedGameState {
        if (state.isCompleted) return state
        val safe = settings?.sanitized()
        val nextType = pickNextTaskType(
            enabledTypes = state.enabledTypes,
            recentTypes = state.recentTypes,
            random = random,
            avoidSameTypeStreak = safe?.avoidSameTypeStreak ?: true
        )
        val task = generateTask(
            itemCount = state.itemCount,
            type = nextType,
            random = random,
            missingOptionsCount = safe?.missingOptionsCount ?: MISSING_OPTIONS_COUNT,
            enabledCategories = safe?.enabledCategories ?: EmojiCategory.entries.toSet()
        )
        return state.copy(
            phase = WhatChangedPhase.MEMORIZE,
            currentTask = task,
            selectedIndices = emptySet(),
            selectedOption = null,
            recentTypes = (state.recentTypes + task.type).takeLast(2),
            lastAnswerCorrect = null
        )
    }

    fun encodeState(state: WhatChangedGameState): String =
        json.encodeToString(state)

    fun decodeState(raw: String?): WhatChangedGameState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<WhatChangedGameState>(raw)
        }.getOrNull()
    }

    fun difficultyParamsJson(state: WhatChangedGameState): String =
        """{"itemCount":${state.itemCount},"memorizeSeconds":${state.memorizeSeconds},"requiredStars":${state.requiredStars}}"""

    private fun distinctGroupCapacity(catalog: List<EmojiItem>): Int {
        var count = 0
        val seenGroups = mutableSetOf<String>()
        for (item in catalog) {
            val group = item.visualGroup
            if (group == null) {
                count++
            } else if (seenGroups.add(group)) {
                count++
            }
        }
        return count
    }
}
