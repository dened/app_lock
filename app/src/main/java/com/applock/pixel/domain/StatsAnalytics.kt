package com.applock.pixel.domain

import com.applock.pixel.data.ChallengeSessionRecord
import com.applock.pixel.data.ChallengeType
import com.applock.pixel.data.db.ChallengeTaskRecordEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class StatsPeriod(val label: String, val days: Int?) {
    DAYS_7("7 дней", 7),
    DAYS_30("30 дней", 30),
    ALL("Всё время", null);

    fun cutoffMillis(nowMs: Long): Long? {
        val d = days ?: return null
        return nowMs - d * MILLIS_PER_DAY
    }

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}

data class ConfusionPair(
    val expected: String,
    val selected: String,
    val count: Int
)

data class WeeklyStatsPoint(
    val weekStartMs: Long,
    val label: String,
    val totalTasks: Int,
    val accuracy: Float?,
    val maxLevel: Int?,
    val avgLevel: Float?
)

data class GameStatsSummary(
    val challengeType: ChallengeType,
    val period: StatsPeriod,
    val difficultyLevelFilter: Int? = null,
    val taskTypeFilter: String? = null,
    val totalTasks: Int,
    val completedTasks: Int,
    val firstTryAccuracy: Float?,
    val achievedLevel: Int?,
    val medianResponseMs: Long?,
    val guessRate: Float,
    val abandonedRate: Float,
    val avgUnlockTimeMs: Long?,
    val confusionPairs: List<ConfusionPair>,
    val weeklyPoints: List<WeeklyStatsPoint>,
    val shouldSuggestSimplify: Boolean
)

/**
 * Pure Kotlin analytics calculator for parent statistics screen.
 * Accuracy comparisons respect explicit [difficultyLevel] and [taskType] filters.
 */
object StatsAnalytics {

    const val ACHIEVED_LEVEL_MIN_TASKS = 10
    const val ACHIEVED_LEVEL_MIN_ACCURACY = 0.80
    const val MAX_CONFUSION_PAIRS = 5

    fun calculate(
        challengeType: ChallengeType,
        period: StatsPeriod,
        tasks: List<ChallengeTaskRecordEntity>,
        sessions: List<ChallengeSessionRecord>,
        nowMs: Long = System.currentTimeMillis(),
        difficultyLevel: Int? = null,
        taskType: String? = null,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale("ru")
    ): GameStatsSummary {
        val cutoff = period.cutoffMillis(nowMs)

        val periodTasks = tasks.filter { task ->
            task.challengeType == challengeType.name &&
                (cutoff == null || task.createdAt >= cutoff)
        }

        val taskTypeFilteredTasks = if (taskType != null) {
            periodTasks.filter { it.taskType == taskType }
        } else {
            periodTasks
        }

        val filteredTasks = if (difficultyLevel != null) {
            taskTypeFilteredTasks.filter { it.difficultyLevel == difficultyLevel }
        } else {
            taskTypeFilteredTasks
        }

        val completedTasks = filteredTasks.filterNot { it.isAbandoned }

        val firstTryAccuracy = if (completedTasks.isEmpty()) {
            null
        } else {
            completedTasks.count { it.isCorrect && it.firstTry }.toFloat() / completedTasks.size.toFloat()
        }

        val achievedLevel = computeAchievedLevel(taskTypeFilteredTasks)

        val medianResponseMs = computeMedian(
            completedTasks.mapNotNull { task ->
                task.responseMs?.takeIf { it >= 0L }
            }
        )

        val totalTasks = filteredTasks.size
        val guessRate = if (totalTasks == 0) {
            0f
        } else {
            filteredTasks.count { it.isGuess }.toFloat() / totalTasks.toFloat()
        }
        val abandonedRate = if (totalTasks == 0) {
            0f
        } else {
            filteredTasks.count { it.isAbandoned }.toFloat() / totalTasks.toFloat()
        }

        val unlockedSessions = sessions.filter { session ->
            session.challengeType == challengeType &&
                session.isUnlocked &&
                (cutoff == null || session.startedAt >= cutoff)
        }
        val avgUnlockTimeMs = if (unlockedSessions.isEmpty()) {
            null
        } else {
            unlockedSessions.map { it.durationMillis }.average().toLong()
        }

        val confusionPairs = computeConfusionPairs(filteredTasks)

        val weeklyPoints = computeWeeklyPoints(
            tasks = filteredTasks,
            timeZone = timeZone,
            locale = locale
        )

        val shouldSuggestSimplify = computeShouldSuggestSimplify(
            tasks = filteredTasks,
            difficultyLevel = difficultyLevel
        )

        return GameStatsSummary(
            challengeType = challengeType,
            period = period,
            difficultyLevelFilter = difficultyLevel,
            taskTypeFilter = taskType,
            totalTasks = totalTasks,
            completedTasks = completedTasks.size,
            firstTryAccuracy = firstTryAccuracy,
            achievedLevel = achievedLevel,
            medianResponseMs = medianResponseMs,
            guessRate = guessRate,
            abandonedRate = abandonedRate,
            avgUnlockTimeMs = avgUnlockTimeMs,
            confusionPairs = confusionPairs,
            weeklyPoints = weeklyPoints,
            shouldSuggestSimplify = shouldSuggestSimplify
        )
    }

    fun availableDifficultyLevels(
        challengeType: ChallengeType,
        period: StatsPeriod,
        tasks: List<ChallengeTaskRecordEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<Int> {
        val cutoff = period.cutoffMillis(nowMs)
        return tasks.asSequence()
            .filter { it.challengeType == challengeType.name && (cutoff == null || it.createdAt >= cutoff) }
            .mapNotNull { it.difficultyLevel }
            .distinct()
            .sorted()
            .toList()
    }

    fun availableTaskTypes(
        challengeType: ChallengeType,
        period: StatsPeriod,
        tasks: List<ChallengeTaskRecordEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val cutoff = period.cutoffMillis(nowMs)
        return tasks.asSequence()
            .filter { it.challengeType == challengeType.name && (cutoff == null || it.createdAt >= cutoff) }
            .mapNotNull { it.taskType?.takeIf { type -> type.isNotBlank() } }
            .distinct()
            .sorted()
            .toList()
    }

    internal fun computeAchievedLevel(tasks: List<ChallengeTaskRecordEntity>): Int? {
        return tasks
            .filter { !it.isAbandoned && it.difficultyLevel != null }
            .groupBy { it.difficultyLevel!! }
            .filter { (_, levelTasks) ->
                if (levelTasks.size < ACHIEVED_LEVEL_MIN_TASKS) {
                    false
                } else {
                    val correctCount = levelTasks.count { it.isCorrect }
                    correctCount.toDouble() / levelTasks.size.toDouble() >= ACHIEVED_LEVEL_MIN_ACCURACY
                }
            }
            .keys
            .maxOrNull()
    }

    internal fun computeMedian(values: List<Long>): Long? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[middle]
        } else {
            (sorted[middle - 1] + sorted[middle]) / 2L
        }
    }

    internal fun computeConfusionPairs(tasks: List<ChallengeTaskRecordEntity>): List<ConfusionPair> {
        return tasks
            .filter {
                !it.isCorrect &&
                    !it.isAbandoned &&
                    !it.confusionExpected.isNullOrBlank() &&
                    !it.confusionSelected.isNullOrBlank()
            }
            .groupBy { it.confusionExpected!!.trim() to it.confusionSelected!!.trim() }
            .map { (pair, occurrences) ->
                ConfusionPair(
                    expected = pair.first,
                    selected = pair.second,
                    count = occurrences.size
                )
            }
            .sortedWith(
                compareByDescending<ConfusionPair> { it.count }
                    .thenBy { it.expected }
                    .thenBy { it.selected }
            )
            .take(MAX_CONFUSION_PAIRS)
    }

    internal fun computeWeeklyPoints(
        tasks: List<ChallengeTaskRecordEntity>,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale("ru")
    ): List<WeeklyStatsPoint> {
        if (tasks.isEmpty()) return emptyList()

        val labelFormat = SimpleDateFormat("dd.MM", locale).apply {
            this.timeZone = timeZone
        }

        return tasks
            .groupBy { weekStartMillis(it.createdAt, timeZone) }
            .entries
            .sortedBy { it.key }
            .map { (weekStart, weekTasks) ->
                val completed = weekTasks.filterNot { it.isAbandoned }
                val accuracy = if (completed.isEmpty()) {
                    null
                } else {
                    completed.count { it.isCorrect && it.firstTry }.toFloat() / completed.size.toFloat()
                }
                val levels = weekTasks.mapNotNull { it.difficultyLevel }
                WeeklyStatsPoint(
                    weekStartMs = weekStart,
                    label = labelFormat.format(Date(weekStart)),
                    totalTasks = weekTasks.size,
                    accuracy = accuracy,
                    maxLevel = levels.maxOrNull(),
                    avgLevel = if (levels.isEmpty()) null else levels.average().toFloat()
                )
            }
    }

    internal fun weekStartMillis(epochMillis: Long, timeZone: TimeZone): Long {
        val calendar = Calendar.getInstance(timeZone).apply {
            firstDayOfWeek = Calendar.MONDAY
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val dayOfWeek = get(Calendar.DAY_OF_WEEK)
            val daysFromMonday = (dayOfWeek - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_MONTH, -daysFromMonday)
        }
        return calendar.timeInMillis
    }

    private fun computeShouldSuggestSimplify(
        tasks: List<ChallengeTaskRecordEntity>,
        difficultyLevel: Int?
    ): Boolean {
        if (tasks.isEmpty()) return false
        val sortedByTime = tasks.sortedBy { it.createdAt }
        val maxObservedLevel = sortedByTime.mapNotNull { it.difficultyLevel }.maxOrNull() ?: 1
        val currentLevel = (difficultyLevel ?: sortedByTime.lastOrNull()?.difficultyLevel ?: 1)
            .coerceAtLeast(1)
        val decision = AdaptiveDifficultyEngine.evaluate(
            currentLevel = currentLevel,
            minLevel = 1,
            maxLevel = maxOf(currentLevel, maxObservedLevel),
            recentTasks = sortedByTime.map {
                TaskOutcome(
                    isCorrect = it.isCorrect,
                    isAbandoned = it.isAbandoned,
                    isGuess = it.isGuess,
                    createdAt = it.createdAt
                )
            }
        )
        return decision.shouldSuggestSimplify
    }
}
