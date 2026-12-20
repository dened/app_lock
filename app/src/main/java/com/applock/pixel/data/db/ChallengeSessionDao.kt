package com.applock.pixel.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChallengeSessionDao {
    @Query("SELECT * FROM challenge_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<ChallengeSessionEntity>>

    @Insert
    suspend fun insert(entity: ChallengeSessionEntity)

    @Query("DELETE FROM challenge_sessions")
    suspend fun clearAll()
}
