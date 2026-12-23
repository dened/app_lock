package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.domain.WhatSoundedEngine
import com.applock.pixel.domain.WhatSoundedGameState
import com.applock.pixel.domain.WhatSoundedPhase
import com.applock.pixel.ui.audio.FakeGameAudioPlayer
import com.applock.pixel.ui.lock.WhatSoundedChallengeScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class WhatSoundedChallengeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun listeningPhase_showsEarIndicator_andDoesNotShowClickableCards() {
        val settings = WhatSoundedSettings(
            currentLevel = 2,
            maxLevel = 5,
            requiredStars = 3,
            hintShown = true
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = false)
        val initialState = WhatSoundedEngine.createNewGame(settings, random = Random(1))

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MaterialTheme {
                WhatSoundedChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onCompleted = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(100L)

        composeRule.onNodeWithTag("what_sounded_listening").assertIsDisplayed()
        initialState.choiceSoundIds.forEach { soundId ->
            composeRule.onAllNodesWithTag("what_sounded_card_$soundId").assertCountEquals(0)
        }
        composeRule.onAllNodesWithTag("what_sounded_replay").assertCountEquals(0)
    }

    @Test
    fun choosingPhase_showsStarsCardsReplayAndMutedIndicator() {
        val settings = WhatSoundedSettings(
            currentLevel = 2,
            maxLevel = 5,
            requiredStars = 3,
            hintShown = true
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = true)
        val initialState = WhatSoundedEngine.createNewGame(settings, random = Random(7))
            .copy(phase = WhatSoundedPhase.CHOOSING)

        composeRule.setContent {
            MaterialTheme {
                WhatSoundedChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onCompleted = {}
                )
            }
        }

        // StarsProgressRow: 0 earned, 3 unearned
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(3)

        // SoundMutedIndicator visible when media is muted
        composeRule.onNodeWithText("Включи звук").assertIsDisplayed()

        // All choice cards and replay button are visible and enabled
        assertEquals(4, initialState.choiceSoundIds.size)
        initialState.choiceSoundIds.forEach { soundId ->
            composeRule.onNodeWithTag("what_sounded_card_$soundId")
                .assertIsDisplayed()
                .assertIsEnabled()
        }
        composeRule.onNodeWithTag("what_sounded_replay")
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun correctAnswer_addsStarWithoutEarlyCompletion_thenCompletesOnce() {
        val settings = WhatSoundedSettings(
            currentLevel = 1,
            maxLevel = 5,
            requiredStars = 2,
            hintShown = true
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = false)
        val initialState = WhatSoundedEngine.createNewGame(settings, random = Random(42))
            .copy(phase = WhatSoundedPhase.CHOOSING)
        var currentState: WhatSoundedGameState? = initialState
        var completedCount = 0

        composeRule.setContent {
            MaterialTheme {
                WhatSoundedChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onGameStateChanged = { currentState = it },
                    onCompleted = { completedCount += 1 }
                )
            }
        }

        composeRule.onAllNodesWithText("Включи звук").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(2)

        // First correct answer -> +1 star, NOT completed yet
        val firstTarget = initialState.targetSoundIds.first()
        composeRule.onNodeWithTag("what_sounded_card_$firstTarget")
            .assertIsEnabled()
            .performClick()

        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(1)
        assertEquals(WhatSoundedPhase.CORRECT, currentState?.phase)
        assertEquals(0, completedCount)

        // Wait for next task to finish LISTENING and enter CHOOSING
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            currentState?.phase == WhatSoundedPhase.CHOOSING && currentState?.earnedStars == 1
        }
        assertEquals(0, completedCount)

        // Second (final) correct answer -> 2/2 stars, calls onCompleted exactly once
        val secondTarget = currentState!!.targetSoundIds.first()
        composeRule.onNodeWithTag("what_sounded_card_$secondTarget")
            .assertIsEnabled()
            .performClick()

        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(2)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(0)
        assertEquals(WhatSoundedPhase.CORRECT, currentState?.phase)

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            completedCount > 0
        }
        assertEquals(1, completedCount)
    }

    @Test
    fun level4TwoSounds_evaluatesOnlyAfterBothSlotsFilled() {
        val settings = WhatSoundedSettings(
            currentLevel = 4,
            maxLevel = 5,
            requiredStars = 2,
            hintShown = true
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = false)
        val initialState = WhatSoundedEngine.createNewGame(settings, random = Random(99))
            .copy(phase = WhatSoundedPhase.CHOOSING)
        var currentState: WhatSoundedGameState? = initialState
        var completedCount = 0

        assertEquals(2, initialState.targetSoundIds.size)

        composeRule.setContent {
            MaterialTheme {
                WhatSoundedChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onGameStateChanged = { currentState = it },
                    onCompleted = { completedCount += 1 }
                )
            }
        }

        composeRule.onNodeWithTag("what_sounded_slots").assertIsDisplayed()
        composeRule.onNodeWithTag("what_sounded_slot_0").assertIsDisplayed()
        composeRule.onNodeWithTag("what_sounded_slot_1").assertIsDisplayed()

        // Tap first sound -> stays in CHOOSING, 0 stars, not evaluated yet
        composeRule.onNodeWithTag("what_sounded_card_${initialState.targetSoundIds[0]}")
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(WhatSoundedPhase.CHOOSING, currentState?.phase)
        assertEquals(listOf(initialState.targetSoundIds[0]), currentState?.selectedSoundIds)
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        assertEquals(0, completedCount)

        // Tap second sound -> both slots filled, evaluated as CORRECT, +1 star
        composeRule.onNodeWithTag("what_sounded_card_${initialState.targetSoundIds[1]}")
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(WhatSoundedPhase.CORRECT, currentState?.phase)
        assertEquals(1, currentState?.earnedStars)
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        assertEquals(0, completedCount)
    }
}
