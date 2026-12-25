package com.applock.pixel.data.remote

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteStatsMapperTest {

    @Test
    fun mapsSessionFieldsAndComputesDuration() {
        val record = ChallengeSessionRecord(
            id = 42L,
            packageName = "com.youtube",
            appLabel = "YouTube",
            challengeType = ChallengeType.MATH,
            startedAt = 100_000L,
            completedAt = 145_000L,
            mathSolvedCount = 3,
            mathErrorsCount = 1,
            isUnlocked = true,
            abandonedCount = 0,
            tasksCount = 4
        )

        assertEquals("100000_145000_MATH", RemoteStatsMapper.sessionDocId(record))
        val map = RemoteStatsMapper.toMap(record)
        assertEquals("com.youtube", map["packageName"])
        assertEquals("YouTube", map["appLabel"])
        assertEquals("MATH", map["challengeType"])
        assertEquals(45_000L, map["durationMs"])
        assertEquals(3, map["mathSolvedCount"])
        assertEquals(1, map["mathErrorsCount"])
        assertEquals(true, map["isUnlocked"])
    }
}
