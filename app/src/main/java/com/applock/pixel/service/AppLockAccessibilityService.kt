package com.applock.pixel.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.util.Log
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
    private var lastNonSelfPackage: String? = null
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
                lastNonSelfPackage = null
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
                val pkg = currentForegroundPackage
                if (pkg != null && pkg != packageName && pkg !in ignoredPackages) {
                    evaluatePackage(pkg)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val rawPkg = event.packageName?.toString() ?: return
        val className = event.className?.toString()

        Log.d(TAG, "Window state changed: pkg=$rawPkg, class=$className")

        if (rawPkg == packageName) {
            // Our own app or LockActivity is in front; pause timed usage counting
            val app = application as AppLockApplication
            app.sessionManager.usageTimer
                .onForegroundAppChanged(null, app.sessionManager.elapsedRealtimeProvider())
            currentForegroundPackage = rawPkg
            timerJob?.cancel()
            return
        }

        if (rawPkg.contains("inputmethod")) {
            // Soft keyboard overlay: keep counting usage for the underlying app
            return
        }

        if (rawPkg == SYSTEM_UI_PACKAGE &&
            className?.contains("VolumeDialog", ignoreCase = true) == true
        ) {
            // Transient volume overlay: keep counting usage for the underlying app
            return
        }

        if (rawPkg in ignoredPackages) {
            // Launcher or system UI: pause timer, and if user went to launcher, clear instant unlock
            val app = application as AppLockApplication
            app.sessionManager.usageTimer
                .onForegroundAppChanged(null, app.sessionManager.elapsedRealtimeProvider())
            if (rawPkg.contains("launcher")) {
                app.sessionManager.onActivePackageChanged(rawPkg)
                lastNonSelfPackage = rawPkg
            }
            currentForegroundPackage = rawPkg
            timerJob?.cancel()
            return
        }

        val pkg = ForegroundPackageResolver.resolveEffectivePackage(
            rawPkg = rawPkg,
            className = className,
            currentForegroundPackage = currentForegroundPackage,
            lastNonSelfPackage = lastNonSelfPackage,
            selfPackage = packageName,
            settings = currentSettings
        )
        if (pkg != rawPkg) {
            Log.d(TAG, "Mapped $rawPkg ($className) -> $pkg")
        }

        lastNonSelfPackage = pkg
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
            session.usageTimer.onForegroundAppChanged(null, session.elapsedRealtimeProvider())
            if (!session.isInstantUnlocked(pkg)) {
                Log.d(TAG, "Launching instant lock for $pkg")
                launchLockScreen(
                    targetPackage = pkg,
                    mode = LockActivity.MODE_INSTANT,
                    challengeType = ChallengeType.MATH
                )
            } else {
                Log.d(TAG, "Skipping instant lock for $pkg (already unlocked in session)")
            }
            return
        }

        val timedRule = settings.timedLockedApps[pkg]
        if (timedRule != null) {
            val now = session.elapsedRealtimeProvider()
            session.usageTimer.onForegroundAppChanged(pkg, now)
            startTimedMonitor(pkg, timedRule.intervalMinutes, timedRule.resolvedChallengeTypes())
        } else {
            timerJob?.cancel()
            session.usageTimer.onForegroundAppChanged(null, session.elapsedRealtimeProvider())
        }
    }

    private fun startTimedMonitor(
        pkg: String,
        intervalMinutes: Int,
        challengeTypes: Set<ChallengeType>
    ) {
        timerJob?.cancel()
        val app = application as AppLockApplication
        timerJob = serviceScope.launch {
            while (isActive && currentForegroundPackage == pkg) {
                val now = app.sessionManager.elapsedRealtimeProvider()
                val reached = app.sessionManager.usageTimer.tickAndCheckLimit(
                    packageName = pkg,
                    limitMinutes = intervalMinutes,
                    nowMs = now
                )
                if (reached) {
                    val chosenChallenge = challengeTypes.randomOrNull() ?: ChallengeType.MATH
                    launchLockScreen(
                        targetPackage = pkg,
                        mode = LockActivity.MODE_CHALLENGE,
                        challengeType = chosenChallenge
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

    companion object {
        private const val TAG = "AppLockA11yService"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}

internal object ForegroundPackageResolver {
    const val GOOGLE_QUICK_SEARCH_PACKAGE = "com.google.android.googlequicksearchbox"
    const val BARD_PACKAGE = "com.google.android.apps.bard"

    private val GEMINI_CLASS_MARKERS = listOf(
        "robin",
        "bard",
        "gemini",
        "assistant.surfaces.voice"
    )

    /**
     * Maps Google Quick Search Box Gemini/Bard windows to the standalone Gemini package
     * when that package is locked, since `com.google.android.apps.bard` delegates its UI there.
     */
    fun resolveEffectivePackage(
        rawPkg: String,
        className: String?,
        currentForegroundPackage: String?,
        lastNonSelfPackage: String?,
        selfPackage: String,
        settings: AppLockSettings
    ): String {
        if (rawPkg != GOOGLE_QUICK_SEARCH_PACKAGE) {
            return rawPkg
        }
        val isBardLocked = BARD_PACKAGE in settings.instantLockedPackages ||
            BARD_PACKAGE in settings.timedLockedApps
        if (!isBardLocked) {
            return rawPkg
        }

        val isContinuingBardSession = currentForegroundPackage == BARD_PACKAGE ||
            (currentForegroundPackage == selfPackage && lastNonSelfPackage == BARD_PACKAGE)
        if (isContinuingBardSession) {
            return BARD_PACKAGE
        }

        if (className.isNullOrBlank()) {
            return rawPkg
        }
        val lowerClass = className.lowercase()
        val isGeminiActivity = GEMINI_CLASS_MARKERS.any { marker -> marker in lowerClass }
        return if (isGeminiActivity) BARD_PACKAGE else rawPkg
    }
}
