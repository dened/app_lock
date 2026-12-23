package com.applock.pixel

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicLong

@RunWith(AndroidJUnit4::class)
class BlockingAndTimedGamesIntegrationTest {

    private lateinit var device: UiDevice
    private lateinit var app: AppLockApplication
    private val fakeClockMs = AtomicLong(100_000L)

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = TestHelpers.getDeviceWithAccessibilityPreserved(instrumentation)
        app = instrumentation.targetContext.applicationContext as AppLockApplication

        fakeClockMs.set(100_000L)
        app.sessionManager.elapsedRealtimeProvider = { fakeClockMs.get() }

        TestHelpers.resetAppState(app)
        TestHelpers.enableAccessibilityService(instrumentation)
        TestHelpers.pressHome(device)
    }

    @After
    fun tearDown() {
        app.sessionManager.elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
        TestHelpers.resetAppState(app)
        TestHelpers.pressHome(device)
    }

    @Test
    fun instantLock_blocksTargetAppAndShowsPatternScreen() {
        runBlocking {
            app.repository.setAppAvailable(TestHelpers.TARGET_SETTINGS_PACKAGE, available = false)
        }
        Thread.sleep(500L)

        TestHelpers.launchTargetApp(app, TestHelpers.TARGET_SETTINGS_PACKAGE)

        val patternPrompt = device.wait(
            Until.findObject(By.text("Введите графический ключ")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected LockActivity pattern screen to block Settings", patternPrompt)
    }

    @Test
    fun timedLock_triggersMathMinigame_unlocksOnSolve_andRetriggersAfterInterval() {
        runBlocking {
            app.repository.updateMathSettings(maxAddend = 6, addendCount = 2, requiredCount = 2)
            app.repository.setTimedRule(
                TimedAppRule(
                    packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                    intervalMinutes = 1,
                    challengeTypes = setOf(ChallengeType.MATH)
                )
            )
        }
        Thread.sleep(500L)

        // 1. Open target app: should NOT be blocked immediately
        TestHelpers.launchTargetApp(app, TestHelpers.TARGET_SETTINGS_PACKAGE)
        val settingsVisible = device.wait(
            Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertTrue("Expected target app to open before time limit", settingsVisible)
        assertNull(
            "Math challenge should not appear before 1 minute elapses",
            device.findObject(By.text("Время отдохнуть и решить задачи"))
        )

        // 2. Advance clock past 1 minute -> Math minigame must appear
        fakeClockMs.addAndGet(62_000L)
        val mathTitle = device.wait(
            Until.findObject(By.text("Время отдохнуть и решить задачи")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected Math minigame after 1 minute", mathTitle)

        // 3. Solve 2 problems -> LockActivity should close and return to Settings
        repeat(2) {
            val addends = TestHelpers.solveCurrentMathProblem(device)
            assertEquals(2, addends.size)
            assertTrue(addends.all { it in 1..6 })
        }

        val returnedToSettings = device.wait(
            Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertTrue("Expected target app to return after solving math challenge", returnedToSettings)

        // 4. Advance clock past 1 minute AGAIN without leaving app -> must re-trigger!
        fakeClockMs.addAndGet(62_000L)
        val mathTitleSecondTime = device.wait(
            Until.findObject(By.text("Время отдохнуть и решить задачи")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull(
            "Expected Math minigame to re-trigger after second interval",
            mathTitleSecondTime
        )
    }

    @Test
    fun timedLock_switchesGameBetweenMemoryAndMath() {
        // Start with MEMORY minigame
        runBlocking {
            app.repository.setTimedRule(
                TimedAppRule(
                    packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                    intervalMinutes = 1,
                    challengeTypes = setOf(ChallengeType.MEMORY)
                )
            )
        }
        Thread.sleep(500L)

        TestHelpers.launchTargetApp(app, TestHelpers.TARGET_SETTINGS_PACKAGE)
        assertTrue(
            device.wait(
                Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
                TestHelpers.LAUNCH_TIMEOUT_MS
            )
        )

        fakeClockMs.addAndGet(62_000L)
        val memoryTitle = device.wait(
            Until.findObject(By.text("Найди все пары (Мемо 5×6)")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected Memory 5x6 minigame to appear", memoryTitle)
        assertNotNull(
            "Expected Memory progress counter",
            device.findObject(By.textContains("Найдено: 0 / 15"))
        )

        // Now change the rule to MATH and return home
        TestHelpers.pressHome(device)
        runBlocking {
            app.repository.setTimedRule(
                TimedAppRule(
                    packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                    intervalMinutes = 1,
                    challengeTypes = setOf(ChallengeType.MATH)
                )
            )
            app.sessionManager.usageTimer.clearAll()
        }
        Thread.sleep(500L)

        TestHelpers.launchTargetApp(app, TestHelpers.TARGET_SETTINGS_PACKAGE)
        assertTrue(
            device.wait(
                Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
                TestHelpers.LAUNCH_TIMEOUT_MS
            )
        )

        fakeClockMs.addAndGet(62_000L)
        val mathTitle = device.wait(
            Until.findObject(By.text("Время отдохнуть и решить задачи")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected minigame to switch to Math after rule change", mathTitle)
    }

    @Test
    fun timedLock_survivesVolumeOverlayAndNotificationShade() {
        runBlocking {
            app.repository.updateMathSettings(maxAddend = 5, addendCount = 2, requiredCount = 1)
            app.repository.setTimedRule(
                TimedAppRule(
                    packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                    intervalMinutes = 1,
                    challengeTypes = setOf(ChallengeType.MATH)
                )
            )
        }
        Thread.sleep(500L)

        TestHelpers.launchTargetApp(app, TestHelpers.TARGET_SETTINGS_PACKAGE)
        assertTrue(
            device.wait(
                Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
                15_000L
            )
        )

        // Trigger SystemUI overlays while using the timed-locked app:
        // 1. Volume slider (auto-dismisses without re-firing app window event)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        TestHelpers.runShellCommand(instrumentation, "input keyevent KEYCODE_VOLUME_UP")
        Thread.sleep(1_000L)

        // 2. Notification shade + Quick Settings expand and collapse
        TestHelpers.runShellCommand(instrumentation, "cmd statusbar expand-notifications")
        Thread.sleep(700L)
        TestHelpers.runShellCommand(instrumentation, "cmd statusbar collapse")
        Thread.sleep(700L)
        TestHelpers.runShellCommand(instrumentation, "cmd statusbar expand-settings")
        Thread.sleep(700L)
        TestHelpers.runShellCommand(instrumentation, "cmd statusbar collapse")
        device.wait(
            Until.hasObject(By.pkg(TestHelpers.TARGET_SETTINGS_PACKAGE).depth(0)),
            5_000L
        )

        // Advance clock past 1 minute -> Math challenge must still trigger!
        fakeClockMs.addAndGet(62_000L)
        val mathTitle = device.wait(
            Until.findObject(By.text("Время отдохнуть и решить задачи")),
            15_000L
        )
        assertNotNull("Expected Math minigame after SystemUI overlays", mathTitle)
    }
}
