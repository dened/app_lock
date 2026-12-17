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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_lock_prefs")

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
    val memoryColumns: Int = 5,
    val memoryRows: Int = 6,
    val protectSystemSettings: Boolean = true,
    val onboardingCompleted: Boolean = false
)

object PatternHasher {
    fun hash(pattern: List<Int>): String {
        val raw = pattern.joinToString("-")
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}

class AppLockRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val LOCKING_ENABLED = booleanPreferencesKey("locking_enabled")
        val INSTANT_LOCKED = stringSetPreferencesKey("instant_locked_packages")
        val TIMED_LOCKED_JSON = stringPreferencesKey("timed_locked_json")
        val PATTERN_HASH = stringPreferencesKey("pattern_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val MATH_MAX_ADDEND = intPreferencesKey("math_max_addend")
        val MATH_ADDEND_COUNT = intPreferencesKey("math_addend_count")
        val MATH_REQUIRED_COUNT = intPreferencesKey("math_required_count")
        val MEMORY_COLUMNS = intPreferencesKey("memory_columns")
        val MEMORY_ROWS = intPreferencesKey("memory_rows")
        val PROTECT_SETTINGS = booleanPreferencesKey("protect_system_settings")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<AppLockSettings> = context.dataStore.data.map { prefs ->
        val timedMap: Map<String, TimedAppRule> = prefs[Keys.TIMED_LOCKED_JSON]?.let { raw ->
            runCatching { json.decodeFromString<Map<String, TimedAppRule>>(raw) }
                .getOrDefault(emptyMap())
        } ?: emptyMap()

        AppLockSettings(
            lockingEnabled = prefs[Keys.LOCKING_ENABLED] ?: false,
            instantLockedPackages = prefs[Keys.INSTANT_LOCKED] ?: emptySet(),
            timedLockedApps = timedMap,
            patternHash = prefs[Keys.PATTERN_HASH],
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: true,
            mathMaxAddend = (prefs[Keys.MATH_MAX_ADDEND] ?: 7).coerceIn(2, 50),
            mathAddendCount = (prefs[Keys.MATH_ADDEND_COUNT] ?: 2).coerceIn(2, 5),
            mathRequiredCount = (prefs[Keys.MATH_REQUIRED_COUNT] ?: 3).coerceIn(1, 5),
            memoryColumns = (prefs[Keys.MEMORY_COLUMNS] ?: 5).coerceIn(2, 6),
            memoryRows = (prefs[Keys.MEMORY_ROWS] ?: 6).coerceIn(2, 8),
            protectSystemSettings = prefs[Keys.PROTECT_SETTINGS] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false
        )
    }

    suspend fun setLockingEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOCKING_ENABLED] = enabled
        }
    }

    suspend fun toggleInstantLock(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.INSTANT_LOCKED]?.toMutableSet() ?: mutableSetOf()
            if (enabled) current.add(packageName) else current.remove(packageName)
            prefs[Keys.INSTANT_LOCKED] = current

            // Ensure an app isn't in both lists simultaneously
            if (enabled) {
                val timed = decodeTimedMap(prefs[Keys.TIMED_LOCKED_JSON]).toMutableMap()
                if (timed.remove(packageName) != null) {
                    prefs[Keys.TIMED_LOCKED_JSON] = json.encodeToString(timed)
                }
            }
        }
    }

    suspend fun setTimedRule(rule: TimedAppRule?) {
        // Not used for deletion; use removeTimedRule for that
        if (rule == null) return
        context.dataStore.edit { prefs ->
            val timed = decodeTimedMap(prefs[Keys.TIMED_LOCKED_JSON]).toMutableMap()
            timed[rule.packageName] = rule
            prefs[Keys.TIMED_LOCKED_JSON] = json.encodeToString(timed)

            val instant = prefs[Keys.INSTANT_LOCKED]?.toMutableSet() ?: mutableSetOf()
            if (instant.remove(rule.packageName)) {
                prefs[Keys.INSTANT_LOCKED] = instant
            }
        }
    }

    suspend fun removeTimedRule(packageName: String) {
        context.dataStore.edit { prefs ->
            val timed = decodeTimedMap(prefs[Keys.TIMED_LOCKED_JSON]).toMutableMap()
            if (timed.remove(packageName) != null) {
                prefs[Keys.TIMED_LOCKED_JSON] = json.encodeToString(timed)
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

    suspend fun updateMathSettings(maxAddend: Int, addendCount: Int, requiredCount: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MATH_MAX_ADDEND] = maxAddend.coerceIn(2, 50)
            prefs[Keys.MATH_ADDEND_COUNT] = addendCount.coerceIn(2, 5)
            prefs[Keys.MATH_REQUIRED_COUNT] = requiredCount.coerceIn(1, 5)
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
        return runCatching { json.decodeFromString<Map<String, TimedAppRule>>(raw) }
            .getOrDefault(emptyMap())
    }
}
