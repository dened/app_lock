package com.applock.pixel.domain.profile

import java.time.Instant
import java.time.ZoneId

object LockProfileEngine {

    fun currentStage(profile: LockProfile, state: ActiveLockState): LockStage? {
        val sorted = profile.stages.sortedBy { it.orderIndex }
        if (sorted.isEmpty()) return null
        if (state.isHardLocked) return null
        val index = state.currentStageIndex.coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }

    fun evaluateReset(
        profile: LockProfile,
        state: ActiveLockState,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ActiveLockState {
        if (state.profileId != profile.id) {
            return resetState(
                profileId = profile.id,
                nowMillis = nowMillis,
                zoneId = zoneId,
                resetHour = (profile.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
            )
        }

        return when (val policy = profile.resetPolicy) {
            is ResetPolicy.Daily -> {
                val safeHour = policy.resetHour.coerceIn(0, 23)
                val effectiveDay = effectiveEpochDay(nowMillis, zoneId, safeHour)
                if (state.lastResetEpochDay == 0) {
                    state.copy(lastResetEpochDay = effectiveDay)
                } else if (effectiveDay > state.lastResetEpochDay) {
                    resetState(
                        profileId = profile.id,
                        nowMillis = nowMillis,
                        zoneId = zoneId,
                        resetHour = safeHour
                    )
                } else {
                    state
                }
            }

            is ResetPolicy.Cooldown -> {
                val breakMs = policy.breakMinutes.coerceAtLeast(1) * 60_000L
                val hasProgress = state.currentStageIndex > 0 ||
                    state.currentRepeatIndex > 0 ||
                    state.accumulatedUsageMillis > 0L ||
                    state.pendingGameType != null ||
                    state.isHardLocked
                if (hasProgress &&
                    state.lastUpdatedMillis > 0L &&
                    nowMillis - state.lastUpdatedMillis >= breakMs
                ) {
                    resetState(profileId = profile.id, nowMillis = nowMillis, zoneId = zoneId)
                } else {
                    state
                }
            }

            ResetPolicy.Manual -> state
        }
    }

    fun shouldTriggerChallenge(profile: LockProfile, state: ActiveLockState): Boolean {
        if (state.isHardLocked) return false
        val stage = currentStage(profile, state) ?: return false
        val limitMs = stage.intervalMinutes.coerceAtLeast(LockStage.MIN_INTERVAL_MINUTES) * 60_000L
        return state.accumulatedUsageMillis >= limitMs
    }

    fun onChallengeCompleted(
        profile: LockProfile,
        state: ActiveLockState,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ActiveLockState {
        val sorted = profile.stages.sortedBy { it.orderIndex }
        if (sorted.isEmpty()) {
            return state.copy(
                accumulatedUsageMillis = 0L,
                pendingGameType = null,
                isHardLocked = true,
                lastUpdatedMillis = nowMillis
            )
        }

        val stageIdx = state.currentStageIndex.coerceIn(0, sorted.lastIndex)
        val stage = sorted[stageIdx]

        val resetDay = state.lastResetEpochDay.takeIf { it > 0 } ?: effectiveEpochDay(
            nowMillis,
            zoneId,
            (profile.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
        )

        if (stage.isInfinite) {
            return state.copy(
                profileId = profile.id,
                currentStageIndex = stageIdx,
                currentRepeatIndex = 0,
                accumulatedUsageMillis = 0L,
                pendingGameType = null,
                isHardLocked = false,
                lastResetEpochDay = resetDay,
                lastUpdatedMillis = nowMillis
            )
        }

        val requiredRepeats = stage.repeatCount.coerceAtLeast(1)
        if (state.currentRepeatIndex + 1 < requiredRepeats) {
            return state.copy(
                profileId = profile.id,
                currentStageIndex = stageIdx,
                currentRepeatIndex = state.currentRepeatIndex + 1,
                accumulatedUsageMillis = 0L,
                pendingGameType = null,
                isHardLocked = false,
                lastResetEpochDay = resetDay,
                lastUpdatedMillis = nowMillis
            )
        }

        if (stageIdx + 1 < sorted.size) {
            return state.copy(
                profileId = profile.id,
                currentStageIndex = stageIdx + 1,
                currentRepeatIndex = 0,
                accumulatedUsageMillis = 0L,
                pendingGameType = null,
                isHardLocked = false,
                lastResetEpochDay = resetDay,
                lastUpdatedMillis = nowMillis
            )
        }

        return state.copy(
            profileId = profile.id,
            currentStageIndex = stageIdx,
            currentRepeatIndex = requiredRepeats - 1,
            accumulatedUsageMillis = 0L,
            pendingGameType = null,
            isHardLocked = true,
            lastResetEpochDay = resetDay,
            lastUpdatedMillis = nowMillis
        )
    }

    fun onParentUnlocked(
        profile: LockProfile,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ActiveLockState = resetState(
        profileId = profile.id,
        nowMillis = nowMillis,
        zoneId = zoneId,
        resetHour = (profile.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
    )

    fun resetState(
        profileId: String,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        resetHour: Int = 0
    ): ActiveLockState = ActiveLockState(
        profileId = profileId,
        currentStageIndex = 0,
        currentRepeatIndex = 0,
        accumulatedUsageMillis = 0L,
        pendingGameType = null,
        isHardLocked = false,
        lastResetEpochDay = effectiveEpochDay(nowMillis, zoneId, resetHour.coerceIn(0, 23)),
        lastUpdatedMillis = nowMillis
    )

    /**
     * Returns total minutes before parent hard lock, or null if any stage repeats infinitely.
     */
    fun calculateTotalDurationMinutes(profile: LockProfile): Int? {
        if (profile.stages.isEmpty()) return 0
        var total = 0
        for (stage in profile.stages) {
            if (stage.isInfinite) return null
            total += stage.intervalMinutes.coerceAtLeast(1) * stage.repeatCount.coerceAtLeast(1)
        }
        return total
    }

    fun formatRemainingMillis(remainingMs: Long): String {
        val safeSec = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val mins = safeSec / 60L
        val secs = safeSec % 60L
        return if (mins > 0) {
            "$mins мин ${secs.toString().padStart(2, '0')} с"
        } else {
            "$secs с"
        }
    }

    fun effectiveEpochDay(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        resetHour: Int = 0
    ): Int {
        val zoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val shifted = zoned.minusHours(resetHour.coerceIn(0, 23).toLong())
        return shifted.toLocalDate().toEpochDay().toInt()
    }
}
