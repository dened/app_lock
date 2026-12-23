package com.applock.pixel.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeTypeTest {

    @Test
    fun `registry contains metadata for every ChallengeType`() {
        assertEquals(ChallengeType.entries.size, ChallengeRegistry.all.size)
        ChallengeType.entries.forEach { type ->
            val meta = ChallengeRegistry.metadata(type)
            assertEquals(type, meta.type)
            assertTrue(meta.displayName.isNotBlank())
            assertTrue(meta.defaultStars in 1..10)
        }
    }

    @Test
    fun `MATH, MEMORY, WHAT_CHANGED and MUSICAL_ANIMALS are playable in Stage 2`() {
        assertEquals(
            setOf(
                ChallengeType.MATH,
                ChallengeType.MEMORY,
                ChallengeType.WHAT_CHANGED,
                ChallengeType.MUSICAL_ANIMALS
            ),
            ChallengeRegistry.playable.toSet()
        )
        assertTrue(ChallengeType.MATH.isPlayable)
        assertTrue(ChallengeType.MEMORY.isPlayable)
        assertTrue(ChallengeType.WHAT_CHANGED.isPlayable)
        assertTrue(ChallengeType.MUSICAL_ANIMALS.isPlayable)
        assertFalse(ChallengeType.WHAT_SOUNDED.isPlayable)
    }

    @Test
    fun `audio requirement flags match game types`() {
        assertFalse(ChallengeType.MATH.requiresAudio)
        assertFalse(ChallengeType.MEMORY.requiresAudio)
        assertFalse(ChallengeType.WHAT_CHANGED.requiresAudio)
        assertTrue(ChallengeType.MUSICAL_ANIMALS.requiresAudio)
        assertTrue(ChallengeType.WHAT_SOUNDED.requiresAudio)
    }
}
