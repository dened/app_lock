package com.applock.pixel.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.applock.pixel.AppLockApplication
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.ui.lock.LockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AppLockAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentSettings = AppLockSettings()
    private var currentForegroundPackage: String? = null
    private var timerJob: Job? = null

    private val ignoredPackages = setOf(
        "com.android.systemui",
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher3",
        "com.google.android.inputmethod.latin",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                val app = application as AppLockApplication
                app.sessionManager.onScreenOff()
                currentForegroundPackage = null
                timerJob?.cancel()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as AppLockApplication

        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        serviceScope.launch {
            app.repository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName) {
            // Our own app or LockActivity is in front; pause timed usage counting
            (application as AppLockApplication).sessionManager.usageTimer
                .onForegroundAppChanged(null, SystemClock.elapsedRealtime())
            timerJob?.cancel()
            return
        }

        if (pkg in ignoredPackages) {
            // Launcher or system UI: pause timer, and if user went to launcher, clear instant unlock
            val app = application as AppLockApplication
            app.sessionManager.usageTimer.onForegroundAppChanged(null, SystemClock.elapsedRealtime())
            if (pkg.contains("launcher")) {
                app.sessionManager.onActivePackageChanged(pkg)
            }
            currentForegroundPackage = pkg
            timerJob?.cancel()
            return
        }

        if (pkg == currentForegroundPackage) return
        currentForegroundPackage = pkg

        val app = application as AppLockApplication
        app.sessionManager.onActivePackageChanged(pkg)

        evaluatePackage(pkg)
    }

    private fun evaluatePackage(pkg: String) {
        val settings = currentSettings
        val app = application as AppLockApplication
        val session = app.sessionManager

        val isInstantLocked = pkg in settings.instantLockedPackages ||
            (settings.protectSystemSettings && pkg == "com.android.settings")

        if (isInstantLocked && settings.patternHash != null) {
            timerJob?.cancel()
            session.usageTimer.onForegroundAppChanged(null, SystemClock.elapsedRealtime())
            if (!session.isInstantUnlocked(pkg)) {
                launchLockScreen(
                    targetPackage = pkg,
                    mode = LockActivity.MODE_INSTANT,
                    challengeType = ChallengeType.MATH
                )
            }
            return
        }

        val timedRule = settings.timedLockedApps[pkg]
        if (timedRule != null) {
            val now = SystemClock.elapsedRealtime()
            session.usageTimer.onForegroundAppChanged(pkg, now)
            startTimedMonitor(pkg, timedRule.intervalMinutes, timedRule.challengeType)
        } else {
            timerJob?.cancel()
            session.usageTimer.onForegroundAppChanged(null, SystemClock.elapsedRealtime())
        }
    }

    private fun startTimedMonitor(
        pkg: String,
        intervalMinutes: Int,
        challengeType: ChallengeType
    ) {
        timerJob?.cancel()
        val app = application as AppLockApplication
        timerJob = serviceScope.launch {
            while (isActive && currentForegroundPackage == pkg) {
                val now = SystemClock.elapsedRealtime()
                val reached = app.sessionManager.usageTimer.tickAndCheckLimit(
                    packageName = pkg,
                    limitMinutes = intervalMinutes,
                    nowMs = now
                )
                if (reached) {
                    launchLockScreen(
                        targetPackage = pkg,
                        mode = LockActivity.MODE_CHALLENGE,
                        challengeType = challengeType
                    )
                    break
                }
                delay(1_000L)
            }
        }
    }

    private fun launchLockScreen(
        targetPackage: String,
        mode: String,
        challengeType: ChallengeType
    ) {
        val intent = Intent(this, LockActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(LockActivity.EXTRA_TARGET_PACKAGE, targetPackage)
            putExtra(LockActivity.EXTRA_LOCK_MODE, mode)
            putExtra(LockActivity.EXTRA_CHALLENGE_TYPE, challengeType.name)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {
        timerJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(screenOffReceiver) }
        serviceScope.cancel()
    }
}
