package com.applock.pixel

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameSettingsIntegrationTest {

    private lateinit var device: UiDevice
    private lateinit var app: AppLockApplication

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        device = UiDevice.getInstance(instrumentation)
        app = instrumentation.targetContext.applicationContext as AppLockApplication
        TestHelpers.resetAppState(app)
        TestHelpers.pressHome(device)
    }

    @After
    fun tearDown() {
        TestHelpers.resetAppState(app)
        TestHelpers.pressHome(device)
    }

    private fun launchChallenge(challengeType: ChallengeType) {
        val intent = Intent(app, LockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, TestHelpers.TARGET_SETTINGS_PACKAGE)
            putExtra(LockActivity.EXTRA_LOCK_MODE, LockActivity.MODE_CHALLENGE)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, challengeType.name)
        }
        app.startActivity(intent)
    }

    @Test
    fun mathSettings_areRespectedOnFirstProblemAndRequiredCount() {
        runBlocking {
            app.repository.updateMathSettings(maxAddend = 4, addendCount = 2, requiredCount = 2)
        }
        Thread.sleep(300L)

        launchChallenge(ChallengeType.MATH)
        assertNotNull(
            device.wait(
                Until.findObject(By.text("Время отдохнуть и решить задачи")),
                TestHelpers.LAUNCH_TIMEOUT_MS
            )
        )

        val firstAddends = TestHelpers.solveCurrentMathProblem(device)
        assertEquals("Expected 2 addends on first problem", 2, firstAddends.size)
        assertTrue("Expected addends in 1..4, got $firstAddends", firstAddends.all { it in 1..4 })

        // Still on math screen after 1st problem (requiredCount = 2)
        assertNotNull(
            device.wait(Until.findObject(By.textContains("?")), 3_000L)
        )

        val secondAddends = TestHelpers.solveCurrentMathProblem(device)
        assertEquals(2, secondAddends.size)
        assertTrue(secondAddends.all { it in 1..4 })

        // Should finish LockActivity after 2nd problem
        val closed = device.wait(
            Until.gone(By.text("Время отдохнуть и решить задачи")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertTrue("Expected LockActivity to close after 2 solved problems", closed)
    }

    @Test
    fun mathSettings_changingSettingsUpdatesAddendCountMaxAndRequiredCount() {
        runBlocking {
            app.repository.updateMathSettings(maxAddend = 25, addendCount = 4, requiredCount = 4)
        }
        Thread.sleep(300L)

        launchChallenge(ChallengeType.MATH)
        assertNotNull(
            device.wait(
                Until.findObject(By.text("Время отдохнуть и решить задачи")),
                TestHelpers.LAUNCH_TIMEOUT_MS
            )
        )

        // First problem must already reflect updated addendCount=4 (or 2 for doubling/missing) and maxAddend=25
        val firstAddends = TestHelpers.solveCurrentMathProblem(device)
        assertTrue("Expected 2 or 4 addends on first problem, got ${firstAddends.size}", firstAddends.size in setOf(2, 4))
        assertTrue("Expected addends in 1..25, got $firstAddends", firstAddends.all { it in 1..25 })

        // Solve 2 more (total 3 of 4) -> must still stay open
        repeat(2) {
            val addends = TestHelpers.solveCurrentMathProblem(device)
            assertTrue(addends.size in setOf(2, 4))
            assertTrue(addends.all { it in 1..25 })
            assertNotNull(device.wait(Until.findObject(By.textContains("?")), 3_000L))
        }

        // Solve 4th -> must close
        TestHelpers.solveCurrentMathProblem(device)
        val closed = device.wait(
            Until.gone(By.text("Время отдохнуть и решить задачи")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertTrue("Expected LockActivity to close after 4 solved problems", closed)
    }

    @Test
    fun gameSelection_persistsAndChangesBetweenMathAndMemory() = runBlocking {
        app.repository.setTimedRule(
            TimedAppRule(
                packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                intervalMinutes = 5,
                challengeTypes = setOf(ChallengeType.MATH)
            )
        )
        var settings = app.repository.settingsFlow.first()
        assertEquals(
            setOf(ChallengeType.MATH),
            settings.timedLockedApps[TestHelpers.TARGET_SETTINGS_PACKAGE]?.resolvedChallengeTypes()
        )

        // Change to MEMORY
        app.repository.setTimedRule(
            TimedAppRule(
                packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                intervalMinutes = 10,
                challengeTypes = setOf(ChallengeType.MEMORY)
            )
        )
        settings = app.repository.settingsFlow.first()
        val updatedRule = settings.timedLockedApps[TestHelpers.TARGET_SETTINGS_PACKAGE]
        assertNotNull(updatedRule)
        assertEquals(10, updatedRule!!.intervalMinutes)
        assertEquals(setOf(ChallengeType.MEMORY), updatedRule.resolvedChallengeTypes())

        // Change to both MATH + MEMORY
        app.repository.setTimedRule(
            TimedAppRule(
                packageName = TestHelpers.TARGET_SETTINGS_PACKAGE,
                intervalMinutes = 10,
                challengeTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY)
            )
        )
        settings = app.repository.settingsFlow.first()
        assertEquals(
            setOf(ChallengeType.MATH, ChallengeType.MEMORY),
            settings.timedLockedApps[TestHelpers.TARGET_SETTINGS_PACKAGE]?.resolvedChallengeTypes()
        )
    }

    @Test
    fun memorySettings_applyToLockActivityAndRespectTopSafeArea() {
        runBlocking {
            app.repository.updateMemorySettings(columns = 3, rows = 3)
            val saved = app.repository.settingsFlow.first()
            assertEquals(3, saved.memoryColumns)
            assertEquals(3, saved.memoryRows)
        }
        Thread.sleep(300L)

        launchChallenge(ChallengeType.MEMORY)
        val title = device.wait(
            Until.findObject(By.text("Найди все пары (Мемо 3×3)")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected Memo 3x3 title", title)
        val bounds = title!!.visibleBounds
        assertTrue(
            "Expected Memo title to be below status bar / camera cutout, but top=${bounds.top}",
            bounds.top >= 48
        )

        val dir = InstrumentationRegistry.getInstrumentation()
            .targetContext.getExternalFilesDir("screenshots")!!
        dir.mkdirs()
        device.takeScreenshot(java.io.File(dir, "lock_activity_memo_3x3.png"))
    }

    @Test
    fun mainActivity_respectsTopSafeArea() {
        val intent = Intent(app, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        app.startActivity(intent)

        val title = device.wait(
            Until.findObject(By.text("App Lock (Настройки)")),
            TestHelpers.LAUNCH_TIMEOUT_MS
        )
        assertNotNull("Expected App Lock lock screen in MainActivity", title)
        assertTrue(
            "Expected MainActivity content below status bar, top=${title!!.visibleBounds.top}",
            title.visibleBounds.top >= 48
        )

        val dir = InstrumentationRegistry.getInstrumentation()
            .targetContext.getExternalFilesDir("screenshots")!!
        dir.mkdirs()
        device.takeScreenshot(java.io.File(dir, "main_activity_lock.png"))
    }
}
