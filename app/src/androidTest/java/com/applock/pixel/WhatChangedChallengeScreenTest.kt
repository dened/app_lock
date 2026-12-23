package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.domain.WhatChangedEngine
import com.applock.pixel.domain.WhatChangedGameState
import com.applock.pixel.domain.WhatChangedPhase
import com.applock.pixel.domain.WhatChangedTaskType
import com.applock.pixel.ui.lock.WhatChangedChallengeScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class WhatChangedChallengeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun phasesProgress_memorizeToCurtainToAnswer() {
        val settings = WhatChangedSettings(
            itemCount = 3,
            enabledTypes = setOf(WhatChangedTaskType.MISSING),
            memorizeSeconds = 2,
            requiredStars = 2
        )
        val initialState = WhatChangedEngine.createNewGame(settings, Random(1))

        composeRule.setContent {
            MaterialTheme {
                WhatChangedChallengeScreen(
                    appLabel = "Test App",
                    settings = settings,
                    initialGameState = initialState,
                    onCompleted = {}
                )
            }
        }

        // MEMORIZE phase
        composeRule.onNodeWithText("👀 Запомни!").assertIsDisplayed()
        composeRule.onNodeWithTag("what_changed_board").assertIsDisplayed()

        // Wait for CURTAIN phase (memorizeSeconds = 2s)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("what_changed_curtain").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Что-то меняется…").assertIsDisplayed()

        // Wait for ANSWER phase (CURTAIN_DURATION_MS = 1.5s)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Что пропало?", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Выбери пропавший предмет:").assertIsDisplayed()
    }

    @Test
    fun correctAndWrongAnswers_updateStarsAndCompleteOnlyAtRequiredStars() {
        val settings = WhatChangedSettings(
            itemCount = 3,
            enabledTypes = setOf(WhatChangedTaskType.MISSING),
            memorizeSeconds = 2,
            requiredStars = 2
        )
        val initialState = WhatChangedEngine.createNewGame(settings, Random(42))
            .copy(phase = WhatChangedPhase.ANSWER)
        var currentState: WhatChangedGameState? = initialState
        var completedCount = 0

        composeRule.setContent {
            MaterialTheme {
                WhatChangedChallengeScreen(
                    appLabel = "Test App",
                    settings = settings,
                    initialGameState = initialState,
                    onGameStateChanged = { currentState = it },
                    onCompleted = { completedCount += 1 }
                )
            }
        }

        // Starts with 0 / 2 stars
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(2)
        composeRule.onNodeWithText("Выбери пропавший предмет:").assertIsDisplayed()

        // 1) Correct answer -> +1 star, NOT completed yet
        val firstAnswer = initialState.currentTask.missingAnswerEmoji
        assertNotNull(firstAnswer)
        composeRule.onNodeWithText(firstAnswer!!).performClick()

        composeRule.onNodeWithText("Верно! +1 ⭐").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(1)
        assertEquals(0, completedCount)

        // Wait for next task (CORRECT_DISPLAY_MS = 900ms) -> MEMORIZE
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            currentState?.phase == WhatChangedPhase.MEMORIZE && currentState?.earnedStars == 1
        }
        assertEquals(0, completedCount)

        // Wait until second task reaches ANSWER
        composeRule.waitUntil(timeoutMillis = 7_000L) {
            composeRule.onAllNodesWithText("Выбери пропавший предмет:")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 2) Wrong answer -> shows "Было:" / "Стало:", does NOT lose stars
        val secondTask = currentState!!.currentTask
        val wrongOption = secondTask.missingOptions.first { it != secondTask.missingAnswerEmoji }
        composeRule.onNodeWithText(wrongOption).performClick()

        composeRule.onNodeWithText("Было:").assertIsDisplayed()
        composeRule.onNodeWithText("Стало:").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(1)
        assertEquals(0, completedCount)

        // Advance past WRONG phase using the button
        composeRule.onNodeWithText("Дальше").performClick()

        // Wait until third task reaches ANSWER
        composeRule.waitUntil(timeoutMillis = 7_000L) {
            currentState?.phase == WhatChangedPhase.ANSWER
        }
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithText("Выбери пропавший предмет:")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 3) Final correct answer -> reaches 2 / 2 stars and calls onCompleted exactly once
        val thirdAnswer = currentState!!.currentTask.missingAnswerEmoji
        assertNotNull(thirdAnswer)
        composeRule.onNodeWithText(thirdAnswer!!).performClick()

        composeRule.onNodeWithText("Верно! +1 ⭐").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(2)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(0)

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            completedCount > 0
        }
        assertEquals(1, completedCount)
    }
}
