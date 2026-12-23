package com.applock.pixel.domain.profile

import com.applock.pixel.data.ChallengeRegistry
import com.applock.pixel.data.ChallengeType
import kotlin.random.Random

object GameSelectorPicker {

    fun pick(
        selector: GameSelector,
        playableTypes: List<ChallengeType> = ChallengeRegistry.playable,
        random: Random = Random.Default
    ): ChallengeType {
        val fallback = playableTypes.firstOrNull() ?: ChallengeType.MATH
        val playableSet = playableTypes.toSet()

        return when (selector) {
            is GameSelector.Fixed -> {
                if (selector.challengeType in playableSet) selector.challengeType else fallback
            }

            is GameSelector.Weighted -> {
                val validEntries = selector.weights.entries
                    .filter { (type, weight) -> weight > 0 && type in playableSet }
                val totalWeight = validEntries.sumOf { it.value }
                if (totalWeight <= 0) return fallback

                var randomValue = random.nextInt(totalWeight)
                for ((game, weight) in validEntries) {
                    if (randomValue < weight) return game
                    randomValue -= weight
                }
                validEntries.first().key
            }
        }
    }

    /**
     * Normalizes weights for the provided playable games so that they sum to exactly 100
     * while preserving proportions. Used by the UI "lock to 100%" editor.
     */
    fun normalizeToPercent(
        rawWeights: Map<ChallengeType, Int>,
        changedType: ChallengeType,
        newPercent: Int,
        playableTypes: List<ChallengeType> = ChallengeRegistry.playable
    ): Map<ChallengeType, Int> {
        if (playableTypes.isEmpty()) return emptyMap()
        if (playableTypes.size == 1) return mapOf(playableTypes.first() to 100)

        val clampedNew = newPercent.coerceIn(0, 100)
        val others = playableTypes.filter { it != changedType }
        val remaining = 100 - clampedNew

        val result = mutableMapOf<ChallengeType, Int>()
        result[changedType] = clampedNew

        val currentOthersSum = others.sumOf { (rawWeights[it] ?: 0).coerceAtLeast(0) }
        if (remaining == 0) {
            others.forEach { result[it] = 0 }
            return result
        }

        if (currentOthersSum <= 0) {
            val base = remaining / others.size
            var remainder = remaining - base * others.size
            others.forEach { type ->
                val extra = if (remainder > 0) {
                    remainder--
                    1
                } else {
                    0
                }
                result[type] = base + extra
            }
            return result
        }

        var assigned = 0
        others.forEachIndexed { index, type ->
            val share = if (index == others.lastIndex) {
                remaining - assigned
            } else {
                val w = (rawWeights[type] ?: 0).coerceAtLeast(0)
                ((w.toLong() * remaining) / currentOthersSum).toInt()
            }
            result[type] = share.coerceAtLeast(0)
            assigned += result.getValue(type)
        }
        return result
    }
}
