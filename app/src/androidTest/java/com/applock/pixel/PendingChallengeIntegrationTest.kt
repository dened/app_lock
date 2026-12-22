package com.applock.pixel

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.MemoryGameEngine
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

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

    @Test
    fun repository_preservesMemoryBoardAndSessionStartedAt() = runBlocking {
        val allowed = setOf(ChallengeType.MEMORY)
        assertEquals(
            ChallengeType.MEMORY,
            app.repository.getOrCreatePendingChallengeType(testPkg, allowed)
        )
        app.repository.ensurePendingChallengeSession(
            packageName = testPkg,
            challengeType = ChallengeType.MEMORY,
            startedAt = 1_700_000_000_000L
        )
        val game = MemoryGameEngine.createNewGame(
            columns = 3,
            rows = 3,
            random = Random(42)
        )
        app.repository.savePendingMemoryState(testPkg, game)

        val saved = app.repository.pendingChallengesFlow.first()[testPkg]
        assertEquals(1_700_000_000_000L, saved?.sessionStartedAt ?: -1L)
        assertEquals(game, saved?.matchingMemoryState(columns = 3, rows = 3))
        assertNull(saved?.matchingMemoryState(columns = 2, rows = 2))
    }

    @Test
    fun repository_preservesMathSessionWhenProblemIsSavedAgain() = runBlocking {
        app.repository.getOrCreatePendingChallengeType(testPkg, setOf(ChallengeType.MATH))
        app.repository.ensurePendingChallengeSession(
            packageName = testPkg,
            challengeType = ChallengeType.MATH,
            startedAt = 1_700_000_000_000L
        )
        app.repository.savePendingMathSessionStats(
            packageName = testPkg,
            startedAt = 1_700_000_000_000L,
            solvedCount = 1,
            errorsCount = 2
        )
        val problem = MathProblem(
            expressionText = "3 + 4 = ?",
            correctAnswer = 7,
            type = MathProblemType.ADDITION,
            factKey = "3+4"
        )
        val settings = app.repository.settingsFlow.first().mathSettings
        app.repository.savePendingMathState(
            packageName = testPkg,
            problem = problem,
            solvedCount = 1,
            mathSettings = settings
        )

        val saved = app.repository.pendingChallengesFlow.first()[testPkg]
        assertEquals(1_700_000_000_000L, saved?.sessionStartedAt ?: -1L)
        assertEquals(problem, saved?.mathProblem)
        assertEquals(1, saved?.mathSessionSolvedCount ?: -1)
        assertEquals(2, saved?.mathSessionErrorsCount ?: -1)
    }

    @Test
    fun recreatingLockActivity_preservesMathProblem() {
        val intent = Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, testPkg)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, ChallengeType.MATH.name)
        }

        ActivityScenario.launch<LockActivity>(intent).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("?", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val firstExpression = composeRule.onNode(hasText("?", substring = true))
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") { it.text }

            // Wait until DataStore persists the generated problem before recreating
            runBlocking {
                var savedExpr: String? = null
                repeat(20) {
                    savedExpr = app.repository.pendingChallengesFlow.first()[testPkg]?.mathProblem?.expressionText
                    if (savedExpr != null) return@repeat
                    kotlinx.coroutines.delay(100L)
                }
                assertEquals(firstExpression, savedExpr)
            }

            scenario.recreate()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("?", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val afterRecreateExpression = composeRule.onNode(hasText("?", substring = true))
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .joinToString("") { it.text }
            assertEquals(firstExpression, afterRecreateExpression)
        }
    }

    @Test
    fun recreatingLockActivity_preservesMemoryBoardState() {
        val initialGame = MemoryGameEngine.createNewGame(
            columns = 3,
            rows = 3,
            random = Random(42)
        )
        runBlocking {
            app.repository.updateMemorySettings(columns = 3, rows = 3)
            app.repository.getOrCreatePendingChallengeType(testPkg, setOf(ChallengeType.MEMORY))
            app.repository.savePendingMemoryState(testPkg, initialGame)
        }

        val intent = Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, testPkg)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, ChallengeType.MEMORY.name)
        }

        ActivityScenario.launch<LockActivity>(intent).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("?"))
                    .fetchSemanticsNodes().size == 9
            }

            composeRule.onNodeWithTag("memory_card_0").performClick()

            // Wait until card 0 is persisted as face-up in DataStore
            runBlocking {
                var persisted = false
                repeat(20) {
                    val saved = app.repository.pendingChallengesFlow.first()[testPkg]
                        ?.matchingMemoryState(columns = 3, rows = 3)
                    if (saved?.cards?.getOrNull(0)?.isFaceUp == true ||
                        saved?.cards?.getOrNull(0)?.isMatched == true
                    ) {
                        persisted = true
                        return@repeat
                    }
                    kotlinx.coroutines.delay(100L)
                }
                assertTrue("Expected card 0 state to be persisted before recreate", persisted)
            }

            scenario.recreate()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                val nodes = composeRule.onAllNodes(hasText("?")).fetchSemanticsNodes()
                nodes.size == 8
            }
            val afterRecreate = runBlocking {
                app.repository.pendingChallengesFlow.first()[testPkg]
                    ?.matchingMemoryState(columns = 3, rows = 3)
            }
            assertNotNull(afterRecreate)
            assertTrue(
                "Expected card 0 to remain face-up or matched after recreate",
                afterRecreate!!.cards[0].isFaceUp || afterRecreate.cards[0].isMatched
            )
        }
    }
}
