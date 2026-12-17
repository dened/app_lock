package com.applock.pixel.domain

import kotlin.random.Random

data class MathProblem(
    val addends: List<Int>,
    val correctAnswer: Int,
    val options: List<Int>
) {
    val expressionText: String
        get() = addends.joinToString(" + ") + " = ?"
}

object MathProblemGenerator {

    fun generate(
        maxAddend: Int = 7,
        addendCount: Int = 2,
        random: Random = Random.Default
    ): MathProblem {
        val safeMax = maxAddend.coerceIn(2, 99)
        val safeCount = addendCount.coerceIn(2, 6)

        val addends = List(safeCount) { random.nextInt(1, safeMax + 1) }
        val correctAnswer = addends.sum()

        val distractors = LinkedHashSet<Int>()
        distractors.add(correctAnswer)

        val minPossible = safeCount
        val maxPossible = safeMax * safeCount + 4

        var attempts = 0
        while (distractors.size < 4 && attempts < 100) {
            attempts++
            val offset = random.nextInt(-4, 5)
            if (offset == 0) continue
            val candidate = correctAnswer + offset
            if (candidate >= minPossible && candidate <= maxPossible) {
                distractors.add(candidate)
            }
        }

        // Fallback if narrow range didn't yield 4 unique options
        var fallback = minPossible
        while (distractors.size < 4) {
            if (fallback != correctAnswer) {
                distractors.add(fallback)
            }
            fallback++
        }

        return MathProblem(
            addends = addends,
            correctAnswer = correctAnswer,
            options = distractors.toList().shuffled(random)
        )
    }
}
