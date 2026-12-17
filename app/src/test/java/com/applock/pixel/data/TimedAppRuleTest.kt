package com.applock.pixel.data

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class TimedAppRuleTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `defaults to MATH when no challenge types specified`() {
        val rule = TimedAppRule(packageName = "com.example.app")
        assertEquals(setOf(ChallengeType.MATH), rule.resolvedChallengeTypes())
    }

    @Test
    fun `migrates legacy single challengeType from JSON`() {
        val legacyJson = """{"packageName":"com.example.app","intervalMinutes":10,"challengeType":"MEMORY"}"""
        val decoded = json.decodeFromString<TimedAppRule>(legacyJson)
        assertEquals(setOf(ChallengeType.MEMORY), decoded.resolvedChallengeTypes())
    }

    @Test
    fun `roundtrips multiple selected challengeTypes`() {
        val rule = TimedAppRule(
            packageName = "com.example.app",
            intervalMinutes = 20,
            challengeTypes = setOf(ChallengeType.MATH, ChallengeType.MEMORY)
        )
        val encoded = json.encodeToString(rule)
        val decoded = json.decodeFromString<TimedAppRule>(encoded)
        assertEquals(setOf(ChallengeType.MATH, ChallengeType.MEMORY), decoded.resolvedChallengeTypes())
    }
}
