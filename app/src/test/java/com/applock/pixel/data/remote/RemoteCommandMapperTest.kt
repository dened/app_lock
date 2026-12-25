package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.MathChallengeSettings
import com.applock.pixel.data.MemorySettings
import com.applock.pixel.data.MusicalAnimalsSettings
import com.applock.pixel.data.WhatChangedSettings
import com.applock.pixel.data.WhatSoundedSettings
import com.applock.pixel.domain.MathProblemType
import com.applock.pixel.domain.WhatChangedTaskType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteCommandMapperTest {

    @Test
    fun `parses MEMORY 3x3 launch command and applies to base settings`() {
        val raw = mapOf(
            "id" to "cmd-mem-1",
            "type" to "LAUNCH_GAME",
            "challengeType" to "MEMORY",
            "createdAt" to 1700000000000L,
            "gameConfig" to mapOf(
                "columns" to 3,
                "rows" to 3,
                "previewSeconds" to 2
            )
        )

        val command = RemoteCommandMapper.fromMap(raw, "fallback") as RemoteCommand.LaunchGame
        assertEquals("cmd-mem-1", command.id)
        assertEquals(ChallengeType.MEMORY, command.challengeType)

        val applied = command.config.applyToMemory(MemorySettings(columns = 5, rows = 6))
        assertEquals(3, applied.columns)
        assertEquals(3, applied.rows)
        assertEquals(2, applied.previewSeconds)
    }

    @Test
    fun `parses WHAT_SOUNDED 3 sounds and 5 stars and enables custom difficulty`() {
        val raw = mapOf(
            "type" to "LAUNCH_GAME",
            "challengeType" to "WHAT_SOUNDED",
            "createdAt" to 123456L,
            "gameConfig" to mapOf(
                "requiredStars" to 5,
                "customSoundCount" to 3,
                "customChoiceCount" to 4,
                "customSameGroup" to true
            )
        )

        val command = RemoteCommandMapper.fromMap(raw, "cmd-ws-1") as RemoteCommand.LaunchGame
        assertEquals("cmd-ws-1", command.id)
        assertEquals(ChallengeType.WHAT_SOUNDED, command.challengeType)

        val applied = command.config.applyToWhatSounded(WhatSoundedSettings())
        assertEquals(5, applied.requiredStars)
        assertEquals(3, applied.customSoundCount)
        assertEquals(4, applied.customChoiceCount)
        assertTrue(applied.customSameGroup)
        assertTrue(applied.useCustomDifficulty)
        assertFalse(applied.autoDifficulty)
    }

    @Test
    fun `parses MATH WHAT_CHANGED and MUSICAL_ANIMALS configs with sanitization`() {
        val mathCmd = RemoteCommandMapper.fromMap(
            mapOf(
                "type" to "LAUNCH_GAME",
                "challengeType" to "MATH",
                "gameConfig" to mapOf(
                    "requiredCount" to 4,
                    "additionAddendCount" to 3,
                    "doublingMaxNumber" to 12,
                    "enabledTypes" to listOf("DOUBLING", "MISSING_ADDEND")
                )
            ),
            "cmd-math"
        ) as RemoteCommand.LaunchGame

        val mathSettings = mathCmd.config.applyToMath(MathChallengeSettings())
        assertEquals(4, mathSettings.requiredCount)
        assertEquals(3, mathSettings.additionAddendCount)
        assertEquals(12, mathSettings.doublingMaxNumber)
        assertEquals(setOf(MathProblemType.DOUBLING, MathProblemType.MISSING_ADDEND), mathSettings.enabledTypes)

        val wcCmd = RemoteCommandMapper.fromMap(
            mapOf(
                "type" to "LAUNCH_GAME",
                "challengeType" to "WHAT_CHANGED",
                "gameConfig" to mapOf(
                    "requiredStars" to 6,
                    "itemCount" to 5,
                    "memorizeSeconds" to 6,
                    "enabledTypes" to listOf("SWAPPED", "REPLACED")
                )
            ),
            "cmd-wc"
        ) as RemoteCommand.LaunchGame

        val wcSettings = wcCmd.config.applyToWhatChanged(WhatChangedSettings())
        assertEquals(6, wcSettings.requiredStars)
        assertEquals(5, wcSettings.itemCount)
        assertEquals(6, wcSettings.memorizeSeconds)
        assertEquals(setOf(WhatChangedTaskType.SWAPPED, WhatChangedTaskType.REPLACED), wcSettings.enabledTypes)

        val maCmd = RemoteCommandMapper.fromMap(
            mapOf(
                "type" to "LAUNCH_GAME",
                "challengeType" to "MUSICAL_ANIMALS",
                "gameConfig" to mapOf(
                    "requiredStars" to 4,
                    "sequenceLength" to 5,
                    "animalCount" to 5
                )
            ),
            "cmd-ma"
        ) as RemoteCommand.LaunchGame

        val maSettings = maCmd.config.applyToMusicalAnimals(MusicalAnimalsSettings())
        assertEquals(4, maSettings.requiredStars)
        assertEquals(5, maSettings.sequenceLength)
        assertEquals(5, maSettings.animalCount)
    }

    @Test
    fun `parses SHOW_MESSAGE and clamps duration and text length`() {
        val msgCmd = RemoteCommandMapper.fromMap(
            mapOf(
                "type" to "SHOW_MESSAGE",
                "text" to "  Пора делать уроки!  ",
                "durationSeconds" to 999
            ),
            "cmd-msg-1"
        ) as RemoteCommand.ShowMessage

        assertEquals("cmd-msg-1", msgCmd.id)
        assertEquals("Пора делать уроки!", msgCmd.text)
        assertEquals(RemoteCommandMapper.MAX_MESSAGE_DURATION_SEC, msgCmd.durationSeconds)

        val shortMsg = RemoteCommandMapper.fromMap(
            mapOf(
                "type" to "SHOW_MESSAGE",
                "text" to "Привет",
                "durationSeconds" to 1
            ),
            "cmd-msg-2"
        ) as RemoteCommand.ShowMessage
        assertEquals(RemoteCommandMapper.MIN_MESSAGE_DURATION_SEC, shortMsg.durationSeconds)
    }

    @Test
    fun `returns null for blank message or unknown command`() {
        assertNull(
            RemoteCommandMapper.fromMap(
                mapOf("type" to "SHOW_MESSAGE", "text" to "   "),
                "id1"
            )
        )
        assertNull(
            RemoteCommandMapper.fromMap(
                mapOf("type" to "UNKNOWN_TYPE"),
                "id2"
            )
        )
        assertNull(
            RemoteCommandMapper.fromMap(
                mapOf("type" to "LAUNCH_GAME", "challengeType" to "NO_SUCH_GAME"),
                "id3"
            )
        )
    }

    @Test
    fun `RemoteGameConfig round-trips through JSON`() {
        val config = RemoteGameConfig(
            requiredStars = 5,
            columns = 3,
            rows = 3,
            customSoundCount = 3
        )
        val encoded = Json.encodeToString(config)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<RemoteGameConfig>(encoded)
        assertEquals(config, decoded)
    }
}
