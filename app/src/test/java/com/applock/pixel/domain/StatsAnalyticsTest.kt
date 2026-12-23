package com.applock.pixel.domain

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.db.ChallengeTaskRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class StatsAnalyticsTest {

    private val dayMs = 24L * 60L * 60L * 1000L
    private val nowMs = 1_760_000_000_000L // Fixed UTC timestamp
    private val utc = TimeZone.getTimeZone("UTC")

    private fun task(
        id: Long = 0,
        challengeType: ChallengeType = ChallengeType.WHAT_SOUNDED,
        taskType: String? = "sound_match",
        difficultyLevel: Int? = 1,
        isCorrect: Boolean = true,
        firstTry: Boolean = true,
        isAbandoned: Boolean = false,
        isGuess: Boolean = false,
        responseMs: Long? = 2_000L,
        confusionExpected: String? = null,
        confusionSelected: String? = null,
        createdAt: Long = nowMs - dayMs
    ): ChallengeTaskRecordEntity = ChallengeTaskRecordEntity(
        id = id,
        sessionId = 1L,
        challengeType = challengeType.name,
        taskType = taskType,
        difficultyLevel = difficultyLevel,
        isCorrect = isCorrect,
        firstTry = firstTry,
        isAbandoned = isAbandoned,
        isGuess = isGuess,
        responseMs = responseMs,
        confusionExpected = confusionExpected,
        confusionSelected = confusionSelected,
        createdAt = createdAt
    )

    private fun session(
        id: Long,
        challengeType: ChallengeType = ChallengeType.WHAT_SOUNDED,
        startedAt: Long = nowMs - dayMs,
        durationMs: Long = 10_000L,
        isUnlocked: Boolean = true
    ): ChallengeSessionRecord = ChallengeSessionRecord(
        id = id,
        packageName = "com.example.app",
        appLabel = "App",
        challengeType = challengeType,
        startedAt = startedAt,
        completedAt = startedAt + durationMs,
        isUnlocked = isUnlocked
    )

    @Test
    fun periodFiltering_respects7Days30DaysAndAll() {
        val tasks = listOf(
            task(id = 1, isCorrect = true, firstTry = true, createdAt = nowMs - 2 * dayMs),
            task(id = 2, isCorrect = false, firstTry = false, createdAt = nowMs - 15 * dayMs),
            task(id = 3, isCorrect = false, firstTry = false, createdAt = nowMs - 45 * dayMs)
        )
        val sessions = listOf(
            session(id = 1, startedAt = nowMs - 2 * dayMs, durationMs = 10_000L),
            session(id = 2, startedAt = nowMs - 15 * dayMs, durationMs = 20_000L),
            session(id = 3, startedAt = nowMs - 45 * dayMs, durationMs = 30_000L),
            session(id = 4, startedAt = nowMs - dayMs, durationMs = 99_000L, isUnlocked = false)
        )

        val d7 = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.DAYS_7,
            tasks,
            sessions,
            nowMs = nowMs,
            timeZone = utc
        )
        assertEquals(1, d7.totalTasks)
        assertEquals(1f, d7.firstTryAccuracy!!, 0.001f)
        assertEquals(10_000L, d7.avgUnlockTimeMs)

        val d30 = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.DAYS_30,
            tasks,
            sessions,
            nowMs = nowMs,
            timeZone = utc
        )
        assertEquals(2, d30.totalTasks)
        assertEquals(0.5f, d30.firstTryAccuracy!!, 0.001f)
        assertEquals(15_000L, d30.avgUnlockTimeMs)

        val all = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.ALL,
            tasks,
            sessions,
            nowMs = nowMs,
            timeZone = utc
        )
        assertEquals(3, all.totalTasks)
        assertEquals(1f / 3f, all.firstTryAccuracy!!, 0.001f)
        assertEquals(20_000L, all.avgUnlockTimeMs)
    }

    @Test
    fun computeMedian_handlesEmptyOddAndEvenLists() {
        assertNull(StatsAnalytics.computeMedian(emptyList()))
        assertEquals(3_000L, StatsAnalytics.computeMedian(listOf(5_000L, 1_000L, 3_000L)))
        assertEquals(2_500L, StatsAnalytics.computeMedian(listOf(4_000L, 1_000L, 3_000L, 2_000L)))
    }

    @Test
    fun achievedLevel_requires80PercentOnAtLeast10NonAbandonedTasks() {
        // Level 1: 8/10 correct -> qualified
        val level1 = (1..8).map { task(difficultyLevel = 1, isCorrect = true) } +
            (1..2).map { task(difficultyLevel = 1, isCorrect = false) }
        // Level 2: 9/9 correct -> NOT qualified (fewer than 10)
        val level2 = (1..9).map { task(difficultyLevel = 2, isCorrect = true) } +
            listOf(task(difficultyLevel = 2, isCorrect = false, isAbandoned = true))
        // Level 3: 7/10 correct -> NOT qualified (70% < 80%)
        val level3 = (1..7).map { task(difficultyLevel = 3, isCorrect = true) } +
            (1..3).map { task(difficultyLevel = 3, isCorrect = false) }

        assertEquals(1, StatsAnalytics.computeAchievedLevel(level1 + level2 + level3))
        assertNull(StatsAnalytics.computeAchievedLevel(level2 + level3))
    }

    @Test
    fun confusionPairs_groupsAndReturnsTop5SortedByCountDesc() {
        val tasks = listOf(
            task(isCorrect = false, confusionExpected = "собака", confusionSelected = "кошка"),
            task(isCorrect = false, confusionExpected = "собака", confusionSelected = "кошка"),
            task(isCorrect = false, confusionExpected = "собака", confusionSelected = "кошка"),
            task(isCorrect = false, confusionExpected = "кошка", confusionSelected = "утка"),
            task(isCorrect = false, confusionExpected = "кошка", confusionSelected = "утка"),
            task(isCorrect = false, confusionExpected = "a", confusionSelected = "b"),
            task(isCorrect = false, confusionExpected = "c", confusionSelected = "d"),
            task(isCorrect = false, confusionExpected = "e", confusionSelected = "f"),
            task(isCorrect = false, confusionExpected = "g", confusionSelected = "h"),
            // Correct or abandoned should be ignored
            task(isCorrect = true, confusionExpected = "x", confusionSelected = "y"),
            task(isCorrect = false, isAbandoned = true, confusionExpected = "z", confusionSelected = "w")
        )

        val pairs = StatsAnalytics.computeConfusionPairs(tasks)
        assertEquals(5, pairs.size)
        assertEquals(ConfusionPair("собака", "кошка", 3), pairs[0])
        assertEquals(ConfusionPair("кошка", "утка", 2), pairs[1])
    }

    @Test
    fun weeklyPoints_groupsTasksByWeekAndComputesAccuracyAndLevel() {
        val week1Base = StatsAnalytics.weekStartMillis(nowMs - 14 * dayMs, utc) + 3_600_000L
        val week2Base = week1Base + 7 * dayMs

        val tasks = listOf(
            task(difficultyLevel = 1, isCorrect = true, firstTry = true, createdAt = week1Base),
            task(difficultyLevel = 2, isCorrect = false, firstTry = false, createdAt = week1Base + dayMs),
            task(difficultyLevel = 3, isCorrect = true, firstTry = true, createdAt = week2Base)
        )

        val points = StatsAnalytics.computeWeeklyPoints(tasks, timeZone = utc)
        assertEquals(2, points.size)
        assertEquals(2, points[0].totalTasks)
        assertEquals(0.5f, points[0].accuracy!!, 0.001f)
        assertEquals(2, points[0].maxLevel)
        assertEquals(1.5f, points[0].avgLevel!!, 0.001f)

        assertEquals(1, points[1].totalTasks)
        assertEquals(1.0f, points[1].accuracy!!, 0.001f)
        assertEquals(3, points[1].maxLevel)
        assertEquals(3.0f, points[1].avgLevel!!, 0.001f)
    }

    @Test
    fun shouldSuggestSimplify_usesAdaptiveDifficultyEngineThreshold() {
        val okTasks = (1..7).map {
            task(id = it.toLong(), isCorrect = true, createdAt = nowMs - (20 - it) * 1000L)
        } + (8..10).map {
            task(id = it.toLong(), isCorrect = false, isGuess = true, createdAt = nowMs - (20 - it) * 1000L)
        }
        val okSummary = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.DAYS_7,
            okTasks,
            emptyList(),
            nowMs = nowMs,
            timeZone = utc
        )
        assertFalse("Exactly 30% should not suggest simplify", okSummary.shouldSuggestSimplify)
        assertEquals(0.3f, okSummary.guessRate, 0.001f)

        val highRiskTasks = (1..6).map {
            task(id = it.toLong(), isCorrect = true, createdAt = nowMs - (20 - it) * 1000L)
        } + (7..8).map {
            task(id = it.toLong(), isCorrect = false, isGuess = true, createdAt = nowMs - (20 - it) * 1000L)
        } + (9..10).map {
            task(id = it.toLong(), isCorrect = false, isAbandoned = true, createdAt = nowMs - (20 - it) * 1000L)
        }
        val highRiskSummary = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.DAYS_7,
            highRiskTasks,
            emptyList(),
            nowMs = nowMs,
            timeZone = utc
        )
        assertTrue("40% abandoned/guess should suggest simplify", highRiskSummary.shouldSuggestSimplify)
        assertEquals(0.2f, highRiskSummary.guessRate, 0.001f)
        assertEquals(0.2f, highRiskSummary.abandonedRate, 0.001f)
    }

    @Test
    fun filters_compareStrictlyAtSameDifficultyAndTaskType() {
        val tasks = listOf(
            task(difficultyLevel = 1, taskType = "A", isCorrect = true, firstTry = true),
            task(difficultyLevel = 1, taskType = "B", isCorrect = false, firstTry = false),
            task(difficultyLevel = 2, taskType = "A", isCorrect = false, firstTry = false)
        )

        val filtered = StatsAnalytics.calculate(
            ChallengeType.WHAT_SOUNDED,
            StatsPeriod.ALL,
            tasks,
            emptyList(),
            nowMs = nowMs,
            difficultyLevel = 1,
            taskType = "A",
            timeZone = utc
        )
        assertEquals(1, filtered.totalTasks)
        assertEquals(1f, filtered.firstTryAccuracy!!, 0.001f)
        assertEquals(1, filtered.difficultyLevelFilter)
        assertEquals("A", filtered.taskTypeFilter)
    }
}
