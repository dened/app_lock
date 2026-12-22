package com.applock.pixel.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.applock.pixel.AppLockApplication
import com.applock.pixel.analytics.AppDiagnostics
import com.applock.pixel.data.AppLockSettings
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.PendingChallenge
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
    private var pendingChallenges: Map<String, PendingChallenge> = emptyMap()
    private lateinit var packageTracker: ForegroundPackageTracker
    private var timerJob: Job? = null

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                val app = application as AppLockApplication
                app.sessionManager.onScreenOff()
                if (::packageTracker.isInitialized) {
                    packageTracker.onScreenOff()
                }
                timerJob?.cancel()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        packageTracker = ForegroundPackageTracker(packageName)
        val app = application as AppLockApplication

        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        AppDiagnostics.setKey("a11y_connected", true)
        AppDiagnostics.logEvent(
            "a11y_service_connected",
            mapOf("has_overlay_permission" to Settings.canDrawOverlays(this))
        )

        serviceScope.launch {
            app.repository.pendingChallengesFlow.collectLatest { pending ->
                pendingChallenges = pending
            }
        }

        serviceScope.launch {
            var previousLockingEnabled: Boolean? = null
            app.repository.settingsFlow.collectLatest { settings ->
                val lockingChanged = previousLockingEnabled != null &&
                    previousLockingEnabled != settings.lockingEnabled
                previousLockingEnabled = settings.lockingEnabled
                currentSettings = settings

                AppDiagnostics.setKey("locking_enabled", settings.lockingEnabled)
                AppDiagnostics.setKey("instant_unlocked_count", settings.instantUnlockedPackages.size)
                AppDiagnostics.setKey("timed_locked_count", settings.timedLockedApps.size)
                AppDiagnostics.setKey("has_pattern", settings.patternHash != null)
                AppDiagnostics.setKey(
                    "bard_instant_locked",
                    settings.isInstantLocked(
                        packageName = ForegroundPackageTracker.BARD_PACKAGE,
                        selfPackageName = packageName
                    )
                )
                AppDiagnostics.setKey(
                    "bard_timed_locked",
                    ForegroundPackageTracker.BARD_PACKAGE in settings.timedLockedApps
                )

                if (lockingChanged) {
                    AppDiagnostics.logEvent(
                        "locking_toggled",
                        mapOf("enabled" to settings.lockingEnabled)
                    )
                    timerJob?.cancel()
                    app.sessionManager.resetSession()
                } else if (!settings.lockingEnabled) {
                    timerJob?.cancel()
                    app.sessionManager.resetSession()
                }

                if (!settings.lockingEnabled) {
                    return@collectLatest
                }

                val pkg = packageTracker.currentForegroundPackage
                if (pkg != null && pkg != packageName && !packageTracker.isLauncherPackage(pkg)) {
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

        if (!::packageTracker.isInitialized) {
            packageTracker = ForegroundPackageTracker(packageName)
        }

        val app = application as AppLockApplication
        val resolution = packageTracker.onWindowStateChanged(rawPkg, className, currentSettings)
        logWindowTransition(rawPkg, className, resolution)

        when (resolution) {
            ForegroundPackageTracker.Resolution.IgnoreOverlay -> {
                // Keep current foreground package and active timer untouched for IME / SystemUI / permission overlays.
                return
            }

            ForegroundPackageTracker.Resolution.SelfInForeground -> {
                app.sessionManager.usageTimer
                    .onForegroundAppChanged(null, app.sessionManager.elapsedRealtimeProvider())
                timerJob?.cancel()
                return
            }

            is ForegroundPackageTracker.Resolution.Launcher -> {
                app.sessionManager.usageTimer
                    .onForegroundAppChanged(null, app.sessionManager.elapsedRealtimeProvider())
                app.sessionManager.onActivePackageChanged(resolution.packageName)
                timerJob?.cancel()
                return
            }

            is ForegroundPackageTracker.Resolution.App -> {
                if (resolution.packageName != rawPkg) {
                    Log.d(TAG, "Mapped $rawPkg ($className) -> ${resolution.packageName}")
                }
                if (!resolution.changed) return
                if (!currentSettings.lockingEnabled) return
                app.sessionManager.onActivePackageChanged(resolution.packageName)
                evaluatePackage(resolution.packageName)
            }
        }
    }

    private fun evaluatePackage(pkg: String) {
        val settings = currentSettings
        val app = application as AppLockApplication
        val session = app.sessionManager

        if (!settings.lockingEnabled) {
            timerJob?.cancel()
            session.usageTimer.onForegroundAppChanged(null, session.elapsedRealtimeProvider())
            return
        }

        val isInstantLocked = settings.isInstantLocked(
            packageName = pkg,
            selfPackageName = packageName
        )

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
            val allowedTypes = timedRule.resolvedChallengeTypes()
            val existingPending = pendingChallenges[pkg]
            if (existingPending != null && existingPending.challengeType in allowedTypes) {
                timerJob?.cancel()
                session.usageTimer.onForegroundAppChanged(null, session.elapsedRealtimeProvider())
                Log.d(TAG, "Resuming pending challenge for $pkg (${existingPending.challengeType})")
                launchLockScreen(
                    targetPackage = pkg,
                    mode = LockActivity.MODE_CHALLENGE,
                    challengeType = existingPending.challengeType
                )
                return
            }
            Log.d(TAG, "Starting timed monitor for $pkg (${timedRule.intervalMinutes} min)")
            val now = session.elapsedRealtimeProvider()
            session.usageTimer.onForegroundAppChanged(pkg, now)
            startTimedMonitor(pkg, timedRule.intervalMinutes, allowedTypes)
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
        val startAccumulatedMs = app.sessionManager.usageTimer.getAccumulatedMs(pkg)
        AppDiagnostics.logEvent(
            "timed_monitor_started",
            mapOf(
                "target_pkg" to pkg,
                "interval_min" to intervalMinutes,
                "accumulated_ms" to startAccumulatedMs
            )
        )
        timerJob = serviceScope.launch {
            var limitReached = false
            try {
                while (isActive && packageTracker.currentForegroundPackage == pkg) {
                    val now = app.sessionManager.elapsedRealtimeProvider()
                    val reached = app.sessionManager.usageTimer.tickAndCheckLimit(
                        packageName = pkg,
                        limitMinutes = intervalMinutes,
                        nowMs = now
                    )
                    if (reached) {
                        limitReached = true
                        val totalMs = app.sessionManager.usageTimer.getAccumulatedMs(pkg)
                        Log.d(TAG, "Timed limit reached for $pkg, launching challenge")
                        AppDiagnostics.logEvent(
                            "timed_limit_reached",
                            mapOf(
                                "target_pkg" to pkg,
                                "interval_min" to intervalMinutes,
                                "accumulated_ms" to totalMs
                            )
                        )
                        val chosenChallenge = app.repository.getOrCreatePendingChallengeType(
                            packageName = pkg,
                            allowedTypes = challengeTypes
                        )
                        launchLockScreen(
                            targetPackage = pkg,
                            mode = LockActivity.MODE_CHALLENGE,
                            challengeType = chosenChallenge
                        )
                        break
                    }
                    delay(1_000L)
                }
            } finally {
                if (!limitReached) {
                    AppDiagnostics.logEvent(
                        "timed_monitor_stopped",
                        mapOf(
                            "target_pkg" to pkg,
                            "new_fg_pkg" to (packageTracker.currentForegroundPackage ?: "null"),
                            "accumulated_ms" to app.sessionManager.usageTimer.getAccumulatedMs(pkg)
                        )
                    )
                }
            }
        }
    }

    private fun logWindowTransition(
        rawPkg: String,
        className: String?,
        resolution: ForegroundPackageTracker.Resolution
    ) {
        val resolutionName = when (resolution) {
            ForegroundPackageTracker.Resolution.IgnoreOverlay -> "ignore_overlay"
            ForegroundPackageTracker.Resolution.SelfInForeground -> "self"
            is ForegroundPackageTracker.Resolution.Launcher -> "launcher"
            is ForegroundPackageTracker.Resolution.App -> if (resolution.changed) "app_changed" else "app_same"
        }
        val resolvedPkg = when (resolution) {
            is ForegroundPackageTracker.Resolution.Launcher -> resolution.packageName
            is ForegroundPackageTracker.Resolution.App -> resolution.packageName
            else -> packageTracker.currentForegroundPackage ?: rawPkg
        }

        AppDiagnostics.setKey("last_raw_pkg", rawPkg)
        AppDiagnostics.setKey("last_class_name", className.orEmpty())
        AppDiagnostics.setKey("last_resolved_pkg", resolvedPkg)
        AppDiagnostics.setKey("last_resolution", resolutionName)
        AppDiagnostics.logBreadcrumb("WSC raw=$rawPkg cls=$className res=$resolutionName resolved=$resolvedPkg")

        val isInterestingOverlay = resolution is ForegroundPackageTracker.Resolution.IgnoreOverlay &&
            (rawPkg.contains("inputmethod", ignoreCase = true) ||
                rawPkg == ForegroundPackageTracker.GOOGLE_QUICK_SEARCH_PACKAGE ||
                rawPkg == ForegroundPackageTracker.BARD_PACKAGE)
        val isChangedAppOrGemini = (resolution is ForegroundPackageTracker.Resolution.App && resolution.changed) ||
            rawPkg == ForegroundPackageTracker.GOOGLE_QUICK_SEARCH_PACKAGE ||
            rawPkg == ForegroundPackageTracker.BARD_PACKAGE

        if (isInterestingOverlay || isChangedAppOrGemini) {
            AppDiagnostics.logEvent(
                "a11y_window_event",
                mapOf(
                    "raw_pkg" to rawPkg,
                    "class_name" to (className ?: "null"),
                    "resolved_pkg" to resolvedPkg,
                    "resolution" to resolutionName,
                    "bard_locked" to (
                        currentSettings.isInstantLocked(
                            packageName = ForegroundPackageTracker.BARD_PACKAGE,
                            selfPackageName = packageName
                        ) ||
                            ForegroundPackageTracker.BARD_PACKAGE in currentSettings.timedLockedApps
                        )
                )
            )
        }
    }

    private fun launchLockScreen(
        targetPackage: String,
        mode: String,
        challengeType: ChallengeType
    ) {
        val hasOverlay = Settings.canDrawOverlays(this)
        AppDiagnostics.logEvent(
            "lock_launch_attempt",
            mapOf(
                "target_pkg" to targetPackage,
                "lock_mode" to mode,
                "challenge_type" to challengeType.name,
                "has_overlay_permission" to hasOverlay
            )
        )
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
        runCatching {
            startActivity(intent)
        }.onFailure { error ->
            AppDiagnostics.logEvent(
                "lock_launch_failed",
                mapOf(
                    "target_pkg" to targetPackage,
                    "lock_mode" to mode,
                    "error_type" to error.javaClass.simpleName,
                    "has_overlay_permission" to hasOverlay
                )
            )
            AppDiagnostics.recordNonFatal(
                tag = "launch_lock_screen",
                throwable = error,
                context = mapOf(
                    "target_pkg" to targetPackage,
                    "lock_mode" to mode,
                    "has_overlay_permission" to hasOverlay.toString()
                )
            )
        }
    }

    override fun onInterrupt() {
        timerJob?.cancel()
        AppDiagnostics.setKey("a11y_connected", false)
        AppDiagnostics.logEvent("a11y_service_interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        AppDiagnostics.setKey("a11y_connected", false)
        AppDiagnostics.logEvent("a11y_service_destroyed")
        runCatching { unregisterReceiver(screenOffReceiver) }
        serviceScope.cancel()
    }

    companion object {
        private const val TAG = "AppLockA11yService"
    }
}
