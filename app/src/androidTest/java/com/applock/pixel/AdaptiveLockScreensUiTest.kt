package com.applock.pixel

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.applock.pixel.E2E.assertWithinRoot
import com.applock.pixel.E2E.bounds
import com.applock.pixel.E2E.mathExpressionText
import com.applock.pixel.E2E.patternGridBounds
import com.applock.pixel.E2E.rootBounds
import com.applock.pixel.E2E.waitForTag
import com.applock.pixel.E2E.waitForText
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.ui.components.PATTERN_LOCK_TEST_TAG
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E coverage for adaptive lock screens on phone and tablet windows:
 * - MathChallengeScreen switches between two-pane (tablet landscape) and single-column.
 * - BiometricPatternLockScreen switches between side-by-side (short phone landscape) and single-column.
 * - MemoryChallengeScreen keeps the full board visible without clipping on tablets.
 */
@RunWith(AndroidJUnit4::class)
class AdaptiveLockScreensUiTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var app: AppLockApplication
    private lateinit var device: UiDevice
    private lateinit var displayState: E2E.DisplayState
    private lateinit var rotationState: E2E.RotationState
    private var scenario: ActivityScenario<LockActivity>? = null

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = TestHelpers.getDeviceWithAccessibilityPreserved(instrumentation)
        app = instrumentation.targetContext.applicationContext as AppLockApplication

        displayState = E2E.captureDisplayState()
        rotationState = E2E.captureRotationState()
        E2E.restoreDisplayState(E2E.DisplayState(null, null), device)
        E2E.rotatePortrait(device)

        TestHelpers.resetAppState(app)
        runBlocking {
            app.repository.setLockingEnabled(false)
            app.repository.setOnboardingCompleted(true)
            app.repository.setBiometricEnabled(false)
            app.repository.clearPendingChallenge(E2E.MATH_TARGET_PACKAGE)
            app.repository.clearPendingChallenge(E2E.MEMORY_TARGET_PACKAGE)
            app.repository.clearPendingChallenge(E2E.LOCK_TARGET_PACKAGE)
        }
        TestHelpers.pressHome(device)
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
        E2E.restoreRotationState(rotationState, device)
        E2E.restoreDisplayState(displayState, device)
        runBlocking {
            app.repository.clearPendingChallenge(E2E.MATH_TARGET_PACKAGE)
            app.repository.clearPendingChallenge(E2E.MEMORY_TARGET_PACKAGE)
            app.repository.clearPendingChallenge(E2E.LOCK_TARGET_PACKAGE)
        }
        TestHelpers.resetAppState(app)
        TestHelpers.pressHome(device)
    }

    // ------------------------------------------------------------------ math

    @Test
    fun mathChallenge_tabletLandscape_usesTwoPaneLayout_withinRoot() {
        E2E.applyDisplayOverride(E2E.TABLET_LANDSCAPE, device)
        scenario = E2E.launchChallenge(app, ChallengeType.MATH, E2E.MATH_TARGET_PACKAGE)
        composeRule.mathExpressionText()

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a wide tablet window, got ${root.width}x${root.height}",
            root.width >= 840f && root.height >= 480f
        )

        val exprBounds = composeRule.onAllNodes(hasText("=", substring = true))[0].bounds()
        val key1Bounds = composeRule.onNode(hasText("1") and hasClickAction()).bounds()
        val okBounds = composeRule.onNode(hasText("OK") and hasClickAction()).bounds()

        assertWithinRoot(exprBounds, root, "Math expression on tablet landscape")
        assertWithinRoot(key1Bounds, root, "Keypad digit 1 on tablet landscape")
        assertWithinRoot(okBounds, root, "Keypad OK button on tablet landscape")
        assertTrue(
            "Expected two-pane math layout (keypad to the right of expression), " +
                "expr=$exprBounds, key1=$key1Bounds",
            key1Bounds.left >= exprBounds.right - 2f
        )
    }

    @Test
    fun mathChallenge_phonePortrait_usesSingleColumnLayout_withinRoot() {
        scenario = E2E.launchChallenge(app, ChallengeType.MATH, E2E.MATH_TARGET_PACKAGE)
        composeRule.mathExpressionText()

        val root = composeRule.rootBounds()
        val exprBounds = composeRule.onAllNodes(hasText("=", substring = true))[0].bounds()
        val key1Bounds = composeRule.onNode(hasText("1") and hasClickAction()).bounds()
        val okBounds = composeRule.onNode(hasText("OK") and hasClickAction()).bounds()

        assertWithinRoot(exprBounds, root, "Math expression on phone portrait")
        assertWithinRoot(key1Bounds, root, "Keypad digit 1 on phone portrait")
        assertWithinRoot(okBounds, root, "Keypad OK button on phone portrait")
        assertTrue(
            "Expected single-column math layout (keypad below expression), " +
                "expr=$exprBounds, key1=$key1Bounds",
            key1Bounds.top >= exprBounds.bottom - 2f
        )
    }

    @Test
    fun mathChallenge_tabletPortrait_usesSingleColumnLayout_withinRoot() {
        E2E.applyDisplayOverride(E2E.TABLET_PORTRAIT, device)
        scenario = E2E.launchChallenge(app, ChallengeType.MATH, E2E.MATH_TARGET_PACKAGE)
        composeRule.mathExpressionText()

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a portrait tablet window, got ${root.width}x${root.height}",
            root.height > root.width && root.width >= 600f
        )

        val exprBounds = composeRule.onAllNodes(hasText("=", substring = true))[0].bounds()
        val key1Bounds = composeRule.onNode(hasText("1") and hasClickAction()).bounds()
        val okBounds = composeRule.onNode(hasText("OK") and hasClickAction()).bounds()

        assertWithinRoot(exprBounds, root, "Math expression on tablet portrait")
        assertWithinRoot(key1Bounds, root, "Keypad digit 1 on tablet portrait")
        assertWithinRoot(okBounds, root, "Keypad OK button on tablet portrait")
        assertTrue(
            "Expected single-column math layout on tablet portrait, " +
                "expr=$exprBounds, key1=$key1Bounds",
            key1Bounds.top >= exprBounds.bottom - 2f
        )
    }

    @Test
    fun mathChallenge_phoneLandscape_usesSingleColumnLayout() {
        E2E.rotateLandscape(device)
        scenario = E2E.launchChallenge(app, ChallengeType.MATH, E2E.MATH_TARGET_PACKAGE)
        composeRule.mathExpressionText()

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a short landscape window, got ${root.width}x${root.height}",
            root.width > root.height
        )

        val exprBounds = composeRule.onAllNodes(hasText("=", substring = true))[0].bounds()
        val key1Node = composeRule.onNode(hasText("1") and hasClickAction())
        val key1Bounds = key1Node.bounds()

        assertTrue(
            "Expected single-column math layout on short phone landscape (keypad below expression), " +
                "expr=$exprBounds, key1=$key1Bounds",
            key1Bounds.top >= exprBounds.bottom - 2f
        )
        key1Node.performScrollTo()
        composeRule.waitForIdle()
        assertWithinRoot(
            key1Node.bounds(),
            composeRule.rootBounds(),
            "Scrolled keypad digit 1 on phone landscape"
        )
    }

    // --------------------------------------------------------------- pattern

    @Test
    fun patternLock_phoneLandscape_usesSideBySideLayout_fullGridWithinRoot() {
        E2E.rotateLandscape(device)
        scenario = E2E.launchInstantLock(app, E2E.LOCK_TARGET_PACKAGE)
        composeRule.waitForTag(PATTERN_LOCK_TEST_TAG)
        composeRule.waitForText("Введите графический ключ")

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a landscape window, got ${root.width}x${root.height}",
            root.width > root.height
        )

        val headerBounds = composeRule.onNodeWithText("Введите графический ключ").bounds()
        val gridBounds = composeRule.patternGridBounds()

        assertWithinRoot(headerBounds, root, "Pattern header on phone landscape")
        assertWithinRoot(gridBounds, root, "Pattern grid on phone landscape")
        assertTrue(
            "Expected side-by-side pattern layout (grid to the right of header), " +
                "header=$headerBounds, grid=$gridBounds",
            gridBounds.left >= headerBounds.right - 2f
        )
    }

    @Test
    fun patternLock_phonePortrait_usesSingleColumnLayout_fullGridWithinRoot() {
        scenario = E2E.launchInstantLock(app, E2E.LOCK_TARGET_PACKAGE)
        composeRule.waitForTag(PATTERN_LOCK_TEST_TAG)
        composeRule.waitForText("Введите графический ключ")

        val root = composeRule.rootBounds()
        val headerBounds = composeRule.onNodeWithText("Введите графический ключ").bounds()
        val gridBounds = composeRule.patternGridBounds()

        assertWithinRoot(headerBounds, root, "Pattern header on phone portrait")
        assertWithinRoot(gridBounds, root, "Pattern grid on phone portrait")
        assertTrue(
            "Expected single-column pattern layout (grid below header), " +
                "header=$headerBounds, grid=$gridBounds",
            gridBounds.top >= headerBounds.bottom - 2f
        )
    }

    @Test
    fun patternLock_tabletLandscape_usesSingleColumnLayout_fullGridWithinRoot() {
        E2E.applyDisplayOverride(E2E.TABLET_LANDSCAPE, device)
        scenario = E2E.launchInstantLock(app, E2E.LOCK_TARGET_PACKAGE)
        composeRule.waitForTag(PATTERN_LOCK_TEST_TAG)
        composeRule.waitForText("Введите графический ключ")

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a tall tablet landscape window, got ${root.width}x${root.height}",
            root.width >= 840f && root.height >= 480f
        )

        val headerBounds = composeRule.onNodeWithText("Введите графический ключ").bounds()
        val gridBounds = composeRule.patternGridBounds()

        assertWithinRoot(headerBounds, root, "Pattern header on tablet landscape")
        assertWithinRoot(gridBounds, root, "Pattern grid on tablet landscape")
        assertTrue(
            "Expected single-column pattern layout on tall tablet landscape, " +
                "header=$headerBounds, grid=$gridBounds",
            gridBounds.top >= headerBounds.bottom - 2f
        )
    }

    // ---------------------------------------------------------------- memory

    @Test
    fun memoryChallenge_tabletLandscape_boardFitsWithoutClipping() {
        E2E.applyDisplayOverride(E2E.TABLET_LANDSCAPE, device)
        scenario = E2E.launchChallenge(app, ChallengeType.MEMORY, E2E.MEMORY_TARGET_PACKAGE)
        composeRule.waitForTag("memory_board")
        composeRule.waitForText("Найди все пары (Мемо", substring = true)

        val root = composeRule.rootBounds()
        val titleBounds = composeRule.onNodeWithText("Найди все пары (Мемо", substring = true).bounds()
        val boardBounds = composeRule.onNodeWithTag("memory_board").bounds()

        assertWithinRoot(titleBounds, root, "Memory title on tablet landscape")
        assertWithinRoot(boardBounds, root, "Memory board on tablet landscape")
        assertTrue(
            "Expected memory board below title, title=$titleBounds, board=$boardBounds",
            boardBounds.top >= titleBounds.bottom - 2f
        )
    }

    @Test
    fun memoryChallenge_tabletPortrait_boardFitsWithoutClipping() {
        E2E.applyDisplayOverride(E2E.TABLET_PORTRAIT, device)
        scenario = E2E.launchChallenge(app, ChallengeType.MEMORY, E2E.MEMORY_TARGET_PACKAGE)
        composeRule.waitForTag("memory_board")
        composeRule.waitForText("Найди все пары (Мемо", substring = true)

        val root = composeRule.rootBounds()
        val titleBounds = composeRule.onNodeWithText("Найди все пары (Мемо", substring = true).bounds()
        val boardBounds = composeRule.onNodeWithTag("memory_board").bounds()

        assertWithinRoot(titleBounds, root, "Memory title on tablet portrait")
        assertWithinRoot(boardBounds, root, "Memory board on tablet portrait")
        assertTrue(
            "Expected memory board below title, title=$titleBounds, board=$boardBounds",
            boardBounds.top >= titleBounds.bottom - 2f
        )
    }
}
