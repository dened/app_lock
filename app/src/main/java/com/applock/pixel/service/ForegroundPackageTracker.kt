package com.applock.pixel.service

import com.applock.pixel.data.AppLockSettings

/**
 * Resolves raw Accessibility window-state events into logical foreground package transitions,
 * keeping delegated Gemini sessions and transient system overlays from prematurely cancelling
 * active usage timers.
 */
class ForegroundPackageTracker(
    private val selfPackageName: String
) {
    sealed interface Resolution {
        /** Transient overlay (IME, SystemUI, permission dialog); keep current package and timer untouched. */
        data object IgnoreOverlay : Resolution

        /** Our own app / LockActivity is in front; pause timer while keeping [lastTargetPackage]. */
        data object SelfInForeground : Resolution

        /** User navigated to a launcher; pause timer and clear instant-unlock session. */
        data class Launcher(val packageName: String) : Resolution

        /** Active foreground app package (either unchanged or newly entered). */
        data class App(val packageName: String, val changed: Boolean) : Resolution
    }

    var currentForegroundPackage: String? = null
        private set

    private var lastTargetPackage: String? = null

    fun onScreenOff() {
        currentForegroundPackage = null
        lastTargetPackage = null
    }

    fun isLauncherPackage(rawPkg: String): Boolean {
        return rawPkg in LAUNCHER_PACKAGES || rawPkg.contains("launcher", ignoreCase = true)
    }

    fun onWindowStateChanged(
        rawPkg: String,
        className: String?,
        settings: AppLockSettings
    ): Resolution {
        if (rawPkg == selfPackageName) {
            currentForegroundPackage = rawPkg
            return Resolution.SelfInForeground
        }

        if (isTransientOverlay(rawPkg)) {
            return Resolution.IgnoreOverlay
        }

        if (isLauncherPackage(rawPkg)) {
            currentForegroundPackage = rawPkg
            lastTargetPackage = null
            return Resolution.Launcher(rawPkg)
        }

        val resolvedPkg = resolveEffectivePackage(rawPkg, className, settings)
        val changed = resolvedPkg != currentForegroundPackage
        currentForegroundPackage = resolvedPkg
        lastTargetPackage = resolvedPkg
        return Resolution.App(resolvedPkg, changed)
    }

    fun resolveEffectivePackage(
        rawPkg: String,
        className: String?,
        settings: AppLockSettings
    ): String {
        if (!settings.lockingEnabled || rawPkg != GOOGLE_QUICK_SEARCH_PACKAGE) {
            return rawPkg
        }
        val isBardLocked = settings.isInstantLocked(BARD_PACKAGE, selfPackageName) ||
            BARD_PACKAGE in settings.timedLockedApps
        if (!isBardLocked) {
            return rawPkg
        }

        // Keep an active (or LockActivity-paused) Gemini session mapped to BARD_PACKAGE even when
        // googlequicksearchbox emits obfuscated dialog/sheet class names (e.g. "vk", FrameLayout).
        if (currentForegroundPackage == BARD_PACKAGE ||
            (currentForegroundPackage == selfPackageName && lastTargetPackage == BARD_PACKAGE)
        ) {
            return BARD_PACKAGE
        }

        if (className.isNullOrBlank()) {
            return rawPkg
        }
        val lowerClass = className.lowercase()
        val isGeminiActivity = GEMINI_CLASS_MARKERS.any { marker -> marker in lowerClass }
        return if (isGeminiActivity) BARD_PACKAGE else rawPkg
    }

    private fun isTransientOverlay(rawPkg: String): Boolean {
        if (rawPkg.contains("inputmethod", ignoreCase = true)) return true
        return rawPkg in TRANSIENT_OVERLAY_PACKAGES
    }

    companion object {
        const val GOOGLE_QUICK_SEARCH_PACKAGE = "com.google.android.googlequicksearchbox"
        const val BARD_PACKAGE = "com.google.android.apps.bard"

        private val GEMINI_CLASS_MARKERS = listOf(
            "robin",
            "bard",
            "gemini",
            "assistant.surfaces.voice"
        )

        private val TRANSIENT_OVERLAY_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )

        private val LAUNCHER_PACKAGES = setOf(
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher3"
        )
    }
}
