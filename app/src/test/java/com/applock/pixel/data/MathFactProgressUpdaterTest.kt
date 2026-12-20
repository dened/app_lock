package com.applock.pixel.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MathFactProgressUpdaterTest {

    @Test
    fun recordShown_incrementsShownCountOnly() {
        val initial = MathFactProgress(attempts = 2, errors = 1, shownCount = 3)
        val updated = MathFactProgressUpdater.recordShown(initial)

        assertEquals(4, updated.shownCount)
        assertEquals(2, updated.attempts)
        assertEquals(1, updated.errors)
        assertEquals(0, updated.solvedCount)
    }

    @Test
    fun recordAttempt_tracksSolvedAndFirstTryStreak() {
        val now = 1_000_000L
        val afterFirst = MathFactProgressUpdater.recordAttempt(
            current = MathFactProgress(),
            isCorrect = true,
            firstTry = true,
            now = now
        )

        assertEquals(1, afterFirst.attempts)
        assertEquals(1, afterFirst.solvedCount)
        assertEquals(1, afterFirst.correctFirstTry)
        assertEquals(1, afterFirst.successStreak)
        assertEquals(0, afterFirst.errors)
        assertEquals(listOf(true), afterFirst.recentResults)
        assertEquals(100, afterFirst.lastFiveAccuracyPercent)
        assertEquals(now + MathFactProgressUpdater.DAY_IN_MILLIS, afterFirst.nextReviewAt)
    }

    @Test
    fun recordAttempt_retryCorrectIncrementsSolvedAndResetsStreak() {
        val now = 2_000_000L
        val current = MathFactProgress(
            attempts = 2,
            errors = 1,
            correctFirstTry = 1,
            successStreak = 1,
            recentResults = listOf(true, false)
        )

        val updated = MathFactProgressUpdater.recordAttempt(
            current = current,
            isCorrect = true,
            firstTry = false,
            now = now
        )

        assertEquals(3, updated.attempts)
        assertEquals(1, updated.solvedCount)
        assertEquals(1, updated.correctFirstTry)
        assertEquals(0, updated.successStreak)
        assertEquals(listOf(true, false, true), updated.recentResults)
        assertEquals(66, updated.lastFiveAccuracyPercent)
        assertEquals(now + MathFactProgressUpdater.ERROR_REVIEW_DELAY, updated.nextReviewAt)
    }

    @Test
    fun recordAttempt_keepsOnlyLastFiveResults() {
        var state = MathFactProgress()
        val sequence = listOf(true, true, true, false, true, false, false)
        sequence.forEachIndexed { index, isCorrect ->
            state = MathFactProgressUpdater.recordAttempt(
                current = state,
                isCorrect = isCorrect,
                firstTry = isCorrect,
                now = index * 1000L
            )
        }

        // Last 5 of [T, T, T, F, T, F, F] -> [T, F, T, F, F] => 2/5 = 40%
        assertEquals(listOf(true, false, true, false, false), state.recentResults)
        assertEquals(40, state.lastFiveAccuracyPercent)
        assertEquals(7, state.attempts)
        assertEquals(4, state.solvedCount)
        assertEquals(3, state.errors)
    }

    @Test
    fun lastFiveAccuracyPercent_nullWhenEmpty() {
        assertNull(MathFactProgress().lastFiveAccuracyPercent)
    }

    @Test
    fun encodeAndDecodeRecentResults_roundTripsAndCapsAtFive() {
        val encoded = MathFactProgressUpdater.encodeRecentResults(
            listOf(true, true, false, true, false, true)
        )
        assertEquals("1,0,1,0,1", encoded)
        assertEquals(
            listOf(true, false, true, false, true),
            MathFactProgressUpdater.decodeRecentResults(encoded)
        )
        assertEquals(emptyList<Boolean>(), MathFactProgressUpdater.decodeRecentResults(""))
    }

    @Test
    fun legacyJsonWithoutNewFields_decodesWithDefaults() {
        val json = Json { ignoreUnknownKeys = true }
        val legacyJson = """{"attempts":5,"errors":2,"correctFirstTry":3,"successStreak":1}"""
        val decoded = json.decodeFromString<MathFactProgress>(legacyJson)

        assertEquals(5, decoded.attempts)
        assertEquals(2, decoded.errors)
        assertEquals(0, decoded.shownCount)
        assertEquals(0, decoded.solvedCount)
        assertEquals(emptyList<Boolean>(), decoded.recentResults)
    }
}
