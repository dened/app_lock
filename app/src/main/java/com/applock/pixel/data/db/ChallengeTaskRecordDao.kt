package com.applock.pixel.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChallengeTaskRecordDao {
    @Insert
    suspend fun insert(entity: ChallengeTaskRecordEntity): Long

    @Query("SELECT * FROM challenge_task_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ChallengeTaskRecordEntity>>

    @Query(
        """
        SELECT * FROM challenge_task_records
        WHERE challengeType = :challengeType AND createdAt >= :sinceMs
        ORDER BY createdAt DESC
        """
    )
    fun observeByGameSince(
        challengeType: String,
        sinceMs: Long
    ): Flow<List<ChallengeTaskRecordEntity>>

    @Query(
        """
        SELECT * FROM challenge_task_records
        WHERE challengeType = :challengeType
          AND difficultyLevel = :difficultyLevel
          AND isAbandoned = 0
          AND createdAt >= :sinceMs
        ORDER BY createdAt DESC
        LIMIT :limit
        """
    )
    fun observeLastCompletedForGameAndLevel(
        challengeType: String,
        difficultyLevel: Int,
        sinceMs: Long = 0L,
        limit: Int = 10
    ): Flow<List<ChallengeTaskRecordEntity>>

    @Query("DELETE FROM challenge_task_records")
    suspend fun deleteAll()
}
