package com.applock.pixel

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.InputStreamReader

object TestHelpers {

    const val APP_PACKAGE = "com.applock.pixel"
    const val TARGET_SETTINGS_PACKAGE = "com.android.settings"
    const val LAUNCH_TIMEOUT_MS = 8_000L

    fun getDeviceWithAccessibilityPreserved(instrumentation: Instrumentation): UiDevice {
        Configurator.getInstance().uiAutomationFlags =
            UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        return UiDevice.getInstance(instrumentation)
    }

    fun runShellCommand(instrumentation: Instrumentation, cmd: String): String {
        val pfd: ParcelFileDescriptor = instrumentation.uiAutomation.executeShellCommand(cmd)
        BufferedReader(InputStreamReader(ParcelFileDescriptor.AutoCloseInputStream(pfd))).use { reader ->
            return reader.readText()
        }
    }

    fun enableAccessibilityService(instrumentation: Instrumentation) {
        val appPackage = instrumentation.targetContext.packageName
        val serviceComponent = "$appPackage/$APP_PACKAGE.service.AppLockAccessibilityService"
        runShellCommand(
            instrumentation,
            "appops set $appPackage ACCESS_RESTRICTED_SETTINGS allow"
        )
        runShellCommand(
            instrumentation,
            "appops set $appPackage SYSTEM_ALERT_WINDOW allow"
        )
        runShellCommand(
            instrumentation,
            "settings put secure enabled_accessibility_services null"
        )
        Thread.sleep(300L)
        runShellCommand(
            instrumentation,
            "settings put secure enabled_accessibility_services $serviceComponent"
        )
        runShellCommand(instrumentation, "settings put secure accessibility_enabled 1")
        // Give the system a brief moment to bind the AccessibilityService
        Thread.sleep(2_000L)
    }

    fun resetAppState(app: AppLockApplication) = runBlocking {
        val current = app.repository.settingsFlow.first()
        current.instantUnlockedPackages.forEach { pkg ->
            app.repository.setAppAvailable(pkg, available = false)
        }
        current.timedLockedApps.keys.forEach { pkg ->
            app.repository.removeTimedRule(pkg)
        }
        app.repository.savePattern(listOf(0, 1, 2, 5))
        app.repository.setBiometricEnabled(false)
        app.repository.setProtectSystemSettings(false)
        app.repository.setOnboardingCompleted(true)
        app.repository.setLockingEnabled(true)
        app.repository.updateMathSettings(maxAddend = 7, addendCount = 2, requiredCount = 3)
        app.repository.updateMemorySettings(columns = 5, rows = 6)
        app.sessionManager.onScreenOff()
        app.sessionManager.usageTimer.clearAll()
    }

    fun launchTargetApp(context: Context, packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        } ?: error("No launch intent for $packageName")
        context.startActivity(intent)
    }

    fun pressHome(device: UiDevice) {
        device.pressHome()
        device.waitForIdle(2_000L)
    }

    /**
     * Reads the current math expression (`a + b + ... = ?`, `? + b = c`, or `a + ? = c`)
     * from the UI, enters the correct answer on the keypad, taps OK, and returns the addends.
     */
    fun solveCurrentMathProblem(device: UiDevice): List<Int> {
        val exprObj = device.wait(Until.findObject(By.textContains("?")), 6_000L)
            ?: error("Math expression not found on screen")
        val exprText = exprObj.text
        val (lhs, rhs) = exprText.split("=").map { it.trim() }
        val (addends, answer) = if (rhs == "?") {
            val parsed = lhs.split("+").map { it.trim().toInt() }
            parsed to parsed.sum()
        } else {
            val total = rhs.toInt()
            val known = lhs.split("+").map { it.trim() }.first { it != "?" }.toInt()
            val missing = total - known
            listOf(known, missing) to missing
        }

        answer.toString().forEach { digit ->
            val digitBtn = device.wait(Until.findObject(By.text(digit.toString())), 3_000L)
                ?: error("Keypad digit '$digit' not found for expression '$exprText'")
            digitBtn.click()
        }
        val okBtn = device.wait(Until.findObject(By.text("OK")), 3_000L)
            ?: error("OK button not found for expression '$exprText'")
        okBtn.click()
        device.wait(Until.findObject(By.textContains("Правильно")), 2_000L)
        device.wait(Until.gone(By.textContains("Правильно")), 7_000L)
        device.waitForIdle(1_000L)
        return addends
    }
}
