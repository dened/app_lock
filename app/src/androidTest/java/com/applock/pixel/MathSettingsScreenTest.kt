package com.applock.pixel

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.MathChallengeSettings
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.ui.screens.MathSettingsScreen
import com.applock.pixel.ui.screens.SettingsTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MathSettingsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun defaultState_onlyAdditionCheckedAndCannotBeUnchecked() {
        composeRule.setContent {
            MaterialTheme {
                MathSettingsScreen(
                    settings = MathChallengeSettings(),
                    onUpdate = {},
                    onBack = {}
                )
            }
        }

        val checkboxes = composeRule.onAllNodes(isToggleable())
        checkboxes.assertCountEquals(3)
        checkboxes[0].assertIsOn().assertIsNotEnabled()
        checkboxes[1].assertIsOff().assertIsEnabled()
        checkboxes[2].assertIsOff().assertIsEnabled()

        composeRule.onNodeWithText("Настройки сложения (ADDITION)").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Настройки удвоения (DOUBLING)").assertCountEquals(0)
        composeRule.onAllNodesWithText("Где может быть знак вопроса (?):").assertCountEquals(0)
    }

    @Test
    fun checkingDoublingAndMissingAddend_showsCardsAndAllowsUncheckingAddition() {
        composeRule.setContent {
            MaterialTheme {
                var current by remember { mutableStateOf(MathChallengeSettings()) }
                MathSettingsScreen(
                    settings = current,
                    onUpdate = { current = it },
                    onBack = {}
                )
            }
        }

        // Enable DOUBLING
        composeRule.onNodeWithText("Удвоение (DOUBLING)").performScrollTo().performClick()
        composeRule.onNodeWithText("Настройки удвоения (DOUBLING)").performScrollTo().assertIsDisplayed()

        // Enable MISSING_ADDEND
        composeRule.onNodeWithText("Пропущенное слагаемое (MISSING_ADDEND)").performScrollTo().performClick()
        composeRule.onNodeWithText("Где может быть знак вопроса (?):")
            .performScrollTo()
            .assertIsDisplayed()

        // Now ADDITION checkbox is enabled and can be unchecked
        composeRule.onNodeWithText("Сложение (ADDITION)").performScrollTo()
        val checkboxes = composeRule.onAllNodes(isToggleable())
        checkboxes[0].assertIsOn().assertIsEnabled()
        checkboxes[1].assertIsOn().assertIsEnabled()
        checkboxes[2].assertIsOn().assertIsEnabled()

        composeRule.onNodeWithText("Сложение (ADDITION)").performClick()
        composeRule.onAllNodes(isToggleable())[0].assertIsOff().assertIsEnabled()
        composeRule.onAllNodesWithText("Настройки сложения (ADDITION)").assertCountEquals(0)
    }

    @Test
    fun missingAddend_lastSelectedPositionChipIsDisabled() {
        val initial = MathChallengeSettings(
            enabledTypes = setOf(MathProblemType.MISSING_ADDEND),
            missingAddendCount = 3,
            missingAddendPositions = setOf(1)
        )

        composeRule.setContent {
            MaterialTheme {
                var current by remember { mutableStateOf(initial) }
                MathSettingsScreen(
                    settings = current,
                    onUpdate = { current = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText("2-е слагаемое")
            .performScrollTo()
            .assertIsSelected()
            .assertIsNotEnabled()
        composeRule.onNodeWithText("1-е слагаемое")
            .performScrollTo()
            .assertIsNotSelected()
            .assertIsEnabled()
        composeRule.onNodeWithText("3-е слагаемое")
            .performScrollTo()
            .assertIsNotSelected()
            .assertIsEnabled()

        // Selecting a second chip re-enables the first one
        composeRule.onNodeWithText("1-е слагаемое").performClick()
        composeRule.onNodeWithText("1-е слагаемое").assertIsSelected().assertIsEnabled()
        composeRule.onNodeWithText("2-е слагаемое").assertIsSelected().assertIsEnabled()
    }

    @Test
    fun addendSlotEditor_presetsUpdateSelectionAndLastNumberChipIsDisabled() {
        val updates = mutableListOf<MathChallengeSettings>()

        composeRule.setContent {
            MaterialTheme {
                var current by remember { mutableStateOf(MathChallengeSettings()) }
                MathSettingsScreen(
                    settings = current,
                    onUpdate = {
                        updates.add(it)
                        current = it
                    },
                    onBack = {}
                )
            }
        }

        // Slot 1 presets (index 0 because slots 1 and 2 are both initially expanded)
        composeRule.onAllNodesWithText("Только 1")[0].performScrollTo().performClick()
        assertEquals(setOf(1), updates.last().additionOptionsForSlot(0))

        // Chip "1" in slot 1 is now the sole selected number and must be disabled
        composeRule.onAllNodesWithText("1")[0]
            .performScrollTo()
            .assertIsSelected()
            .assertIsNotEnabled()

        composeRule.onAllNodesWithText("1–7")[0].performScrollTo().performClick()
        assertEquals((1..7).toSet(), updates.last().additionOptionsForSlot(0))

        composeRule.onAllNodesWithText("1–9")[0].performScrollTo().performClick()
        assertEquals((1..9).toSet(), updates.last().additionOptionsForSlot(0))

        composeRule.onAllNodesWithText("1–10")[0].performScrollTo().performClick()
        assertEquals((1..10).toSet(), updates.last().additionOptionsForSlot(0))
    }

    @Test
    fun settingsTab_showsMathSummaryCardAndInvokesOnOpenMathSettings() {
        var openedMathSettings = false
        val settings = AppLockSettings(
            mathSettings = MathChallengeSettings(
                requiredCount = 4,
                enabledTypes = setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING)
            )
        )

        composeRule.setContent {
            MaterialTheme {
                SettingsTab(
                    settings = settings,
                    onOpenMathSettings = { openedMathSettings = true },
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

        composeRule.onNodeWithText("Математический челлендж").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Типы: Сложение, Удвоение").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Примеров для разблокировки: 4").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Настроить математику").performScrollTo().performClick()
        assertTrue(openedMathSettings)
    }
}
