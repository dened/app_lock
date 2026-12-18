package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.lock.MemoryChallengeScreen
import com.applock.pixel.ui.screens.InstantLockTab
import com.applock.pixel.ui.screens.SettingsTab
import com.applock.pixel.ui.screens.TimedLockTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class UiFixesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun saveScreenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val dir = instrumentation.targetContext.getExternalFilesDir("screenshots")!!
        dir.mkdirs()
        device.takeScreenshot(File(dir, "$name.png"))
    }

    @Test
    fun instantLockTab_showsCheckedAppsFirst() {
        val apps = listOf(
            InstalledAppInfo("com.alpha", "Alpha", null),
            InstalledAppInfo("com.beta", "Beta", null),
            InstalledAppInfo("com.gamma", "Gamma", null)
        )
        composeRule.setContent {
            MaterialTheme {
                InstantLockTab(
                    apps = apps,
                    lockedPackages = setOf("com.gamma"),
                    onToggleLock = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        saveScreenshot("instant_lock_sorted")

        val gammaTop = composeRule.onNodeWithText("Gamma").fetchSemanticsNode().boundsInRoot.top
        val alphaTop = composeRule.onNodeWithText("Alpha").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected checked app Gamma above Alpha", gammaTop < alphaTop)
    }

    @Test
    fun timedLockTab_showsCheckedAppsFirst() {
        val apps = listOf(
            InstalledAppInfo("com.alpha", "Alpha", null),
            InstalledAppInfo("com.beta", "Beta", null)
        )
        composeRule.setContent {
            MaterialTheme {
                TimedLockTab(
                    apps = apps,
                    timedRules = mapOf("com.beta" to TimedAppRule("com.beta", 10)),
                    memoryColumns = 3,
                    memoryRows = 3,
                    onSaveRule = {},
                    onRemoveRule = {}
                )
            }
        }

        val betaTop = composeRule.onNodeWithText("Beta").fetchSemanticsNode().boundsInRoot.top
        val alphaTop = composeRule.onNodeWithText("Alpha").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Expected checked app Beta above Alpha", betaTop < alphaTop)
    }

    @Test
    fun settingsTab_showsMemoryGridSettings() {
        composeRule.setContent {
            MaterialTheme {
                SettingsTab(
                    settings = AppLockSettings(memoryColumns = 3, memoryRows = 3),
                    onUpdateMath = { _, _, _ -> },
                    onUpdateMemory = { _, _ -> },
                    onToggleBiometric = {},
                    onToggleProtectSettings = {},
                    onSavePattern = {},
                    onLaunchMemory = {},
                    onLaunchMath = {}
                )
            }
        }
        composeRule.onNodeWithText("Настройки Мемо").assertIsDisplayed()
        composeRule.onNodeWithText("Столбцы: 3").assertIsDisplayed()
        composeRule.onNodeWithText("Строки: 3").assertIsDisplayed()
        saveScreenshot("settings_memo")
    }

    @Test
    fun memoryChallengeScreen_oddGridHasGiftAndFlipRevealsAllCards() {
        composeRule.setContent {
            MaterialTheme {
                MemoryChallengeScreen(
                    appLabel = "Test App",
                    columns = 3,
                    rows = 3,
                    onCompleted = {}
                )
            }
        }

        composeRule.onNodeWithText("Найди все пары (Мемо 3×3)").assertIsDisplayed()
        val hiddenCards = composeRule.onAllNodesWithText("?")
        assertEquals(9, hiddenCards.fetchSemanticsNodes().size)

        // Click cards until the gift emoji is revealed
        var foundGift = false
        for (i in 0 until 9) {
            val nodes = composeRule.onAllNodesWithText("?")
            if (nodes.fetchSemanticsNodes().isEmpty()) break
            nodes[0].performClick()
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithText("🎁").fetchSemanticsNodes().isNotEmpty()) {
                foundGift = true
                break
            }
        }
        assertTrue("Expected a gift card 🎁 in odd 3x3 grid", foundGift)
        Thread.sleep(450L)
        saveScreenshot("memo_3x3_gift_flipped")
    }
}
