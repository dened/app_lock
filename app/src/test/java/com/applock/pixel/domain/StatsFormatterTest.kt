package com.applock.pixel.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsFormatterTest {

    @Test
    fun formatDuration_formatsSecondsMinutesAndHours() {
        assertEquals("0 сек", StatsFormatter.formatDuration(0L))
        assertEquals("0 сек", StatsFormatter.formatDuration(-500L))
        assertEquals("42 сек", StatsFormatter.formatDuration(42_500L))
        assertEquals("1 мин 5 сек", StatsFormatter.formatDuration(65_000L))
        assertEquals("1 ч 2 мин", StatsFormatter.formatDuration(3_725_000L))
    }

    @Test
    fun formatMathFact_formatsAllTypes() {
        val addition = StatsFormatter.formatMathFact("ADDITION:2+5")
        assertEquals("2 + 5 = ?", addition.expression)
        assertEquals("Сложение", addition.typeLabel)
        assertEquals(MathProblemType.ADDITION, addition.type)

        val doubling = StatsFormatter.formatMathFact("DOUBLING:4+4")
        assertEquals("4 + 4 = ?", doubling.expression)
        assertEquals("Удвоение", doubling.typeLabel)
        assertEquals(MathProblemType.DOUBLING, doubling.type)

        val missing = StatsFormatter.formatMathFact("MISSING_ADDEND:3+5")
        assertEquals("3 + 5 = 8", missing.expression)
        assertEquals("Проп. слагаемое", missing.typeLabel)
        assertEquals(MathProblemType.MISSING_ADDEND, missing.type)
    }
}
