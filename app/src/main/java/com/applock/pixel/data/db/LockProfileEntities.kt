package com.applock.pixel.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.ActiveLockState
import com.applock.pixel.domain.profile.FinalAction
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockStage
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy

@Entity(tableName = "lock_profiles")
data class LockProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mode: ProfileMode,
    val finalAction: FinalAction,
    val resetPolicy: ResetPolicy,
    val isActive: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
) {
    companion object {
        fun fromDomain(profile: LockProfile): LockProfileEntity = LockProfileEntity(
            id = profile.id,
            name = profile.name,
            mode = profile.mode,
            finalAction = profile.finalAction,
            resetPolicy = profile.resetPolicy,
            isActive = profile.isActive,
            createdAtMillis = profile.createdAtMillis,
            updatedAtMillis = profile.updatedAtMillis
        )
    }
}

@Entity(
    tableName = "lock_stages",
    foreignKeys = [
        ForeignKey(
            entity = LockProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId")]
)
data class LockStageEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val orderIndex: Int,
    val intervalMinutes: Int,
    val repeatCount: Int,
    val gameSelector: GameSelector
) {
    fun toDomain(): LockStage = LockStage(
        id = id,
        orderIndex = orderIndex,
        intervalMinutes = intervalMinutes,
        repeatCount = repeatCount,
        gameSelector = gameSelector
    )

    companion object {
        fun fromDomain(profileId: String, stage: LockStage): LockStageEntity = LockStageEntity(
            id = stage.id,
            profileId = profileId,
            orderIndex = stage.orderIndex,
            intervalMinutes = stage.intervalMinutes,
            repeatCount = stage.repeatCount,
            gameSelector = stage.gameSelector
        )
    }
}

data class LockProfileWithStages(
    @Embedded val profile: LockProfileEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "profileId"
    )
    val stages: List<LockStageEntity>
) {
    fun toDomain(): LockProfile = LockProfile(
        id = profile.id,
        name = profile.name,
        mode = profile.mode,
        stages = stages.sortedBy { it.orderIndex }.map { it.toDomain() },
        finalAction = profile.finalAction,
        resetPolicy = profile.resetPolicy,
        isActive = profile.isActive,
        createdAtMillis = profile.createdAtMillis,
        updatedAtMillis = profile.updatedAtMillis
    )
}

@Entity(tableName = "active_lock_state")
data class ActiveLockStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val profileId: String,
    val currentStageIndex: Int = 0,
    val currentRepeatIndex: Int = 0,
    val accumulatedUsageMillis: Long = 0L,
    val pendingGameType: ChallengeType? = null,
    val isHardLocked: Boolean = false,
    val lastResetEpochDay: Int = 0,
    val lastUpdatedMillis: Long = 0L
) {
    fun toDomain(): ActiveLockState = ActiveLockState(
        profileId = profileId,
        currentStageIndex = currentStageIndex,
        currentRepeatIndex = currentRepeatIndex,
        accumulatedUsageMillis = accumulatedUsageMillis,
        pendingGameType = pendingGameType,
        isHardLocked = isHardLocked,
        lastResetEpochDay = lastResetEpochDay,
        lastUpdatedMillis = lastUpdatedMillis
    )

    companion object {
        const val SINGLETON_ID = 1

        fun fromDomain(state: ActiveLockState): ActiveLockStateEntity = ActiveLockStateEntity(
            id = SINGLETON_ID,
            profileId = state.profileId,
            currentStageIndex = state.currentStageIndex,
            currentRepeatIndex = state.currentRepeatIndex,
            accumulatedUsageMillis = state.accumulatedUsageMillis,
            pendingGameType = state.pendingGameType,
            isHardLocked = state.isHardLocked,
            lastResetEpochDay = state.lastResetEpochDay,
            lastUpdatedMillis = state.lastUpdatedMillis
        )
    }
}
