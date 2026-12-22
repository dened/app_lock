package com.applock.pixel.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChallengeSessionEntity::class,
        MathFactProgressEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppLockDatabase : RoomDatabase() {
    abstract fun challengeSessionDao(): ChallengeSessionDao
    abstract fun mathFactProgressDao(): MathFactProgressDao

    companion object {
        private const val DATABASE_NAME = "app_lock_stats.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN memoryFlipsCount INTEGER")
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN memoryIdealFlips INTEGER")
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN mathProblemsJson TEXT")
            }
        }

        @Volatile
        private var instance: AppLockDatabase? = null

        fun getInstance(context: Context): AppLockDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppLockDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
