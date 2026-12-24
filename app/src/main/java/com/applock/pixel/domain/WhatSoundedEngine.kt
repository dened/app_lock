package com.applock.pixel.domain

import com.applock.pixel.data.WhatSoundedSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
enum class WhatSoundedPhase {
    LISTENING,
    CHOOSING,
    CORRECT,
    WRONG
}

@Serializable
data class WhatSoundedLevelConfig(
    val level: Int,
    val soundCount: Int,
    val choiceCount: Int,
    val sameGroup: Boolean
)

@Serializable
data class WhatSoundedGameState(
    val level: Int,
    val maxLevel: Int,
    val requiredStars: Int,
    val earnedStars: Int = 0,
    val targetSoundIds: List<String>,
    val choiceSoundIds: List<String>,
    val selectedSoundIds: List<String> = emptyList(),
    val previousTargetIds: List<String> = emptyList(),
    val replayCount: Int = 0,
    val isInputLocked: Boolean = false,
    val phase: WhatSoundedPhase = WhatSoundedPhase.LISTENING
) {
    val isCompleted: Boolean
        get() = earnedStars >= requiredStars
}

data class WhatSoundedTapResult(
    val state: WhatSoundedGameState,
    val isIgnored: Boolean = false,
    val isCorrect: Boolean? = null,
    val taskFinished: Boolean = false,
    val isCompleted: Boolean = false,
    val expectedSoundId: String? = null,
    val selectedSoundId: String? = null
)

/**
 * Pure Kotlin domain engine for the "What Sounded?" mini-game.
 */
object WhatSoundedEngine {

    const val INITIAL_LISTEN_DELAY_MS = 1000L
    const val SOUND_GAP_MS = 700L
    const val CORRECT_DISPLAY_MS = 1200L
    const val WRONG_DISPLAY_MS = 1500L

    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun levelConfig(level: Int): WhatSoundedLevelConfig =
        when (level.coerceIn(WhatSoundedSettings.MIN_LEVEL, WhatSoundedSettings.MAX_LEVEL)) {
            1 -> WhatSoundedLevelConfig(level = 1, soundCount = 1, choiceCount = 2, sameGroup = false)
            2 -> WhatSoundedLevelConfig(level = 2, soundCount = 1, choiceCount = 4, sameGroup = false)
            3 -> WhatSoundedLevelConfig(level = 3, soundCount = 1, choiceCount = 4, sameGroup = true)
            4 -> WhatSoundedLevelConfig(level = 4, soundCount = 2, choiceCount = 4, sameGroup = false)
            else -> WhatSoundedLevelConfig(level = 5, soundCount = 3, choiceCount = 6, sameGroup = false)
        }

    fun effectiveConfig(settings: WhatSoundedSettings, level: Int = settings.currentLevel): WhatSoundedLevelConfig {
        val safe = settings.sanitized()
        return if (safe.useCustomDifficulty) {
            WhatSoundedLevelConfig(
                level = level.coerceIn(WhatSoundedSettings.MIN_LEVEL, safe.maxLevel),
                soundCount = safe.customSoundCount,
                choiceCount = safe.customChoiceCount,
                sameGroup = safe.customSameGroup
            )
        } else {
            levelConfig(level)
        }
    }

    fun resolveCatalog(
        enabledGroups: Set<String>,
        config: WhatSoundedLevelConfig,
        baseCatalog: List<SoundItem> = SoundCatalog.items
    ): List<SoundItem> {
        val filtered = baseCatalog.filter { it.group in enabledGroups }
        val hasEnough = if (config.sameGroup) {
            filtered.groupBy { it.group }.any { it.value.size >= config.choiceCount }
        } else {
            filtered.size >= config.choiceCount
        }
        return if (hasEnough) filtered else baseCatalog
    }

    fun createNewGame(
        settings: WhatSoundedSettings,
        catalog: List<SoundItem> = SoundCatalog.items,
        random: Random = Random.Default
    ): WhatSoundedGameState {
        val safe = settings.sanitized()
        val config = effectiveConfig(safe, safe.currentLevel)
        val effectiveCatalog = resolveCatalog(safe.enabledGroups, config, catalog)
        val (targets, choices) = generateTask(
            level = safe.currentLevel,
            previousTargetIds = emptyList(),
            catalog = effectiveCatalog,
            configOverride = config,
            random = random
        )
        return WhatSoundedGameState(
            level = safe.currentLevel,
            maxLevel = safe.maxLevel,
            requiredStars = safe.requiredStars,
            earnedStars = 0,
            targetSoundIds = targets,
            choiceSoundIds = choices,
            selectedSoundIds = emptyList(),
            previousTargetIds = emptyList(),
            replayCount = 0,
            isInputLocked = false,
            phase = WhatSoundedPhase.LISTENING
        )
    }

    fun generateTask(
        level: Int,
        previousTargetIds: List<String> = emptyList(),
        catalog: List<SoundItem> = SoundCatalog.items,
        configOverride: WhatSoundedLevelConfig? = null,
        random: Random = Random.Default
    ): Pair<List<String>, List<String>> {
        val config = configOverride ?: levelConfig(level)
        val previousPrimaryTarget = previousTargetIds.firstOrNull()

        val selectedChoices: List<SoundItem> = if (config.sameGroup) {
            pickSameGroupChoices(catalog, config.choiceCount, previousPrimaryTarget, random)
        } else {
            pickDifferentGroupChoices(catalog, config.choiceCount, random)
        }

        val choiceIds = selectedChoices.map { it.id }.shuffled(random)
        val targets = pickTargets(
            choiceIds = choiceIds,
            soundCount = config.soundCount,
            previousTargetIds = previousTargetIds,
            random = random
        )
        return targets to choiceIds
    }

    private fun pickSameGroupChoices(
        catalog: List<SoundItem>,
        choiceCount: Int,
        previousPrimaryTarget: String?,
        random: Random
    ): List<SoundItem> {
        val eligibleGroups = catalog
            .groupBy { it.group }
            .filter { (_, groupItems) -> groupItems.size >= choiceCount }
            .values
            .toList()
        require(eligibleGroups.isNotEmpty()) {
            "Need at least one group with $choiceCount items for same-group level"
        }

        // Prefer groups that have enough items distinct from previousPrimaryTarget
        val group = eligibleGroups[random.nextInt(eligibleGroups.size)]
        val shuffled = group.shuffled(random)
        val taken = shuffled.take(choiceCount)

        // Ensure at least one item differs from previousPrimaryTarget (guaranteed since choiceCount >= 2)
        if (taken.all { it.id == previousPrimaryTarget }) {
            return group.filter { it.id != previousPrimaryTarget }.take(choiceCount)
        }
        return taken
    }

    private fun pickDifferentGroupChoices(
        catalog: List<SoundItem>,
        choiceCount: Int,
        random: Random
    ): List<SoundItem> {
        require(catalog.size >= choiceCount) {
            "Need at least $choiceCount items in catalog, got ${catalog.size}"
        }
        val byGroup = catalog.groupBy { it.group }
        val groupKeys = byGroup.keys.shuffled(random)
        val result = ArrayList<SoundItem>(choiceCount)
        val usedIds = HashSet<String>()

        // Pick one random item from each distinct group first
        for (groupKey in groupKeys) {
            if (result.size >= choiceCount) break
            val groupItems = byGroup.getValue(groupKey)
            val chosen = groupItems[random.nextInt(groupItems.size)]
            result.add(chosen)
            usedIds.add(chosen.id)
        }

        // If choiceCount exceeds number of groups (e.g. level 5 with 6 choices and 5 groups),
        // fill remaining slots from unused items
        if (result.size < choiceCount) {
            val remaining = catalog.filter { it.id !in usedIds }.shuffled(random)
            for (item in remaining) {
                if (result.size >= choiceCount) break
                result.add(item)
                usedIds.add(item.id)
            }
        }
        return result
    }

    private fun pickTargets(
        choiceIds: List<String>,
        soundCount: Int,
        previousTargetIds: List<String>,
        random: Random
    ): List<String> {
        val previousPrimary = previousTargetIds.firstOrNull()
        val firstPool = choiceIds.filter { it != previousPrimary }.ifEmpty { choiceIds }
        val first = firstPool[random.nextInt(firstPool.size)]

        if (soundCount <= 1) return listOf(first)

        val remaining = choiceIds.filter { it != first }.shuffled(random)
        val targets = mutableListOf(first)
        for (i in 1 until soundCount) {
            val next = remaining.getOrNull(i - 1) ?: choiceIds[random.nextInt(choiceIds.size)]
            targets.add(next)
        }

        // Ensure we don't repeat the exact previous sequence if avoidable
        if (targets == previousTargetIds && remaining.size >= soundCount - 1) {
            val reversedTail = targets.subList(1, targets.size).reversed()
            val candidate = listOf(targets[0]) + reversedTail
            if (candidate != previousTargetIds) return candidate
        }
        return targets
    }

    fun matchesSettings(
        state: WhatSoundedGameState,
        settings: WhatSoundedSettings
    ): Boolean {
        val safe = settings.sanitized()
        val config = effectiveConfig(safe, state.level)
        return state.requiredStars == safe.requiredStars &&
            state.maxLevel == safe.maxLevel &&
            state.level in WhatSoundedSettings.MIN_LEVEL..safe.maxLevel &&
            state.targetSoundIds.size == config.soundCount &&
            state.choiceSoundIds.size == config.choiceCount
    }

    fun onListeningFinished(state: WhatSoundedGameState): WhatSoundedGameState {
        if (state.phase != WhatSoundedPhase.LISTENING) return state
        return state.copy(
            phase = WhatSoundedPhase.CHOOSING,
            isInputLocked = false
        )
    }

    fun onReplayRequested(state: WhatSoundedGameState): WhatSoundedGameState {
        if (state.phase != WhatSoundedPhase.CHOOSING || state.isInputLocked) return state
        return state.copy(
            selectedSoundIds = emptyList(),
            replayCount = state.replayCount + 1,
            phase = WhatSoundedPhase.LISTENING,
            isInputLocked = false
        )
    }

    fun onChoiceTapped(
        state: WhatSoundedGameState,
        soundId: String
    ): WhatSoundedTapResult {
        if (state.phase != WhatSoundedPhase.CHOOSING || state.isInputLocked) {
            return WhatSoundedTapResult(state = state, isIgnored = true)
        }
        if (state.selectedSoundIds.size >= state.targetSoundIds.size) {
            return WhatSoundedTapResult(state = state, isIgnored = true)
        }
        if (soundId !in state.choiceSoundIds) {
            return WhatSoundedTapResult(state = state, isIgnored = true)
        }

        val updatedSelected = state.selectedSoundIds + soundId
        if (updatedSelected.size < state.targetSoundIds.size) {
            return WhatSoundedTapResult(
                state = state.copy(selectedSoundIds = updatedSelected),
                isIgnored = false,
                taskFinished = false
            )
        }

        // All slots filled -> evaluate full answer
        val isMatch = updatedSelected == state.targetSoundIds
        if (isMatch) {
            val updatedStars = (state.earnedStars + 1).coerceAtMost(state.requiredStars)
            val completed = updatedStars >= state.requiredStars
            return WhatSoundedTapResult(
                state = state.copy(
                    selectedSoundIds = updatedSelected,
                    earnedStars = updatedStars,
                    isInputLocked = true,
                    phase = WhatSoundedPhase.CORRECT
                ),
                isIgnored = false,
                isCorrect = true,
                taskFinished = true,
                isCompleted = completed,
                expectedSoundId = state.targetSoundIds.firstOrNull(),
                selectedSoundId = updatedSelected.firstOrNull()
            )
        } else {
            val mismatchIndex = updatedSelected.indices.firstOrNull {
                updatedSelected[it] != state.targetSoundIds.getOrNull(it)
            } ?: 0
            return WhatSoundedTapResult(
                state = state.copy(
                    selectedSoundIds = updatedSelected,
                    isInputLocked = true,
                    phase = WhatSoundedPhase.WRONG
                ),
                isIgnored = false,
                isCorrect = false,
                taskFinished = true,
                isCompleted = false,
                expectedSoundId = state.targetSoundIds.getOrNull(mismatchIndex),
                selectedSoundId = updatedSelected.getOrNull(mismatchIndex)
            )
        }
    }

    fun onAdvanceToNextTask(
        state: WhatSoundedGameState,
        newLevel: Int = state.level,
        settings: WhatSoundedSettings? = null,
        catalog: List<SoundItem> = SoundCatalog.items,
        random: Random = Random.Default
    ): WhatSoundedGameState {
        if (state.isCompleted) return state
        if (state.phase != WhatSoundedPhase.CORRECT && state.phase != WhatSoundedPhase.WRONG) {
            return state
        }
        val safeLevel = newLevel.coerceIn(WhatSoundedSettings.MIN_LEVEL, state.maxLevel)
        val config = settings?.let { effectiveConfig(it, safeLevel) }
        val effectiveCatalog = if (settings != null && config != null) {
            resolveCatalog(settings.sanitized().enabledGroups, config, catalog)
        } else {
            catalog
        }
        val (nextTargets, nextChoices) = generateTask(
            level = safeLevel,
            previousTargetIds = state.targetSoundIds,
            catalog = effectiveCatalog,
            configOverride = config,
            random = random
        )
        return state.copy(
            level = safeLevel,
            previousTargetIds = state.targetSoundIds,
            targetSoundIds = nextTargets,
            choiceSoundIds = nextChoices,
            selectedSoundIds = emptyList(),
            replayCount = 0,
            isInputLocked = false,
            phase = WhatSoundedPhase.LISTENING
        )
    }

    fun encodeState(state: WhatSoundedGameState): String =
        json.encodeToString(state)

    fun decodeState(raw: String?): WhatSoundedGameState? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<WhatSoundedGameState>(raw)
        }.getOrNull()
    }

    fun difficultyParamsJson(state: WhatSoundedGameState): String {
        val config = levelConfig(state.level)
        return """{"level":${state.level},"soundCount":${config.soundCount},"choiceCount":${config.choiceCount},"sameGroup":${config.sameGroup},"requiredStars":${state.requiredStars}}"""
    }
}
