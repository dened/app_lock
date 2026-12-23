package com.applock.pixel.service

/**
 * Tracks a single shared (global) usage timer in milliseconds.
 *
 * Once started by launching any waiting-list app, the timer keeps accumulating time
 * regardless of app switches or minimizing all windows. It pauses only while the
 * screen is off (without resetting) and resets only when a challenge is completed
 * or the session is explicitly cleared.
 *
 * Pure Kotlin for deterministic unit testing.
 */
class UsageTimerManager {

    private var accumulatedMs: Long = 0L
    private var isStarted: Boolean = false
    private var isRunning: Boolean = false
    private var lastTickMs: Long = 0L

    fun startIfNeeded(nowMs: Long) {
        if (!isStarted) {
            isStarted = true
            isRunning = true
            lastTickMs = nowMs
        } else if (!isRunning) {
            isRunning = true
            lastTickMs = nowMs
        } else {
            flush(nowMs)
        }
    }

    fun onScreenOff(nowMs: Long) {
        if (!isRunning) return
        flush(nowMs)
        isRunning = false
    }

    fun onScreenOn(nowMs: Long) {
        if (!isStarted || isRunning) return
        isRunning = true
        lastTickMs = nowMs
    }

    /**
     * Advances the global timer up to [nowMs] (starting it if not yet started)
     * and returns true if accumulated usage has reached [limitMinutes].
     */
    fun tickAndCheckLimit(limitMinutes: Int, nowMs: Long): Boolean {
        startIfNeeded(nowMs)
        val limitMs = limitMinutes.coerceAtLeast(1) * 60_000L
        return accumulatedMs >= limitMs
    }

    fun getAccumulatedMs(nowMs: Long? = null): Long {
        if (nowMs != null) {
            flush(nowMs)
        }
        return accumulatedMs
    }

    fun isTimerStarted(): Boolean = isStarted

    fun isTimerRunning(): Boolean = isRunning

    fun resetTimer(nowMs: Long) {
        accumulatedMs = 0L
        isStarted = false
        isRunning = false
        lastTickMs = nowMs
    }

    fun clearAll() {
        accumulatedMs = 0L
        isStarted = false
        isRunning = false
        lastTickMs = 0L
    }

    private fun flush(nowMs: Long) {
        if (!isRunning) return
        if (nowMs > lastTickMs) {
            accumulatedMs += (nowMs - lastTickMs)
        }
        lastTickMs = nowMs
    }
}
