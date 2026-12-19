package com.applock.pixel.data

import com.applock.pixel.domain.MathProblemType
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class MathChallengeSettingsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `sanitized clamps scalar bounds to valid ranges`() {
        val tooLow = MathChallengeSettings(
            requiredCount = 0,
            enabledTypes = emptySet(),
            additionAddendCount = 1,
            doublingMaxNumber = 0,
            doublingAddendCount = -5,
            missingAddendCount = 1
        ).sanitized()

        assertEquals(MathChallengeSettings.MIN_REQUIRED, tooLow.requiredCount)
        assertEquals(setOf(MathProblemType.ADDITION), tooLow.enabledTypes)
        assertEquals(MathChallengeSettings.MIN_ADDENDS, tooLow.additionAddendCount)
        assertEquals(MathChallengeSettings.MIN_DOUBLING_MAX, tooLow.doublingMaxNumber)
        assertEquals(MathChallengeSettings.MIN_ADDENDS, tooLow.doublingAddendCount)
        assertEquals(MathChallengeSettings.MIN_ADDENDS, tooLow.missingAddendCount)

        val tooHigh = MathChallengeSettings(
            requiredCount = 99,
            additionAddendCount = 10,
            doublingMaxNumber = 100,
            doublingAddendCount = 8,
            missingAddendCount = 7
        ).sanitized()

        assertEquals(MathChallengeSettings.MAX_REQUIRED, tooHigh.requiredCount)
        assertEquals(MathChallengeSettings.MAX_ADDENDS, tooHigh.additionAddendCount)
        assertEquals(MathChallengeSettings.MAX_DOUBLING_MAX, tooHigh.doublingMaxNumber)
        assertEquals(MathChallengeSettings.MAX_ADDENDS, tooHigh.doublingAddendCount)
        assertEquals(MathChallengeSettings.MAX_ADDENDS, tooHigh.missingAddendCount)
    }

    @Test
    fun `sanitized filters slot values to 1 to 20 and falls back when empty`() {
        val raw = MathChallengeSettings(
            additionAddendOptions = listOf(
                emptySet(),
                setOf(0, -3, 21, 50),
                setOf(0, 1, 5, 20, 21)
            ),
            missingAddendOptions = listOf(
                setOf(-1, 25),
                emptySet()
            )
        ).sanitized()

        assertEquals(MathChallengeSettings.MAX_ADDENDS, raw.additionAddendOptions.size)
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.additionAddendOptions[0])
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.additionAddendOptions[1])
        assertEquals(setOf(1, 5, 20), raw.additionAddendOptions[2])
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.additionAddendOptions[3])
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.additionAddendOptions[4])

        assertEquals(MathChallengeSettings.MAX_ADDENDS, raw.missingAddendOptions.size)
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.missingAddendOptions[0])
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.missingAddendOptions[1])
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, raw.missingAddendOptions[2])
    }

    @Test
    fun `sanitized clamps missingAddendPositions and falls back when all out of range`() {
        val partiallyOutOfRange = MathChallengeSettings(
            missingAddendCount = 3,
            missingAddendPositions = setOf(-1, 0, 2, 3, 4)
        ).sanitized()
        assertEquals(setOf(0, 2), partiallyOutOfRange.missingAddendPositions)

        val allOutOfRange = MathChallengeSettings(
            missingAddendCount = 2,
            missingAddendPositions = setOf(2, 3, 4)
        ).sanitized()
        assertEquals(setOf(0, 1), allOutOfRange.missingAddendPositions)

        val emptyPositions = MathChallengeSettings(
            missingAddendCount = 4,
            missingAddendPositions = emptySet()
        ).sanitized()
        assertEquals(setOf(0, 1, 2, 3), emptyPositions.missingAddendPositions)
    }

    @Test
    fun `withAdditionSlot and withMissingSlot ignore empty sets and out-of-range indices`() {
        val base = MathChallengeSettings()

        assertEquals(base, base.withAdditionSlot(-1, setOf(1, 2)))
        assertEquals(base, base.withAdditionSlot(MathChallengeSettings.MAX_ADDENDS, setOf(1, 2)))
        assertEquals(base, base.withAdditionSlot(0, emptySet()))

        assertEquals(base, base.withMissingSlot(-1, setOf(1, 2)))
        assertEquals(base, base.withMissingSlot(MathChallengeSettings.MAX_ADDENDS, setOf(1, 2)))
        assertEquals(base, base.withMissingSlot(1, emptySet()))

        val updatedAddition = base.withAdditionSlot(2, setOf(0, 3, 8, 25))
        assertEquals(setOf(3, 8), updatedAddition.additionOptionsForSlot(2))

        val updatedAdditionAllInvalid = base.withAdditionSlot(0, setOf(0, 99))
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, updatedAdditionAllInvalid.additionOptionsForSlot(0))

        val updatedMissing = base.withMissingSlot(4, setOf(1, 10, 20, 21))
        assertEquals(setOf(1, 10, 20), updatedMissing.missingOptionsForSlot(4))
    }

    @Test
    fun `withAdditionSlot and withMissingSlot pad short option lists`() {
        val short = MathChallengeSettings(
            additionAddendOptions = listOf(setOf(2)),
            missingAddendOptions = listOf(setOf(3))
        )
        val updatedAdd = short.withAdditionSlot(3, setOf(5, 6))
        assertEquals(MathChallengeSettings.MAX_ADDENDS, updatedAdd.additionAddendOptions.size)
        assertEquals(setOf(5, 6), updatedAdd.additionOptionsForSlot(3))
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, updatedAdd.additionOptionsForSlot(1))

        val updatedMiss = short.withMissingSlot(2, setOf(4))
        assertEquals(MathChallengeSettings.MAX_ADDENDS, updatedMiss.missingAddendOptions.size)
        assertEquals(setOf(4), updatedMiss.missingOptionsForSlot(2))
        assertEquals(MathChallengeSettings.DEFAULT_ADDEND_RANGE, updatedMiss.missingOptionsForSlot(1))
    }

    @Test
    fun `fromLegacy migrates valid and out-of-range values cleanly`() {
        val normal = MathChallengeSettings.fromLegacy(
            maxAddend = 9,
            addendCount = 3,
            requiredCount = 4,
            enabledTypes = setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING)
        )
        assertEquals(4, normal.requiredCount)
        assertEquals(setOf(MathProblemType.ADDITION, MathProblemType.DOUBLING), normal.enabledTypes)
        assertEquals(3, normal.additionAddendCount)
        assertEquals(3, normal.doublingAddendCount)
        assertEquals(3, normal.missingAddendCount)
        assertEquals(9, normal.doublingMaxNumber)
        assertEquals((1..9).toSet(), normal.additionOptionsForSlot(0))
        assertEquals((1..9).toSet(), normal.missingOptionsForSlot(2))
        assertEquals(setOf(0, 1, 2), normal.missingAddendPositions)

        val largeMax = MathChallengeSettings.fromLegacy(
            maxAddend = 35,
            addendCount = 9,
            requiredCount = 0,
            enabledTypes = emptySet()
        )
        assertEquals(MathChallengeSettings.MIN_REQUIRED, largeMax.requiredCount)
        assertEquals(setOf(MathProblemType.ADDITION), largeMax.enabledTypes)
        assertEquals(35, largeMax.doublingMaxNumber)
        assertEquals((1..20).toSet(), largeMax.additionOptionsForSlot(0))
        assertEquals(MathChallengeSettings.MAX_ADDENDS, largeMax.additionAddendCount)
        assertEquals(setOf(0, 1, 2, 3, 4), largeMax.missingAddendPositions)
    }

    @Test
    fun `roundtrips MathChallengeSettings through JSON`() {
        val original = MathChallengeSettings(
            requiredCount = 4,
            enabledTypes = setOf(MathProblemType.ADDITION, MathProblemType.MISSING_ADDEND),
            additionAddendCount = 3,
            additionAddendOptions = listOf(
                setOf(1, 2),
                setOf(3, 4, 5),
                setOf(6, 10, 20),
                setOf(1..7).flatten().toSet(),
                setOf(1..7).flatten().toSet()
            ),
            doublingMaxNumber = 18,
            doublingAddendCount = 4,
            missingAddendCount = 3,
            missingAddendOptions = listOf(
                setOf(1),
                setOf(2, 5),
                setOf(3, 4),
                setOf(1..7).flatten().toSet(),
                setOf(1..7).flatten().toSet()
            ),
            missingAddendPositions = setOf(0, 2)
        )

        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<MathChallengeSettings>(encoded)
        assertEquals(original, decoded)
    }
}
