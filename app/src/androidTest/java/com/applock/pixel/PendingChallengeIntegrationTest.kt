package com.applock.pixel

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingChallengeIntegrationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var app: AppLockApplication
    private val testPkg = "com.example.gemini.test"

    @Before
    fun setUp() {
        app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as AppLockApplication
        runBlocking {
            app.repository.clearPendingChallenge(testPkg)
            app.repository.updateMathSettings(maxAddend = 7, addendCount = 2, requiredCount = 3)
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            app.repository.clearPendingChallenge(testPkg)
        }
    }

    @Test
    fun relaunchingLockActivity_preservesChallengeModeAndMathProblem() {
        val allowed = setOf(ChallengeType.MATH, ChallengeType.MEMORY)

        // Persist MATH as the initial pending challenge
        val chosen = runBlocking {
            val firstType = app.repository.getOrCreatePendingChallengeType(
                packageName = testPkg,
                allowedTypes = setOf(ChallengeType.MATH)
            )
            // Subsequent call with both MATH and MEMORY allowed must still return MATH
            val secondType = app.repository.getOrCreatePendingChallengeType(
                packageName = testPkg,
                allowedTypes = allowed
            )
            assertEquals(ChallengeType.MATH, firstType)
            assertEquals(ChallengeType.MATH, secondType)
            secondType
        }

        val intent = Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, testPkg)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, chosen.name)
        }

        var firstExpression = ""
        ActivityScenario.launch<LockActivity>(intent).use {
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("?", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val node = composeRule.onNode(hasText("?", substring = true)).fetchSemanticsNode()
            firstExpression = node.config[SemanticsProperties.Text].joinToString("") { it.text }
            assertTrue("Expected a math expression with '='", firstExpression.contains("="))

            // Wait until DataStore persists the generated math problem
            runBlocking {
                var savedExpr: String? = null
                repeat(20) {
                    savedExpr = app.repository.pendingChallengesFlow.first()[testPkg]?.mathProblem?.expressionText
                    if (savedExpr != null) return@repeat
                    kotlinx.coroutines.delay(100L)
                }
                assertEquals(firstExpression, savedExpr)
            }
        }

        // Simulate relaunching LockActivity after it was killed from memory
        // (even if an Intent with MEMORY were passed, PendingChallenge must keep MATH and the same problem)
        val relaunchIntent = Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, testPkg)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, ChallengeType.MEMORY.name)
        }

        ActivityScenario.launch<LockActivity>(relaunchIntent).use {
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("?", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val node = composeRule.onNode(hasText("?", substring = true)).fetchSemanticsNode()
            val secondExpression = node.config[SemanticsProperties.Text].joinToString("") { it.text }
            assertEquals(firstExpression, secondExpression)

            val savedPending = runBlocking {
                app.repository.pendingChallengesFlow.first()[testPkg]
            }
            assertNotNull(savedPending)
            assertEquals(ChallengeType.MATH, savedPending?.challengeType)
            assertEquals(firstExpression, savedPending?.mathProblem?.expressionText)
        }
    }
}
