package com.applock.pixel.domain

import kotlin.random.Random

data class MemoryCard(
    val id: Int,
    val emoji: String,
    val isFaceUp: Boolean = false,
    val isMatched: Boolean = false
)

data class MemoryGameState(
    val cards: List<MemoryCard>,
    val firstSelectedIndex: Int? = null,
    val secondSelectedIndex: Int? = null,
    val matchedPairs: Int = 0,
    val totalPairs: Int = TOTAL_PAIRS
) {
    val isCompleted: Boolean
        get() = matchedPairs >= totalPairs

    val isWaitingForMismatchReset: Boolean
        get() = firstSelectedIndex != null && secondSelectedIndex != null

    companion object {
        const val COLUMNS = 5
        const val ROWS = 6
        const val TOTAL_CARDS = COLUMNS * ROWS // 30
        const val TOTAL_PAIRS = TOTAL_CARDS / 2 // 15
    }
}

object MemoryGameEngine {

    private val emojiPool = listOf(
        "🐶", "🐱", "🦊", "🐼", "🦁",
        "🐸", "🐵", "🦄", "🐝", "🐢",
        "🍎", "🍕", "🚀", "⭐", "🎈",
        "🐙", "🦋", "🍓", "⚽", "🚗"
    )

    fun createNewGame(random: Random = Random.Default): MemoryGameState {
        val chosen = emojiPool.shuffled(random).take(MemoryGameState.TOTAL_PAIRS)
        val deck = (chosen + chosen)
            .shuffled(random)
            .mapIndexed { index, emoji ->
                MemoryCard(id = index, emoji = emoji)
            }
        return MemoryGameState(cards = deck)
    }

    fun onCardClicked(state: MemoryGameState, index: Int): MemoryGameState {
        if (state.isCompleted || state.isWaitingForMismatchReset) return state
        if (index !in state.cards.indices) return state

        val clicked = state.cards[index]
        if (clicked.isFaceUp || clicked.isMatched) return state

        val updatedCards = state.cards.toMutableList()
        updatedCards[index] = clicked.copy(isFaceUp = true)

        val firstIdx = state.firstSelectedIndex
        if (firstIdx == null) {
            return state.copy(
                cards = updatedCards,
                firstSelectedIndex = index
            )
        }

        val firstCard = updatedCards[firstIdx]
        return if (firstCard.emoji == clicked.emoji) {
            updatedCards[firstIdx] = firstCard.copy(isMatched = true)
            updatedCards[index] = updatedCards[index].copy(isMatched = true)
            state.copy(
                cards = updatedCards,
                firstSelectedIndex = null,
                secondSelectedIndex = null,
                matchedPairs = state.matchedPairs + 1
            )
        } else {
            state.copy(
                cards = updatedCards,
                secondSelectedIndex = index
            )
        }
    }

    fun hideMismatchedCards(state: MemoryGameState): MemoryGameState {
        val first = state.firstSelectedIndex ?: return state
        val second = state.secondSelectedIndex ?: return state

        val updatedCards = state.cards.toMutableList()
        if (first in updatedCards.indices && !updatedCards[first].isMatched) {
            updatedCards[first] = updatedCards[first].copy(isFaceUp = false)
        }
        if (second in updatedCards.indices && !updatedCards[second].isMatched) {
            updatedCards[second] = updatedCards[second].copy(isFaceUp = false)
        }

        return state.copy(
            cards = updatedCards,
            firstSelectedIndex = null,
            secondSelectedIndex = null
        )
    }
}
