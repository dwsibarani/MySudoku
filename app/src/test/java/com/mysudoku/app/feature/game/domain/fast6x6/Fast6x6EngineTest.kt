package com.mysudoku.app.feature.game.domain.fast6x6

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Fast6x6EngineTest {

    private val solver = Fast6x6BitmaskSolver()
    private val generator = Fast6x6PuzzleGenerator(solver)
    private val hintEngine = Fast6x6SmartHintEngine(solver)

    private val validSolvedString =
        "123456" +
            "456123" +
            "231564" +
            "564231" +
            "312645" +
            "645312"

    @Test
    fun geometry_boxMappingAnd2x3Boxes_areExact() {
        assertEquals(6, Fast6x6Geometry.GRID_SIZE)
        assertEquals(2, Fast6x6Geometry.BOX_ROWS)
        assertEquals(3, Fast6x6Geometry.BOX_COLS)
        assertEquals(36, Fast6x6Geometry.CELL_COUNT)

        val expectedBoxes = arrayOf(
            intArrayOf(0, 1, 2, 6, 7, 8),
            intArrayOf(3, 4, 5, 9, 10, 11),
            intArrayOf(12, 13, 14, 18, 19, 20),
            intArrayOf(15, 16, 17, 21, 22, 23),
            intArrayOf(24, 25, 26, 30, 31, 32),
            intArrayOf(27, 28, 29, 33, 34, 35),
        )

        for (box in 0 until Fast6x6Geometry.GRID_SIZE) {
            val cells = Fast6x6Geometry.boxCells[box]
            assertEquals(6, cells.size)
            assertEquals(6, cells.toSet().size)
            assertEquals(expectedBoxes[box].toList(), cells.toList())
            for (cell in cells) {
                assertEquals(box, Fast6x6Geometry.boxOf[cell])
                val coord = Fast6x6CellCoord.fromIndex(cell)
                assertEquals(box, coord.box)
            }
        }
    }

    @Test
    fun geometry_peersForAll36Cells_have12UniqueSymmetricPeers() {
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val peers = Fast6x6Geometry.peersOf[index]
            assertEquals("Cell $index should have 12 peers", 12, peers.size)
            assertEquals("Peers of cell $index should be unique", 12, peers.toSet().size)
            assertFalse("Cell $index must not be its own peer", index in peers)

            for (peer in peers) {
                assertTrue(
                    "Peer relation must be symmetric between $index and $peer",
                    index in Fast6x6Geometry.peersOf[peer],
                )
            }
        }
    }

    @Test
    fun grid_immutabilityAndStructuralEquality_workCorrectly() {
        val source = IntArray(Fast6x6Geometry.CELL_COUNT) { index ->
            validSolvedString[index] - '0'
        }
        val grid1 = SudokuGrid6x6.fromIntArray(source)
        val grid2 = SudokuGrid6x6.fromString(validSolvedString)

        assertEquals(grid1, grid2)
        assertEquals(grid1.hashCode(), grid2.hashCode())

        // Mutating original source array must not mutate grid1.
        source[0] = 0
        assertEquals(1, grid1[0])
        assertEquals(grid2, grid1)

        // Mutating copied array must not mutate grid1.
        val copy = grid1.toIntArrayCopy()
        copy[5] = 0
        assertEquals(6, grid1[5])

        val modified = grid1.withValue(0, 0)
        assertEquals(1, grid1[0])
        assertEquals(0, modified[0])
        assertNotEquals(grid1, modified)
    }

    @Test
    fun grid_serializationAndValidation_handlesValidAndInvalidInputs() {
        val dotFormatted = validSolvedString.replace('1', '.')
        val fromDots = SudokuGrid6x6.fromString(dotFormatted)
        assertEquals(validSolvedString.replace('1', '0'), fromDots.toSerializedString())
        assertEquals(30, fromDots.filledCount)
        assertEquals(6, fromDots.emptyCount)

        assertNull(SudokuGrid6x6.fromStringOrNull(null))
        assertNull(SudokuGrid6x6.fromStringOrNull(""))
        assertNull(SudokuGrid6x6.fromStringOrNull("123456"))
        assertNull(SudokuGrid6x6.fromStringOrNull(validSolvedString + "0"))
        assertNull(SudokuGrid6x6.fromStringOrNull(validSolvedString.replace('6', '7')))
        assertNull(SudokuGrid6x6.fromStringOrNull(validSolvedString.replace('2', 'A')))
    }

    @Test
    fun grid_conflictsCanPlaceAndValidCandidates_workAcrossRowColAnd2x3Box() {
        val solved = SudokuGrid6x6.fromString(validSolvedString)
        assertTrue(solved.isSolved)
        assertFalse(solved.hasConflicts)
        assertTrue(solved.findConflictingIndices().isEmpty())

        // Clear cell (0,0) -> only digit 1 is valid.
        val oneEmpty = solved.withValue(0, 0, 0)
        assertFalse(oneEmpty.isSolved)
        assertTrue(oneEmpty.canPlace(0, 1))
        assertFalse(oneEmpty.canPlace(0, 2))
        assertEquals(setOf(1), oneEmpty.validCandidates(0))

        // Row conflict: place 2 at (0,0) conflicting with (0,1) = 2.
        val rowConflict = oneEmpty.withValue(0, 0, 2)
        assertTrue(rowConflict.hasConflicts)
        assertTrue(Fast6x6Geometry.indexOf(0, 0) in rowConflict.findConflictingIndices())
        assertTrue(Fast6x6Geometry.indexOf(0, 1) in rowConflict.findConflictingIndices())

        // Column conflict: clear (0,0) and (2,0) then put 4 at (2,0) conflicting with (1,0) = 4.
        val colConflict = SudokuGrid6x6.EMPTY
            .withValue(1, 0, 4)
            .withValue(2, 0, 4)
        assertTrue(colConflict.hasConflicts)
        assertEquals(
            setOf(Fast6x6Geometry.indexOf(1, 0), Fast6x6Geometry.indexOf(2, 0)),
            colConflict.findConflictingIndices(),
        )

        // Box 2x3 conflict: (0,0) and (1,2) are both in Box 0.
        val boxConflict = SudokuGrid6x6.EMPTY
            .withValue(0, 0, 5)
            .withValue(1, 2, 5)
        assertTrue(boxConflict.hasConflicts)
        assertEquals(
            setOf(Fast6x6Geometry.indexOf(0, 0), Fast6x6Geometry.indexOf(1, 2)),
            boxConflict.findConflictingIndices(),
        )
    }

    @Test
    fun solver_generateSolvedGrid_isValidAndDeterministicForSameSeed() {
        val gridA = solver.generateSolvedGrid(Random(1234L))
        val gridB = solver.generateSolvedGrid(Random(1234L))
        val gridC = solver.generateSolvedGrid(Random(9876L))

        assertTrue(gridA.isSolved)
        assertEquals(gridA, gridB)
        assertTrue(gridC.isSolved)
        assertNotEquals(gridA, gridC)
    }

    @Test
    fun solver_solveAndCountSolutions_handleValidConflictingUnsolvableAndDoNotMutateInput() {
        val generated = generator.generate(Random(77L))
        val solved = solver.solve(generated.puzzle)
        assertEquals(generated.solution, solved)
        assertEquals(1, solver.countSolutions(generated.puzzle, limit = 2))
        assertTrue(solver.hasUniqueSolution(generated.puzzle))

        // Caller's IntArray must not be mutated.
        val rawCells = generated.puzzle.toIntArrayCopy()
        val rawBefore = rawCells.copyOf()
        assertEquals(1, solver.countSolutions(rawCells, limit = 2))
        assertTrue(rawBefore.contentEquals(rawCells))

        // Empty board has multiple solutions (capped at limit = 2).
        assertEquals(2, solver.countSolutions(SudokuGrid6x6.EMPTY, limit = 2))
        assertFalse(solver.hasUniqueSolution(SudokuGrid6x6.EMPTY))

        // Conflicting board returns null / 0.
        val conflicting = SudokuGrid6x6.EMPTY
            .withValue(0, 0, 3)
            .withValue(0, 5, 3)
        assertNull(solver.solve(conflicting))
        assertEquals(0, solver.countSolutions(conflicting, limit = 2))

        // Unsolvable non-conflicting board: cell (0,0) has all digits 1..6 used by its peers.
        val unsolvable = SudokuGrid6x6.EMPTY
            .withValue(0, 1, 1)
            .withValue(0, 2, 2)
            .withValue(0, 3, 3)
            .withValue(0, 4, 4)
            .withValue(0, 5, 5)
            .withValue(1, 0, 6)
        assertFalse(unsolvable.hasConflicts)
        assertNull(solver.solve(unsolvable))
        assertEquals(0, solver.countSolutions(unsolvable, limit = 2))
    }

    @Test
    fun generator_isDeterministicAndProducesValidUniquePuzzlesAcrossSeeds() {
        val first = generator.generate(Random(42L))
        val second = generator.generate(Random(42L))
        assertEquals(first, second)

        val seeds = listOf(1L, 7L, 42L, 99L, 2025L, 31415L, 65536L, 77777L, 88888L, 99999L)
        for (seed in seeds) {
            val result = generator.generate(Random(seed))
            assertTrue(
                "Seed $seed clueCount=${result.clueCount} outside 12..15",
                result.clueCount in Fast6x6PuzzleGenerator.DEFAULT_MIN_CLUES..Fast6x6PuzzleGenerator.DEFAULT_MAX_CLUES,
            )
            assertEquals(result.clueCount, result.puzzle.filledCount)
            assertTrue(result.solution.isSolved)
            assertTrue(solver.hasUniqueSolution(result.puzzle))

            for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                val clue = result.puzzle[index]
                if (clue != 0) {
                    assertEquals(result.solution[index], clue)
                }
            }
        }
    }

    @Test
    fun smartHint_handlesConflictsMismatchSolvedAndUnsolvableBoards() {
        val solved = SudokuGrid6x6.fromString(validSolvedString)

        assertEquals(
            Fast6x6SmartHintResult.BoardAlreadySolved,
            hintEngine.findNextStepHint(solved, solved),
        )

        // Direct row conflict.
        val directConflict = SudokuGrid6x6.EMPTY
            .withValue(0, 0, 1)
            .withValue(0, 4, 1)
        val directResult = hintEngine.findNextStepHint(directConflict)
        assertTrue(directResult is Fast6x6SmartHintResult.BoardHasConflicts)
        assertEquals(
            setOf(Fast6x6Geometry.indexOf(0, 0), Fast6x6Geometry.indexOf(0, 4)),
            (directResult as Fast6x6SmartHintResult.BoardHasConflicts).conflictingIndices,
        )

        // Non-conflicting cell that disagrees with knownSolution.
        val mismatchedBoard = SudokuGrid6x6.EMPTY.withValue(0, 0, 6) // solution[0] == 1
        val mismatchResult = hintEngine.findNextStepHint(mismatchedBoard, solved)
        assertTrue(mismatchResult is Fast6x6SmartHintResult.BoardHasConflicts)
        assertEquals(
            setOf(Fast6x6Geometry.indexOf(0, 0)),
            (mismatchResult as Fast6x6SmartHintResult.BoardHasConflicts).conflictingIndices,
        )

        // Unsolvable board without direct conflicts.
        val unsolvable = SudokuGrid6x6.EMPTY
            .withValue(0, 1, 1)
            .withValue(0, 2, 2)
            .withValue(0, 3, 3)
            .withValue(0, 4, 4)
            .withValue(0, 5, 5)
            .withValue(1, 0, 6)
        assertEquals(
            Fast6x6SmartHintResult.NoValidSolution,
            hintEngine.findNextStepHint(unsolvable),
        )
    }

    @Test
    fun smartHint_findsNakedSingleAndHiddenSingleAccurately() {
        val solved = SudokuGrid6x6.fromString(validSolvedString)

        // Naked Single: only cell (2, 3) is empty (expected digit 5).
        val nakedBoard = solved.withValue(2, 3, 0)
        val nakedResult = hintEngine.findNextStepHint(nakedBoard, solved)
        assertTrue(nakedResult is Fast6x6SmartHintResult.Found)
        val nakedHint = (nakedResult as Fast6x6SmartHintResult.Found).hint
        assertEquals(Fast6x6LogicTechnique.NAKED_SINGLE, nakedHint.technique)
        assertEquals(Fast6x6HintActionType.PLACE_DIGIT, nakedHint.actionType)
        assertEquals(Fast6x6CellCoord(2, 3), nakedHint.targetCell)
        assertEquals(5, nakedHint.suggestedDigit)
        assertTrue(nakedHint.relatedUnits.isNotEmpty())
        assertTrue(nakedHint.explanation.isNotBlank())

        // Hidden Single with zero Naked Singles:
        // Clear (0,0)=1, (0,1)=2, (0,2)=3, (2,0)=2, (2,1)=3, (4,0)=3, (4,2)=2.
        // Every empty cell has >= 2 candidates, while digit 1 in Row 1 can only go at R1C1.
        val hiddenBoard = solved
            .withValue(0, 0, 0)
            .withValue(0, 1, 0)
            .withValue(0, 2, 0)
            .withValue(2, 0, 0)
            .withValue(2, 1, 0)
            .withValue(4, 0, 0)
            .withValue(4, 2, 0)

        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            if (hiddenBoard.isEmpty(index)) {
                assertTrue(
                    "Empty cell $index should have at least 2 candidates",
                    hiddenBoard.validCandidates(index).size >= 2,
                )
            }
        }

        val hiddenResult = hintEngine.findNextStepHint(hiddenBoard, solved)
        assertTrue(hiddenResult is Fast6x6SmartHintResult.Found)
        val hiddenHint = (hiddenResult as Fast6x6SmartHintResult.Found).hint
        assertEquals(Fast6x6LogicTechnique.HIDDEN_SINGLE, hiddenHint.technique)
        assertEquals(Fast6x6HintActionType.PLACE_DIGIT, hiddenHint.actionType)
        assertEquals(Fast6x6CellCoord(0, 0), hiddenHint.targetCell)
        assertEquals(1, hiddenHint.suggestedDigit)
        assertEquals(listOf(Fast6x6Unit(Fast6x6UnitType.ROW, 0)), hiddenHint.relatedUnits)
        assertTrue(hiddenHint.explanation.isNotBlank())
    }

    @Test
    fun smartHint_onGeneratedPuzzles_isAlwaysConsistentWithSolution() {
        val seeds = listOf(11L, 22L, 33L, 44L, 55L)
        for (seed in seeds) {
            val generated = generator.generate(Random(seed))
            val result = hintEngine.findNextStepHint(generated.puzzle, generated.solution)
            assertTrue("Expected Found hint for seed $seed", result is Fast6x6SmartHintResult.Found)
            val hint = (result as Fast6x6SmartHintResult.Found).hint
            assertTrue(hint.title.isNotBlank())
            assertTrue(hint.explanation.isNotBlank())

            when (hint.actionType) {
                Fast6x6HintActionType.PLACE_DIGIT -> {
                    val suggested = hint.suggestedDigit
                    assertNotNull(suggested)
                    assertEquals(generated.solution[hint.targetCell], suggested)
                }

                Fast6x6HintActionType.ELIMINATE_CANDIDATES -> {
                    assertTrue(hint.eliminations.isNotEmpty())
                    for (elimination in hint.eliminations) {
                        val trueDigit = generated.solution[elimination.cell]
                        assertFalse(
                            "Elimination must never remove true solution digit $trueDigit at ${elimination.cell.label}",
                            trueDigit in elimination.digits,
                        )
                    }
                }
            }
        }
    }
}
