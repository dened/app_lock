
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
import com.applock.pixel.domain.MathProblem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by
preferencesDataStore(name = "app_lock_prefs")

@Serializable
enum class ChallengeType {
    MATH,
    MEMORY
}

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
    val instantLockedPackages: Set<String> = emptySet(),
    val timedLockedApps: Map<String, TimedAppRule> = emptyMap(),
    val patternHash: String? = null,
    val biometricEnabled: Boolean = true,
    val mathMaxAddend: Int = 7,
    val mathAddendCount: Int = 2,
    val mathRequiredCount: Int = 3,
    val mathSettings: MathChallengeSettings = MathChallengeSettings(),
    val memoryColumns: Int = 5,
    val memoryRows: Int = 6,
    val protectSystemSettings: Boolean = true,
    val onboardingCompleted: Boolean = false
)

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

    private object Keys {
        val LOCKING_ENABLED = booleanPreferencesKey("locking_enabled")
        val INSTANT_LOCKED = stringSetPreferencesKey("instant_locked_packages")
        val TIMED_LOCKED_JSON = stringPreferencesKey("timed_locked_json")
        val PATTERN_HASH = stringPreferencesKey("pattern_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")

        val MATH_MAX_ADDEND = intPreferencesKey("math_max_addend")
        val MATH_ADDEND_COUNT = intPreferencesKey("math_addend_count")
        val MATH_REQUIRED_COUNT = intPreferencesKey("math_required_count")
        val MATH_SETTINGS_JSON = stringPreferencesKey("math_settings_json")
        val MATH_PROGRESS_JSON = stringPreferencesKey("math_progress_json")

        val MEMORY_COLUMNS = intPreferencesKey("memory_columns")
        val MEMORY_ROWS = intPreferencesKey("memory_rows")

        val PROTECT_SETTINGS = booleanPreferencesKey("protect_system_settings")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PENDING_CHALLENGES_JSON = stringPreferencesKey("pending_challenges_json")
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

            AppLockSettings(
                lockingEnabled = prefs[Keys.LOCKING_ENABLED] ?: false,
                instantLockedPackages = prefs[Keys.INSTANT_LOCKED] ?: emptySet(),
                timedLockedApps = timedMap,
                patternHash = prefs[Keys.PATTERN_HASH],
                biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
                mathMaxAddend = legacyMaxAddend,
                mathAddendCount = legacyAddendCount,
                mathRequiredCount = mathSettings.requiredCount,
                mathSettings = mathSettings,
                memoryColumns = (prefs[Keys.MEMORY_COLUMNS] ?: 5).coerceIn(2, 6),
                memoryRows = (prefs[Keys.MEMORY_ROWS] ?: 6).coerceIn(2, 8),
                protectSystemSettings = prefs[Keys.PROTECT_SETTINGS] ?: true,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
            )
        }

    val mathProgressFlow: Flow<Map<String, MathFactProgress>> =
        context.dataStore.data.map { prefs ->
            decodeMathProgress(prefs[Keys.MATH_PROGRESS_JSON])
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

            val current = pendingMap[packageName]
            if (current != null &&
                current.challengeType == ChallengeType.MATH &&
                current.mathProblem == problem &&
                current.mathSolvedCount == solvedCount &&
                current.mathSettings?.sanitized() == safeSettings
            ) {
                return@edit
            }

            pendingMap[packageName] = PendingChallenge(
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

            val current = pendingMap[packageName]
            if (current != null &&
                current.challengeType == ChallengeType.MATH &&
                current.mathProblem == problem &&
                current.mathSolvedCount == solvedCount &&
                current.mathMaxAddend == maxAddend &&
                current.mathAddendCount == addendCount
            ) {
                return@edit
            }

            pendingMap[packageName] = PendingChallenge(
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
     * Сохраняет каждую попытку решения математического примера.
     *
     * attempts:
     *   Увеличивается при каждом отправленном ответе.
     *
     * errors:
     *   Увеличивается только при неправильном ответе.
     *
     * correctFirstTry:
     *   Увеличивается только при правильном ответе с первой попытки.
     *
     * successStreak:
     *   Увеличивается только при правильном ответе с первой попытки.
     *   Любая ошибка или правильный ответ после ошибки сбрасывает серию.
     *
     * Повторение:
     *   Правильный ответ с первой попытки:
     *   1, 3, 7, 14 дней.
     *
     *   Ошибка или правильный ответ после ошибки:
     *   повтор через 10 минут.
     */
    suspend fun recordMathAttempt(
        factKey: String,
        isCorrect: Boolean,
        firstTry: Boolean
    ) {
        if (factKey.isBlank()) return

        val now = System.currentTimeMillis()

        context.dataStore.edit { prefs ->

            val progress = decodeMathProgress(
                prefs[Keys.MATH_PROGRESS_JSON]
            ).toMutableMap()

            val current = progress[factKey] ?: MathFactProgress()

            val updated = when {
                // Правильный ответ с первой попытки.
                isCorrect && firstTry -> {
                    val newStreak = current.successStreak + 1

                    val reviewDays = when (newStreak) {
                        1 -> 1L
                        2 -> 3L
                        3 -> 7L
                        else -> 14L
                    }

                    current.copy(
                        attempts = current.attempts + 1,
                        correctFirstTry = current.correctFirstTry + 1,
                        successStreak = newStreak,
                        lastSolvedAt = now,
                        nextReviewAt = now + reviewDays * DAY_IN_MILLIS
                    )
                }

                // Правильный ответ, но до этого были ошибки.
                isCorrect -> {
                    current.copy(
                        attempts = current.attempts + 1,
                        successStreak = 0,
                        lastSolvedAt = now,
                        nextReviewAt = now + ERROR_REVIEW_DELAY
                    )
                }

                // Неправильный ответ.
                else -> {
                    current.copy(
                        attempts = current.attempts + 1,
                        errors = current.errors + 1,
                        successStreak = 0,
                        nextReviewAt = now + ERROR_REVIEW_DELAY
                    )
                }
            }

            progress[factKey] = updated

            // Сохраняем всю статистику одной атомарной операцией.
            prefs[Keys.MATH_PROGRESS_JSON] =
                json.encodeToString(progress)
        }
    }

    suspend fun setLockingEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCKING_ENABLED] = enabled
            if (!enabled) {
                prefs.remove(Keys.PENDING_CHALLENGES_JSON)
            }
        }
    }

    suspend fun toggleInstantLock(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.INSTANT_LOCKED]?.toMutableSet()
                ?: mutableSetOf()

            if (enabled) current.add(packageName)
            else current.remove(packageName)

            prefs[Keys.INSTANT_LOCKED] = current

            if (enabled) {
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
            val timed = decodeTimedMap(
                prefs[Keys.TIMED_LOCKED_JSON]
            ).toMutableMap()

            timed[rule.packageName] = rule

            prefs[Keys.TIMED_LOCKED_JSON] =
                json.encodeToString(timed)

            val instant = prefs[Keys.INSTANT_LOCKED]?.toMutableSet()
                ?: mutableSetOf()

            if (instant.remove(rule.packageName)) {
                prefs[Keys.INSTANT_LOCKED] = instant
            }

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
        context.dataStore.edit { prefs ->
            prefs[Keys.MEMORY_COLUMNS] = columns.coerceIn(2, 6)
            prefs[Keys.MEMORY_ROWS] = rows.coerceIn(2, 8)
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

    companion object {
        private const val DAY_IN_MILLIS = 24 * 60 * 60 * 1000L
        private const val ERROR_REVIEW_DELAY = 10 * 60 * 1000L
    }
}
