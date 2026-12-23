package com.applock.pixel.domain

import com.applock.pixel.data.WhatChangedSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WhatChangedEngineTest {

    @Test
    fun `all combinations of itemCount 3 to 6 and task types generate valid tasks`() {
        val random = Random(42)
        for (itemCount in 3..6) {
            for (type in WhatChangedTaskType.entries) {
                repeat(25) {
                    val task = WhatChangedEngine.generateTask(itemCount, type, random)
                    assertEquals(type, task.type)
                    assertEquals(itemCount, task.originalItems.size)
                    assertEquals(itemCount, task.originalIds.size)
                    assertEquals(itemCount, task.changedItems.size)

                    // No duplicate items in original board
                    assertEquals(itemCount, task.originalIds.distinct().size)
                    assertEquals(itemCount, task.originalItems.distinct().size)

                    // No duplicate non-null visualGroup in original board
                    val groups = task.originalIds.mapNotNull { EmojiCatalog.byId(it)?.visualGroup }
                    assertEquals(groups.size, groups.distinct().size)

                    when (type) {
                        WhatChangedTaskType.MISSING -> {
                            val idx = requireNotNull(task.missingIndex)
                            assertTrue(idx in 0 until itemCount)
                            assertEquals(WhatChangedEngine.MISSING_PLACEHOLDER, task.changedItems[idx])
                            assertEquals(3, task.missingOptions.size)
                            assertEquals(3, task.missingOptions.distinct().size)
                            assertTrue(task.missingAnswerEmoji in task.missingOptions)
                            assertEquals(task.originalItems[idx], task.missingAnswerEmoji)

                            // Distractors must not match screen items or their visualGroups
                            val screenIds = task.originalIds.toSet()
                            val screenGroups = task.originalIds
                                .mapNotNull { EmojiCatalog.byId(it)?.visualGroup }
                                .toSet()
                            task.missingOptionIds.forEach { optId ->
                                if (optId != task.missingAnswerId) {
                                    assertFalse(optId in screenIds)
                                    val optGroup = EmojiCatalog.byId(optId)?.visualGroup
                                    if (optGroup != null) {
                                        assertFalse(optGroup in screenGroups)
                                    }
                                }
                            }
                        }

                        WhatChangedTaskType.SWAPPED -> {
                            assertEquals(2, task.swappedIndices.size)
                            val (a, b) = task.swappedIndices
                            assertTrue(a in 0 until itemCount && b in 0 until itemCount && a < b)
                            assertEquals(task.originalItems[a], task.changedItems[b])
                            assertEquals(task.originalItems[b], task.changedItems[a])
                            val diffs = (0 until itemCount).filter {
                                task.originalItems[it] != task.changedItems[it]
                            }
                            assertEquals(listOf(a, b), diffs)
                        }

                        WhatChangedTaskType.REPLACED -> {
                            val idx = requireNotNull(task.replacedIndex)
                            assertTrue(idx in 0 until itemCount)
                            assertNotEquals(task.originalItems[idx], task.changedItems[idx])
                            assertEquals(task.replacedToEmoji, task.changedItems[idx])
                            val diffs = (0 until itemCount).filter {
                                task.originalItems[it] != task.changedItems[it]
                            }
                            assertEquals(listOf(idx), diffs)

                            val screenIds = task.originalIds.toSet()
                            val screenGroups = task.originalIds
                                .mapNotNull { EmojiCatalog.byId(it)?.visualGroup }
                                .toSet()
                            val newId = requireNotNull(task.replacedToId)
                            assertFalse(newId in screenIds)
                            val newGroup = EmojiCatalog.byId(newId)?.visualGroup
                            if (newGroup != null) {
                                assertFalse(newGroup in screenGroups)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `never picks three identical task types in a row when multiple types enabled`() {
        val subsets = listOf(
            setOf(WhatChangedTaskType.MISSING, WhatChangedTaskType.SWAPPED),
            setOf(WhatChangedTaskType.MISSING, WhatChangedTaskType.REPLACED),
            setOf(WhatChangedTaskType.SWAPPED, WhatChangedTaskType.REPLACED),
            WhatChangedTaskType.entries.toSet()
        )
        val random = Random(123)
        for (enabled in subsets) {
            val recent = mutableListOf<WhatChangedTaskType>()
            val history = mutableListOf<WhatChangedTaskType>()
            repeat(200) {
                val next = WhatChangedEngine.pickNextTaskType(enabled, recent, random)
                assertTrue(next in enabled)
                history += next
                recent += next
                if (recent.size > 2) recent.removeAt(0)
            }
            for (i in 2 until history.size) {
                val threeSame = history[i] == history[i - 1] && history[i - 1] == history[i - 2]
                assertFalse("Found 3 identical in a row for $enabled at $i: ${history[i]}", threeSame)
            }
        }
    }

    @Test
    fun `swapped selection allows deselecting and checks on second selection`() {
        val settings = WhatChangedSettings(
            itemCount = 4,
            enabledTypes = setOf(WhatChangedTaskType.SWAPPED),
            requiredStars = 2
        )
        val initial = WhatChangedEngine.advanceToAnswer(
            WhatChangedEngine.createNewGame(settings, Random(7))
        )
        val (a, b) = initial.currentTask.swappedIndices

        val afterFirst = WhatChangedEngine.toggleSwappedIndex(initial, a)
        assertFalse(afterFirst.answered)
        assertEquals(setOf(a), afterFirst.state.selectedIndices)

        val afterDeselect = WhatChangedEngine.toggleSwappedIndex(afterFirst.state, a)
        assertFalse(afterDeselect.answered)
        assertTrue(afterDeselect.state.selectedIndices.isEmpty())

        val reselect = WhatChangedEngine.toggleSwappedIndex(afterDeselect.state, a)
        val complete = WhatChangedEngine.toggleSwappedIndex(reselect.state, b)
        assertTrue(complete.answered)
        assertTrue(complete.isCorrect)
        assertEquals(WhatChangedPhase.CORRECT, complete.state.phase)
        assertEquals(1, complete.state.earnedStars)
        assertFalse(complete.state.isCompleted)
    }

    @Test
    fun `wrong answer does not deduct stars and unlock requires all stars`() {
        val settings = WhatChangedSettings(
            itemCount = 3,
            enabledTypes = setOf(WhatChangedTaskType.MISSING),
            requiredStars = 2
        )
        var state = WhatChangedEngine.advanceToAnswer(
            WhatChangedEngine.createNewGame(settings, Random(11))
        )
        assertFalse(state.isCompleted)

        // First answer correct -> 1 star (still not completed)
        val correctEmoji = requireNotNull(state.currentTask.missingAnswerEmoji)
        val first = WhatChangedEngine.selectMissingOption(state, correctEmoji)
        assertTrue(first.isCorrect)
        assertEquals(1, first.state.earnedStars)
        assertFalse(first.state.isCompleted)

        // Next task -> wrong answer -> stars stay at 1
        state = WhatChangedEngine.advanceToAnswer(
            WhatChangedEngine.nextTask(first.state, Random(12))
        )
        val wrongEmoji = state.currentTask.missingOptions.first {
            it != state.currentTask.missingAnswerEmoji
        }
        val wrong = WhatChangedEngine.selectMissingOption(state, wrongEmoji)
        assertFalse(wrong.isCorrect)
        assertEquals(WhatChangedPhase.WRONG, wrong.state.phase)
        assertEquals(1, wrong.state.earnedStars)
        assertFalse(wrong.state.isCompleted)

        // Third task -> correct -> 2 stars -> completed!
        state = WhatChangedEngine.advanceToAnswer(
            WhatChangedEngine.nextTask(wrong.state, Random(13))
        )
        val finalCorrect = WhatChangedEngine.selectMissingOption(
            state,
            requireNotNull(state.currentTask.missingAnswerEmoji)
        )
        assertTrue(finalCorrect.isCorrect)
        assertEquals(2, finalCorrect.state.earnedStars)
        assertTrue(finalCorrect.state.isCompleted)
    }

    @Test
    fun `state serialization round-trip preserves task, phase and stars`() {
        val settings = WhatChangedSettings(
            itemCount = 5,
            enabledTypes = WhatChangedTaskType.entries.toSet(),
            memorizeSeconds = 6,
            requiredStars = 4
        )
        val state = WhatChangedEngine.createNewGame(settings, Random(99))
            .copy(earnedStars = 2, phase = WhatChangedPhase.ANSWER)
        val encoded = WhatChangedEngine.encodeState(state)
        val decoded = WhatChangedEngine.decodeState(encoded)
        assertNotNull(decoded)
        assertEquals(state, decoded)
    }

    @Test
    fun `settings sanitization and toggle keep at least one enabled type`() {
        val defaults = WhatChangedSettings()
        assertEquals(3, defaults.itemCount)
        assertEquals(setOf(WhatChangedTaskType.MISSING), defaults.enabledTypes)
        assertEquals(4, defaults.memorizeSeconds)
        assertEquals(3, defaults.requiredStars)

        // Cannot remove the last remaining type
        val afterAttempt = defaults.toggleTaskType(WhatChangedTaskType.MISSING)
        assertEquals(setOf(WhatChangedTaskType.MISSING), afterAttempt.enabledTypes)

        // Adding another type and removing the first works
        val added = defaults.toggleTaskType(WhatChangedTaskType.SWAPPED)
        assertEquals(
            setOf(WhatChangedTaskType.MISSING, WhatChangedTaskType.SWAPPED),
            added.enabledTypes
        )
        val removedFirst = added.toggleTaskType(WhatChangedTaskType.MISSING)
        assertEquals(setOf(WhatChangedTaskType.SWAPPED), removedFirst.enabledTypes)

        // Out-of-range values get clamped
        val clamped = WhatChangedSettings(
            itemCount = 99,
            enabledTypes = emptySet(),
            memorizeSeconds = 1,
            requiredStars = 50
        ).sanitized()
        assertEquals(6, clamped.itemCount)
        assertEquals(setOf(WhatChangedTaskType.MISSING), clamped.enabledTypes)
        assertEquals(2, clamped.memorizeSeconds)
        assertEquals(10, clamped.requiredStars)
    }
}
