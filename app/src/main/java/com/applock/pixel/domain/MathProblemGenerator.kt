
package com.applock.pixel.domain

import com.applock.pixel.data.MathChallengeSettings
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
        settings: MathChallengeSettings,
        random: Random = Random.Default
    ): MathProblem {
        return generateRandom(
            settings = settings.sanitized(),
            random = random
        )
    }

    fun generate(
        maxAddend: Int = 7,
        addendCount: Int = 2,
        random: Random = Random.Default
    ): MathProblem {
        val settings = MathChallengeSettings.fromLegacy(
            maxAddend = maxAddend,
            addendCount = addendCount,
            enabledTypes = MathProblemType.entries.toSet()
        )
        return generateRandom(
            settings = settings,
            random = random
        )
    }

    fun generateAdaptive(
        settings: MathChallengeSettings,
        progress: Map<String, MathFactProgress>,
        previousFactKey: String? = null,
        random: Random = Random.Default
    ): MathProblem {
        val safeSettings = settings.sanitized()
        if (!safeSettings.adaptiveEnabled) {
            return generateRandom(
                settings = safeSettings,
                random = random
            )
        }
        val candidates = LinkedHashMap<String, MathProblem>()

        repeat(CANDIDATE_COUNT) {
            val problem = generateRandom(
                settings = safeSettings,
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
                settings = safeSettings,
                random = random
            )
        }

        val top = scored.take(TOP_CANDIDATES)
        return weightedChoice(top, random)
    }

    fun generateAdaptive(
        maxAddend: Int,
        addendCount: Int,
        progress: Map<String, MathFactProgress>,
        previousFactKey: String? = null,
        random: Random = Random.Default
    ): MathProblem {
        val settings = MathChallengeSettings.fromLegacy(
            maxAddend = maxAddend,
            addendCount = addendCount,
            enabledTypes = MathProblemType.entries.toSet()
        )
        return generateAdaptive(
            settings = settings,
            progress = progress,
            previousFactKey = previousFactKey,
            random = random
        )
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

    private fun pickType(
        settings: MathChallengeSettings,
        random: Random
    ): MathProblemType {
        val weighted = listOf(
            MathProblemType.ADDITION to settings.additionWeight,
            MathProblemType.DOUBLING to settings.doublingWeight,
            MathProblemType.MISSING_ADDEND to settings.missingAddendWeight
        ).filter { it.first in settings.enabledTypes && it.second > 0 }

        if (weighted.isEmpty()) return settings.enabledTypes.firstOrNull() ?: MathProblemType.ADDITION
        if (weighted.size == 1) return weighted[0].first

        val total = weighted.sumOf { it.second }
        var roll = random.nextInt(total)
        for ((type, weight) in weighted) {
            roll -= weight
            if (roll < 0) return type
        }
        return weighted.last().first
    }

    private fun generateRandom(
        settings: MathChallengeSettings,
        random: Random
    ): MathProblem {
        return when (pickType(settings, random)) {
            MathProblemType.ADDITION -> generateAddition(settings, random)
            MathProblemType.DOUBLING -> generateDoubling(settings, random)
            MathProblemType.MISSING_ADDEND -> generateMissingAddend(settings, random)
        }
    }

    private fun generateAddition(
        settings: MathChallengeSettings,
        random: Random
    ): MathProblem {
        val count = settings.additionAddendCount
        val addends = MutableList(count) { index ->
            settings.additionAddendOptions[index].random(random)
        }

        // Не создаём удвоение в обычном сложении из двух чисел,
        // если это отключено и во втором наборе есть другие допустимые числа.
        if (!settings.allowDoublesInAddition && count == 2 && addends[0] == addends[1]) {
            val alternatives = settings.additionAddendOptions[1].filter { it != addends[0] }
            if (alternatives.isNotEmpty()) {
                addends[1] = alternatives.random(random)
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
        settings: MathChallengeSettings,
        random: Random
    ): MathProblem {
        val number = random.nextInt(1, settings.doublingMaxNumber + 1)
        val count = settings.doublingAddendCount
        val addends = List(count) { number }
        val answer = number * count

        return MathProblem(
            expressionText = "${addends.joinToString(" + ")} = ?",
            correctAnswer = answer,
            type = MathProblemType.DOUBLING,
            factKey = addends.joinToString("+")
        )
    }

    private fun generateMissingAddend(
        settings: MathChallengeSettings,
        random: Random
    ): MathProblem {
        val count = settings.missingAddendCount
        val addends = List(count) { index ->
            settings.missingAddendOptions[index].random(random)
        }

        val answer = addends.sum()
        val hiddenIndex = settings.missingAddendPositions.random(random)

        val parts = addends.mapIndexed { index, value ->
            if (index == hiddenIndex) "?" else value.toString()
        }

        val key = addends.sorted().joinToString("+")

        return MathProblem(
            expressionText = "${parts.joinToString(" + ")} = $answer",
            correctAnswer = addends[hiddenIndex],
            type = MathProblemType.MISSING_ADDEND,
            factKey = key
        )
    }
}
