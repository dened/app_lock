package com.applock.pixel.data

import com.applock.pixel.domain.EmojiCatalog
import com.applock.pixel.domain.EmojiCategory
import com.applock.pixel.domain.MathProblemGenerator
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.MemoryGameEngine
import com.applock.pixel.domain.MusicalAnimalsEngine
import com.applock.pixel.domain.SoundCatalog
import com.applock.pixel.domain.WhatChangedEngine
import com.applock.pixel.domain.WhatChangedPhase
import com.applock.pixel.domain.WhatChangedTaskType
import com.applock.pixel.domain.WhatSoundedEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AllGamesSettingsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun memorySettings_sanitizesAndTogglesCategories() {
        val raw = MemorySettings(
            columns = 99,
            rows = 1,
            mismatchDelayMs = 10L,
            completionDelayMs = 9999L,
            previewSeconds = 42,
            enabledCategories = emptySet()
        ).sanitized()

        assertEquals(8, raw.columns)
        assertEquals(2, raw.rows)
        assertEquals(MemorySettings.MIN_MISMATCH_DELAY_MS, raw.mismatchDelayMs)
        assertEquals(MemorySettings.MAX_COMPLETION_DELAY_MS, raw.completionDelayMs)
        assertEquals(MemorySettings.MAX_PREVIEW_SECONDS, raw.previewSeconds)
        assertEquals(MemorySettings.DEFAULT_ENABLED_CATEGORIES, raw.enabledCategories)

        val single = MemorySettings(enabledCategories = setOf(EmojiCategory.FOOD))
        assertEquals(setOf(EmojiCategory.FOOD), single.toggleCategory(EmojiCategory.FOOD).enabledCategories)
    }

    @Test
    fun memoryEngine_respectsSelectedCategoryWhenSufficient() {
        val game = MemoryGameEngine.createNewGame(
            columns = 2,
            rows = 2,
            enabledCategories = setOf(EmojiCategory.FOOD),
            random = Random(42)
        )
        val foodEmojis = EmojiCatalog.byCategory(EmojiCategory.FOOD).map { it.emoji }.toSet()
        assertTrue(game.cards.all { it.emoji in foodEmojis })
    }

    @Test
    fun memoryEngine_fallsBackGracefullyWhenCategoryTooSmall() {
        val game = MemoryGameEngine.createNewGame(
            columns = 6,
            rows = 6,
            enabledCategories = setOf(EmojiCategory.TRANSPORT),
            random = Random(7)
        )
        assertEquals(36, game.cards.size)
        assertEquals(18, game.totalPairs)
    }

    @Test
    fun mathSettings_serializationBackwardCompatAndDoublesToggle() {
        val legacyJson = """{"requiredCount":2,"enabledTypes":["ADDITION"]}"""
        val decoded = json.decodeFromString<MathChallengeSettings>(legacyJson).sanitized()
        assertEquals(MathChallengeSettings.DEFAULT_ADDITION_WEIGHT, decoded.additionWeight)
        assertTrue(decoded.adaptiveEnabled)
        assertFalse(decoded.allowDoublesInAddition)

        val allowDoubles = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.ADDITION),
            additionAddendCount = 2,
            additionAddendOptions = List(MathChallengeSettings.MAX_ADDENDS) { setOf(3) },
            allowDoublesInAddition = true,
            adaptiveEnabled = false
        )
        val problem = MathProblemGenerator.generateAdaptive(allowDoubles, emptyMap(), random = Random(1))
        assertEquals("3 + 3 = ?", problem.expressionText)
    }

    @Test
    fun whatChangedSettings_respectsMissingOptionsCountAndStreakRule() {
        val task = WhatChangedEngine.generateTask(
            itemCount = 4,
            type = WhatChangedTaskType.MISSING,
            missingOptionsCount = 5,
            enabledCategories = setOf(EmojiCategory.ANIMALS, EmojiCategory.FOOD),
            random = Random(11)
        )
        assertEquals(5, task.missingOptions.size)

        val serialized = json.encodeToString(
            WhatChangedSettings(
                missingOptionsCount = 4,
                curtainDurationMs = 2000L,
                avoidSameTypeStreak = false
            )
        )
        val restored = json.decodeFromString<WhatChangedSettings>(serialized).sanitized()
        assertEquals(4, restored.missingOptionsCount)
        assertEquals(2000L, restored.curtainDurationMs)
        assertFalse(restored.avoidSameTypeStreak)
    }

    @Test
    fun musicalAnimalsSettings_respectsAnimalPoolAndErrorThreshold() {
        val settings = MusicalAnimalsSettings(
            animalCount = 3,
            enabledAnimalIds = setOf("dog", "cat", "cow"),
            maxErrorsBeforeNewSequence = 3,
            maxConsecutiveSameAnimal = 1
        ).sanitized()

        val game = MusicalAnimalsEngine.createNewGame(settings, random = Random(9))
        assertEquals(setOf("dog", "cat", "cow"), game.boardAnimalIds.toSet())

        val inputState = MusicalAnimalsEngine.onShowFinished(game)
        val wrongId = inputState.boardAnimalIds.first { it != inputState.currentSequence.first() }
        val r1 = MusicalAnimalsEngine.onAnimalTapped(inputState, wrongId, maxErrorsBeforeNewSequence = 3)
        assertEquals(1, r1.state.errorsOnCurrentSequence)
        assertFalse(r1.taskFinished)
        val r2 = MusicalAnimalsEngine.onAnimalTapped(
            r1.state.copy(phase = com.applock.pixel.domain.MusicalAnimalsPhase.INPUT),
            wrongId,
            maxErrorsBeforeNewSequence = 3
        )
        assertEquals(2, r2.state.errorsOnCurrentSequence)
        assertFalse(r2.taskFinished)
        val r3 = MusicalAnimalsEngine.onAnimalTapped(
            r2.state.copy(phase = com.applock.pixel.domain.MusicalAnimalsPhase.INPUT),
            wrongId,
            maxErrorsBeforeNewSequence = 3
        )
        assertTrue(r3.taskFinished)
        assertFalse(r3.taskSucceeded)
    }

    @Test
    fun whatSoundedSettings_respectsCustomDifficultyAndGroups() {
        val settings = WhatSoundedSettings(
            useCustomDifficulty = true,
            customSoundCount = 2,
            customChoiceCount = 5,
            customSameGroup = true,
            enabledGroups = setOf("animals", "transport")
        ).sanitized()

        val state = WhatSoundedEngine.createNewGame(settings, random = Random(123))
        assertEquals(2, state.targetSoundIds.size)
        assertEquals(5, state.choiceSoundIds.size)
        assertTrue(WhatSoundedEngine.matchesSettings(state, settings))

        val groupsUsed = state.choiceSoundIds.mapNotNull { SoundCatalog.byId(it)?.group }.toSet()
        assertEquals(1, groupsUsed.size)
        assertTrue(groupsUsed.first() in setOf("animals", "transport"))
    }
}
