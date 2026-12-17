package com.applock.pixel.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathProblemGeneratorTest {

    @Test
    fun `default settings generate addends between 1 and 7 with 4 unique options`() {
        val random = Random(42)
        repeat(50) {
            val problem = MathProblemGenerator.generate(
                maxAddend = 7,
                addendCount = 2,
                random = random
            )
            assertEquals(2, problem.addends.size)
            assertTrue(problem.addends.all { it in 1..7 })
            assertEquals(problem.addends.sum(), problem.correctAnswer)
            assertEquals(4, problem.options.size)
            assertEquals(4, problem.options.toSet().size)
            assertTrue(problem.correctAnswer in problem.options)
        }
    }

    @Test
    fun `custom addend count and max addend are respected`() {
        val random = Random(123)
        repeat(50) {
            val problem = MathProblemGenerator.generate(
                maxAddend = 15,
                addendCount = 3,
                random = random
            )
            assertEquals(3, problem.addends.size)
            assertTrue(problem.addends.all { it in 1..15 })
            assertEquals(problem.addends.sum(), problem.correctAnswer)
            assertEquals(4, problem.options.toSet().size)
            assertTrue(problem.correctAnswer in problem.options)
        }
    }
}
