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
    fun `only MATH and MEMORY are playable in Stage 0`() {
        assertEquals(
            setOf(ChallengeType.MATH, ChallengeType.MEMORY),
            ChallengeRegistry.playable.toSet()
        )
        assertTrue(ChallengeType.MATH.isPlayable)
        assertTrue(ChallengeType.MEMORY.isPlayable)
        assertFalse(ChallengeType.WHAT_CHANGED.isPlayable)
        assertFalse(ChallengeType.MUSICAL_ANIMALS.isPlayable)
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
