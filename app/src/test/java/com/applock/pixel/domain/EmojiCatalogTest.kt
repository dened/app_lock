package com.applock.pixel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiCatalogTest {

    @Test
    fun `catalog size is between 52 and 60`() {
        val size = EmojiCatalog.items.size
        assertTrue("Expected catalog size in 52..60, got $size", size in 52..60)
        assertEquals(size, EmojiCatalog.allEmojis.size)
    }

    @Test
    fun `all emojis and ids are unique and non-blank`() {
        val items = EmojiCatalog.items
        assertTrue(items.all { it.emoji.isNotBlank() })
        assertTrue(items.all { it.id.isNotBlank() })
        assertEquals(items.size, items.map { it.emoji }.toSet().size)
        assertEquals(items.size, items.map { it.id }.toSet().size)
    }

    @Test
    fun `every category is populated`() {
        EmojiCategory.entries.forEach { category ->
            val count = EmojiCatalog.byCategory(category).size
            assertTrue("Expected category $category to be non-empty", count > 0)
        }
    }

    @Test
    fun `gift emoji is excluded from catalog`() {
        assertFalse(MemoryGameState.GIFT_EMOJI in EmojiCatalog.allEmojis)
    }

    @Test
    fun `byId returns matching item`() {
        val item = EmojiCatalog.byId("dog")
        assertNotNull(item)
        assertEquals("🐶", item?.emoji)
        assertEquals(EmojiCategory.ANIMALS, item?.category)
    }
}
