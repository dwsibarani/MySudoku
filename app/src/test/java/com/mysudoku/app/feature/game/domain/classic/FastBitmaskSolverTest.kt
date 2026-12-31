package com.mysudoku.app.feature.game.domain.classic

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FastBitmaskSolverTest {

    private val solver = FastBitmaskSolver()

    @Test
    fun solveFindsExpectedUniqueSolutionAndPreservesClues() {
        val puzzle = SudokuGrid9x9.fromString(UNIQUE_PUZZLE)
        val expected = SudokuGrid9x9.fromString(UNIQUE_SOLUTION)

        val solved = solver.solve(puzzle)
        assertNotNull(solved)
        assertTrue(solved!!.isSolved)
        assertEquals(expected, solved)

        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (puzzle[index] != 0) {
                assertEquals(puzzle[index], solved[index])
            }
        }
    }

    @Test
    fun solveReturnsSameGridWhenAlreadySolved() {
        val solved = SudokuGrid9x9.fromString(UNIQUE_SOLUTION)
        assertEquals(solved, solver.solve(solved))
        assertEquals(1, solver.countSolutions(solved, limit = 2))
        assertTrue(solver.hasUniqueSolution(solved))
    }

    @Test
    fun solveAndCountReturnFailureOnConflictingGrid() {
        val conflicting = SudokuGrid9x9.fromString(UNIQUE_PUZZLE).withValue(0, 2, 5)
        assertTrue(conflicting.hasConflicts)

        assertNull(solver.solve(conflicting))
        assertEquals(0, solver.countSolutions(conflicting, limit = 2))
        assertFalse(solver.hasUniqueSolution(conflicting))
    }

    @Test
    fun solveAndCountDetectConflictFreeUnsolvableBoard() {
        // Row 0 has 1..8 in cols 0..7; cell (1, 8) has 9 -> no direct conflict, but (0, 8) has 0 candidates.
        val unsolvable = SudokuGrid9x9.fromString(
            "123456780" +
                "000000009" +
                "000000000" +
                "000000000" +
                "000000000" +
                "000000000" +
                "000000000" +
                "000000000" +
                "000000000",
        )
        assertFalse(unsolvable.hasConflicts)

        assertNull(solver.solve(unsolvable))
        assertEquals(0, solver.countSolutions(unsolvable, limit = 2))
        assertFalse(solver.hasUniqueSolution(unsolvable))
    }

    @Test
    fun countSolutionsAndHasUniqueSolutionHandleUniqueAndMultiSolutionBoards() {
        val unique = SudokuGrid9x9.fromString(UNIQUE_PUZZLE)
        assertEquals(1, solver.countSolutions(unique, limit = 2))
        assertTrue(solver.hasUniqueSolution(unique))

        val multiSolution = SudokuGrid9x9.fromString("123456789" + "0".repeat(72))
        assertEquals(2, solver.countSolutions(multiSolution, limit = 2))
        assertEquals(5, solver.countSolutions(multiSolution, limit = 5))
        assertFalse(solver.hasUniqueSolution(multiSolution))
    }

    @Test
    fun intArrayOverloadsMatchGridOverloadsWithoutMutatingInput() {
        val puzzle = SudokuGrid9x9.fromString(UNIQUE_PUZZLE)
        val cells = puzzle.toIntArrayCopy()
        val snapshot = cells.copyOf()

        assertEquals(1, solver.countSolutions(cells, limit = 2))
        assertTrue(solver.hasUniqueSolution(cells))
        assertArrayEquals(snapshot, cells)

        val multiCells = SudokuGrid9x9.fromString("530070000" + "0".repeat(72)).toIntArrayCopy()
        val multiSnapshot = multiCells.copyOf()
        assertEquals(2, solver.countSolutions(multiCells, limit = 2))
        assertFalse(solver.hasUniqueSolution(multiCells))
        assertArrayEquals(multiSnapshot, multiCells)
    }

    @Test
    fun invalidParametersThrowIllegalArgumentException() {
        val puzzle = SudokuGrid9x9.fromString(UNIQUE_PUZZLE)

        assertThrows(IllegalArgumentException::class.java) {
            solver.countSolutions(puzzle, limit = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            solver.countSolutions(IntArray(80), limit = 2)
        }
        assertThrows(IllegalArgumentException::class.java) {
            solver.countSolutions(IntArray(81), limit = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            solver.hasUniqueSolution(IntArray(10))
        }
    }

    @Test
    fun generateSolvedGridIsValidAndDeterministicBySeed() {
        val gridA1 = solver.generateSolvedGrid(Random(12345L))
        val gridA2 = solver.generateSolvedGrid(Random(12345L))
        val gridB = solver.generateSolvedGrid(Random(67890L))

        assertTrue(gridA1.isSolved)
        assertTrue(gridB.isSolved)
        assertEquals(gridA1, gridA2)
        assertNotEquals(gridA1, gridB)
    }

    @Test
    fun solveRandomizedIsValidAndDeterministicBySeed() {
        val multiSolution = SudokuGrid9x9.fromString("530070000" + "0".repeat(72))

        val solvedA1 = solver.solveRandomized(multiSolution, Random(2026L))
        val solvedA2 = solver.solveRandomized(multiSolution, Random(2026L))
        val solvedB = solver.solveRandomized(multiSolution, Random(9999L))

        assertNotNull(solvedA1)
        assertNotNull(solvedB)
        assertTrue(solvedA1!!.isSolved)
        assertTrue(solvedB!!.isSolved)
        assertEquals(solvedA1, solvedA2)
        assertNotEquals(solvedA1, solvedB)

        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (multiSolution[index] != 0) {
                assertEquals(multiSolution[index], solvedA1[index])
                assertEquals(multiSolution[index], solvedB[index])
            }
        }
    }

    private companion object {
        const val UNIQUE_PUZZLE =
            "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
        const val UNIQUE_SOLUTION =
            "534678912672195348198342567859761423426853791713924856961537284287419635345286179"
    }
}
