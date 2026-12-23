package com.applock.pixel.domain

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.db.ChallengeTaskRecordEntity

/**
 * Pure Kotlin RFC-4180 CSV exporter for challenge tasks and sessions.
 * Output is UTF-8 safe with proper quoting of commas, quotes, and line breaks.
 */
object StatsExporter {

    private const val LINE_SEPARATOR = "\r\n"

    val TASKS_HEADER = listOf(
        "id",
        "session_id",
        "challenge_type",
        "task_type",
        "difficulty_level",
        "difficulty_params_json",
        "is_correct",
        "first_try",
        "is_abandoned",
        "is_guess",
        "first_tap_ms",
        "response_ms",
        "replay_count",
        "confusion_expected",
        "confusion_selected",
        "created_at"
    )

    val SESSIONS_HEADER = listOf(
        "id",
        "package_name",
        "app_label",
        "challenge_type",
        "started_at",
        "completed_at",
        "duration_ms",
        "is_unlocked",
        "tasks_count",
        "abandoned_count",
        "math_solved_count",
        "math_errors_count",
        "memory_flips_count",
        "memory_ideal_flips",
        "difficulty_snapshot_json"
    )

    val COMBINED_HEADER = listOf(
        "record_kind",
        "id",
        "challenge_type",
        "timestamp_ms",
        "session_id",
        "package_name",
        "app_label",
        "duration_ms",
        "is_unlocked",
        "tasks_count",
        "abandoned_count",
        "task_type",
        "difficulty_level",
        "is_correct",
        "first_try",
        "is_abandoned",
        "is_guess",
        "first_tap_ms",
        "response_ms",
        "replay_count",
        "confusion_expected",
        "confusion_selected",
        "details_json"
    )

    fun escapeField(value: String?): String {
        if (value == null) return ""
        val needsQuoting = value.any { ch ->
            ch == ',' || ch == '"' || ch == '\n' || ch == '\r'
        }
        if (!needsQuoting) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun formatRow(fields: List<Any?>): String =
        fields.joinToString(separator = ",") { field ->
            escapeField(field?.toString())
        }

    fun exportTasksToCsv(tasks: List<ChallengeTaskRecordEntity>): String {
        val sb = StringBuilder()
        sb.append(formatRow(TASKS_HEADER)).append(LINE_SEPARATOR)
        tasks.forEach { task ->
            sb.append(
                formatRow(
                    listOf(
                        task.id,
                        task.sessionId,
                        task.challengeType,
                        task.taskType,
                        task.difficultyLevel,
                        task.difficultyParamsJson,
                        task.isCorrect,
                        task.firstTry,
                        task.isAbandoned,
                        task.isGuess,
                        task.firstTapMs,
                        task.responseMs,
                        task.replayCount,
                        task.confusionExpected,
                        task.confusionSelected,
                        task.createdAt
                    )
                )
            ).append(LINE_SEPARATOR)
        }
        return sb.toString()
    }

    fun exportSessionsToCsv(sessions: List<ChallengeSessionRecord>): String {
        val sb = StringBuilder()
        sb.append(formatRow(SESSIONS_HEADER)).append(LINE_SEPARATOR)
        sessions.forEach { session ->
            sb.append(
                formatRow(
                    listOf(
                        session.id,
                        session.packageName,
                        session.appLabel,
                        session.challengeType.name,
                        session.startedAt,
                        session.completedAt,
                        session.durationMillis,
                        session.isUnlocked,
                        session.tasksCount,
                        session.abandonedCount,
                        session.mathSolvedCount,
                        session.mathErrorsCount,
                        session.memoryFlipsCount,
                        session.memoryIdealFlips,
                        session.difficultySnapshotJson
                    )
                )
            ).append(LINE_SEPARATOR)
        }
        return sb.toString()
    }

    fun exportAllToCsv(
        tasks: List<ChallengeTaskRecordEntity>,
        sessions: List<ChallengeSessionRecord>
    ): String {
        val sb = StringBuilder()
        sb.append(formatRow(COMBINED_HEADER)).append(LINE_SEPARATOR)
        sessions.forEach { session ->
            sb.append(
                formatRow(
                    listOf(
                        "session",
                        session.id,
                        session.challengeType.name,
                        session.startedAt,
                        session.id,
                        session.packageName,
                        session.appLabel,
                        session.durationMillis,
                        session.isUnlocked,
                        session.tasksCount,
                        session.abandonedCount,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        session.difficultySnapshotJson
                    )
                )
            ).append(LINE_SEPARATOR)
        }
        tasks.forEach { task ->
            sb.append(
                formatRow(
                    listOf(
                        "task",
                        task.id,
                        task.challengeType,
                        task.createdAt,
                        task.sessionId,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        task.taskType,
                        task.difficultyLevel,
                        task.isCorrect,
                        task.firstTry,
                        task.isAbandoned,
                        task.isGuess,
                        task.firstTapMs,
                        task.responseMs,
                        task.replayCount,
                        task.confusionExpected,
                        task.confusionSelected,
                        task.difficultyParamsJson
                    )
                )
            ).append(LINE_SEPARATOR)
        }
        return sb.toString()
    }
}
