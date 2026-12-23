package com.applock.pixel.domain

import com.applock.pixel.data.WhatSoundedSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WhatSoundedEngineTest {

    @Test
    fun `sound catalog has 20 unique items with valid resources and enough similar items`() {
        val items = SoundCatalog.items
        assertEquals(20, items.size)

        val ids = items.map { it.id }
        assertEquals(20, ids.distinct().size)

        items.forEach { item ->
            assertTrue("Missing soundResId for ${item.id}", item.soundResId != 0)
            assertTrue("Missing imageResId for ${item.id}", item.imageResId != 0)
            assertTrue("Blank group for ${item.id}", item.group.isNotBlank())
            assertTrue("Blank soundName for ${item.id}", item.soundName.isNotBlank())
            assertTrue("Blank imageName for ${item.id}", item.imageName.isNotBlank())
            assertEquals(item, SoundCatalog.byId(item.id))
        }

        // Level 3 requires groups with at least 4 items
        assertTrue(SoundCatalog.byGroup("animals").size >= 4)
        assertTrue(SoundCatalog.byGroup("transport").size >= 4)
        assertTrue(SoundCatalog.byGroup("household").size >= 4)
        assertTrue(SoundCatalog.similarEligibleGroups.containsAll(listOf("animals", "transport", "household")))
    }

    @Test
    fun `all 5 levels match TZ counts and grouping rules`() {
        val random = Random(42)

        // Level 1: 1 sound, 2 choices, different groups
        repeat(20) {
            val (targets, choices) = WhatSoundedEngine.generateTask(level = 1, random = random)
            assertEquals(1, targets.size)
            assertEquals(2, choices.size)
            assertTrue(choices.containsAll(targets))
            val groups = choices.mapNotNull { SoundCatalog.byId(it)?.group }
            assertEquals(2, groups.distinct().size)
        }

        // Level 2: 1 sound, 4 choices, different groups
        repeat(20) {
            val (targets, choices) = WhatSoundedEngine.generateTask(level = 2, random = random)
            assertEquals(1, targets.size)
            assertEquals(4, choices.size)
            assertTrue(choices.containsAll(targets))
            val groups = choices.mapNotNull { SoundCatalog.byId(it)?.group }
            assertEquals(4, groups.distinct().size)
        }

        // Level 3: 1 sound, 4 choices, SAME group (similar sounds)
        repeat(20) {
            val (targets, choices) = WhatSoundedEngine.generateTask(level = 3, random = random)
            assertEquals(1, targets.size)
            assertEquals(4, choices.size)
            assertTrue(choices.containsAll(targets))
            val groups = choices.mapNotNull { SoundCatalog.byId(it)?.group }
            assertEquals(1, groups.distinct().size)
        }

        // Level 4: 2 sounds, 4 choices, different groups
        repeat(20) {
            val (targets, choices) = WhatSoundedEngine.generateTask(level = 4, random = random)
            assertEquals(2, targets.size)
            assertEquals(4, choices.size)
            assertTrue(choices.containsAll(targets))
            val groups = choices.mapNotNull { SoundCatalog.byId(it)?.group }
            assertEquals(4, groups.distinct().size)
        }

        // Level 5: 3 sounds, 6 choices, maximum distinct groups (all 5 groups represented)
        repeat(20) {
            val (targets, choices) = WhatSoundedEngine.generateTask(level = 5, random = random)
            assertEquals(3, targets.size)
            assertEquals(6, choices.size)
            assertTrue(choices.containsAll(targets))
            val groups = choices.mapNotNull { SoundCatalog.byId(it)?.group }
            assertEquals(5, groups.distinct().size)
        }
    }

    @Test
    fun `target sound never repeats twice in a row across all levels`() {
        val random = Random(123)
        for (level in 1..5) {
            var previousTargets = emptyList<String>()
            repeat(30) {
                val (targets, _) = WhatSoundedEngine.generateTask(
                    level = level,
                    previousTargetIds = previousTargets,
                    random = random
                )
                if (previousTargets.isNotEmpty()) {
                    assertNotEquals(
                        "Primary target repeated on level $level",
                        previousTargets.first(),
                        targets.first()
                    )
                    assertNotEquals(
                        "Target sequence repeated on level $level",
                        previousTargets,
                        targets
                    )
                }
                previousTargets = targets
            }
        }
    }

    @Test
    fun `levels 4 and 5 evaluate answer only after all slots are filled`() {
        val state4 = WhatSoundedGameState(
            level = 4,
            maxLevel = 5,
            requiredStars = 3,
            earnedStars = 0,
            targetSoundIds = listOf("dog", "car"),
            choiceSoundIds = listOf("dog", "car", "bell", "rain"),
            phase = WhatSoundedPhase.CHOOSING
        )

        // First tap (even if wrong!) must NOT finish the task yet
        val tap1 = WhatSoundedEngine.onChoiceTapped(state4, "car")
        assertFalse(tap1.isIgnored)
        assertFalse(tap1.taskFinished)
        assertEquals(WhatSoundedPhase.CHOOSING, tap1.state.phase)
        assertEquals(listOf("car"), tap1.state.selectedSoundIds)

        // Second tap fills all slots -> evaluated as wrong (order matters!)
        val tap2 = WhatSoundedEngine.onChoiceTapped(tap1.state, "dog")
        assertFalse(tap2.isIgnored)
        assertTrue(tap2.taskFinished)
        assertEquals(false, tap2.isCorrect)
        assertEquals(WhatSoundedPhase.WRONG, tap2.state.phase)
        assertEquals(0, tap2.state.earnedStars)
        assertEquals("dog", tap2.expectedSoundId)
        assertEquals("car", tap2.selectedSoundId)

        // Correct order earns a star
        val ok1 = WhatSoundedEngine.onChoiceTapped(state4, "dog")
        assertFalse(ok1.taskFinished)
        val ok2 = WhatSoundedEngine.onChoiceTapped(ok1.state, "car")
        assertTrue(ok2.taskFinished)
        assertEquals(true, ok2.isCorrect)
        assertEquals(WhatSoundedPhase.CORRECT, ok2.state.phase)
        assertEquals(1, ok2.state.earnedStars)
    }

    @Test
    fun `level 5 requires all 3 slots before evaluation`() {
        val state5 = WhatSoundedGameState(
            level = 5,
            maxLevel = 5,
            requiredStars = 3,
            earnedStars = 0,
            targetSoundIds = listOf("dog", "car", "bell"),
            choiceSoundIds = listOf("dog", "car", "bell", "rain", "drum", "cat"),
            phase = WhatSoundedPhase.CHOOSING
        )

        val t1 = WhatSoundedEngine.onChoiceTapped(state5, "dog")
        assertFalse(t1.taskFinished)
        val t2 = WhatSoundedEngine.onChoiceTapped(t1.state, "car")
        assertFalse(t2.taskFinished)
        val t3 = WhatSoundedEngine.onChoiceTapped(t2.state, "bell")
        assertTrue(t3.taskFinished)
        assertEquals(true, t3.isCorrect)
        assertEquals(1, t3.state.earnedStars)
    }

    @Test
    fun `ignores taps during LISTENING and protects against rapid double taps`() {
        val listening = WhatSoundedGameState(
            level = 1,
            maxLevel = 5,
            requiredStars = 3,
            earnedStars = 0,
            targetSoundIds = listOf("dog"),
            choiceSoundIds = listOf("dog", "car"),
            phase = WhatSoundedPhase.LISTENING
        )

        val ignoredListening = WhatSoundedEngine.onChoiceTapped(listening, "dog")
        assertTrue(ignoredListening.isIgnored)
        assertEquals(0, ignoredListening.state.earnedStars)

        val choosing = WhatSoundedEngine.onListeningFinished(listening)
        assertEquals(WhatSoundedPhase.CHOOSING, choosing.phase)

        val firstTap = WhatSoundedEngine.onChoiceTapped(choosing, "dog")
        assertFalse(firstTap.isIgnored)
        assertTrue(firstTap.state.isInputLocked)
        assertEquals(1, firstTap.state.earnedStars)
        assertEquals(WhatSoundedPhase.CORRECT, firstTap.state.phase)

        // Rapid second tap must be ignored
        val secondTap = WhatSoundedEngine.onChoiceTapped(firstTap.state, "dog")
        assertTrue(secondTap.isIgnored)
        assertEquals(1, secondTap.state.earnedStars)
    }

    @Test
    fun `wrong answer preserves stars and game completes only when earnedStars reaches requiredStars`() {
        var state = WhatSoundedGameState(
            level = 1,
            maxLevel = 5,
            requiredStars = 2,
            earnedStars = 1,
            targetSoundIds = listOf("dog"),
            choiceSoundIds = listOf("dog", "car"),
            phase = WhatSoundedPhase.CHOOSING
        )

        val wrong = WhatSoundedEngine.onChoiceTapped(state, "car")
        assertTrue(wrong.taskFinished)
        assertEquals(false, wrong.isCorrect)
        assertFalse(wrong.isCompleted)
        assertEquals(1, wrong.state.earnedStars)
        assertFalse(wrong.state.isCompleted)

        // Advance to next task
        val next = WhatSoundedEngine.onAdvanceToNextTask(wrong.state, random = Random(7))
        assertEquals(WhatSoundedPhase.LISTENING, next.phase)
        assertEquals(1, next.earnedStars)
        assertTrue(next.selectedSoundIds.isEmpty())

        // Earn final star
        val choosingNext = WhatSoundedEngine.onListeningFinished(next)
        val correct = WhatSoundedEngine.onChoiceTapped(choosingNext, choosingNext.targetSoundIds.first())
        assertTrue(correct.taskFinished)
        assertEquals(true, correct.isCorrect)
        assertTrue(correct.isCompleted)
        assertTrue(correct.state.isCompleted)
        assertEquals(2, correct.state.earnedStars)
    }

    @Test
    fun `state serialization round trip preserves all fields`() {
        val original = WhatSoundedGameState(
            level = 3,
            maxLevel = 5,
            requiredStars = 4,
            earnedStars = 2,
            targetSoundIds = listOf("car"),
            choiceSoundIds = listOf("car", "train", "motorcycle", "airplane"),
            selectedSoundIds = emptyList(),
            previousTargetIds = listOf("dog"),
            replayCount = 2,
            isInputLocked = false,
            phase = WhatSoundedPhase.CHOOSING
        )

        val encoded = WhatSoundedEngine.encodeState(original)
        val decoded = WhatSoundedEngine.decodeState(encoded)
        assertNotNull(decoded)
        assertEquals(original, decoded)
        assertNull(WhatSoundedEngine.decodeState(""))
        assertNull(WhatSoundedEngine.decodeState("{invalid"))
    }

    @Test
    fun `settings sanitized clamps currentLevel to maxLevel`() {
        val raw = WhatSoundedSettings(
            requiredStars = 99,
            maxLevel = 3,
            currentLevel = 5,
            guessThresholdMs = -10L
        )
        val safe = raw.sanitized()
        assertEquals(WhatSoundedSettings.MAX_REQUIRED_STARS, safe.requiredStars)
        assertEquals(3, safe.maxLevel)
        assertEquals(3, safe.currentLevel)
        assertEquals(0L, safe.guessThresholdMs)
    }
}
