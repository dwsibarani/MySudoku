package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.model.Difficulty
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicPuzzleGeneratorTest {

    private val fastSolver = FastBitmaskSolver()
    private val humanSolver = ClassicHumanSolver(fastSolver)
    private val generator = ClassicPuzzleGenerator(fastSolver, humanSolver)

    @Test
    fun generateProducesValidUniqueAndConsistentlyGradedPuzzlesAcrossAllSixDifficulties() {
        for (difficulty in Difficulty.entries) {
            val defaultBudget = generator.defaultBudgetFor(difficulty)
            val deterministicBudget = GenerationBudget(
                maxBoardAttempts = defaultBudget.maxBoardAttempts,
                maxTimeMillis = Long.MAX_VALUE,
            )
            val result = generator.generate(
                difficulty = difficulty,
                random = Random(1000L + difficulty.ordinal),
                budget = deterministicBudget,
            )

            assertEquals(difficulty, result.requestedDifficulty)
            assertFalse("Generated $difficulty puzzle must have no conflicts", result.puzzle.hasConflicts)
            assertTrue("Generated $difficulty solution must be solved", result.solution.isSolved)
            assertEquals(result.puzzle.filledCount, result.clueCount)

            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val clue = result.puzzle[index]
                if (clue != 0) {
                    assertEquals(
                        "Clue at index $index must match solution for $difficulty",
                        result.solution[index],
                        clue,
                    )
                }
            }

            assertTrue(
                "Generated $difficulty puzzle must have a unique solution",
                fastSolver.hasUniqueSolution(result.puzzle),
            )

            val regraded = humanSolver.solveAndGrade(result.puzzle)
            assertTrue("Human solver must solve generated $difficulty puzzle", regraded.solved)
            assertEquals(result.solution, regraded.solvedGrid)
            assertEquals(result.actualDifficulty, regraded.estimatedDifficulty)

            when (difficulty) {
                Difficulty.BEGINNER -> {
                    assertTrue("BEGINNER should be exact match", result.isExactDifficultyMatch)
                    assertTrue("BEGINNER should keep at least 38 clues", result.clueCount >= 38)
                }

                Difficulty.EASY,
                Difficulty.MEDIUM,
                Difficulty.HARD -> {
                    assertTrue("$difficulty should be exact match", result.isExactDifficultyMatch)
                }

                Difficulty.EXPERT,
                Difficulty.EXTREME -> {
                    assertTrue(
                        "$difficulty should reach at least HARD difficulty, was ${result.actualDifficulty}",
                        result.actualDifficulty.ordinal >= Difficulty.HARD.ordinal,
                    )
                }
            }
        }
    }

    @Test
    fun generateIsDeterministicForSameSeedWhenWallClockBudgetIsDisabled() {
        val budget = GenerationBudget(maxBoardAttempts = 30, maxTimeMillis = Long.MAX_VALUE)

        val first = generator.generate(
            difficulty = Difficulty.MEDIUM,
            random = Random(2026L),
            budget = budget,
        )
        val second = generator.generate(
            difficulty = Difficulty.MEDIUM,
            random = Random(2026L),
            budget = budget,
        )

        assertEquals(first.puzzle, second.puzzle)
        assertEquals(first.solution, second.solution)
        assertEquals(first.actualDifficulty, second.actualDifficulty)
        assertEquals(first.score, second.score)
        assertEquals(first.clueCount, second.clueCount)
        assertEquals(first.maxTechnique, second.maxTechnique)
    }

    @Test
    fun generateHandlesTightBudgetWithoutHangingAndValidatesBudgetParameters() {
        val result = generator.generate(
            difficulty = Difficulty.EXTREME,
            random = Random(99L),
            budget = GenerationBudget(maxBoardAttempts = 1, maxTimeMillis = 1L),
        )

        assertEquals(Difficulty.EXTREME, result.requestedDifficulty)
        assertFalse(result.puzzle.hasConflicts)
        assertTrue(result.solution.isSolved)
        assertTrue(fastSolver.hasUniqueSolution(result.puzzle))

        assertThrows(IllegalArgumentException::class.java) {
            GenerationBudget(maxBoardAttempts = 0, maxTimeMillis = 100L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GenerationBudget(maxBoardAttempts = -5, maxTimeMillis = 100L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GenerationBudget(maxBoardAttempts = 1, maxTimeMillis = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GenerationBudget(maxBoardAttempts = 1, maxTimeMillis = -10L)
        }
    }
}
