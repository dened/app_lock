package com.applock.pixel.domain.profile

import com.applock.pixel.data.ChallengeType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ProfileMode {
    SIMPLE,
    SCENARIO
}

@Serializable
enum class FinalAction {
    PARENT_LOCK
}

@Serializable
sealed interface GameSelector {
    @Serializable
    @SerialName("fixed")
    data class Fixed(val challengeType: ChallengeType) : GameSelector

    @Serializable
    @SerialName("weighted")
    data class Weighted(val weights: Map<ChallengeType, Int>) : GameSelector
}

@Serializable
sealed interface ResetPolicy {
    @Serializable
    @SerialName("daily")
    data class Daily(val resetHour: Int = 0) : ResetPolicy

    @Serializable
    @SerialName("cooldown")
    data class Cooldown(val breakMinutes: Int) : ResetPolicy

    @Serializable
    @SerialName("manual")
    data object Manual : ResetPolicy
}

data class LockStage(
    val id: String,
    val orderIndex: Int,
    val intervalMinutes: Int,
    val repeatCount: Int = 1,
    val gameSelector: GameSelector
) {
    val isInfinite: Boolean get() = repeatCount == INFINITE_REPEAT

    companion object {
        const val INFINITE_REPEAT = -1
        const val MIN_INTERVAL_MINUTES = 1
        const val MAX_INTERVAL_MINUTES = 120
    }
}

data class LockProfile(
    val id: String,
    val name: String,
    val mode: ProfileMode,
    val stages: List<LockStage>,
    val finalAction: FinalAction = FinalAction.PARENT_LOCK,
    val resetPolicy: ResetPolicy = ResetPolicy.Daily(resetHour = 0),
    val isActive: Boolean = false,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class ActiveLockState(
    val profileId: String,
    val currentStageIndex: Int = 0,
    val currentRepeatIndex: Int = 0,
    val accumulatedUsageMillis: Long = 0L,
    val pendingGameType: ChallengeType? = null,
    val isHardLocked: Boolean = false,
    val lastResetEpochDay: Int = 0,
    val lastUpdatedMillis: Long = 0L
)
