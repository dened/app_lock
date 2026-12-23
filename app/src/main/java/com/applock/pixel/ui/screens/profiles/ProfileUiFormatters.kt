package com.applock.pixel.ui.screens.profiles

import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockProfileEngine
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy

object ProfileUiFormatters {

    fun formatGameSelector(selector: GameSelector): String = when (selector) {
        is GameSelector.Fixed -> ChallengeRegistry.displayName(selector.challengeType)
        is GameSelector.Weighted -> {
            val active = selector.weights.entries
                .filter { it.value > 0 }
                .sortedByDescending { it.value }
            val total = active.sumOf { it.value }
            if (active.isEmpty() || total <= 0) {
                ChallengeRegistry.displayName(ChallengeType.MATH)
            } else if (active.size == 1) {
                ChallengeRegistry.displayName(active.first().key)
            } else {
                active.joinToString(" / ") { (type, weight) ->
                    val pct = (weight * 100) / total
                    "${ChallengeRegistry.displayName(type)} $pct%"
                }
            }
        }
    }

    fun formatStageSummary(stage: LockStage): String {
        val repeatPart = when {
            stage.isInfinite -> " (∞)"
            stage.repeatCount > 1 -> " ×${stage.repeatCount}"
            else -> ""
        }
        return "${stage.intervalMinutes} мин$repeatPart → ${formatGameSelector(stage.gameSelector)}"
    }

    fun formatProfileChain(profile: LockProfile): String {
        val sorted = profile.stages.sortedBy { it.orderIndex }
        if (sorted.isEmpty()) return "Нет шагов"
        val stepsText = sorted.joinToString(" → ") { stage ->
            val repeatPart = when {
                stage.isInfinite -> " (∞)"
                stage.repeatCount > 1 -> " ×${stage.repeatCount}"
                else -> ""
            }
            "${stage.intervalMinutes} мин$repeatPart (${formatGameSelector(stage.gameSelector)})"
        }
        return if (profile.mode == ProfileMode.SCENARIO && sorted.none { it.isInfinite }) {
            "$stepsText → Замок"
        } else {
            stepsText
        }
    }

    fun formatTotalDuration(profile: LockProfile): String {
        val total = LockProfileEngine.calculateTotalDurationMinutes(profile)
        return if (total == null) {
            "Без финального замка (повтор ∞)"
        } else {
            "Суммарно до замка: ~$total мин"
        }
    }

    fun formatResetPolicy(policy: ResetPolicy): String = when (policy) {
        is ResetPolicy.Daily -> "Сброс ежедневно в ${policy.resetHour.toString().padStart(2, '0')}:00"
        is ResetPolicy.Cooldown -> "Сброс после перерыва ${policy.breakMinutes} мин"
        ResetPolicy.Manual -> "Сброс только вручную"
    }
}
