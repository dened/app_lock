package com.applock.pixel

import android.content.Intent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.ui.components.PATTERN_LOCK_TEST_TAG
import com.applock.pixel.ui.lock.LockActivity
import org.junit.Assert.assertTrue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Shared helpers for the full-screen/tablet E2E suite.
 *
 * Window-size changes are applied at the display level (`wm size` / `wm density`) and
 * rotations via the system user-rotation setting, because those are the only ways to
 * exercise the real adaptive layout decisions (`BoxWithConstraints` maxWidth/maxHeight).
 * Every helper captures and restores the original device state.
 */
object E2E {

    const val MATH_TARGET_PACKAGE = "com.example.applock.e2e.math"
    const val MEMORY_TARGET_PACKAGE = "com.example.applock.e2e.memory"
    const val LOCK_TARGET_PACKAGE = "com.example.applock.e2e.lock"

    val TEST_PATTERN = listOf(0, 1, 2, 5)

    /** Pixel 9a portrait: 411 x 924 dp -> compact width. */
    val PHONE_PORTRAIT = DisplayOverride(null, null, null)
    /** 2560 x 1600 px @ 320 dpi -> 1280 x 800 dp, wide + tall (two-pane). */
    val TABLET_LANDSCAPE = DisplayOverride(2560, 1600, 320)
    /** 1600 x 2560 px @ 320 dpi -> 800 x 1280 dp, medium width tablet portrait. */
    val TABLET_PORTRAIT = DisplayOverride(1600, 2560, 320)

    data class DisplayOverride(
        val widthPx: Int?,
        val heightPx: Int?,
        val densityDpi: Int?
    )

    data class DisplayState(
        val overrideSize: String?,
        val overrideDensity: String?
    )

    data class RotationState(
        val accelerometerRotation: String,
        val userRotation: String
    )

    fun instrumentation() = InstrumentationRegistry.getInstrumentation()

    fun device(): UiDevice = TestHelpers.getDeviceWithAccessibilityPreserved(instrumentation())

    fun shell(command: String): String = TestHelpers.runShellCommand(instrumentation(), command)

    // ---------------------------------------------------------------- display

    fun captureDisplayState(): DisplayState {
        val size = shell("wm size")
        val density = shell("wm density")
        return DisplayState(
            overrideSize = size.lineSequence()
                .firstOrNull { it.startsWith("Override size:") }
                ?.substringAfter("Override size:")?.trim(),
            overrideDensity = density.lineSequence()
                .firstOrNull { it.startsWith("Override density:") }
                ?.substringAfter("Override density:")?.trim()
        )
    }

    fun restoreDisplayState(state: DisplayState, device: UiDevice) {
        if (state.overrideSize != null) {
            shell("wm size ${state.overrideSize}")
        } else {
            shell("wm size reset")
        }
        if (state.overrideDensity != null) {
            shell("wm density ${state.overrideDensity}")
        } else {
            shell("wm density reset")
        }
        waitForDisplayState(state.overrideSize, state.overrideDensity)
        device.waitForIdle(1_000L)
    }

    fun applyDisplayOverride(override: DisplayOverride, device: UiDevice) {
        if (override.widthPx == null || override.heightPx == null) {
            shell("wm size reset")
        } else {
            shell("wm size ${override.widthPx}x${override.heightPx}")
        }
        if (override.densityDpi == null) {
            shell("wm density reset")
        } else {
            shell("wm density ${override.densityDpi}")
        }
        val expectedSize = override.widthPx?.let { w -> "${w}x${override.heightPx}" }
        val expectedDensity = override.densityDpi?.toString()
        waitForDisplayState(expectedSize, expectedDensity)
        device.waitForIdle(1_500L)
    }

    private fun waitForDisplayState(expectedSize: String?, expectedDensity: String?) {
        val deadline = System.currentTimeMillis() + 15_000L
        while (System.currentTimeMillis() < deadline) {
            val size = shell("wm size")
            val density = shell("wm density")
            val sizeOk = if (expectedSize == null) {
                !size.contains("Override size:")
            } else {
                size.contains("Override size: $expectedSize")
            }
            val densityOk = if (expectedDensity == null) {
                !density.contains("Override density:")
            } else {
                density.contains("Override density: $expectedDensity")
            }
            if (sizeOk && densityOk) return
            Thread.sleep(150L)
        }
        error(
            "Display override did not apply (expected size=$expectedSize, " +
                "density=$expectedDensity):\n${shell("wm size")}\n${shell("wm density")}"
        )
    }

    // --------------------------------------------------------------- rotation

    fun captureRotationState(): RotationState = RotationState(
        accelerometerRotation = shell("settings get system accelerometer_rotation").trim(),
        userRotation = shell("settings get system user_rotation").trim()
    )

    fun restoreRotationState(state: RotationState, device: UiDevice) {
        shell("settings put system user_rotation ${state.userRotation}")
        shell("settings put system accelerometer_rotation ${state.accelerometerRotation}")
        Thread.sleep(800L)
        device.waitForIdle(1_000L)
    }

    /** Locks the system rotation to the given user rotation (0 = portrait, 1 = landscape). */
    fun setUserRotation(device: UiDevice, rotation: Int) {
        shell("settings put system accelerometer_rotation 0")
        shell("settings put system user_rotation $rotation")
        val expected = "mCurrentRotation=ROTATION_${rotation * 90}"
        val deadline = System.currentTimeMillis() + 15_000L
        while (System.currentTimeMillis() < deadline) {
            if (shell("dumpsys window displays").contains(expected)) {
                device.waitForIdle(1_500L)
                return
            }
            Thread.sleep(150L)
        }
        error("Rotation $rotation did not apply")
    }

    fun rotateLandscape(device: UiDevice) = setUserRotation(device, 1)

    fun rotatePortrait(device: UiDevice) = setUserRotation(device, 0)

    // ------------------------------------------------------------- activities

    fun launchMainActivity(app: AppLockApplication): ActivityScenario<MainActivity> =
        ActivityScenario.launch(
            Intent(app, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        )

    fun launchChallenge(
        app: AppLockApplication,
        challengeType: ChallengeType,
        targetPackage: String
    ): ActivityScenario<LockActivity> = ActivityScenario.launch(
        Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, challengeType.name)
        }
    )

    fun launchInstantLock(
        app: AppLockApplication,
        targetPackage: String
    ): ActivityScenario<LockActivity> = ActivityScenario.launch(
        Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_INSTANT)
        }
    )

    // ------------------------------------------------------------ compose wait

    fun ComposeTestRule.waitForText(
        text: String,
        substring: Boolean = false,
        timeoutMillis: Long = 15_000L
    ) {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun ComposeTestRule.waitForTextGone(
        text: String,
        substring: Boolean = false,
        timeoutMillis: Long = 15_000L
    ) {
        waitUntil(timeoutMillis) {
            onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isEmpty()
        }
    }

    fun ComposeTestRule.waitForTag(tag: String, timeoutMillis: Long = 15_000L) {
        waitUntil(timeoutMillis) {
            onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    fun ComposeTestRule.rootBounds(): Rect = onRoot().fetchSemanticsNode().boundsInRoot

    fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot

    fun ComposeTestRule.navTabBounds(label: String): Rect =
        onNode(hasText(label) and hasClickAction()).bounds()

    fun ComposeTestRule.clickNavTab(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitForIdle()
    }

    fun assertWithinRoot(
        rect: Rect,
        root: Rect,
        label: String,
        tolerance: Float = 2f
    ) {
        assertTrue(
            "$label is clipped on the left: left=${rect.left}, root=$root",
            rect.left >= root.left - tolerance
        )
        assertTrue(
            "$label is clipped on the right: right=${rect.right}, root=$root",
            rect.right <= root.right + tolerance
        )
        assertTrue(
            "$label is clipped on the top: top=${rect.top}, root=$root",
            rect.top >= root.top - tolerance
        )
        assertTrue(
            "$label is clipped on the bottom: bottom=${rect.bottom}, root=$root",
            rect.bottom <= root.bottom + tolerance
        )
    }

    /** Asserts the four navigation entries are laid out in a single horizontal row. */
    fun assertHorizontalNavigation(bounds: List<Rect>, root: Rect) {
        val centersY = bounds.map { it.center.y }
        val spread = centersY.max() - centersY.min()
        assertTrue(
            "Expected bottom navigation items on one row, y-centers=$centersY",
            spread <= max(24f, root.height * 0.03f)
        )
        val centersX = bounds.map { it.center.x }
        assertTrue(
            "Expected navigation items ordered left-to-right, x-centers=$centersX",
            centersX.zipWithNext().all { (a, b) -> b > a }
        )
        assertTrue(
            "Expected bottom navigation near the bottom of the window, bounds=$bounds",
            bounds.all { it.center.y > root.top + root.height * 0.7f }
        )
    }

    /** Asserts the four navigation entries are laid out in a single vertical rail. */
    fun assertVerticalNavigation(bounds: List<Rect>, root: Rect) {
        val centersX = bounds.map { it.center.x }
        val spread = centersX.max() - centersX.min()
        assertTrue(
            "Expected navigation rail items in one column, x-centers=$centersX",
            spread <= max(24f, root.width * 0.03f)
        )
        val centersY = bounds.map { it.center.y }
        assertTrue(
            "Expected rail items ordered top-to-bottom, y-centers=$centersY",
            centersY.zipWithNext().all { (a, b) -> b > a }
        )
        assertTrue(
            "Expected the rail on the left side, bounds=$bounds",
            bounds.all { it.center.x < root.left + root.width * 0.3f }
        )
        assertTrue(
            "Expected a vertically distributed rail, bounds=$bounds",
            centersY.max() - centersY.min() > root.height * 0.1f
        )
    }

    // --------------------------------------------------------------- pattern

    /**
     * Draws [pattern] on the 3x3 grid. Uses one continuous gesture with a small
     * pre-move so the first node is registered after touch slop is exceeded.
     */
    fun ComposeTestRule.enterPattern(pattern: List<Int> = TEST_PATTERN) {
        require(pattern.isNotEmpty())
        val grid = onNodeWithTag(PATTERN_LOCK_TEST_TAG)
        grid.performTouchInput {
            val cell = width / 3f
            fun center(index: Int) = Offset(
                x = cell * (index % 3) + cell / 2f,
                y = cell * (index / 3) + cell / 2f
            )

            val first = center(pattern.first())
            down(first)
            advanceEventTime(60L)
            // Move inside the first node but past touch slop so onDragStart hits it.
            moveTo(first + Offset(cell * 0.25f, 0f))
            advanceEventTime(60L)
            pattern.drop(1).forEach { index ->
                moveTo(center(index))
                advanceEventTime(60L)
            }
            up()
        }
        waitForIdle()
    }

    fun ComposeTestRule.patternGridBounds(): Rect =
        onNodeWithTag(PATTERN_LOCK_TEST_TAG).bounds()

    fun ComposeTestRule.assertNoPatternError() {
        assertTrue(
            "Unexpected wrong-pattern error",
            onAllNodesWithText("Неверный графический ключ").fetchSemanticsNodes().isEmpty()
        )
    }

    // ------------------------------------------------------------------ math

    fun ComposeTestRule.mathExpressionText(): String {
        waitForText("=", substring = true)
        val node = onAllNodes(hasText("=", substring = true))[0].fetchSemanticsNode()
        return node.config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    fun ComposeTestRule.currentAnswerText(): String? {
        val node = onAllNodes(hasText("—")).fetchSemanticsNodes()
        if (node.isNotEmpty()) return null
        // The answer is a plain, non-clickable numeric text node.
        val candidates = onAllNodes(
            SemanticsMatcher("numeric answer") { semantics ->
                val texts = semantics.config.getOrNull(SemanticsProperties.Text)
                texts != null &&
                    !semantics.config.contains(SemanticsActions.OnClick) &&
                    texts.joinToString("") { it.text }.matches(Regex("\\d{1,3}"))
            }
        ).fetchSemanticsNodes()
        if (candidates.isEmpty()) return null
        return candidates.first().config[SemanticsProperties.Text]
            .joinToString("") { it.text }
    }

    fun answerFor(expression: String): Int {
        val (lhs, rhs) = expression.split("=").map { it.trim() }
        return if (rhs == "?") {
            lhs.split("+").sumOf { it.trim().toInt() }
        } else {
            val total = rhs.toInt()
            val known = lhs.split("+").map { it.trim() }.first { it != "?" }.toInt()
            total - known
        }
    }

    fun ComposeTestRule.enterMathDigits(digits: String) {
        digits.forEach { digit ->
            onNode(hasText(digit.toString()) and hasClickAction())
                .performScrollTo()
                .performClick()
        }
        waitForIdle()
    }

    fun ComposeTestRule.confirmMathAnswer() {
        onNode(hasText("OK") and hasClickAction())
            .performScrollTo()
            .performClick()
        waitForIdle()
    }

    fun ComposeTestRule.solveCurrentMathProblem(): Int {
        val expression = mathExpressionText()
        val answer = answerFor(expression)
        enterMathDigits(answer.toString())
        confirmMathAnswer()
        return answer
    }

    // --------------------------------------------------------------- numeric

    fun assertSame(a: Float, b: Float, tolerance: Float, label: String) {
        assertTrue("$label: expected $a ~= $b (tolerance $tolerance)", abs(a - b) <= tolerance)
    }

    fun assertBetween(value: Float, minValue: Float, maxValue: Float, label: String) {
        assertTrue(
            "$label: expected $value in [$minValue, $maxValue]",
            value >= min(minValue, maxValue) && value <= max(minValue, maxValue)
        )
    }
}
