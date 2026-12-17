package com.applock.pixel.service

/**
 * Tracks active foreground usage time per package in milliseconds.
 * Pure Kotlin for deterministic unit testing.
 */
class UsageTimerManager {

    private val accumulatedMs = mutableMapOf<String, Long>()
    private var activePackage: String? = null
    private var lastTickMs: Long = 0L

    fun onForegroundAppChanged(packageName: String?, nowMs: Long) {
        flushActive(nowMs)
        activePackage = packageName
        lastTickMs = nowMs
    }

    fun onScreenOff(nowMs: Long) {
        flushActive(nowMs)
        activePackage = null
        lastTickMs = nowMs
    }

    /**
     * Advances the timer for [activePackage] up to [nowMs] and returns true
     * if accumulated usage has reached [limitMinutes].
     */
    fun tickAndCheckLimit(packageName: String, limitMinutes: Int, nowMs: Long): Boolean {
        if (activePackage != packageName) {
            onForegroundAppChanged(packageName, nowMs)
        } else {
            flushActive(nowMs)
        }
        val limitMs = limitMinutes.coerceAtLeast(1) * 60_000L
        return (accumulatedMs[packageName] ?: 0L) >= limitMs
    }

    fun getAccumulatedMs(packageName: String): Long = accumulatedMs[packageName] ?: 0L

    fun resetTimer(packageName: String, nowMs: Long) {
        accumulatedMs[packageName] = 0L
        if (activePackage == packageName) {
            lastTickMs = nowMs
        }
    }

    fun clearAll() {
        accumulatedMs.clear()
        activePackage = null
        lastTickMs = 0L
    }

    private fun flushActive(nowMs: Long) {
        val pkg = activePackage ?: return
        if (nowMs > lastTickMs) {
            val delta = nowMs - lastTickMs
            accumulatedMs[pkg] = (accumulatedMs[pkg] ?: 0L) + delta
        }
        lastTickMs = nowMs
    }
}
