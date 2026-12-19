
package com.applock.pixel.domain

import com.applock.pixel.data.MathFactProgress
import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
enum class MathProblemType {
    ADDITION,
    DOUBLING,
    MISSING_ADDEND
}

@Serializable
data class MathProblem(
    val expressionText: String,
    val correctAnswer: Int,
    val type: MathProblemType,
    val factKey: String
) {
    val progressKey: String
        get() = "${type.name}:$factKey"
}

object MathProblemGenerator {

    private const val CANDIDATE_COUNT = 120
    private const val TOP_CANDIDATES = 8

    fun generate(
        maxAddend: Int = 7,
        addendCount: Int = 2,
        random: Random = Random.Default
    ): MathProblem {
        return generateRandom(
            maxAddend = maxAddend,
            addendCount = addendCount,
            random = random
        )
    }

    fun generateAdaptive(
        maxAddend: Int,
        addendCount: Int,
        progress: Map<String, MathFactProgress>,
        previousFactKey: String? = null,
        random: Random = Random.Default
    ): MathProblem {
        val safeMax = maxAddend.coerceIn(2, 50)
        val safeCount = addendCount.coerceIn(2, 5)

        val candidates = LinkedHashMap<String, MathProblem>()

        repeat(CANDIDATE_COUNT) {
            val problem = generateRandom(
                maxAddend = safeMax,
                addendCount = safeCount,
                random = random
            )

            candidates[problem.progressKey] = problem
        }

        val now = System.currentTimeMillis()

        val scored = candidates.values
            .filter { it.progressKey != previousFactKey }
            .map { problem ->
                val factProgress = progress[problem.progressKey]

                problem to calculatePriority(
                    progress = factProgress,
                    now = now,
                    random = random
                )
            }
            .sortedByDescending { it.second }

        if (scored.isEmpty()) {
            return generateRandom(
                maxAddend = safeMax,
                addendCount = safeCount,
                random = random
            )
        }

        val top = scored.take(TOP_CANDIDATES)

        return weightedChoice(top, random)
    }

    private fun calculatePriority(
        progress: MathFactProgress?,
        now: Long,
        random: Random
    ): Double {
        // Совершенно новый факт.
        if (progress == null) {
            return 10.0 + random.nextDouble() * 3.0
        }

        // Факт ещё не изучался успешно.
        if (progress.lastSolvedAt == null) {
            return 15.0 +
                    progress.errors.coerceAtMost(5) * 2.0 +
                    random.nextDouble() * 3.0
        }

        // Наступило время повторения.
        val reviewAt = progress.nextReviewAt ?: 0L

        if (reviewAt <= now) {
            val overdueHours = ((now - reviewAt) / 3_600_000L)
                .coerceAtLeast(0L)

            return 20.0 +
                    progress.errors.coerceAtMost(5) * 2.0 +
                    (overdueHours / 24.0).coerceAtMost(5.0) +
                    random.nextDouble() * 3.0
        }

        // Факт уже решался правильно, но ещё не наступил срок повтора.
        // Чем длиннее серия успехов, тем реже он появляется.
        val streak = progress.successStreak

        return when {
            streak >= 4 -> 0.2 + random.nextDouble() * 0.3
            streak == 3 -> 0.5 + random.nextDouble() * 0.5
            streak == 2 -> 1.0 + random.nextDouble()
            else -> 2.0 + random.nextDouble()
        }
    }

    private fun weightedChoice(
        candidates: List<Pair<MathProblem, Double>>,
        random: Random
    ): MathProblem {
        val weights = candidates.map { it.second.coerceAtLeast(0.01) }
        val total = weights.sum()

        var value = random.nextDouble() * total

        candidates.forEachIndexed { index, candidate ->
            value -= weights[index]

            if (value <= 0.0) {
                return candidate.first
            }
        }

        return candidates.last().first
    }

    private fun generateRandom(
        maxAddend: Int,
        addendCount: Int,
        random: Random
    ): MathProblem {
        val safeMax = maxAddend.coerceIn(2, 50)
        val safeCount = addendCount.coerceIn(2, 5)

        return when (random.nextInt(100)) {
            in 0..49 -> generateAddition(safeMax, safeCount, random)
            in 50..79 -> generateDoubling(safeMax, random)
            else -> generateMissingAddend(safeMax, random)
        }
    }

    private fun generateAddition(
        max: Int,
        count: Int,
        random: Random
    ): MathProblem {
        val addends = MutableList(count) {
            random.nextInt(1, max + 1)
        }

        // Не создаём удвоение в обычном сложении из двух чисел.
        if (count == 2 && addends[0] == addends[1]) {
            addends[1] = if (addends[0] == max) {
                addends[0] - 1
            } else {
                addends[0] + 1
            }
        }

        val answer = addends.sum()

        val key = addends.sorted().joinToString("+")

        return MathProblem(
            expressionText = "${addends.joinToString(" + ")} = ?",
            correctAnswer = answer,
            type = MathProblemType.ADDITION,
            factKey = key
        )
    }

    private fun generateDoubling(
        max: Int,
        random: Random
    ): MathProblem {
        val number = random.nextInt(1, max + 1)
        val answer = number * 2

        return MathProblem(
            expressionText = "$number + $number = ?",
            correctAnswer = answer,
            type = MathProblemType.DOUBLING,
            factKey = "$number+$number"
        )
    }

    private fun generateMissingAddend(
        max: Int,
        random: Random
    ): MathProblem {
        val first = random.nextInt(1, max + 1)
        val second = random.nextInt(1, max + 1)

        val answer = first + second

        val hideFirst = random.nextBoolean()

        val expression = if (hideFirst) {
            "? + $second = $answer"
        } else {
            "$first + ? = $answer"
        }

        val key = listOf(first, second)
            .sorted()
            .joinToString("+")

        return MathProblem(
            expressionText = expression,
            correctAnswer = if (hideFirst) first else second,
            type = MathProblemType.MISSING_ADDEND,
            factKey = key
        )
    }
}
