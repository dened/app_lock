package com.applock.pixel.domain

import com.applock.pixel.data.MusicalAnimalsSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MusicalAnimalsEngineTest {

    @Test
    fun `createNewGame supports all setting ranges`() {
        val random = Random(42)
        for (seqLen in MusicalAnimalsSettings.MIN_SEQUENCE_LENGTH..MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH) {
            for (animalCount in MusicalAnimalsSettings.MIN_ANIMAL_COUNT..MusicalAnimalsSettings.MAX_ANIMAL_COUNT) {
                for (stars in MusicalAnimalsSettings.MIN_REQUIRED_STARS..MusicalAnimalsSettings.MAX_REQUIRED_STARS) {
                    val settings = MusicalAnimalsSettings(
                        sequenceLength = seqLen,
                        animalCount = animalCount,
                        requiredStars = stars,
                        highlightOnShow = stars % 2 == 0
                    )
                    val state = MusicalAnimalsEngine.createNewGame(settings, random = random)

                    assertEquals(seqLen, state.sequenceLength)
                    assertEquals(seqLen, state.currentSequence.size)
                    assertEquals(animalCount, state.animalCount)
                    assertEquals(animalCount, state.boardAnimalIds.size)
                    assertEquals(animalCount, state.boardAnimalIds.toSet().size)
                    assertEquals(stars, state.requiredStars)
                    assertEquals(0, state.earnedStars)
                    assertEquals(MusicalAnimalsPhase.SHOWING, state.phase)
                    assertTrue(state.currentSequence.all { it in state.boardAnimalIds })
                    assertTrue(MusicalAnimalsEngine.matchesSettings(state, settings))
                }
            }
        }
    }

    @Test
    fun `settings sanitization clamps out of range values`() {
        val raw = MusicalAnimalsSettings(
            sequenceLength = 99,
            animalCount = 1,
            requiredStars = 0,
            guessThresholdMs = -10L
        )
        val safe = raw.sanitized()
        assertEquals(MusicalAnimalsSettings.MAX_SEQUENCE_LENGTH, safe.sequenceLength)
        assertEquals(MusicalAnimalsSettings.MIN_ANIMAL_COUNT, safe.animalCount)
        assertEquals(MusicalAnimalsSettings.MIN_REQUIRED_STARS, safe.requiredStars)
        assertEquals(0L, safe.guessThresholdMs)
    }

    @Test
    fun `sequence never has more than 2 identical animals in a row`() {
        val random = Random(1234)
        val board = listOf("dog", "cat", "cow")
        for (length in 2..6) {
            repeat(300) {
                val seq = MusicalAnimalsEngine.generateSequence(
                    boardAnimalIds = board,
                    length = length,
                    random = random
                )
                assertEquals(length, seq.size)
                for (i in 2 until seq.size) {
                    val threeInRow = seq[i] == seq[i - 1] && seq[i - 1] == seq[i - 2]
                    assertFalse("Found 3 identical animals in a row: $seq", threeInRow)
                }
            }
        }
    }

    @Test
    fun `consecutive sequences are never identical`() {
        val random = Random(777)
        val board = listOf("dog", "cat", "cow")
        var previous: List<String>? = null
        repeat(400) {
            val seq = MusicalAnimalsEngine.generateSequence(
                boardAnimalIds = board,
                length = 2,
                previousSequence = previous,
                random = random
            )
            assertNotEquals("Consecutive sequences must differ", previous, seq)
            previous = seq
        }
    }

    @Test
    fun `taps during SHOWING phase are ignored`() {
        val state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 2, animalCount = 4, requiredStars = 3),
            random = Random(1)
        )
        assertEquals(MusicalAnimalsPhase.SHOWING, state.phase)

        val result = MusicalAnimalsEngine.onAnimalTapped(state, state.currentSequence.first())
        assertTrue(result.isIgnored)
        assertEquals(state, result.state)
    }

    @Test
    fun `correct full sequence awards star and advances to CORRECT then next sequence`() {
        val random = Random(5)
        var state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 3, animalCount = 4, requiredStars = 2),
            random = random
        )
        val initialBoard = state.boardAnimalIds
        val firstSeq = state.currentSequence

        state = MusicalAnimalsEngine.onShowFinished(state)
        assertEquals(MusicalAnimalsPhase.INPUT, state.phase)

        // First tap
        val r1 = MusicalAnimalsEngine.onAnimalTapped(state, firstSeq[0])
        assertTrue(r1.isCorrectStep)
        assertFalse(r1.sequenceCompleted)
        assertEquals(MusicalAnimalsPhase.INPUT, r1.state.phase)
        state = r1.state

        // Second tap
        val r2 = MusicalAnimalsEngine.onAnimalTapped(state, firstSeq[1])
        assertTrue(r2.isCorrectStep)
        assertFalse(r2.sequenceCompleted)
        state = r2.state

        // Third tap completes sequence -> +1 star, CORRECT
        val r3 = MusicalAnimalsEngine.onAnimalTapped(state, firstSeq[2])
        assertTrue(r3.isCorrectStep)
        assertTrue(r3.sequenceCompleted)
        assertTrue(r3.taskFinished)
        assertTrue(r3.taskSucceeded)
        assertEquals(1, r3.state.earnedStars)
        assertEquals(MusicalAnimalsPhase.CORRECT, r3.state.phase)
        assertFalse(r3.state.isCompleted)

        // Advance to next sequence -> board stays fixed, sequence differs
        val next = MusicalAnimalsEngine.onAdvanceToNextSequence(r3.state, random = random)
        assertEquals(MusicalAnimalsPhase.SHOWING, next.phase)
        assertEquals(initialBoard, next.boardAnimalIds)
        assertNotEquals(firstSeq, next.currentSequence)
        assertEquals(firstSeq, next.previousSequence)
        assertEquals(0, next.errorsOnCurrentSequence)
        assertEquals(0, next.replayCountOnCurrentSequence)
        assertEquals(emptyList<String>(), next.enteredSequence)
        assertEquals(1, next.earnedStars)
    }

    @Test
    fun `completing final star enters CELEBRATION phase`() {
        var state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 2, animalCount = 4, requiredStars = 1),
            random = Random(9)
        )
        state = MusicalAnimalsEngine.onShowFinished(state)
        state = MusicalAnimalsEngine.onAnimalTapped(state, state.currentSequence[0]).state
        val result = MusicalAnimalsEngine.onAnimalTapped(state, state.currentSequence[1])

        assertTrue(result.sequenceCompleted)
        assertTrue(result.state.isCompleted)
        assertEquals(1, result.state.earnedStars)
        assertEquals(MusicalAnimalsPhase.CELEBRATION, result.state.phase)
    }

    @Test
    fun `first mistake triggers RETRY_SHOW with same sequence and keeps stars`() {
        var state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 3, animalCount = 4, requiredStars = 3),
            random = Random(11)
        ).copy(earnedStars = 1)
        val seq = state.currentSequence
        val wrongAnimal = state.boardAnimalIds.first { it != seq[1] }

        state = MusicalAnimalsEngine.onShowFinished(state)
        state = MusicalAnimalsEngine.onAnimalTapped(state, seq[0]).state

        // Wrong tap on 2nd element
        val err1 = MusicalAnimalsEngine.onAnimalTapped(state, wrongAnimal)
        assertTrue(err1.mistakeMade)
        assertFalse(err1.taskFinished)
        assertEquals(MusicalAnimalsPhase.RETRY_SHOW, err1.state.phase)
        assertEquals(1, err1.state.errorsOnCurrentSequence)
        assertEquals(emptyList<String>(), err1.state.enteredSequence)
        assertEquals(seq, err1.state.currentSequence)
        assertEquals(1, err1.state.earnedStars) // stars never deducted
        assertEquals(seq[1], err1.expectedAnimalId)
        assertEquals(wrongAnimal, err1.selectedAnimalId)

        // Transition back to SHOWING with same sequence
        val retryShowing = MusicalAnimalsEngine.onRetryShowReady(err1.state)
        assertEquals(MusicalAnimalsPhase.SHOWING, retryShowing.phase)
        assertEquals(seq, retryShowing.currentSequence)
    }

    @Test
    fun `second mistake triggers WRONG_NEW then gives new sequence and keeps stars`() {
        val random = Random(22)
        var state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 2, animalCount = 4, requiredStars = 3),
            random = random
        ).copy(earnedStars = 2)
        val initialBoard = state.boardAnimalIds
        val seq = state.currentSequence
        val wrongAnimal = state.boardAnimalIds.first { it != seq[0] }

        // 1st mistake
        state = MusicalAnimalsEngine.onShowFinished(state)
        state = MusicalAnimalsEngine.onAnimalTapped(state, wrongAnimal).state
        assertEquals(MusicalAnimalsPhase.RETRY_SHOW, state.phase)
        state = MusicalAnimalsEngine.onRetryShowReady(state)
        state = MusicalAnimalsEngine.onShowFinished(state)

        // 2nd mistake
        val err2 = MusicalAnimalsEngine.onAnimalTapped(state, wrongAnimal)
        assertTrue(err2.mistakeMade)
        assertTrue(err2.taskFinished)
        assertFalse(err2.taskSucceeded)
        assertEquals(MusicalAnimalsPhase.WRONG_NEW, err2.state.phase)
        assertEquals(2, err2.state.errorsOnCurrentSequence)
        assertEquals(2, err2.state.earnedStars) // stars never deducted

        // Advances to new sequence on the same board
        val next = MusicalAnimalsEngine.onAdvanceToNextSequence(err2.state, random = random)
        assertEquals(MusicalAnimalsPhase.SHOWING, next.phase)
        assertEquals(initialBoard, next.boardAnimalIds)
        assertNotEquals(seq, next.currentSequence)
        assertEquals(2, next.earnedStars)
        assertEquals(0, next.errorsOnCurrentSequence)
    }

    @Test
    fun `replay resets entered input, returns to SHOWING and increments replayCount`() {
        var state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 3, animalCount = 4, requiredStars = 3),
            random = Random(33)
        )
        state = MusicalAnimalsEngine.onShowFinished(state)
        state = MusicalAnimalsEngine.onAnimalTapped(state, state.currentSequence[0]).state
        assertEquals(1, state.enteredSequence.size)

        val replayed = MusicalAnimalsEngine.onReplayRequested(state)
        assertEquals(MusicalAnimalsPhase.SHOWING, replayed.phase)
        assertEquals(emptyList<String>(), replayed.enteredSequence)
        assertEquals(1, replayed.replayCountOnCurrentSequence)
        assertEquals(state.currentSequence, replayed.currentSequence)
    }

    @Test
    fun `replay during SHOWING phase is ignored`() {
        val state = MusicalAnimalsEngine.createNewGame(
            MusicalAnimalsSettings(sequenceLength = 2, animalCount = 4, requiredStars = 3),
            random = Random(44)
        )
        assertEquals(MusicalAnimalsPhase.SHOWING, state.phase)
        val result = MusicalAnimalsEngine.onReplayRequested(state)
        assertEquals(state, result)
        assertEquals(0, result.replayCountOnCurrentSequence)
    }

    @Test
    fun `state serialization roundtrip preserves all fields`() {
        val state = MusicalAnimalsGameState(
            sequenceLength = 4,
            animalCount = 5,
            requiredStars = 6,
            highlightOnShow = false,
            boardAnimalIds = listOf("dog", "cat", "cow", "frog", "sheep"),
            currentSequence = listOf("dog", "frog", "frog", "cat"),
            previousSequence = listOf("cat", "cow", "dog", "sheep"),
            enteredSequence = listOf("dog", "frog"),
            earnedStars = 3,
            errorsOnCurrentSequence = 1,
            replayCountOnCurrentSequence = 2,
            phase = MusicalAnimalsPhase.INPUT
        )

        val encoded = MusicalAnimalsEngine.encodeState(state)
        val decoded = MusicalAnimalsEngine.decodeState(encoded)
        assertNotNull(decoded)
        assertEquals(state, decoded)
        assertNull(MusicalAnimalsEngine.decodeState(null))
        assertNull(MusicalAnimalsEngine.decodeState("not-json"))
    }
}
