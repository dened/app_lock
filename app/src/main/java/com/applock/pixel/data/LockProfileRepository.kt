package com.applock.pixel.data

import com.applock.pixel.data.db.ActiveLockStateEntity
import com.applock.pixel.data.db.LockProfileDao
import com.applock.pixel.data.db.LockProfileEntity
import com.applock.pixel.data.db.LockStageEntity
import com.applock.pixel.domain.profile.ActiveLockState
import com.applock.pixel.domain.profile.GameSelectorPicker
import com.applock.pixel.domain.profile.LockProfile
import com.applock.pixel.domain.profile.LockProfileEngine
import com.applock.pixel.domain.profile.ProfilePresets
import com.applock.pixel.domain.profile.ResetPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import kotlin.random.Random

class LockProfileRepository(
    private val dao: LockProfileDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val random: Random = Random.Default
) {

    private val initMutex = Mutex()

    val profilesFlow: Flow<List<LockProfile>> =
        dao.observeProfilesWithStages()
            .onStart { ensureDefaultProfileExists() }
            .map { list -> list.map { it.toDomain() } }

    val activeProfileFlow: Flow<LockProfile?> =
        dao.observeActiveProfile()
            .onStart { ensureDefaultProfileExists() }
            .map { it?.toDomain() }

    val activeLockStateFlow: Flow<ActiveLockState?> =
        dao.observeActiveState()
            .onStart { ensureDefaultProfileExists() }
            .map { it?.toDomain() }

    suspend fun ensureDefaultProfileExists() {
        initMutex.withLock {
            val count = dao.countProfiles()
            val now = clock()
            if (count == 0) {
                val defaultProfile = ProfilePresets.createDefaultProfile(now)
                saveProfileInternal(defaultProfile)
                val initialState = LockProfileEngine.resetState(
                    profileId = defaultProfile.id,
                    nowMillis = now,
                    zoneId = zoneIdProvider(),
                    resetHour = (defaultProfile.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
                )
                dao.upsertActiveState(ActiveLockStateEntity.fromDomain(initialState))
                return
            }
            val active = dao.getActiveProfile()?.toDomain()
            if (active == null) {
                val first = dao.getAllProfilesWithStages().firstOrNull()?.toDomain() ?: return
                dao.setActiveProfileAndResetState(
                    profileId = first.id,
                    nowMillis = now,
                    resetHour = (first.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
                )
            } else if (dao.getActiveState() == null) {
                val initialState = LockProfileEngine.resetState(
                    profileId = active.id,
                    nowMillis = now,
                    zoneId = zoneIdProvider(),
                    resetHour = (active.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
                )
                dao.upsertActiveState(ActiveLockStateEntity.fromDomain(initialState))
            }
        }
    }

    suspend fun getActiveProfileAndState(applyReset: Boolean = true): Pair<LockProfile, ActiveLockState> {
        ensureDefaultProfileExists()
        val now = clock()
        val zoneId = zoneIdProvider()
        val profile = dao.getActiveProfile()?.toDomain()
            ?: ProfilePresets.createDefaultProfile(now).also { saveProfileInternal(it) }
        val rawState = dao.getActiveState()?.toDomain()
            ?: LockProfileEngine.resetState(
                profileId = profile.id,
                nowMillis = now,
                zoneId = zoneId,
                resetHour = (profile.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
            )
        val effectiveState = if (applyReset) {
            LockProfileEngine.evaluateReset(profile, rawState, now, zoneId)
        } else {
            rawState
        }
        if (effectiveState != rawState || dao.getActiveState() == null) {
            dao.upsertActiveState(ActiveLockStateEntity.fromDomain(effectiveState))
        }
        return profile to effectiveState
    }

    suspend fun saveProfile(profile: LockProfile, activate: Boolean = false) {
        ensureDefaultProfileExists()
        val now = clock()
        val normalizedStages = profile.stages
            .sortedBy { it.orderIndex }
            .mapIndexed { index, stage -> stage.copy(orderIndex = index) }
        val updated = profile.copy(
            name = profile.name.trim().ifEmpty { "Профиль" },
            stages = normalizedStages,
            createdAtMillis = if (profile.createdAtMillis > 0L) profile.createdAtMillis else now,
            updatedAtMillis = now
        )
        saveProfileInternal(updated)
        if (activate) {
            setActiveProfile(updated.id)
        }
    }

    suspend fun deleteProfile(profileId: String): Boolean {
        ensureDefaultProfileExists()
        return dao.deleteInactiveProfile(profileId) > 0
    }

    suspend fun setActiveProfile(profileId: String): Boolean {
        ensureDefaultProfileExists()
        val target = dao.getProfileById(profileId)?.toDomain() ?: return false
        val resetHour = (target.resetPolicy as? ResetPolicy.Daily)?.resetHour ?: 0
        return dao.setActiveProfileAndResetState(
            profileId = target.id,
            nowMillis = clock(),
            resetHour = resetHour
        )
    }

    suspend fun persistAccumulatedUsage(accumulatedMillis: Long) {
        val (profile, state) = getActiveProfileAndState(applyReset = false)
        val safeMs = accumulatedMillis.coerceAtLeast(0L)
        val now = clock()
        val updated = state.copy(
            profileId = profile.id,
            accumulatedUsageMillis = safeMs,
            lastUpdatedMillis = now
        )
        dao.upsertActiveState(ActiveLockStateEntity.fromDomain(updated))
    }

    suspend fun getOrPickPendingGameType(): ChallengeType {
        val (profile, state) = getActiveProfileAndState(applyReset = true)
        state.pendingGameType?.let { existing ->
            return existing
        }
        val stage = LockProfileEngine.currentStage(profile, state)
        val chosen = if (stage != null) {
            GameSelectorPicker.pick(stage.gameSelector, random = random)
        } else {
            ChallengeType.MATH
        }
        val updated = state.copy(
            profileId = profile.id,
            pendingGameType = chosen,
            lastUpdatedMillis = clock()
        )
        dao.upsertActiveState(ActiveLockStateEntity.fromDomain(updated))
        return chosen
    }

    suspend fun completeActiveChallenge(): ActiveLockState {
        val (profile, state) = getActiveProfileAndState(applyReset = false)
        val next = LockProfileEngine.onChallengeCompleted(
            profile = profile,
            state = state,
            nowMillis = clock(),
            zoneId = zoneIdProvider()
        )
        dao.upsertActiveState(ActiveLockStateEntity.fromDomain(next))
        return next
    }

    suspend fun resetActiveLockState(): ActiveLockState {
        val (profile, _) = getActiveProfileAndState(applyReset = false)
        val reset = LockProfileEngine.onParentUnlocked(
            profile = profile,
            nowMillis = clock(),
            zoneId = zoneIdProvider()
        )
        dao.upsertActiveState(ActiveLockStateEntity.fromDomain(reset))
        return reset
    }

    private suspend fun saveProfileInternal(profile: LockProfile) {
        val profileEntity = LockProfileEntity.fromDomain(profile)
        val stageEntities = profile.stages.mapIndexed { index, stage ->
            LockStageEntity.fromDomain(
                profileId = profile.id,
                stage = stage.copy(orderIndex = index)
            )
        }
        dao.saveProfileWithStages(profileEntity, stageEntities)
    }
}
