package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.FinalAction
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy

/**
 * Pure Kotlin mapper between [LockProfile] domain models and plain Firestore-compatible maps.
 * Kept free of Android/Firestore SDK types so it can be unit-tested on the JVM.
 */
object RemoteProfileMapper {

    fun toMap(profile: LockProfile): Map<String, Any?> {
        return mapOf(
            "id" to profile.id,
            "name" to profile.name,
            "mode" to profile.mode.name,
            "finalAction" to profile.finalAction.name,
            "resetPolicy" to resetPolicyToMap(profile.resetPolicy),
            "stages" to profile.stages
                .sortedBy { it.orderIndex }
                .mapIndexed { index, stage -> stageToMap(stage.copy(orderIndex = index)) },
            "createdAtMillis" to profile.createdAtMillis,
            "updatedAtMillis" to profile.updatedAtMillis
        )
    }

    fun fromMap(
        data: Map<String, Any?>,
        fallbackId: String,
        activeProfileId: String?
    ): LockProfile? {
        val id = (data["id"] as? String)?.takeIf { it.isNotBlank() } ?: fallbackId
        if (id.isBlank()) return null

        val name = (data["name"] as? String)?.trim()?.ifEmpty { "Профиль" } ?: "Профиль"
        val mode = parseEnum<ProfileMode>(data["mode"] as? String) ?: ProfileMode.SIMPLE
        val finalAction = parseEnum<FinalAction>(data["finalAction"] as? String) ?: FinalAction.PARENT_LOCK
        val resetPolicy = resetPolicyFromMap(data["resetPolicy"] as? Map<*, *>)

        val rawStages = (data["stages"] as? List<*>)
            ?.mapIndexedNotNull { index, item ->
                (item as? Map<*, *>)?.let { stageFromMap(it, id, index) }
            }
            .orEmpty()

        val createdAtMillis = (data["createdAtMillis"] as? Number)?.toLong() ?: 0L
        val updatedAtMillis = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L

        return LockProfile(
            id = id,
            name = name,
            mode = mode,
            stages = rawStages,
            finalAction = finalAction,
            resetPolicy = resetPolicy,
            isActive = id == activeProfileId,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis
        )
    }

    private fun stageToMap(stage: LockStage): Map<String, Any?> {
        return mapOf(
            "id" to stage.id,
            "orderIndex" to stage.orderIndex,
            "intervalMinutes" to stage.intervalMinutes,
            "repeatCount" to stage.repeatCount,
            "gameSelector" to gameSelectorToMap(stage.gameSelector)
        )
    }

    private fun stageFromMap(
        data: Map<*, *>,
        profileId: String,
        fallbackIndex: Int
    ): LockStage {
        val orderIndex = (data["orderIndex"] as? Number)?.toInt() ?: fallbackIndex
        val id = (data["id"] as? String)?.takeIf { it.isNotBlank() }
            ?: "${profileId}_stage_$orderIndex"
        val intervalMinutes = ((data["intervalMinutes"] as? Number)?.toInt() ?: 15)
            .coerceIn(LockStage.MIN_INTERVAL_MINUTES, LockStage.MAX_INTERVAL_MINUTES)
        val rawRepeat = (data["repeatCount"] as? Number)?.toInt() ?: 1
        val repeatCount = if (rawRepeat <= 0) LockStage.INFINITE_REPEAT else rawRepeat
        val gameSelector = gameSelectorFromMap(data["gameSelector"] as? Map<*, *>)

        return LockStage(
            id = id,
            orderIndex = orderIndex,
            intervalMinutes = intervalMinutes,
            repeatCount = repeatCount,
            gameSelector = gameSelector
        )
    }

    private fun gameSelectorToMap(selector: GameSelector): Map<String, Any?> {
        return when (selector) {
            is GameSelector.Fixed -> mapOf(
                "type" to "fixed",
                "challengeType" to selector.challengeType.name
            )

            is GameSelector.Weighted -> mapOf(
                "type" to "weighted",
                "weights" to selector.weights.mapKeys { it.key.name }
            )
        }
    }

    private fun gameSelectorFromMap(data: Map<*, *>?): GameSelector {
        val type = (data?.get("type") as? String)?.lowercase()
        if (type == "weighted") {
            val rawWeights = data["weights"] as? Map<*, *>
            val parsed = buildMap {
                rawWeights?.forEach { (key, value) ->
                    val challenge = parseEnum<ChallengeType>(key as? String)
                    val weight = (value as? Number)?.toInt() ?: 0
                    if (challenge != null && weight > 0) {
                        put(challenge, weight)
                    }
                }
            }
            if (parsed.isNotEmpty()) {
                return GameSelector.Weighted(parsed)
            }
        }
        val fixedType = parseEnum<ChallengeType>(data?.get("challengeType") as? String)
            ?: ChallengeType.MATH
        return GameSelector.Fixed(fixedType)
    }

    private fun resetPolicyToMap(policy: ResetPolicy): Map<String, Any?> {
        return when (policy) {
            is ResetPolicy.Daily -> mapOf(
                "type" to "daily",
                "resetHour" to policy.resetHour
            )

            is ResetPolicy.Cooldown -> mapOf(
                "type" to "cooldown",
                "breakMinutes" to policy.breakMinutes
            )

            ResetPolicy.Manual -> mapOf(
                "type" to "manual"
            )
        }
    }

    private fun resetPolicyFromMap(data: Map<*, *>?): ResetPolicy {
        return when ((data?.get("type") as? String)?.lowercase()) {
            "cooldown" -> {
                val breakMinutes = ((data["breakMinutes"] as? Number)?.toInt() ?: 15)
                    .coerceIn(1, 240)
                ResetPolicy.Cooldown(breakMinutes = breakMinutes)
            }

            "manual" -> ResetPolicy.Manual
            else -> {
                val resetHour = ((data?.get("resetHour") as? Number)?.toInt() ?: 0)
                    .coerceIn(0, 23)
                ResetPolicy.Daily(resetHour = resetHour)
            }
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?): T? {
        if (raw.isNullOrBlank()) return null
        return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}
