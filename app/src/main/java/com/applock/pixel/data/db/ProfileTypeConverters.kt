package com.applock.pixel.data.db

import androidx.room.TypeConverter
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.domain.profile.FinalAction
import com.applock.pixel.domain.profile.GameSelector
import com.applock.pixel.domain.profile.ProfileMode
import com.applock.pixel.domain.profile.ResetPolicy
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ProfileTypeConverters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromGameSelector(value: GameSelector): String =
        json.encodeToString(value)

    @TypeConverter
    fun toGameSelector(value: String): GameSelector =
        runCatching { json.decodeFromString<GameSelector>(value) }
            .getOrDefault(GameSelector.Fixed(ChallengeType.MATH))

    @TypeConverter
    fun fromResetPolicy(value: ResetPolicy): String =
        json.encodeToString(value)

    @TypeConverter
    fun toResetPolicy(value: String): ResetPolicy =
        runCatching { json.decodeFromString<ResetPolicy>(value) }
            .getOrDefault(ResetPolicy.Daily(resetHour = 0))

    @TypeConverter
    fun fromProfileMode(value: ProfileMode): String = value.name

    @TypeConverter
    fun toProfileMode(value: String): ProfileMode =
        runCatching { ProfileMode.valueOf(value) }.getOrDefault(ProfileMode.SCENARIO)

    @TypeConverter
    fun fromFinalAction(value: FinalAction): String = value.name

    @TypeConverter
    fun toFinalAction(value: String): FinalAction =
        runCatching { FinalAction.valueOf(value) }.getOrDefault(FinalAction.PARENT_LOCK)

    @TypeConverter
    fun fromChallengeType(value: ChallengeType?): String? = value?.name

    @TypeConverter
    fun toChallengeType(value: String?): ChallengeType? =
        value?.let { raw -> runCatching { ChallengeType.valueOf(raw) }.getOrNull() }
}
