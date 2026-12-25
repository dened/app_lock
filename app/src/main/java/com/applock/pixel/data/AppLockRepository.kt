
package com.applock.pixel.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.applock.pixel.data.db.AppLockDatabase
import com.applock.pixel.data.db.ChallengeSessionEntity
import com.applock.pixel.data.db.ChallengeTaskRecordEntity
import com.applock.pixel.data.db.MathFactProgressEntity
import com.applock.pixel.domain.MathProblem
import com.applock.pixel.domain.MemoryGameState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by
preferencesDataStore(name = "app_lock_prefs")

@Serializable
data class TimedAppRule(
    val packageName: String,
    val intervalMinutes: Int = 15,
    val challengeTypes: Set<ChallengeType> = emptySet(),
    val challengeType: ChallengeType? = null
) {
    fun resolvedChallengeTypes(): Set<ChallengeType> {
        if (challengeTypes.isNotEmpty()) return challengeTypes
        return setOf(challengeType ?: ChallengeType.MATH)
    }
}

data class AppLockSettings(
    val lockingEnabled: Boolean = true,
    val instantUnlockedPackages: Set<String> = emptySet(),
    val timedLockedApps: Map<String, TimedAppRule> = emptyMap(),
    val patternHash: String? = null,
    val biometricEnabled: Boolean = true,
    val mathMaxAddend: Int = 7,
    val mathAddendCount: Int = 2,
    val mathRequiredCount: Int = 3,
    val mathSettings: MathChallengeSettings = MathChallengeSettings(),
    val memoryColumns: Int = 5,
    val memoryRows: Int = 6,
    val memorySettings: MemorySettings = MemorySettings(),
    val whatChangedSettings: WhatChangedSettings = WhatChangedSettings(),
    val musicalAnimalsSettings: MusicalAnimalsSettings = MusicalAnimalsSettings(),
    val whatSoundedSettings: WhatSoundedSettings = WhatSoundedSettings(),
    val protectSystemSettings: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val deviceId: String? = null,
    val deviceName: String? = null
) {
    fun isInstantLocked(
        packageName: String,
        selfPackageName: String? = null
    ): Boolean {
        if (packageName == selfPackageName) return false
        if (packageName == "com.android.settings") return protectSystemSettings
        if (packageName in timedLockedApps) return false
        return packageName !in instantUnlockedPackages
    }
}

object PatternHasher {
    fun hash(pattern: List<Int>): String {
        val raw = pattern.joinToString("-")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray())

        return digest.joinToString("") {
            "%02x".format(it)
        }
    }
}

class AppLockRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val database: AppLockDatabase by lazy {
        AppLockDatabase.getInstance(context)
    }
    private val challengeSessionDao by lazy { database.challengeSessionDao() }
    private val mathFactProgressDao by lazy { database.mathFactProgressDao() }
    private val challengeTaskRecordDao by lazy { database.challengeTaskRecordDao() }
    private val migrationMutex = Mutex()

    private object Keys {
        val LOCKING_ENABLED = booleanPreferencesKey("locking_enabled")
        val INSTANT_UNLOCKED = stringSetPreferencesKey("instant_unlocked_packages")
        val TIMED_LOCKED_JSON = stringPreferencesKey("timed_locked_json")
        val PATTERN_HASH = stringPreferencesKey("pattern_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")

        val MATH_MAX_ADDEND = intPreferencesKey("math_max_addend")
        val MATH_ADDEND_COUNT = intPreferencesKey("math_addend_count")
        val MATH_REQUIRED_COUNT = intPreferencesKey("math_required_count")
        val MATH_SETTINGS_JSON = stringPreferencesKey("math_settings_json")
        val MATH_PROGRESS_JSON = stringPreferencesKey("math_progress_json")
        val MATH_PROGRESS_MIGRATED_TO_ROOM = booleanPreferencesKey("math_progress_migrated_to_room")

        val MEMORY_COLUMNS = intPreferencesKey("memory_columns")
        val MEMORY_ROWS = intPreferencesKey("memory_rows")
        val MEMORY_SETTINGS_JSON = stringPreferencesKey("memory_settings_json")

        val WHAT_CHANGED_SETTINGS_JSON = stringPreferencesKey("what_changed_settings_json")
        val MUSICAL_ANIMALS_SETTINGS_JSON = stringPreferencesKey("musical_animals_settings_json")
        val WHAT_SOUNDED_SETTINGS_JSON = stringPreferencesKey("what_sounded_settings_json")

        val PROTECT_SETTINGS = booleanPreferencesKey("protect_system_settings")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PENDING_CHALLENGES_JSON = stringPreferencesKey("pending_challenges_json")
        val DEVICE_ID = stringPreferencesKey("remote_device_id")
        val DEVICE_NAME = stringPreferencesKey("remote_device_name")
    }

    val settingsFlow: Flow<AppLockSettings> =
        context.dataStore.data.map { prefs ->

            val timedMap = decodeTimedMap(
                prefs[Keys.TIMED_LOCKED_JSON]
            )
            val legacyMaxAddend = (prefs[Keys.MATH_MAX_ADDEND] ?: 7).coerceIn(2, 50)
            val legacyAddendCount = (prefs[Keys.MATH_ADDEND_COUNT] ?: 2).coerceIn(2, 5)
            val legacyRequiredCount = (prefs[Keys.MATH_REQUIRED_COUNT] ?: 3).coerceIn(1, 5)
            val mathSettings = decodeMathSettings(prefs[Keys.MATH_SETTINGS_JSON])
                ?: MathChallengeSettings.fromLegacy(
                    maxAddend = legacyMaxAddend,
                    addendCount = legacyAddendCount,
                    requiredCount = legacyRequiredCount
                )

            val legacyMemoryColumns = (prefs[Keys.MEMORY_COLUMNS] ?: 5).coerceIn(2, 8)
            val legacyMemoryRows = (prefs[Keys.MEMORY_ROWS] ?: 6).coerceIn(2, 8)
            val memorySettings = decodeMemorySettings(prefs[Keys.MEMORY_SETTINGS_JSON])
                ?: MemorySettings(
                    columns = legacyMemoryColumns,
                    rows = legacyMemoryRows
                ).sanitized()

            AppLockSettings(
                lockingEnabled = prefs[Keys.LOCKING_ENABLED] ?: false,
                instantUnlockedPackages = prefs[Keys.INSTANT_UNLOCKED] ?: emptySet(),
                timedLockedApps = timedMap,
                patternHash = prefs[Keys.PATTERN_HASH],
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
                mathMaxAddend = legacyMaxAddend,
                mathAddendCount = legacyAddendCount,
                mathRequiredCount = mathSettings.requiredCount,
                mathSettings = mathSettings,
                memoryColumns = memorySettings.columns,
                memoryRows = memorySettings.rows,
                memorySettings = memorySettings,
                whatChangedSettings = decodeWhatChangedSettings(prefs[Keys.WHAT_CHANGED_SETTINGS_JSON]),
                musicalAnimalsSettings = decodeMusicalAnimalsSettings(prefs[Keys.MUSICAL_ANIMALS_SETTINGS_JSON]),
                whatSoundedSettings = decodeWhatSoundedSettings(prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON]),
                protectSystemSettings = prefs[Keys.PROTECT_SETTINGS] ?: true,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                deviceId = prefs[Keys.DEVICE_ID],
                deviceName = prefs[Keys.DEVICE_NAME]
            )
        }

    val mathProgressFlow: Flow<Map<String, MathFactProgress>> =
        mathFactProgressDao.observeAll()
            .onStart { ensureMathProgressMigrated() }
            .map { entities ->
                entities.associate { entity -> entity.factKey to entity.toModel() }
            }

    val challengeSessionsFlow: Flow<List<ChallengeSessionRecord>> =
        challengeSessionDao.observeAll()
            .map { entities ->
                entities.map { it.toRecord() }
            }

    val pendingChallengesFlow: Flow<Map<String, PendingChallenge>> =
        context.dataStore.data.map { prefs ->
            decodePendingChallenges(prefs[Keys.PENDING_CHALLENGES_JSON])
        }

    suspend fun getOrCreatePendingChallengeType(
        packageName: String,
        allowedTypes: Set<ChallengeType>
    ): ChallengeType {
        var resolved = ChallengeType.MATH
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()

            val (challengeType, changed) = PendingChallengeResolver.resolveChallengeType(
                existing = pendingMap[packageName],
                allowedTypes = allowedTypes
            )
            resolved = challengeType

            if (changed) {
                pendingMap[packageName] = PendingChallenge(
                    packageName = packageName,
                    challengeType = challengeType
                )
                prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
            }
        }
        return resolved
    }

    suspend fun ensurePendingChallengeForProfile(
        packageName: String,
        challengeType: ChallengeType
    ) {
        if (packageName.isBlank()) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val existing = pendingMap[packageName]
            if (existing?.challengeType != challengeType) {
                pendingMap[packageName] = PendingChallenge(
                    packageName = packageName,
                    challengeType = challengeType
                )
                prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
            }
        }
    }

    suspend fun savePendingMathState(
        packageName: String,
        problem: MathProblem,
        solvedCount: Int,
        mathSettings: MathChallengeSettings
    ) {
        if (packageName.isBlank()) return
        val safeSettings = mathSettings.sanitized()
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()

            val current = pendingMap[packageName]?.takeIf {
                it.challengeType == ChallengeType.MATH
            }
            if (current != null &&
                current.mathProblem == problem &&
                current.mathSolvedCount == solvedCount &&
                current.mathMaxAddend == null &&
                current.mathAddendCount == null &&
                current.mathSettings?.sanitized() == safeSettings
            ) {
                return@edit
            }

            pendingMap[packageName] = current?.copy(
                mathProblem = problem,
                mathSolvedCount = solvedCount,
                mathMaxAddend = null,
                mathAddendCount = null,
                mathSettings = safeSettings
            ) ?: PendingChallenge(
                packageName = packageName,
                challengeType = ChallengeType.MATH,
                mathProblem = problem,
                mathSolvedCount = solvedCount,
                mathSettings = safeSettings
            )
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun savePendingMathState(
        packageName: String,
        problem: MathProblem,
        solvedCount: Int,
        maxAddend: Int,
        addendCount: Int
    ) {
        if (packageName.isBlank()) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()

            val current = pendingMap[packageName]?.takeIf {
                it.challengeType == ChallengeType.MATH
            }
            if (current != null &&
                current.mathProblem == problem &&
                current.mathSolvedCount == solvedCount &&
                current.mathMaxAddend == maxAddend &&
                current.mathAddendCount == addendCount &&
                current.mathSettings == null
            ) {
                return@edit
            }

            pendingMap[packageName] = current?.copy(
                mathProblem = problem,
                mathSolvedCount = solvedCount,
                mathMaxAddend = maxAddend,
                mathAddendCount = addendCount,
                mathSettings = null
            ) ?: PendingChallenge(
                packageName = packageName,
                challengeType = ChallengeType.MATH,
                mathProblem = problem,
                mathSolvedCount = solvedCount,
                mathMaxAddend = maxAddend,
                mathAddendCount = addendCount
            )
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun ensurePendingChallengeSession(
        packageName: String,
        challengeType: ChallengeType,
        startedAt: Long
    ) {
        if (packageName.isBlank() || startedAt <= 0L) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val current = pendingMap[packageName] ?: return@edit
            if (current.challengeType != challengeType || current.sessionStartedAt != null) {
                return@edit
            }
            pendingMap[packageName] = current.copy(sessionStartedAt = startedAt)
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun savePendingMathSessionStats(
        packageName: String,
        startedAt: Long,
        solvedCount: Int,
        errorsCount: Int,
        problems: List<MathSessionProblemRecord> = emptyList()
    ) {
        if (packageName.isBlank() || startedAt <= 0L) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val current = pendingMap[packageName]?.takeIf {
                it.challengeType == ChallengeType.MATH
            } ?: return@edit
            val updated = current.copy(
                sessionStartedAt = current.sessionStartedAt ?: startedAt,
                mathSessionSolvedCount = solvedCount.coerceAtLeast(0),
                mathSessionErrorsCount = errorsCount.coerceAtLeast(0),
                mathSessionProblems = problems
            )
            if (updated == current) return@edit
            pendingMap[packageName] = updated
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun savePendingMemoryState(
        packageName: String,
        gameState: MemoryGameState
    ) {
        if (packageName.isBlank()) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val current = pendingMap[packageName]?.takeIf {
                it.challengeType == ChallengeType.MEMORY
            } ?: return@edit
            if (current.memoryGame == gameState) return@edit
            pendingMap[packageName] = current.copy(memoryGame = gameState)
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun savePendingChallengeState(
        packageName: String,
        challengeType: ChallengeType,
        statePayloadJson: String
    ) {
        if (packageName.isBlank()) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val current = pendingMap[packageName]?.takeIf {
                it.challengeType == challengeType
            }
            if (current != null && current.statePayloadJson == statePayloadJson) {
                return@edit
            }
            pendingMap[packageName] = current?.copy(statePayloadJson = statePayloadJson)
                ?: PendingChallenge(
                    packageName = packageName,
                    challengeType = challengeType,
                    statePayloadJson = statePayloadJson
                )
            prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
        }
    }

    suspend fun clearPendingChallenge(packageName: String) {
        if (packageName.isBlank()) return
        context.dataStore.edit { prefs ->
            val pendingMap = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()

            if (pendingMap.remove(packageName) != null) {
                prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pendingMap)
            }
        }
    }

    /**
     * Однократная миграция старого прогресса по примерам из DataStore в Room.
     */
    suspend fun ensureMathProgressMigrated() {
        migrationMutex.withLock {
            val prefs = context.dataStore.data.first()
            if (prefs[Keys.MATH_PROGRESS_MIGRATED_TO_ROOM] == true) return

            val legacyRaw = prefs[Keys.MATH_PROGRESS_JSON]
            val legacyMap = decodeMathProgress(legacyRaw)
            if (legacyMap.isNotEmpty()) {
                val entities = legacyMap.map { (factKey, progress) ->
                    MathFactProgressEntity.fromModel(factKey, progress)
                }
                mathFactProgressDao.insertAllIgnore(entities)
            }

            context.dataStore.edit { editable ->
                editable[Keys.MATH_PROGRESS_MIGRATED_TO_ROOM] = true
            }
        }
    }

    /**
     * Увеличивает счётчик показов математического примера.
     */
    suspend fun recordMathShown(factKey: String) {
        if (factKey.isBlank()) return
        ensureMathProgressMigrated()

        val current = mathFactProgressDao.getByKey(factKey)?.toModel() ?: MathFactProgress()
        val updated = MathFactProgressUpdater.recordShown(current)
        mathFactProgressDao.upsert(MathFactProgressEntity.fromModel(factKey, updated))
    }

    /**
     * Сохраняет каждую попытку решения математического примера в Room.
     */
    suspend fun recordMathAttempt(
        factKey: String,
        isCorrect: Boolean,
        firstTry: Boolean
    ) {
        if (factKey.isBlank()) return
        ensureMathProgressMigrated()

        val now = System.currentTimeMillis()
        val current = mathFactProgressDao.getByKey(factKey)?.toModel() ?: MathFactProgress()
        val updated = MathFactProgressUpdater.recordAttempt(
            current = current,
            isCorrect = isCorrect,
            firstTry = firstTry,
            now = now
        )
        mathFactProgressDao.upsert(MathFactProgressEntity.fromModel(factKey, updated))
    }

    /**
     * Сохраняет завершённую или незавершённую сессию миниигры в Room.
     */
    suspend fun recordChallengeSession(record: ChallengeSessionRecord) {
        challengeSessionDao.insert(ChallengeSessionEntity.fromRecord(record))
        onChallengeSessionRecorded?.invoke(record)
    }

    /**
     * Сохраняет запись об отдельном задании миниигры в Room.
     */
    suspend fun recordChallengeTask(record: ChallengeTaskRecordEntity): Long {
        return challengeTaskRecordDao.insert(record)
    }

    val challengeTaskRecordsFlow: Flow<List<ChallengeTaskRecordEntity>>
        get() = challengeTaskRecordDao.observeAll()

    fun observeTaskRecordsByGameSince(
        challengeType: ChallengeType,
        sinceMs: Long
    ): Flow<List<ChallengeTaskRecordEntity>> =
        challengeTaskRecordDao.observeByGameSince(
            challengeType = challengeType.name,
            sinceMs = sinceMs
        )

    fun observeLastCompletedTasksForGameAndLevel(
        challengeType: ChallengeType,
        difficultyLevel: Int,
        sinceMs: Long = 0L,
        limit: Int = 10
    ): Flow<List<ChallengeTaskRecordEntity>> =
        challengeTaskRecordDao.observeLastCompletedForGameAndLevel(
            challengeType = challengeType.name,
            difficultyLevel = difficultyLevel,
            sinceMs = sinceMs,
            limit = limit
        )

    /**
     * Полностью очищает историю миниигр, записи заданий и статистику по математическим примерам.
     */
    suspend fun clearStatistics() {
        ensureMathProgressMigrated()
        challengeSessionDao.clearAll()
        challengeTaskRecordDao.deleteAll()
        mathFactProgressDao.clearAll()
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.MATH_PROGRESS_JSON)
            prefs[Keys.MATH_PROGRESS_MIGRATED_TO_ROOM] = true
        }
        onStatisticsCleared?.invoke()
    }

    @Volatile
    var onChallengeSessionRecorded: (suspend (ChallengeSessionRecord) -> Unit)? = null

    @Volatile
    var onStatisticsCleared: (suspend () -> Unit)? = null

    @Volatile
    var onLocalLockingChanged: (suspend (Boolean) -> Unit)? = null

    @Volatile
    var onLocalDeviceNameChanged: (suspend (String) -> Unit)? = null

    suspend fun getOrCreateDeviceIdentity(
        defaultDeviceType: String,
        defaultDeviceName: String
    ): Pair<String, String> {
        var resolvedId = ""
        var resolvedName = ""
        context.dataStore.edit { prefs ->
            val existingId = prefs[Keys.DEVICE_ID]?.takeIf { it.isNotBlank() }
            val existingName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() }
            resolvedId = existingId ?: "${defaultDeviceType}_${UUID.randomUUID().toString().take(8)}"
            resolvedName = existingName ?: defaultDeviceName
            if (existingId == null) prefs[Keys.DEVICE_ID] = resolvedId
            if (existingName == null) prefs[Keys.DEVICE_NAME] = resolvedName
        }
        return resolvedId to resolvedName
    }

    suspend fun setDeviceName(name: String, fromRemote: Boolean = false) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.DEVICE_NAME] = trimmed
        }
        if (!fromRemote) {
            onLocalDeviceNameChanged?.invoke(trimmed)
        }
    }

    suspend fun setLockingEnabled(enabled: Boolean, fromRemote: Boolean = false) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCKING_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.PENDING_CHALLENGES_JSON)
            }
        }
        if (!fromRemote) {
            onLocalLockingChanged?.invoke(enabled)
        }
    }

    suspend fun setAppAvailable(packageName: String, available: Boolean) {
        context.dataStore.edit { prefs ->
            if (packageName == "com.android.settings") {
                prefs[Keys.PROTECT_SETTINGS] = !available
            }

            val unlocked = prefs[Keys.INSTANT_UNLOCKED]?.toMutableSet()
                ?: mutableSetOf()

            if (available) {
                if (packageName != "com.android.settings") {
                    unlocked.add(packageName)
                }
            } else {
                unlocked.remove(packageName)
            }

            prefs[Keys.INSTANT_UNLOCKED] = unlocked

            if (available) {
                val timed = decodeTimedMap(
                    prefs[Keys.TIMED_LOCKED_JSON]
                ).toMutableMap()

                if (timed.remove(packageName) != null) {
                    prefs[Keys.TIMED_LOCKED_JSON] =
                        json.encodeToString(timed)
                }

                val pending = decodePendingChallenges(
                    prefs[Keys.PENDING_CHALLENGES_JSON]
                ).toMutableMap()
                if (pending.remove(packageName) != null) {
                    prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pending)
                }
            }
        }
    }

    suspend fun setTimedRule(rule: TimedAppRule?) {
        if (rule == null) return

        context.dataStore.edit { prefs ->
            val unlocked = prefs[Keys.INSTANT_UNLOCKED]?.toMutableSet()
                ?: mutableSetOf()
            if (unlocked.remove(rule.packageName)) {
                prefs[Keys.INSTANT_UNLOCKED] = unlocked
            }

            val timed = decodeTimedMap(
                prefs[Keys.TIMED_LOCKED_JSON]
            ).toMutableMap()

            timed[rule.packageName] = rule

            prefs[Keys.TIMED_LOCKED_JSON] =
                json.encodeToString(timed)

            val pending = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            val existingPending = pending[rule.packageName]
            if (existingPending != null &&
                existingPending.challengeType !in rule.resolvedChallengeTypes()
            ) {
                pending.remove(rule.packageName)
                prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pending)
            }
        }
    }

    suspend fun setWaitingListApp(packageName: String, enabled: Boolean) {
        if (enabled) {
            setTimedRule(TimedAppRule(packageName = packageName))
        } else {
            removeTimedRule(packageName)
        }
    }

    suspend fun removeTimedRule(packageName: String) {
        context.dataStore.edit { prefs ->
            val timed = decodeTimedMap(
                prefs[Keys.TIMED_LOCKED_JSON]
            ).toMutableMap()

            if (timed.remove(packageName) != null) {
                prefs[Keys.TIMED_LOCKED_JSON] =
                    json.encodeToString(timed)
            }

            val pending = decodePendingChallenges(
                prefs[Keys.PENDING_CHALLENGES_JSON]
            ).toMutableMap()
            if (pending.remove(packageName) != null) {
                prefs[Keys.PENDING_CHALLENGES_JSON] = json.encodeToString(pending)
            }
        }
    }

    suspend fun savePattern(pattern: List<Int>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PATTERN_HASH] = PatternHasher.hash(pattern)
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun updateMathSettings(settings: MathChallengeSettings) {
        val safe = settings.sanitized()
        context.dataStore.edit { prefs ->
            prefs[Keys.MATH_SETTINGS_JSON] = json.encodeToString(safe)
            prefs[Keys.MATH_REQUIRED_COUNT] = safe.requiredCount
            prefs[Keys.MATH_ADDEND_COUNT] = safe.additionAddendCount
        }
    }

    suspend fun updateMathSettings(
        maxAddend: Int,
        addendCount: Int,
        requiredCount: Int
    ) {
        val legacy = MathChallengeSettings.fromLegacy(
            maxAddend = maxAddend,
            addendCount = addendCount,
            requiredCount = requiredCount
        )
        context.dataStore.edit { prefs ->
            prefs[Keys.MATH_MAX_ADDEND] = maxAddend.coerceIn(2, 50)
            prefs[Keys.MATH_ADDEND_COUNT] = addendCount.coerceIn(2, 5)
            prefs[Keys.MATH_REQUIRED_COUNT] = requiredCount.coerceIn(1, 5)
            prefs[Keys.MATH_SETTINGS_JSON] = json.encodeToString(legacy)
        }
    }

    suspend fun updateMemorySettings(columns: Int, rows: Int) {
        val safeCols = columns.coerceIn(2, 8)
        val safeRows = rows.coerceIn(2, 8)
        context.dataStore.edit { prefs ->
            val current = decodeMemorySettings(prefs[Keys.MEMORY_SETTINGS_JSON])
                ?: MemorySettings(columns = safeCols, rows = safeRows)
            val updated = current.copy(columns = safeCols, rows = safeRows).sanitized()
            prefs[Keys.MEMORY_COLUMNS] = updated.columns
            prefs[Keys.MEMORY_ROWS] = updated.rows
            prefs[Keys.MEMORY_SETTINGS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun updateMemorySettings(settings: MemorySettings) {
        val safe = settings.sanitized()
        context.dataStore.edit { prefs ->
            prefs[Keys.MEMORY_COLUMNS] = safe.columns
            prefs[Keys.MEMORY_ROWS] = safe.rows
            prefs[Keys.MEMORY_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }

    suspend fun updateWhatChangedSettings(settings: WhatChangedSettings) {
        val safe = settings.sanitized()
        context.dataStore.edit { prefs ->
            prefs[Keys.WHAT_CHANGED_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }

    suspend fun updateMusicalAnimalsSettings(settings: MusicalAnimalsSettings) {
        val safe = settings.sanitized()
        context.dataStore.edit { prefs ->
            prefs[Keys.MUSICAL_ANIMALS_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }

    suspend fun updateWhatSoundedSettings(settings: WhatSoundedSettings) {
        val safe = settings.sanitized()
        context.dataStore.edit { prefs ->
            prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }

    suspend fun updateWhatSoundedLevel(newLevel: Int, changedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            val current = decodeWhatSoundedSettings(prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON])
            val safe = current.copy(
                currentLevel = newLevel.coerceIn(WhatSoundedSettings.MIN_LEVEL, current.maxLevel),
                difficultyChangedAt = changedAt
            ).sanitized()
            prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }

    suspend fun markWhatSoundedHintShown() {
        context.dataStore.edit { prefs ->
            val current = decodeWhatSoundedSettings(prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON])
            if (current.hintShown) return@edit
            prefs[Keys.WHAT_SOUNDED_SETTINGS_JSON] = json.encodeToString(current.copy(hintShown = true))
        }
    }

    suspend fun setProtectSystemSettings(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PROTECT_SETTINGS] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
        }
    }

    private fun decodeTimedMap(raw: String?): Map<String, TimedAppRule> {
        if (raw == null) return emptyMap()

        return runCatching {
            json.decodeFromString<Map<String, TimedAppRule>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun decodeMathSettings(raw: String?): MathChallengeSettings? {
        if (raw.isNullOrBlank()) return null

        return runCatching {
            json.decodeFromString<MathChallengeSettings>(raw).sanitized()
        }.getOrNull()
    }

    private fun decodeMemorySettings(raw: String?): MemorySettings? {
        if (raw.isNullOrBlank()) return null

        return runCatching {
            json.decodeFromString<MemorySettings>(raw).sanitized()
        }.getOrNull()
    }

    private fun decodeWhatChangedSettings(raw: String?): WhatChangedSettings {
        if (raw.isNullOrBlank()) return WhatChangedSettings()

        return runCatching {
            json.decodeFromString<WhatChangedSettings>(raw).sanitized()
        }.getOrDefault(WhatChangedSettings())
    }

    private fun decodeMusicalAnimalsSettings(raw: String?): MusicalAnimalsSettings {
        if (raw.isNullOrBlank()) return MusicalAnimalsSettings()

        return runCatching {
            json.decodeFromString<MusicalAnimalsSettings>(raw).sanitized()
        }.getOrDefault(MusicalAnimalsSettings())
    }

    private fun decodeWhatSoundedSettings(raw: String?): WhatSoundedSettings {
        if (raw.isNullOrBlank()) return WhatSoundedSettings()

        return runCatching {
            json.decodeFromString<WhatSoundedSettings>(raw).sanitized()
        }.getOrDefault(WhatSoundedSettings())
    }

    private fun decodeMathProgress(
        raw: String?
    ): Map<String, MathFactProgress> {
        if (raw.isNullOrBlank()) return emptyMap()

        return runCatching {
            json.decodeFromString<Map<String, MathFactProgress>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun decodePendingChallenges(
        raw: String?
    ): Map<String, PendingChallenge> {
        if (raw.isNullOrBlank()) return emptyMap()

        return runCatching {
            json.decodeFromString<Map<String, PendingChallenge>>(raw)
        }.getOrDefault(emptyMap())
    }
}
