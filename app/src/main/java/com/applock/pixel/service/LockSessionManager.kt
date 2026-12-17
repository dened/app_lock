package com.applock.pixel.service

import android.os.SystemClock

class LockSessionManager {

    private val unlockedInstantPackages = mutableSetOf<String>()
    val usageTimer = UsageTimerManager()

    @Synchronized
    fun markInstantUnlocked(packageName: String) {
        unlockedInstantPackages.add(packageName)
    }

    @Synchronized
    fun isInstantUnlocked(packageName: String): Boolean {
        return unlockedInstantPackages.contains(packageName)
    }

    @Synchronized
    fun onActivePackageChanged(newPackage: String) {
        // Lock previously unlocked instant apps once user navigates to another app
        unlockedInstantPackages.retainAll { it == newPackage }
    }

    @Synchronized
    fun onChallengeCompleted(packageName: String) {
        usageTimer.resetTimer(packageName, SystemClock.elapsedRealtime())
    }

    @Synchronized
    fun onScreenOff() {
        unlockedInstantPackages.clear()
        usageTimer.onScreenOff(SystemClock.elapsedRealtime())
    }
}
