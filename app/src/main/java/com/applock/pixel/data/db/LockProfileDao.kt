package com.applock.pixel.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.applock.pixel.domain.profile.LockProfileEngine
import kotlinx.coroutines.flow.Flow

@Dao
interface LockProfileDao {

    @Transaction
    @Query("SELECT * FROM lock_profiles ORDER BY isActive DESC, updatedAtMillis DESC")
    fun observeProfilesWithStages(): Flow<List<LockProfileWithStages>>

    @Transaction
    @Query("SELECT * FROM lock_profiles ORDER BY isActive DESC, updatedAtMillis DESC")
    suspend fun getAllProfilesWithStages(): List<LockProfileWithStages>

    @Transaction
    @Query("SELECT * FROM lock_profiles WHERE isActive = 1 LIMIT 1")
    fun observeActiveProfile(): Flow<LockProfileWithStages?>

    @Transaction
    @Query("SELECT * FROM lock_profiles WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveProfile(): LockProfileWithStages?

    @Transaction
    @Query("SELECT * FROM lock_profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: String): LockProfileWithStages?

    @Query("SELECT COUNT(*) FROM lock_profiles")
    suspend fun countProfiles(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: LockProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStages(stages: List<LockStageEntity>)

    @Query("DELETE FROM lock_stages WHERE profileId = :profileId")
    suspend fun deleteStagesForProfile(profileId: String)

    @Query("DELETE FROM lock_profiles WHERE id = :profileId AND isActive = 0")
    suspend fun deleteInactiveProfile(profileId: String): Int

    @Query("DELETE FROM lock_profiles WHERE id NOT IN (:profileIds)")
    suspend fun deleteProfilesNotIn(profileIds: List<String>): Int

    @Query("DELETE FROM lock_profiles")
    suspend fun deleteAllProfiles(): Int

    @Query("UPDATE lock_profiles SET isActive = CASE WHEN id = :profileId THEN 1 ELSE 0 END")
    suspend fun markOnlyActive(profileId: String)

    @Query("SELECT * FROM active_lock_state WHERE id = 1 LIMIT 1")
    fun observeActiveState(): Flow<ActiveLockStateEntity?>

    @Query("SELECT * FROM active_lock_state WHERE id = 1 LIMIT 1")
    suspend fun getActiveState(): ActiveLockStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveState(state: ActiveLockStateEntity)

    @Transaction
    suspend fun saveProfileWithStages(
        profile: LockProfileEntity,
        stages: List<LockStageEntity>
    ) {
        upsertProfile(profile)
        deleteStagesForProfile(profile.id)
        if (stages.isNotEmpty()) {
            insertStages(stages)
        }
    }

    @Transaction
    suspend fun setActiveProfileAndResetState(
        profileId: String,
        nowMillis: Long,
        resetHour: Int = 0
    ): Boolean {
        val target = getProfileById(profileId) ?: return false
        markOnlyActive(target.profile.id)
        val reset = LockProfileEngine.resetState(
            profileId = target.profile.id,
            nowMillis = nowMillis,
            resetHour = resetHour
        )
        upsertActiveState(ActiveLockStateEntity.fromDomain(reset))
        return true
    }

    @Transaction
    suspend fun replaceProfilesFromRemote(
        profiles: List<LockProfileEntity>,
        stages: List<LockStageEntity>,
        activeProfileId: String,
        nowMillis: Long,
        resetHour: Int,
        resetActiveState: Boolean
    ) {
        val ids = profiles.map { it.id }
        if (ids.isEmpty()) {
            deleteAllProfiles()
        } else {
            deleteProfilesNotIn(ids)
        }
        profiles.forEach { profile ->
            upsertProfile(profile)
            deleteStagesForProfile(profile.id)
        }
        if (stages.isNotEmpty()) {
            insertStages(stages)
        }
        markOnlyActive(activeProfileId)
        if (resetActiveState) {
            val reset = LockProfileEngine.resetState(
                profileId = activeProfileId,
                nowMillis = nowMillis,
                resetHour = resetHour
            )
            upsertActiveState(ActiveLockStateEntity.fromDomain(reset))
        }
    }
}
