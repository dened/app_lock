package com.applock.pixel.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface MathFactProgressDao {
    @Query("SELECT * FROM math_fact_progress")
    fun observeAll(): Flow<List<MathFactProgressEntity>>

    @Query("SELECT * FROM math_fact_progress WHERE factKey = :factKey")
    suspend fun getByKey(factKey: String): MathFactProgressEntity?

    @Upsert
    suspend fun upsert(entity: MathFactProgressEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<MathFactProgressEntity>)

    @Query("DELETE FROM math_fact_progress")
    suspend fun clearAll()
}
