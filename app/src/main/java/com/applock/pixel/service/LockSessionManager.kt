package com.applock.pixel.service

import android.os.SystemClock

class LockSessionManager(
    var elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }
) {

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
    fun onChallengeCompleted() {
        usageTimer.resetTimer(elapsedRealtimeProvider())
    }

    @Synchronized
    fun onScreenOff() {
        unlockedInstantPackages.clear()
        usageTimer.onScreenOff(elapsedRealtimeProvider())
    }

    @Synchronized
    fun onScreenOn() {
        usageTimer.onScreenOn(elapsedRealtimeProvider())
    }

    @Synchronized
    fun resetSession() {
        unlockedInstantPackages.clear()
        usageTimer.clearAll()
    }
}
