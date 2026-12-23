package com.applock.pixel.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChallengeSessionEntity::class,
        MathFactProgressEntity::class,
        ChallengeTaskRecordEntity::class,
        LockProfileEntity::class,
        LockStageEntity::class,
        ActiveLockStateEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(ProfileTypeConverters::class)
abstract class AppLockDatabase : RoomDatabase() {
    abstract fun challengeSessionDao(): ChallengeSessionDao
    abstract fun mathFactProgressDao(): MathFactProgressDao
    abstract fun challengeTaskRecordDao(): ChallengeTaskRecordDao
    abstract fun lockProfileDao(): LockProfileDao

    companion object {
        private const val DATABASE_NAME = "app_lock_stats.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN memoryFlipsCount INTEGER")
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN memoryIdealFlips INTEGER")
                db.execSQL("ALTER TABLE challenge_sessions ADD COLUMN mathProblemsJson TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE challenge_sessions ADD COLUMN isUnlocked INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE challenge_sessions ADD COLUMN abandonedCount INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE challenge_sessions ADD COLUMN tasksCount INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE challenge_sessions ADD COLUMN difficultySnapshotJson TEXT"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `challenge_task_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `challengeType` TEXT NOT NULL,
                        `taskType` TEXT,
                        `difficultyLevel` INTEGER,
                        `difficultyParamsJson` TEXT,
                        `isCorrect` INTEGER NOT NULL,
                        `firstTry` INTEGER NOT NULL,
                        `isAbandoned` INTEGER NOT NULL,
                        `isGuess` INTEGER NOT NULL,
                        `firstTapMs` INTEGER,
                        `responseMs` INTEGER,
                        `replayCount` INTEGER NOT NULL,
                        `confusionExpected` TEXT,
                        `confusionSelected` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_challenge_task_records_challengeType_createdAt` ON `challenge_task_records` (`challengeType`, `createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_challenge_task_records_challengeType_difficultyLevel_createdAt` ON `challenge_task_records` (`challengeType`, `difficultyLevel`, `createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_challenge_task_records_sessionId` ON `challenge_task_records` (`sessionId`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lock_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `finalAction` TEXT NOT NULL,
                        `resetPolicy` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lock_stages` (
                        `id` TEXT NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `intervalMinutes` INTEGER NOT NULL,
                        `repeatCount` INTEGER NOT NULL,
                        `gameSelector` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`profileId`) REFERENCES `lock_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lock_stages_profileId` ON `lock_stages` (`profileId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `active_lock_state` (
                        `id` INTEGER NOT NULL,
                        `profileId` TEXT NOT NULL,
                        `currentStageIndex` INTEGER NOT NULL,
                        `currentRepeatIndex` INTEGER NOT NULL,
                        `accumulatedUsageMillis` INTEGER NOT NULL,
                        `pendingGameType` TEXT,
                        `isHardLocked` INTEGER NOT NULL,
                        `lastResetEpochDay` INTEGER NOT NULL,
                        `lastUpdatedMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
