package com.applock.pixel.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChallengeSessionEntity::class,
        MathFactProgressEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppLockDatabase : RoomDatabase() {
    abstract fun challengeSessionDao(): ChallengeSessionDao
    abstract fun mathFactProgressDao(): MathFactProgressDao

    companion object {
        private const val DATABASE_NAME = "app_lock_stats.db"

        @Volatile
        private var instance: AppLockDatabase? = null

        fun getInstance(context: Context): AppLockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppLockDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
