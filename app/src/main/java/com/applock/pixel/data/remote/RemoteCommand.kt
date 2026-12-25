package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathChallengeSettings
import com.applock.pixel.data.MemorySettings
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.MemoryGameState
import com.applock.pixel.domain.WhatChangedTaskType
import kotlinx.serialization.Serializable

@Serializable
data class RemoteGameConfig(
    // Common
    val requiredStars: Int? = null,
    // MEMORY
    val columns: Int? = null,
    val rows: Int? = null,
    val previewSeconds: Int? = null,
    // WHAT_SOUNDED
    val customSoundCount: Int? = null,
    val customChoiceCount: Int? = null,
    val customSameGroup: Boolean? = null,
    val autoDifficulty: Boolean? = null,
    val currentLevel: Int? = null,
    // MATH
    val requiredCount: Int? = null,
    val mathEnabledTypes: Set<MathProblemType>? = null,
    val additionAddendCount: Int? = null,
    val doublingMaxNumber: Int? = null,
    val adaptiveEnabled: Boolean? = null,
    // WHAT_CHANGED
    val itemCount: Int? = null,
    val memorizeSeconds: Int? = null,
    val whatChangedEnabledTypes: Set<WhatChangedTaskType>? = null,
    // MUSICAL_ANIMALS
    val sequenceLength: Int? = null,
    val animalCount: Int? = null
) {
    fun applyToMemory(base: MemorySettings): MemorySettings {
        val merged = base.copy(
            columns = columns ?: base.columns,
            rows = rows ?: base.rows,
            previewSeconds = previewSeconds ?: base.previewSeconds
        )
        return merged.sanitized()
    }

    fun applyToWhatSounded(base: WhatSoundedSettings): WhatSoundedSettings {
        val hasCustomSoundOrChoice =
            customSoundCount != null || customChoiceCount != null || customSameGroup != null
        val merged = base.copy(
            requiredStars = requiredStars ?: base.requiredStars,
            useCustomDifficulty = if (hasCustomSoundOrChoice) true else base.useCustomDifficulty,
            customSoundCount = customSoundCount ?: base.customSoundCount,
            customChoiceCount = customChoiceCount ?: base.customChoiceCount,
            customSameGroup = customSameGroup ?: base.customSameGroup,
            autoDifficulty = autoDifficulty ?: if (hasCustomSoundOrChoice) false else base.autoDifficulty,
            currentLevel = currentLevel ?: base.currentLevel
        )
        return merged.sanitized()
    }

    fun applyToMath(base: MathChallengeSettings): MathChallengeSettings {
        val merged = base.copy(
            requiredCount = requiredCount ?: requiredStars ?: base.requiredCount,
            enabledTypes = mathEnabledTypes?.takeIf { it.isNotEmpty() } ?: base.enabledTypes,
            additionAddendCount = additionAddendCount ?: base.additionAddendCount,
            doublingMaxNumber = doublingMaxNumber ?: base.doublingMaxNumber,
            adaptiveEnabled = adaptiveEnabled ?: base.adaptiveEnabled
        )
        return merged.sanitized()
    }

    fun applyToWhatChanged(base: WhatChangedSettings): WhatChangedSettings {
        val merged = base.copy(
            requiredStars = requiredStars ?: base.requiredStars,
            itemCount = itemCount ?: base.itemCount,
            memorizeSeconds = memorizeSeconds ?: base.memorizeSeconds,
            enabledTypes = whatChangedEnabledTypes?.takeIf { it.isNotEmpty() } ?: base.enabledTypes
        )
        return merged.sanitized()
    }

    fun applyToMusicalAnimals(base: MusicalAnimalsSettings): MusicalAnimalsSettings {
        val merged = base.copy(
            requiredStars = requiredStars ?: base.requiredStars,
            sequenceLength = sequenceLength ?: base.sequenceLength,
            animalCount = animalCount ?: base.animalCount
        )
        return merged.sanitized()
    }
}

sealed interface RemoteCommand {
    val id: String
    val createdAt: Long

    data class LaunchGame(
        override val id: String,
        override val createdAt: Long,
        val challengeType: ChallengeType,
        val config: RemoteGameConfig
    ) : RemoteCommand

    data class ShowMessage(
        override val id: String,
        override val createdAt: Long,
        val text: String,
        val durationSeconds: Int
    ) : RemoteCommand
}

object RemoteCommandMapper {
    const val TYPE_LAUNCH_GAME = "LAUNCH_GAME"
    const val TYPE_SHOW_MESSAGE = "SHOW_MESSAGE"
    const val MIN_MESSAGE_DURATION_SEC = 3
    const val MAX_MESSAGE_DURATION_SEC = 300
    const val DEFAULT_MESSAGE_DURATION_SEC = 10
    const val MAX_MESSAGE_LENGTH = 500

    fun fromMap(data: Map<String, Any?>, fallbackId: String): RemoteCommand? {
        val id = (data["id"] as? String)?.takeIf { it.isNotBlank() } ?: fallbackId
        val type = (data["type"] as? String)?.trim() ?: return null
        val createdAt = (data["createdAt"] as? Number)?.toLong() ?: 0L

        return when (type) {
            TYPE_LAUNCH_GAME -> {
                val rawChallenge = (data["challengeType"] as? String)?.trim() ?: return null
                val challengeType = runCatching { ChallengeType.valueOf(rawChallenge) }.getOrNull()
                    ?: return null
                @Suppress("UNCHECKED_CAST")
                val rawConfig = data["gameConfig"] as? Map<String, Any?> ?: emptyMap()
                RemoteCommand.LaunchGame(
                    id = id,
                    createdAt = createdAt,
                    challengeType = challengeType,
                    config = parseGameConfig(rawConfig)
                )
            }

            TYPE_SHOW_MESSAGE -> {
                val rawText = (data["text"] as? String)?.trim().orEmpty()
                if (rawText.isEmpty()) return null
                val text = rawText.take(MAX_MESSAGE_LENGTH)
                val duration = ((data["durationSeconds"] as? Number)?.toInt()
                    ?: DEFAULT_MESSAGE_DURATION_SEC)
                    .coerceIn(MIN_MESSAGE_DURATION_SEC, MAX_MESSAGE_DURATION_SEC)
                RemoteCommand.ShowMessage(
                    id = id,
                    createdAt = createdAt,
                    text = text,
                    durationSeconds = duration
                )
            }

            else -> null
        }
    }

    private fun parseGameConfig(raw: Map<String, Any?>): RemoteGameConfig {
        val mathTypes = (raw["enabledTypes"] as? List<*>)
            ?.mapNotNull { item ->
                (item as? String)?.let { name ->
                    runCatching { MathProblemType.valueOf(name) }.getOrNull()
                }
            }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        val wcTypes = (raw["enabledTypes"] as? List<*>)
            ?.mapNotNull { item ->
                (item as? String)?.let { name ->
                    runCatching { WhatChangedTaskType.valueOf(name) }.getOrNull()
                }
            }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        return RemoteGameConfig(
            requiredStars = (raw["requiredStars"] as? Number)?.toInt(),
            columns = (raw["columns"] as? Number)?.toInt()
                ?.coerceIn(MemoryGameState.MIN_COLUMNS, MemoryGameState.MAX_COLUMNS),
            rows = (raw["rows"] as? Number)?.toInt()
                ?.coerceIn(MemoryGameState.MIN_ROWS, MemoryGameState.MAX_ROWS),
            previewSeconds = (raw["previewSeconds"] as? Number)?.toInt(),
            customSoundCount = (raw["customSoundCount"] as? Number)?.toInt(),
            customChoiceCount = (raw["customChoiceCount"] as? Number)?.toInt(),
            customSameGroup = raw["customSameGroup"] as? Boolean,
            autoDifficulty = raw["autoDifficulty"] as? Boolean,
            currentLevel = (raw["currentLevel"] as? Number)?.toInt(),
            requiredCount = (raw["requiredCount"] as? Number)?.toInt(),
            mathEnabledTypes = mathTypes,
            additionAddendCount = (raw["additionAddendCount"] as? Number)?.toInt(),
            doublingMaxNumber = (raw["doublingMaxNumber"] as? Number)?.toInt(),
            adaptiveEnabled = raw["adaptiveEnabled"] as? Boolean,
            itemCount = (raw["itemCount"] as? Number)?.toInt(),
            memorizeSeconds = (raw["memorizeSeconds"] as? Number)?.toInt(),
            whatChangedEnabledTypes = wcTypes,
            sequenceLength = (raw["sequenceLength"] as? Number)?.toInt(),
            animalCount = (raw["animalCount"] as? Number)?.toInt()
        )
    }
}
