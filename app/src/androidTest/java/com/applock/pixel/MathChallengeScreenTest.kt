package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.applock.pixel.data.AppLockRepository
import com.applock.pixel.ui.lock.MathChallengeScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathChallengeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun readCurrentProblemAnswer(): Int {
        val node = composeRule.onNode(hasText("?", substring = true)).fetchSemanticsNode()
        val expr = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        val (lhs, rhs) = expr.split("=").map { it.trim() }
        return if (rhs == "?") {
            lhs.split("+").sumOf { it.trim().toInt() }
        } else {
            val total = rhs.toInt()
            val known = lhs.split("+").map { it.trim() }.first { it != "?" }.toInt()
            total - known
        }
    }

    private fun enterAnswer(value: Int) {
        value.toString().forEach { digit ->
            composeRule.onNodeWithText(digit.toString()).performClick()
        }
        composeRule.onNodeWithText("OK").performClick()
    }

    @Test
    fun wrongAnswerThenCorrectAnswer_doesNotEarnStar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = AppLockRepository(context)
        var completed = false

        composeRule.setContent {
            MaterialTheme {
                MathChallengeScreen(
                    appLabel = "Test App",
                    maxAddend = 7,
                    addendCount = 2,
                    requiredCount = 2,
                    repository = repository,
                    onCompleted = { completed = true }
                )
            }
        }

        composeRule.onNodeWithText("0 из 2").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(2)

        val correct = readCurrentProblemAnswer()
        enterAnswer(correct + 1)

        composeRule.onNodeWithText("Попробуй ещё раз").assertIsDisplayed()
        composeRule.onNodeWithText("0 из 2").assertIsDisplayed()

        // Wait for WRONG feedback (2000ms) to clear
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Попробуй ещё раз").fetchSemanticsNodes().isEmpty()
        }

        // Now enter the correct answer — should NOT award a star since it wasn't first try
        enterAnswer(correct)

        composeRule.onNodeWithText("Правильно!").assertIsDisplayed()
        composeRule.onAllNodesWithText("+1 звезда", substring = true).assertCountEquals(0)
        composeRule.onNodeWithText("0 из 2").assertIsDisplayed()

        // Wait for SUCCESS_WITHOUT_STAR (2400ms) to advance to a new problem
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("Правильно!").fetchSemanticsNodes().isEmpty()
        }

        composeRule.onNodeWithText("0 из 2").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(0)
        assertFalse(completed)
    }

    @Test
    fun firstTryCorrectAnswers_keepEarnedStarsAndComplete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = AppLockRepository(context)
        var completed = false

        composeRule.setContent {
            MaterialTheme {
                MathChallengeScreen(
                    appLabel = "Test App",
                    maxAddend = 7,
                    addendCount = 2,
                    requiredCount = 2,
                    repository = repository,
                    onCompleted = { completed = true }
                )
            }
        }

        // Problem 1: solve on first try
        val answer1 = readCurrentProblemAnswer()
        enterAnswer(answer1)

        composeRule.onNodeWithText("Правильно!  +1 звезда").assertIsDisplayed()
        composeRule.onNodeWithText("1 из 2").assertIsDisplayed()

        // Wait for star flight animation (1600ms + 1850ms + 550ms) and transition to problem 2
        composeRule.waitUntil(timeoutMillis = 7_000L) {
            composeRule.onAllNodesWithText("Правильно!  +1 звезда").fetchSemanticsNodes().isEmpty()
        }

        // Earned star MUST remain filled on problem 2!
        composeRule.onNodeWithText("1 из 2").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("Полученная звезда").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Ещё не полученная звезда").assertCountEquals(1)
        assertFalse(completed)

        // Problem 2: solve on first try
        val answer2 = readCurrentProblemAnswer()
        enterAnswer(answer2)

        composeRule.onNodeWithText("2 из 2").assertIsDisplayed()

        // Wait for second star flight animation and completion callback
        composeRule.waitUntil(timeoutMillis = 7_000L) {
            completed
        }

        assertTrue(completed)
    }
}
