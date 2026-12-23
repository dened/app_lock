package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathSessionProblemRecord
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.screens.AvailableAppsTab
import com.applock.pixel.ui.screens.StatsTab
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class InstantLockAndStatsIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: AppLockApplication

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        app = instrumentation.targetContext.applicationContext as AppLockApplication
        TestHelpers.resetAppState(app)
    }

    @After
    fun tearDown() {
        TestHelpers.resetAppState(app)
    }

    private fun switchForApp(label: String): SemanticsNodeInteraction {
        val labelCenterY = composeRule.onNodeWithText(label)
            .fetchSemanticsNode()
            .boundsInRoot
            .center
            .y
        val toggles = composeRule.onAllNodes(isToggleable())
        val nodes = toggles.fetchSemanticsNodes()
        val matchIndex = nodes.indices.minByOrNull { idx ->
            abs(nodes[idx].boundsInRoot.center.y - labelCenterY)
        } ?: error("No toggle switch found for app '$label'")
        return toggles[matchIndex]
    }

    @Test
    fun availableAppsTab_defaultAllowlistShowsAllLaunchableAppsOff() {
        val apps = listOf(
            InstalledAppInfo("com.example.alpha", "Alpha", null),
            InstalledAppInfo("com.example.beta", "Beta", null)
        )
        composeRule.setContent {
            MaterialTheme {
                AvailableAppsTab(
                    apps = apps,
                    unlockedPackages = emptySet(),
                    timedPackages = emptySet(),
                    onToggleAvailable = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        switchForApp("Alpha").assertIsOff()
        switchForApp("Beta").assertIsOff()
    }

    @Test
    fun availableAppsTab_unlockedAppShowsOnAndTimedAppShowsOffWithSubtitle() {
        val apps = listOf(
            InstalledAppInfo("com.example.locked", "Locked App", null),
            InstalledAppInfo("com.example.unlocked", "Unlocked App", null),
            InstalledAppInfo("com.example.timed", "Timed App", null)
        )
        composeRule.setContent {
            MaterialTheme {
                AvailableAppsTab(
                    apps = apps,
                    unlockedPackages = setOf("com.example.unlocked"),
                    timedPackages = setOf("com.example.timed"),
                    onToggleAvailable = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        switchForApp("Locked App").assertIsOff()
        switchForApp("Unlocked App").assertIsOn()
        switchForApp("Timed App").assertIsOff()
        composeRule.onNodeWithText("В списке ожидания").assertIsDisplayed()
    }

    @Test
    fun availableAppsTab_settingsEntryReflectsProtectSystemSettingsTrue() {
        val apps = listOf(
            InstalledAppInfo(TestHelpers.TARGET_SETTINGS_PACKAGE, "Settings", null),
            InstalledAppInfo("com.example.other", "Other", null)
        )
        composeRule.setContent {
            MaterialTheme {
                AvailableAppsTab(
                    apps = apps,
                    unlockedPackages = setOf(TestHelpers.TARGET_SETTINGS_PACKAGE),
                    timedPackages = emptySet(),
                    protectSystemSettings = true,
                    onToggleAvailable = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        switchForApp("Settings").assertIsOff()
        switchForApp("Other").assertIsOff()
    }

    @Test
    fun availableAppsTab_settingsEntryReflectsProtectSystemSettingsFalse() {
        val apps = listOf(
            InstalledAppInfo(TestHelpers.TARGET_SETTINGS_PACKAGE, "Settings", null),
            InstalledAppInfo("com.example.other", "Other", null)
        )
        composeRule.setContent {
            MaterialTheme {
                AvailableAppsTab(
                    apps = apps,
                    unlockedPackages = emptySet(),
                    timedPackages = emptySet(),
                    protectSystemSettings = false,
                    onToggleAvailable = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        switchForApp("Settings").assertIsOn()
        switchForApp("Other").assertIsOff()
    }

    @Test
    fun repository_setAppAvailablePersistsAllowlistAndSystemSettings() = runBlocking {
        val testPkg = "com.example.sample"

        // Marking app available adds package to allowlist (instantUnlockedPackages) and clears timed rule
        app.repository.setTimedRule(TimedAppRule(testPkg, intervalMinutes = 5))
        app.repository.setAppAvailable(testPkg, available = true)
        var settings = app.repository.settingsFlow.first()
        assertTrue(testPkg in settings.instantUnlockedPackages)
        assertFalse(testPkg in settings.timedLockedApps)
        assertFalse(settings.isInstantLocked(testPkg))

        // Setting timed rule removes app from allowlist
        app.repository.setTimedRule(TimedAppRule(testPkg, intervalMinutes = 5))
        settings = app.repository.settingsFlow.first()
        assertFalse(testPkg in settings.instantUnlockedPackages)
        assertTrue(testPkg in settings.timedLockedApps)

        // Marking app unavailable removes package from allowlist
        app.repository.setAppAvailable(testPkg, available = false)
        settings = app.repository.settingsFlow.first()
        assertFalse(testPkg in settings.instantUnlockedPackages)
        assertTrue(settings.isInstantLocked(testPkg))

        // System settings toggles protectSystemSettings without entering allowlist
        app.repository.setAppAvailable(TestHelpers.TARGET_SETTINGS_PACKAGE, available = false)
        settings = app.repository.settingsFlow.first()
        assertTrue(settings.protectSystemSettings)
        assertFalse(TestHelpers.TARGET_SETTINGS_PACKAGE in settings.instantUnlockedPackages)

        app.repository.setAppAvailable(TestHelpers.TARGET_SETTINGS_PACKAGE, available = true)
        settings = app.repository.settingsFlow.first()
        assertFalse(settings.protectSystemSettings)
        assertFalse(TestHelpers.TARGET_SETTINGS_PACKAGE in settings.instantUnlockedPackages)
    }

    @Test
    fun statsTab_memoCardRendersFlipsAndIdealFlips() {
        val memoSession = ChallengeSessionRecord(
            id = 1L,
            packageName = "com.example.game",
            appLabel = "Demo Game",
            challengeType = ChallengeType.MEMORY,
            startedAt = 1_700_000_000_000L,
            completedAt = 1_700_000_045_000L,
            memoryFlipsCount = 22,
            memoryIdealFlips = 16
        )

        composeRule.setContent {
            MaterialTheme {
                StatsTab(
                    sessions = listOf(memoSession),
                    mathProgress = emptyMap(),
                    onClearStatistics = {},
                    showClearDialog = false,
                    onDismissClearDialog = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Demo Game").assertIsDisplayed()
        composeRule.onNodeWithText("Переворотов: 22").assertIsDisplayed()
        composeRule.onNodeWithText("Идеал: 16").assertIsDisplayed()
    }

    @Test
    fun statsTab_mathCardSpoilerStartsCollapsedAndExpandsWithProblemsAndErrors() {
        val problems = listOf(
            MathSessionProblemRecord(
                expressionText = "3 + 4 = ?",
                correctAnswer = 7,
                solvedFirstTry = true,
                errorsCount = 0
            ),
            MathSessionProblemRecord(
                expressionText = "? + 5 = 9",
                correctAnswer = 4,
                solvedFirstTry = false,
                errorsCount = 2
            )
        )
        val mathSession = ChallengeSessionRecord(
            id = 2L,
            packageName = "com.example.video",
            appLabel = "Video App",
            challengeType = ChallengeType.MATH,
            startedAt = 1_700_000_100_000L,
            completedAt = 1_700_000_130_000L,
            mathSolvedCount = 2,
            mathErrorsCount = 2,
            mathProblems = problems
        )

        composeRule.setContent {
            MaterialTheme {
                StatsTab(
                    sessions = listOf(mathSession),
                    mathProgress = emptyMap(),
                    onClearStatistics = {},
                    showClearDialog = false,
                    onDismissClearDialog = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Collapsed by default
        composeRule.onNodeWithText("Примеры (2)").assertIsDisplayed()
        composeRule.onAllNodesWithText("3 + 4 = 7").assertCountEquals(0)
        composeRule.onAllNodesWithText("4 + 5 = 9").assertCountEquals(0)
        composeRule.onAllNodesWithText("ошибок: 2").assertCountEquals(0)

        // Expand spoiler
        composeRule.onNodeWithText("Примеры (2)").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("3 + 4 = 7").assertIsDisplayed()
        composeRule.onNodeWithText("4 + 5 = 9").assertIsDisplayed()
        composeRule.onNodeWithText("ошибок: 2").assertIsDisplayed()
    }
}
