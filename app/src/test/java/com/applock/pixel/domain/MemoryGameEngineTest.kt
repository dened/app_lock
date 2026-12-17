package com.applock.pixel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MemoryGameEngineTest {

    @Test
    fun `new game creates 30 cards with 15 emoji pairs`() {
        val state = MemoryGameEngine.createNewGame(Random(1))
        assertEquals(30, state.cards.size)
        assertEquals(15, state.totalPairs)
        assertEquals(0, state.matchedPairs)
        assertFalse(state.isCompleted)

        val grouped = state.cards.groupBy { it.emoji }
        assertEquals(15, grouped.size)
        assertTrue(grouped.values.all { it.size == 2 })
    }

    @Test
    fun `matching pair increments matchedPairs and keeps cards face up`() {
        var state = MemoryGameEngine.createNewGame(Random(2))
        val targetEmoji = state.cards.first().emoji
        val indices = state.cards.mapIndexedNotNull { i, card ->
            if (card.emoji == targetEmoji) i else null
        }
        assertEquals(2, indices.size)

        state = MemoryGameEngine.onCardClicked(state, indices[0])
        state = MemoryGameEngine.onCardClicked(state, indices[1])

        assertEquals(1, state.matchedPairs)
        assertFalse(state.isWaitingForMismatchReset)
        assertTrue(state.cards[indices[0]].isMatched)
        assertTrue(state.cards[indices[1]].isMatched)
    }

    @Test
    fun `mismatched pair waits for reset and hides both cards`() {
        var state = MemoryGameEngine.createNewGame(Random(3))
        val firstIndex = 0
        val secondIndex = state.cards.indexOfFirst { it.emoji != state.cards[firstIndex].emoji }

        state = MemoryGameEngine.onCardClicked(state, firstIndex)
        state = MemoryGameEngine.onCardClicked(state, secondIndex)

        assertEquals(0, state.matchedPairs)
        assertTrue(state.isWaitingForMismatchReset)

        state = MemoryGameEngine.hideMismatchedCards(state)
        assertFalse(state.isWaitingForMismatchReset)
        assertFalse(state.cards[firstIndex].isFaceUp)
        assertFalse(state.cards[secondIndex].isFaceUp)
    }

    @Test
    fun `solving all 15 pairs completes the game`() {
        var state = MemoryGameEngine.createNewGame(Random(4))
        val pairs = state.cards.indices.groupBy { state.cards[it].emoji }.values
        for (pair in pairs) {
            state = MemoryGameEngine.onCardClicked(state, pair[0])
            state = MemoryGameEngine.onCardClicked(state, pair[1])
        }
        assertEquals(15, state.matchedPairs)
        assertTrue(state.isCompleted)
    }
}
