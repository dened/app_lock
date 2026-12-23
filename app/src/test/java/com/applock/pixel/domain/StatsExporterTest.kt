package com.applock.pixel.domain

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.db.ChallengeTaskRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsExporterTest {

    @Test
    fun escapeField_escapesCommasQuotesAndNewlines() {
        assertEquals("", StatsExporter.escapeField(null))
        assertEquals("simple", StatsExporter.escapeField("simple"))
        assertEquals("\"a,b\"", StatsExporter.escapeField("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", StatsExporter.escapeField("say \"hi\""))
        assertEquals("\"line1\nline2\"", StatsExporter.escapeField("line1\nline2"))
        assertEquals("\"line1\r\nline2\"", StatsExporter.escapeField("line1\r\nline2"))
    }

    @Test
    fun exportTasksToCsv_emptyListReturnsHeaderOnly() {
        val csv = StatsExporter.exportTasksToCsv(emptyList())
        val expectedHeader = StatsExporter.TASKS_HEADER.joinToString(",") + "\r\n"
        assertEquals(expectedHeader, csv)
    }

    @Test
    fun exportSessionsToCsv_emptyListReturnsHeaderOnly() {
        val csv = StatsExporter.exportSessionsToCsv(emptyList())
        val expectedHeader = StatsExporter.SESSIONS_HEADER.joinToString(",") + "\r\n"
        assertEquals(expectedHeader, csv)
    }

    @Test
    fun exportTasksToCsv_escapesJsonQuotesAndCommas() {
        val task = ChallengeTaskRecordEntity(
            id = 7,
            sessionId = 3,
            challengeType = ChallengeType.WHAT_SOUNDED.name,
            taskType = "sound,match",
            difficultyLevel = 2,
            difficultyParamsJson = """{"animals":4,"delay":500}""",
            isCorrect = false,
            firstTry = false,
            isAbandoned = false,
            isGuess = true,
            firstTapMs = 450L,
            responseMs = 800L,
            replayCount = 1,
            confusionExpected = "кот, серый",
            confusionSelected = "собака \"лай\"",
            createdAt = 123456789L
        )

        val csv = StatsExporter.exportTasksToCsv(listOf(task))
        val lines = csv.split("\r\n").filter { it.isNotEmpty() }
        assertEquals(2, lines.size)
        assertEquals(StatsExporter.TASKS_HEADER.joinToString(","), lines[0])
        assertTrue(lines[1].contains("\"sound,match\""))
        assertTrue(lines[1].contains("\"{\"\"animals\"\":4,\"\"delay\"\":500}\""))
        assertTrue(lines[1].contains("\"кот, серый\""))
        assertTrue(lines[1].contains("\"собака \"\"лай\"\"\""))
    }

    @Test
    fun exportSessionsToCsv_escapesAppLabelAndSnapshot() {
        val session = ChallengeSessionRecord(
            id = 11,
            packageName = "com.example.game",
            appLabel = "Игра, \"Тест\"",
            challengeType = ChallengeType.MATH,
            startedAt = 1000L,
            completedAt = 6000L,
            isUnlocked = true,
            tasksCount = 3,
            abandonedCount = 0,
            mathSolvedCount = 3,
            mathErrorsCount = 1,
            difficultySnapshotJson = """{"max":7}"""
        )

        val csv = StatsExporter.exportSessionsToCsv(listOf(session))
        val lines = csv.split("\r\n").filter { it.isNotEmpty() }
        assertEquals(2, lines.size)
        assertEquals(StatsExporter.SESSIONS_HEADER.joinToString(","), lines[0])
        assertTrue(lines[1].contains("\"Игра, \"\"Тест\"\"\""))
        assertTrue(lines[1].contains("\"{\"\"max\"\":7}\""))
    }

    @Test
    fun exportAllToCsv_includesHeaderAndBothKinds() {
        val session = ChallengeSessionRecord(
            id = 1,
            packageName = "com.example.app",
            appLabel = "App",
            challengeType = ChallengeType.MEMORY,
            startedAt = 100L,
            completedAt = 500L
        )
        val task = ChallengeTaskRecordEntity(
            id = 2,
            sessionId = 1,
            challengeType = ChallengeType.MEMORY.name,
            isCorrect = true,
            firstTry = true,
            createdAt = 200L
        )
        val csv = StatsExporter.exportAllToCsv(tasks = listOf(task), sessions = listOf(session))
        val lines = csv.split("\r\n").filter { it.isNotEmpty() }
        assertEquals(3, lines.size)
        assertEquals(StatsExporter.COMBINED_HEADER.joinToString(","), lines[0])
        assertTrue(lines[1].startsWith("session,1,MEMORY,"))
        assertTrue(lines[2].startsWith("task,2,MEMORY,"))
    }
}
