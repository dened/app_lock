package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.domain.MusicalAnimalsEngine
import com.applock.pixel.domain.MusicalAnimalsGameState
import com.applock.pixel.domain.MusicalAnimalsPhase
import com.applock.pixel.ui.audio.FakeGameAudioPlayer
import com.applock.pixel.ui.lock.MusicalAnimalsChallengeScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class MusicalAnimalsChallengeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsStarsAnimalsAndMutedIndicator_andBlocksClicksWhileShowing() {
        val settings = MusicalAnimalsSettings(
            sequenceLength = 2,
            animalCount = 4,
            requiredStars = 3,
            highlightOnShow = true
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = true)
        val initialState = MusicalAnimalsEngine.createNewGame(settings, random = Random(1))
        var currentState: MusicalAnimalsGameState? = initialState

        composeRule.setContent {
            MaterialTheme {
                MusicalAnimalsChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onGameStateChanged = { currentState = it },
                    onCompleted = {}
                )
            }
        }

        // StarsProgressRow: 0 earned, 3 unearned
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(3)

        // SoundMutedIndicator is visible when media is muted
        composeRule.onNodeWithText("Включи звук").assertIsDisplayed()

        // All animal buttons are rendered and disabled during SHOWING
        assertEquals(settings.animalCount, initialState.boardAnimalIds.size)
        initialState.boardAnimalIds.forEach { animalId ->
            composeRule.onNodeWithTag("musical_animal_btn_$animalId")
                .assertIsDisplayed()
                .assertIsNotEnabled()
        }
        composeRule.onNodeWithTag("musical_animals_replay").assertIsNotEnabled()

        // Attempting to tap during SHOWING must be ignored
        val targetAnimalId = initialState.currentSequence.first()
        composeRule.onNodeWithTag("musical_animal_btn_$targetAnimalId").performClick()

        assertEquals(MusicalAnimalsPhase.SHOWING, currentState?.phase)
        assertTrue(currentState?.enteredSequence?.isEmpty() == true)
        assertTrue(audioPlayer.playedResIds.isEmpty())
    }

    @Test
    fun correctSequence_addsStarWithoutEarlyCompletion_thenCompletesOnAllStars() {
        val settings = MusicalAnimalsSettings(
            sequenceLength = 2,
            animalCount = 4,
            requiredStars = 2,
            highlightOnShow = false
        )
        val audioPlayer = FakeGameAudioPlayer(initialMuted = false)
        val initialState = MusicalAnimalsEngine.createNewGame(settings, random = Random(42))
            .copy(phase = MusicalAnimalsPhase.INPUT)
        var currentState: MusicalAnimalsGameState? = initialState
        var completedCount = 0

        composeRule.setContent {
            MaterialTheme {
                MusicalAnimalsChallengeScreen(
                    settings = settings,
                    audioPlayer = audioPlayer,
                    initialGameState = initialState,
                    onGameStateChanged = { currentState = it },
                    onCompleted = { completedCount += 1 }
                )
            }
        }

        // SoundMutedIndicator hidden when media is not muted
        composeRule.onAllNodesWithText("Включи звук").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(2)

        // First correct sequence -> +1 star, NOT completed yet
        initialState.currentSequence.forEach { animalId ->
            composeRule.onNodeWithTag("musical_animal_btn_$animalId")
                .assertIsEnabled()
                .performClick()
        }

        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(1)
        assertEquals(MusicalAnimalsPhase.CORRECT, currentState?.phase)
        assertEquals(0, completedCount)

        // Wait for next sequence to finish SHOWING and enter INPUT
        composeRule.waitUntil(timeoutMillis = 6_000L) {
            currentState?.phase == MusicalAnimalsPhase.INPUT && currentState?.earnedStars == 1
        }
        assertEquals(0, completedCount)

        // Second (final) correct sequence -> 2 / 2 stars, enters CELEBRATION, calls onCompleted once
        val secondSequence = currentState!!.currentSequence
        secondSequence.forEach { animalId ->
            composeRule.onNodeWithTag("musical_animal_btn_$animalId")
                .assertIsEnabled()
                .performClick()
        }

        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(2)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(0)
        assertEquals(MusicalAnimalsPhase.CELEBRATION, currentState?.phase)

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            completedCount > 0
        }
        assertEquals(1, completedCount)
    }
}
