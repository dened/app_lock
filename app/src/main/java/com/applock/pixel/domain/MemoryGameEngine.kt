package com.applock.pixel.domain

import kotlinx.serialization.Serializable
import kotlin.random.Random

@Serializable
data class MemoryCard(
    val id: Int,
    val emoji: String,
    val isFaceUp: Boolean = false,
    val isMatched: Boolean = false,
    val isGift: Boolean = false
)

@Serializable
data class MemoryGameState(
    val cards: List<MemoryCard>,
    val columns: Int = DEFAULT_COLUMNS,
    val rows: Int = DEFAULT_ROWS,
    val firstSelectedIndex: Int? = null,
    val secondSelectedIndex: Int? = null,
    val matchedPairs: Int = 0,
    val totalPairs: Int = (columns * rows) / 2,
    val hasGift: Boolean = (columns * rows) % 2 != 0,
    val flipsCount: Int = 0
) {
    val isCompleted: Boolean
        get() = matchedPairs >= totalPairs

    val idealFlips: Int
        get() = totalPairs * 2

    val isWaitingForMismatchReset: Boolean
        get() = firstSelectedIndex != null && secondSelectedIndex != null

    companion object {
        const val MIN_COLUMNS = 2
        const val MAX_COLUMNS = 8
        const val MIN_ROWS = 2
        const val MAX_ROWS = 8
        const val DEFAULT_COLUMNS = 5
        const val DEFAULT_ROWS = 6
        const val GIFT_EMOJI = "🎁"
    }
}

object MemoryGameEngine {

    private val emojiPool: List<String>
        get() = EmojiCatalog.allEmojis

    fun createNewGame(random: Random): MemoryGameState =
        createNewGame(
            columns = MemoryGameState.DEFAULT_COLUMNS,
            rows = MemoryGameState.DEFAULT_ROWS,
            random = random
        )

    fun createNewGame(
        columns: Int = MemoryGameState.DEFAULT_COLUMNS,
        rows: Int = MemoryGameState.DEFAULT_ROWS,
        enabledCategories: Set<EmojiCategory> = EmojiCategory.entries.toSet(),
        random: Random = Random.Default
    ): MemoryGameState {
        val safeCols = columns.coerceIn(MemoryGameState.MIN_COLUMNS, MemoryGameState.MAX_COLUMNS)
        val safeRows = rows.coerceIn(MemoryGameState.MIN_ROWS, MemoryGameState.MAX_ROWS)
        val totalCards = safeCols * safeRows
        val totalPairs = totalCards / 2
        val hasGift = totalCards % 2 != 0

        val preferred = EmojiCatalog.items
            .filter { it.category in enabledCategories }
            .map { it.emoji }
            .ifEmpty { emojiPool }
        val chosen = if (preferred.size >= totalPairs) {
            preferred.shuffled(random).take(totalPairs)
        } else {
            val preferredSet = preferred.toSet()
            val fallback = emojiPool.filter { it !in preferredSet }.shuffled(random)
            (preferred.shuffled(random) + fallback).take(totalPairs)
        }
        val baseCards = (chosen + chosen).map { emoji ->
            MemoryCard(id = 0, emoji = emoji)
        } + if (hasGift) {
            listOf(MemoryCard(id = 0, emoji = MemoryGameState.GIFT_EMOJI, isGift = true))
        } else {
            emptyList()
        }

        val deck = baseCards
            .shuffled(random)
            .mapIndexed { index, card ->
                card.copy(id = index)
            }
        return MemoryGameState(
            cards = deck,
            columns = safeCols,
            rows = safeRows,
            totalPairs = totalPairs,
            hasGift = hasGift
        )
    }

    fun onCardClicked(state: MemoryGameState, index: Int): MemoryGameState {
        if (state.isCompleted || state.isWaitingForMismatchReset) return state
        if (index !in state.cards.indices) return state

        val clicked = state.cards[index]
        if (clicked.isFaceUp || clicked.isMatched) return state

        val updatedCards = state.cards.toMutableList()
        if (clicked.isGift) {
            updatedCards[index] = clicked.copy(isFaceUp = true, isMatched = true)
            return state.copy(cards = updatedCards)
        }

        updatedCards[index] = clicked.copy(isFaceUp = true)
        val nextFlips = state.flipsCount + 1

        val firstIdx = state.firstSelectedIndex ?: return state.copy(
            cards = updatedCards,
            firstSelectedIndex = index,
            flipsCount = nextFlips
        )

        val firstCard = updatedCards[firstIdx]
        return if (firstCard.emoji == clicked.emoji) {
            updatedCards[firstIdx] = firstCard.copy(isMatched = true)
            updatedCards[index] = updatedCards[index].copy(isMatched = true)
            state.copy(
                cards = updatedCards,
                firstSelectedIndex = null,
                secondSelectedIndex = null,
                matchedPairs = state.matchedPairs + 1,
                flipsCount = nextFlips
            )
        } else {
            state.copy(
                cards = updatedCards,
                secondSelectedIndex = index,
                flipsCount = nextFlips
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
