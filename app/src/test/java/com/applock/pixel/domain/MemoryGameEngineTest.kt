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

    @Test
    fun `custom even grid creates expected pairs without gift`() {
        val state = MemoryGameEngine.createNewGame(columns = 4, rows = 4, random = Random(5))
        assertEquals(4, state.columns)
        assertEquals(4, state.rows)
        assertEquals(16, state.cards.size)
        assertEquals(8, state.totalPairs)
        assertFalse(state.hasGift)
        assertTrue(state.cards.none { it.isGift })
    }

    @Test
    fun `odd grid creates pairs plus one gift card`() {
        val state = MemoryGameEngine.createNewGame(columns = 3, rows = 3, random = Random(6))
        assertEquals(9, state.cards.size)
        assertEquals(4, state.totalPairs)
        assertTrue(state.hasGift)

        val gifts = state.cards.filter { it.isGift }
        assertEquals(1, gifts.size)
        assertEquals(MemoryGameState.GIFT_EMOJI, gifts.first().emoji)

        val nonGiftGroups = state.cards.filterNot { it.isGift }.groupBy { it.emoji }
        assertEquals(4, nonGiftGroups.size)
        assertTrue(nonGiftGroups.values.all { it.size == 2 })
    }

    @Test
    fun `clicking gift card reveals and matches it without disturbing pair selection`() {
        var state = MemoryGameEngine.createNewGame(columns = 3, rows = 3, random = Random(7))
        val giftIndex = state.cards.indexOfFirst { it.isGift }
        val nonGiftIndex = state.cards.indexOfFirst { !it.isGift }

        // Select a regular card first
        state = MemoryGameEngine.onCardClicked(state, nonGiftIndex)
        assertEquals(nonGiftIndex, state.firstSelectedIndex)

        // Click the gift card while firstSelectedIndex is active
        state = MemoryGameEngine.onCardClicked(state, giftIndex)
        assertTrue(state.cards[giftIndex].isFaceUp)
        assertTrue(state.cards[giftIndex].isMatched)
        assertEquals(nonGiftIndex, state.firstSelectedIndex)
        assertEquals(null, state.secondSelectedIndex)
        assertEquals(0, state.matchedPairs)
    }

    @Test
    fun `solving all pairs in odd grid completes game`() {
        var state = MemoryGameEngine.createNewGame(columns = 3, rows = 3, random = Random(8))
        val pairs = state.cards.indices
            .filter { !state.cards[it].isGift }
            .groupBy { state.cards[it].emoji }
            .values
        for (pair in pairs) {
            state = MemoryGameEngine.onCardClicked(state, pair[0])
            state = MemoryGameEngine.onCardClicked(state, pair[1])
        }
        assertEquals(4, state.matchedPairs)
        assertTrue(state.isCompleted)
    }

    @Test
    fun `max 8x8 grid creates 64 cards with 32 unique emoji pairs`() {
        val state = MemoryGameEngine.createNewGame(
            columns = MemoryGameState.MAX_COLUMNS,
            rows = MemoryGameState.MAX_ROWS,
            random = Random(9)
        )
        assertEquals(8, state.columns)
        assertEquals(8, state.rows)
        assertEquals(64, state.cards.size)
        assertEquals(32, state.totalPairs)
        assertFalse(state.hasGift)
        assertTrue(state.cards.none { it.emoji == MemoryGameState.GIFT_EMOJI })

        val grouped = state.cards.groupBy { it.emoji }
        assertEquals(32, grouped.size)
        assertTrue(grouped.values.all { it.size == 2 })
    }

    @Test
    fun `flipsCount increments on valid non-gift flips and ignores repeats and gift card`() {
        var state = MemoryGameEngine.createNewGame(columns = 3, rows = 3, random = Random(10))
        assertEquals(0, state.flipsCount)
        assertEquals(8, state.idealFlips)

        val giftIndex = state.cards.indexOfFirst { it.isGift }
        val firstNonGift = state.cards.indexOfFirst { !it.isGift }
        val matchingIndex = state.cards.indexOfFirst {
            it.emoji == state.cards[firstNonGift].emoji && it.id != state.cards[firstNonGift].id
        }
        val mismatchedIndex = state.cards.indexOfFirst {
            !it.isGift && it.emoji != state.cards[firstNonGift].emoji
        }

        // Gift click does not increment flipsCount
        state = MemoryGameEngine.onCardClicked(state, giftIndex)
        assertEquals(0, state.flipsCount)

        // First regular click increments flipsCount
        state = MemoryGameEngine.onCardClicked(state, firstNonGift)
        assertEquals(1, state.flipsCount)

        // Re-clicking already open card does not increment flipsCount
        state = MemoryGameEngine.onCardClicked(state, firstNonGift)
        assertEquals(1, state.flipsCount)

        // Mismatch increments flipsCount to 2
        state = MemoryGameEngine.onCardClicked(state, mismatchedIndex)
        assertEquals(2, state.flipsCount)
        assertTrue(state.isWaitingForMismatchReset)

        // Clicking while waiting for mismatch reset does not increment flipsCount
        state = MemoryGameEngine.onCardClicked(state, matchingIndex)
        assertEquals(2, state.flipsCount)

        // Resetting mismatch keeps flipsCount
        state = MemoryGameEngine.hideMismatchedCards(state)
        assertEquals(2, state.flipsCount)

        // Matching pair increments flipsCount by 2
        state = MemoryGameEngine.onCardClicked(state, firstNonGift)
        state = MemoryGameEngine.onCardClicked(state, matchingIndex)
        assertEquals(4, state.flipsCount)
        assertEquals(1, state.matchedPairs)
    }

    @Test
    fun `perfect play finishes with flipsCount equal to idealFlips`() {
        var state = MemoryGameEngine.createNewGame(columns = 4, rows = 4, random = Random(11))
        assertEquals(16, state.idealFlips)

        val pairs = state.cards.indices.groupBy { state.cards[it].emoji }.values
        for (pair in pairs) {
            state = MemoryGameEngine.onCardClicked(state, pair[0])
            state = MemoryGameEngine.onCardClicked(state, pair[1])
        }

        assertTrue(state.isCompleted)
        assertEquals(state.idealFlips, state.flipsCount)
    }
}
