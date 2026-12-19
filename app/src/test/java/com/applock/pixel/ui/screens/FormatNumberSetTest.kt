package com.applock.pixel.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatNumberSetTest {

    @Test
    fun `empty set returns em dash`() {
        assertEquals("—", formatNumberSet(emptySet()))
    }

    @Test
    fun `single number returns that number`() {
        assertEquals("1", formatNumberSet(setOf(1)))
        assertEquals("12", formatNumberSet(setOf(12)))
    }

    @Test
    fun `contiguous range formats with en dash`() {
        assertEquals("1–7", formatNumberSet((1..7).toSet()))
        assertEquals("3–5", formatNumberSet(setOf(5, 3, 4)))
        assertEquals("1–2", formatNumberSet(setOf(2, 1)))
    }

    @Test
    fun `disjoint numbers and ranges format separated by comma`() {
        assertEquals("1, 3, 5", formatNumberSet(setOf(5, 1, 3)))
        assertEquals("1–3, 5, 7–9", formatNumberSet(setOf(1, 2, 3, 5, 7, 8, 9)))
        assertEquals("1, 3–4, 10, 19–20", formatNumberSet(setOf(20, 19, 10, 4, 3, 1)))
    }
}
