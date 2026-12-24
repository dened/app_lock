package com.applock.pixel.data

import com.applock.pixel.domain.MathProblemType
import kotlinx.serialization.Serializable

@Serializable
data class MathChallengeSettings(
    val requiredCount: Int = 3,
    val enabledTypes: Set<MathProblemType> = setOf(MathProblemType.ADDITION),

    // ADDITION
    val additionAddendCount: Int = 2,
    val additionAddendOptions: List<Set<Int>> = List(MAX_ADDENDS) { DEFAULT_ADDEND_RANGE },

    // DOUBLING
    val doublingMaxNumber: Int = 7,
    val doublingAddendCount: Int = 2,

    // MISSING_ADDEND
    val missingAddendCount: Int = 2,
    val missingAddendOptions: List<Set<Int>> = List(MAX_ADDENDS) { DEFAULT_ADDEND_RANGE },
    val missingAddendPositions: Set<Int> = setOf(0, 1),

    // GENERATION & WEIGHTS
    val additionWeight: Int = DEFAULT_ADDITION_WEIGHT,
    val doublingWeight: Int = DEFAULT_DOUBLING_WEIGHT,
    val missingAddendWeight: Int = DEFAULT_MISSING_ADDEND_WEIGHT,
    val adaptiveEnabled: Boolean = DEFAULT_ADAPTIVE_ENABLED,
    val allowDoublesInAddition: Boolean = DEFAULT_ALLOW_DOUBLES_IN_ADDITION
) {
    fun sanitized(): MathChallengeSettings {
        val safeRequired = requiredCount.coerceIn(MIN_REQUIRED, MAX_REQUIRED)
        val safeEnabled = enabledTypes.ifEmpty { setOf(MathProblemType.ADDITION) }

        val safeAdditionCount = additionAddendCount.coerceIn(MIN_ADDENDS, MAX_ADDENDS)
        val safeAdditionOptions = sanitizeAddendOptions(additionAddendOptions)

        val safeDoublingMax = doublingMaxNumber.coerceIn(MIN_DOUBLING_MAX, MAX_DOUBLING_MAX)
        val safeDoublingCount = doublingAddendCount.coerceIn(MIN_ADDENDS, MAX_ADDENDS)

        val safeMissingCount = missingAddendCount.coerceIn(MIN_ADDENDS, MAX_ADDENDS)
        val safeMissingOptions = sanitizeAddendOptions(missingAddendOptions)
        val safeMissingPositions = missingAddendPositions
            .filter { it in 0 until safeMissingCount }
            .toSet()
            .ifEmpty { (0 until safeMissingCount).toSet() }

        return copy(
            requiredCount = safeRequired,
            enabledTypes = safeEnabled,
            additionAddendCount = safeAdditionCount,
            additionAddendOptions = safeAdditionOptions,
            doublingMaxNumber = safeDoublingMax,
            doublingAddendCount = safeDoublingCount,
            missingAddendCount = safeMissingCount,
            missingAddendOptions = safeMissingOptions,
            missingAddendPositions = safeMissingPositions,
            additionWeight = additionWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
            doublingWeight = doublingWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT),
            missingAddendWeight = missingAddendWeight.coerceIn(MIN_WEIGHT, MAX_WEIGHT)
        )
    }

    fun additionOptionsForSlot(index: Int): Set<Int> {
        val safe = sanitized()
        return safe.additionAddendOptions.getOrElse(index) { DEFAULT_ADDEND_RANGE }
    }

    fun missingOptionsForSlot(index: Int): Set<Int> {
        val safe = sanitized()
        return safe.missingAddendOptions.getOrElse(index) { DEFAULT_ADDEND_RANGE }
    }

    fun withAdditionSlot(index: Int, values: Set<Int>): MathChallengeSettings {
        if (index !in 0 until MAX_ADDENDS || values.isEmpty()) return this
        val updated = additionAddendOptions.toMutableList()
        while (updated.size < MAX_ADDENDS) updated.add(DEFAULT_ADDEND_RANGE)
        updated[index] = values.filter { it in 1..MAX_SELECTABLE_NUMBER }.toSet().ifEmpty { DEFAULT_ADDEND_RANGE }
        return copy(additionAddendOptions = updated)
    }

    fun withMissingSlot(index: Int, values: Set<Int>): MathChallengeSettings {
        if (index !in 0 until MAX_ADDENDS || values.isEmpty()) return this
        val updated = missingAddendOptions.toMutableList()
        while (updated.size < MAX_ADDENDS) updated.add(DEFAULT_ADDEND_RANGE)
        updated[index] = values.filter { it in 1..MAX_SELECTABLE_NUMBER }.toSet().ifEmpty { DEFAULT_ADDEND_RANGE }
        return copy(missingAddendOptions = updated)
    }

    companion object {
        const val MIN_REQUIRED = 1
        const val MAX_REQUIRED = 5
        const val MIN_ADDENDS = 2
        const val MAX_ADDENDS = 5
        const val MIN_DOUBLING_MAX = 2
        const val MAX_DOUBLING_MAX = 50
        const val MAX_SELECTABLE_NUMBER = 20
        const val MIN_WEIGHT = 1
        const val MAX_WEIGHT = 100
        const val DEFAULT_ADDITION_WEIGHT = 50
        const val DEFAULT_DOUBLING_WEIGHT = 30
        const val DEFAULT_MISSING_ADDEND_WEIGHT = 20
        const val DEFAULT_ADAPTIVE_ENABLED = true
        const val DEFAULT_ALLOW_DOUBLES_IN_ADDITION = false
        val DEFAULT_ADDEND_RANGE: Set<Int> = (1..7).toSet()

        fun fromLegacy(
            maxAddend: Int,
            addendCount: Int,
            requiredCount: Int = 3,
            enabledTypes: Set<MathProblemType> = setOf(MathProblemType.ADDITION)
        ): MathChallengeSettings {
            val safeMax = maxAddend.coerceIn(2, MAX_DOUBLING_MAX)
            val safeSelectableMax = safeMax.coerceAtMost(MAX_SELECTABLE_NUMBER)
            val range = (1..safeSelectableMax).toSet()
            val safeCount = addendCount.coerceIn(MIN_ADDENDS, MAX_ADDENDS)
            return MathChallengeSettings(
                requiredCount = requiredCount.coerceIn(MIN_REQUIRED, MAX_REQUIRED),
                enabledTypes = enabledTypes.ifEmpty { setOf(MathProblemType.ADDITION) },
                additionAddendCount = safeCount,
                additionAddendOptions = List(MAX_ADDENDS) { range },
                doublingMaxNumber = safeMax,
                doublingAddendCount = safeCount,
                missingAddendCount = safeCount,
                missingAddendOptions = List(MAX_ADDENDS) { range },
                missingAddendPositions = (0 until safeCount).toSet()
            ).sanitized()
        }

        private fun sanitizeAddendOptions(raw: List<Set<Int>>): List<Set<Int>> {
            return List(MAX_ADDENDS) { index ->
                raw.getOrNull(index)
                    ?.filter { it in 1..MAX_SELECTABLE_NUMBER }
                    ?.toSet()
                    ?.ifEmpty { DEFAULT_ADDEND_RANGE }
                    ?: DEFAULT_ADDEND_RANGE
            }
        }
    }
}
