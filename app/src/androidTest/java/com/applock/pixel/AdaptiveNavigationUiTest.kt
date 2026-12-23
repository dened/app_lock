package com.applock.pixel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.applock.pixel.E2E.assertHorizontalNavigation
import com.applock.pixel.E2E.assertVerticalNavigation
import com.applock.pixel.E2E.assertWithinRoot
import com.applock.pixel.E2E.bounds
import com.applock.pixel.E2E.clickNavTab
import com.applock.pixel.E2E.navTabBounds
import com.applock.pixel.E2E.rootBounds
import com.applock.pixel.E2E.waitForText
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E coverage for adaptive navigation and non-clipped content on phone/tablet windows.
 *
 * Compact width (phone portrait) must keep the bottom navigation bar, medium/expanded
 * widths (tablet portrait/landscape, phone landscape) must switch to the navigation rail.
 * Settings, statistics and onboarding must stay inside the window at those sizes.
 */
@RunWith(AndroidJUnit4::class)
class AdaptiveNavigationUiTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private lateinit var app: AppLockApplication
    private lateinit var device: UiDevice
    private lateinit var displayState: E2E.DisplayState
    private lateinit var rotationState: E2E.RotationState
    private var scenario: ActivityScenario<MainActivity>? = null

    private val tabLabels = listOf("Доступные", "Таймер", "Статистика", "Настройки")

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
        }
        TestHelpers.pressHome(device)
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
        E2E.restoreRotationState(rotationState, device)
        E2E.restoreDisplayState(displayState, device)
        TestHelpers.resetAppState(app)
        TestHelpers.pressHome(device)
    }

    @Test
    fun compactPhone_showsBottomNavigation_andSettingsAndStatsStayVisible() {
        scenario = E2E.launchMainActivity(app)
        composeRule.waitForText("Блокировка активна")

        val root = composeRule.rootBounds()
        val tabBounds = tabLabels.map { composeRule.navTabBounds(it) }
        assertHorizontalNavigation(tabBounds, root)

        composeRule.clickNavTab("Настройки")
        composeRule.waitForText("Статус службы")
        val serviceStatus = composeRule.onNodeWithText("Статус службы").bounds()
        assertWithinRoot(serviceStatus, root, "Settings service status card")

        composeRule.onNodeWithText("Биометрия").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Изменить графический ключ").performScrollTo().assertIsDisplayed()

        composeRule.clickNavTab("Статистика")
        composeRule.waitForText("История (", substring = true)
        val historyTab = composeRule.onNodeWithText("История (", substring = true).bounds()
        val factsTab = composeRule.onNodeWithText("Примеры (", substring = true).bounds()
        assertWithinRoot(historyTab, root, "Stats history tab")
        assertWithinRoot(factsTab, root, "Stats facts tab")

        // The bottom bar must still be usable after switching tabs.
        assertHorizontalNavigation(tabLabels.map { composeRule.navTabBounds(it) }, root)
    }

    @Test
    fun tabletLandscape_showsNavigationRail_andContentStaysVisible() {
        E2E.applyDisplayOverride(E2E.TABLET_LANDSCAPE, device)
        scenario = E2E.launchMainActivity(app)
        composeRule.waitForText("Блокировка активна")

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a wide tablet window, got ${root.width}x${root.height}",
            root.width >= 840f && root.height >= 480f
        )
        val tabBounds = tabLabels.map { composeRule.navTabBounds(it) }
        assertVerticalNavigation(tabBounds, root)

        composeRule.clickNavTab("Настройки")
        composeRule.waitForText("Статус службы")
        assertWithinRoot(
            composeRule.onNodeWithText("Статус службы").bounds(),
            root,
            "Tablet settings service status card"
        )
        composeRule.onNodeWithText("Биометрия").performScrollTo().assertIsDisplayed()

        composeRule.clickNavTab("Статистика")
        composeRule.waitForText("История (", substring = true)
        assertWithinRoot(
            composeRule.onNodeWithText("История (", substring = true).bounds(),
            root,
            "Tablet stats history tab"
        )
        assertWithinRoot(
            composeRule.onNodeWithText("Примеры (", substring = true).bounds(),
            root,
            "Tablet stats facts tab"
        )
    }

    @Test
    fun tabletPortrait_showsNavigationRail_andSettingsNotClipped() {
        E2E.applyDisplayOverride(E2E.TABLET_PORTRAIT, device)
        scenario = E2E.launchMainActivity(app)
        composeRule.waitForText("Блокировка активна")

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a medium/expanded tablet window, got ${root.width}x${root.height}",
            root.width >= 600f
        )
        assertVerticalNavigation(tabLabels.map { composeRule.navTabBounds(it) }, root)

        composeRule.clickNavTab("Настройки")
        composeRule.waitForText("Статус службы")
        assertWithinRoot(
            composeRule.onNodeWithText("Статус службы").bounds(),
            root,
            "Portrait tablet settings service status card"
        )
    }

    @Test
    fun phoneLandscape_showsNavigationRail_andSettingsNotClipped() {
        E2E.rotateLandscape(device)
        scenario = E2E.launchMainActivity(app)
        composeRule.waitForText("Блокировка активна")

        val root = composeRule.rootBounds()
        assertTrue(
            "Expected a wide, short landscape window, got ${root.width}x${root.height}",
            root.width > root.height
        )
        assertVerticalNavigation(tabLabels.map { composeRule.navTabBounds(it) }, root)

        composeRule.clickNavTab("Настройки")
        composeRule.waitForText("Статус службы")
        assertWithinRoot(
            composeRule.onNodeWithText("Статус службы").bounds(),
            root,
            "Landscape settings service status card"
        )
    }

    @Test
    fun wideTabletOnboarding_isScrollableAndNotClipped() {
        E2E.applyDisplayOverride(E2E.TABLET_LANDSCAPE, device)
        runBlocking { app.repository.setOnboardingCompleted(false) }

        scenario = E2E.launchMainActivity(app)
        composeRule.waitForText("Настройка App Lock")

        val root = composeRule.rootBounds()
        assertWithinRoot(
            composeRule.onNodeWithText("Настройка App Lock").bounds(),
            root,
            "Onboarding title"
        )
        composeRule.onNodeWithText("1. Родительский ключ").assertIsDisplayed()
        composeRule.onNodeWithText("3. Специальные возможности")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Продолжить").performScrollTo().assertIsDisplayed()
    }
}
