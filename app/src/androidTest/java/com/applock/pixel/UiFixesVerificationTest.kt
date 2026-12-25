package com.applock.pixel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.TimedAppRule
import com.applock.pixel.domain.profile.ProfilePresets
import com.applock.pixel.ui.InstalledAppInfo
import com.applock.pixel.ui.lock.MemoryChallengeScreen
import com.applock.pixel.ui.screens.AvailableAppsTab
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
    fun availableAppsTab_showsCheckedAppsFirst() {
        val apps = listOf(
            InstalledAppInfo("com.alpha", "Alpha", null),
            InstalledAppInfo("com.beta", "Beta", null),
            InstalledAppInfo("com.gamma", "Gamma", null)
        )
        composeRule.setContent {
            MaterialTheme {
                AvailableAppsTab(
                    apps = apps,
                    unlockedPackages = setOf("com.gamma"),
                    timedPackages = emptySet(),
                    onToggleAvailable = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        saveScreenshot("available_apps_sorted")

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
                    activeProfile = null,
                    activeLockState = null,
                    memoryColumns = 3,
                    memoryRows = 3,
                    onToggleWaitingApp = { _, _ -> },
                    onOpenProfilesList = {},
                    onEditActiveProfile = {},
                    onResetProgress = {}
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
                    onOpenMathSettings = {},
                    onUpdateMemory = { _, _ -> },
                    onUpdateWhatChanged = {},
                    onToggleBiometric = {},
                    onToggleProtectSettings = {},
                    onSavePattern = {},
                    onLaunchMemory = {},
                    onLaunchMath = {},
                    onLaunchWhatChanged = {}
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
        val hiddenNodes = composeRule.onAllNodesWithText("?").fetchSemanticsNodes()
        assertEquals(9, hiddenNodes.size)

        // Record all 9 card centers deterministically so each card is flipped at most once
        val cardCenters = hiddenNodes
            .map { it.boundsInRoot.center }
            .sortedWith(compareBy({ it.y.toInt() }, { it.x.toInt() }))

        fun clickCardAt(targetCenter: androidx.compose.ui.geometry.Offset) {
            val collection = composeRule.onAllNodesWithText("?")
            val currentNodes = collection.fetchSemanticsNodes()
            val matchIndex = currentNodes.indices.minByOrNull { idx ->
                val c = currentNodes[idx].boundsInRoot.center
                val dx = c.x - targetCenter.x
                val dy = c.y - targetCenter.y
                dx * dx + dy * dy
            } ?: return
            collection[matchIndex].performClick()
        }

        fun waitForGiftOrFlipped(expectedHiddenCount: Int): Boolean {
            composeRule.waitUntil(timeoutMillis = 2_000L) {
                composeRule.onAllNodesWithText("🎁").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithText("?").fetchSemanticsNodes().size <= expectedHiddenCount
            }
            return composeRule.onAllNodesWithText("🎁").fetchSemanticsNodes().isNotEmpty()
        }

        var foundGift = false
        for (pairStart in cardCenters.indices step 2) {
            val beforePairHidden = composeRule.onAllNodesWithText("?").fetchSemanticsNodes().size
            clickCardAt(cardCenters[pairStart])
            if (waitForGiftOrFlipped(beforePairHidden - 1)) {
                foundGift = true
                break
            }

            if (pairStart + 1 < cardCenters.size) {
                clickCardAt(cardCenters[pairStart + 1])
                if (waitForGiftOrFlipped(beforePairHidden - 2)) {
                    foundGift = true
                    break
                }
                // Wait for either a matched pair (stays at beforePairHidden - 2) or mismatch reset (returns to beforePairHidden)
                Thread.sleep(900L)
                composeRule.waitUntil(timeoutMillis = 2_000L) {
                    val count = composeRule.onAllNodesWithText("?").fetchSemanticsNodes().size
                    count == beforePairHidden || count == beforePairHidden - 2
                }
            }
        }
        assertTrue(
            "Expected a gift card 🎁 in odd 3x3 grid (remaining ?= ${composeRule.onAllNodesWithText("?").fetchSemanticsNodes().size})",
            foundGift
        )
        Thread.sleep(450L)
        saveScreenshot("memo_3x3_gift_flipped")
    }

    @Test
    fun availableAppsTab_headerScrollsWithAppList() {
        val apps = (1..20).map { i ->
            InstalledAppInfo("com.app$i", "App $i", null)
        }
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.height(300.dp)) {
                    AvailableAppsTab(
                        apps = apps,
                        unlockedPackages = emptySet(),
                        timedPackages = emptySet(),
                        onToggleAvailable = { _, _ -> },
                        headerContent = { Text("HEADER_BANNER") }
                    )
                }
            }
        }

        composeRule.onNodeWithText("HEADER_BANNER").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("App 20"))
        composeRule.onNodeWithText("App 20").assertIsDisplayed()
        assertTrue(
            "Expected header banner to scroll off-screen when scrolling to bottom",
            composeRule.onAllNodesWithText("HEADER_BANNER").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun timedLockTab_headerAndProfileBannerScrollWithAppList() {
        val apps = (1..20).map { i ->
            InstalledAppInfo("com.app$i", "App $i", null)
        }
        val profile = ProfilePresets.createDefaultProfile()
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.height(300.dp)) {
                    TimedLockTab(
                        apps = apps,
                        timedRules = emptyMap(),
                        activeProfile = profile,
                        activeLockState = null,
                        onToggleWaitingApp = { _, _ -> },
                        onOpenProfilesList = {},
                        onEditActiveProfile = {},
                        onResetProgress = {},
                        headerContent = { Text("HEADER_BANNER") }
                    )
                }
            }
        }

        composeRule.onNodeWithText("HEADER_BANNER").assertIsDisplayed()
        composeRule.onNodeWithText(profile.name).assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("App 20"))
        composeRule.onNodeWithText("App 20").assertIsDisplayed()
        assertTrue(
            "Expected header banner to scroll off-screen",
            composeRule.onAllNodesWithText("HEADER_BANNER").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Expected active profile banner to scroll off-screen",
            composeRule.onAllNodesWithText(profile.name).fetchSemanticsNodes().isEmpty()
        )
    }
}
