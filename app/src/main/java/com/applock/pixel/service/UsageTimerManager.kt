package com.applock.pixel.service

/**
 * Tracks a single shared (global) usage timer in milliseconds.
 *
 * Once started by launching any waiting-list app, the timer keeps accumulating time
 * while the screen is on (regardless of app switches or minimizing all windows).
 * It pauses when the screen turns off (without resetting), stays paused on screen-on
 * until a waiting-list app is explicitly opened again ([startIfNeeded]), and resets
 * only when a challenge is completed, reset policy triggers, or the session is cleared.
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

    /**
     * Screen turning on does NOT resume the timer by itself; the timer resumes only when
     * the user explicitly opens a waiting-list app (via [startIfNeeded]).
     */
    fun onScreenOn(@Suppress("UNUSED_PARAMETER") nowMs: Long) {
        // Intentionally no-op: keep timer paused until a waiting-list app is opened.
    }

    /**
     * Restores persisted usage time (e.g. after process restart) without starting the timer yet.
     */
    fun restoreAccumulatedMs(savedMs: Long) {
        val safeMs = savedMs.coerceAtLeast(0L)
        if (!isStarted && safeMs > 0L) {
            accumulatedMs = safeMs
            isStarted = true
            isRunning = false
            lastTickMs = 0L
        } else if (safeMs > accumulatedMs) {
            accumulatedMs = safeMs
        }
    }

    /**
     * Advances the global timer up to [nowMs] (starting/resuming it if not yet running)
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
