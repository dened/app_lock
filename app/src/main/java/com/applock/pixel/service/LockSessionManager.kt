package com.applock.pixel.service

import android.os.SystemClock

class LockSessionManager(
    var elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val instantUnlockTimeoutMs: Long = INSTANT_UNLOCK_TIMEOUT_MS
) {

    private val unlockedInstantPackages = mutableMapOf<String, Long>()
    val usageTimer = UsageTimerManager()

    @Synchronized
    fun markInstantUnlocked(packageName: String) {
        val now = elapsedRealtimeProvider()
        unlockedInstantPackages[packageName] = now + instantUnlockTimeoutMs
    }

    @Synchronized
    fun isInstantUnlocked(packageName: String): Boolean {
        val now = elapsedRealtimeProvider()
        pruneExpiredUnlocks(now)
        val expiresAt = unlockedInstantPackages[packageName] ?: return false
        return now < expiresAt
    }

    @Synchronized
    fun onActivePackageChanged(@Suppress("UNUSED_PARAMETER") newPackage: String) {
        // Keep parent-unlocked apps unlocked until their grace timeout expires or screen turns off.
        pruneExpiredUnlocks(elapsedRealtimeProvider())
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

    private fun pruneExpiredUnlocks(nowMs: Long) {
        val iterator = unlockedInstantPackages.entries.iterator()
        while (iterator.hasNext()) {
            if (nowMs >= iterator.next().value) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val INSTANT_UNLOCK_TIMEOUT_MS = 5 * 60_000L
    }
}
