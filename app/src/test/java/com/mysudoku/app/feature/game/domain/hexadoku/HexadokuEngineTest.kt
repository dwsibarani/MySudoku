package com.mysudoku.app.feature.game.domain.hexadoku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HexadokuEngineTest {

    private val solver = HexadokuBitmaskSolver()
    private val generator = HexadokuPuzzleGenerator(solver)
    private val hintEngine = HexadokuSmartHintEngine(solver)

    private fun canonicalSolvedGrid(): SudokuGrid16x16 {
        val cells = IntArray(HexadokuGeometry.CELL_COUNT) { index ->
            val r = index / HexadokuGeometry.GRID_SIZE
            val c = index % HexadokuGeometry.GRID_SIZE
            ((r % 4) * 4 + (r / 4) + c) % 16 + 1
        }
        return SudokuGrid16x16.fromIntArray(cells)
    }

    @Test
    fun geometry_4x4BoxesPeersAndSymbolMapping_areExact() {
        assertEquals(16, HexadokuGeometry.GRID_SIZE)
        assertEquals(4, HexadokuGeometry.BOX_SIZE)
        assertEquals(256, HexadokuGeometry.CELL_COUNT)
        assertEquals(0xFFFF, HexadokuGeometry.ALL_SYMBOLS_MASK)
        assertEquals(39, HexadokuGeometry.PEER_COUNT)

        // Verify all 16 4x4 boxes.
        val allBoxCells = HashSet<Int>(256)
        for (box in 0 until HexadokuGeometry.GRID_SIZE) {
            val cells = HexadokuGeometry.boxCells[box]
            assertEquals(16, cells.size)
            assertEquals(16, cells.toSet().size)
            for (cell in cells) {
                assertEquals(box, HexadokuGeometry.boxOf[cell])
                val coord = HexadokuCellCoord.fromIndex(cell)
                assertEquals(box, coord.box)
                allBoxCells.add(cell)
            }
        }
        assertEquals(256, allBoxCells.size)

        // Verify all 256 cells have 39 unique symmetric peers excluding self.
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val peers = HexadokuGeometry.peersOf[index]
            assertEquals("Cell $index should have 39 peers", 39, peers.size)
            assertEquals("Peers of cell $index should be unique", 39, peers.toSet().size)
            assertFalse("Cell $index must not be its own peer", index in peers)
            for (peer in peers) {
                assertTrue(
                    "Peer relation must be symmetric between $index and $peer",
                    index in HexadokuGeometry.peersOf[peer],
                )
            }
        }

        // Verify symbol mapping 0..16 <-> '0', '1'..'9', 'A'..'G'.
        assertEquals('0', HexadokuGeometry.valueToChar(0))
        assertEquals(0, HexadokuGeometry.charToValueOrNull('0'))
        assertEquals(0, HexadokuGeometry.charToValueOrNull('.'))

        val expectedChars = "123456789ABCDEFG"
        for (value in 1..16) {
            val ch = expectedChars[value - 1]
            assertEquals(ch, HexadokuGeometry.valueToChar(value))
            assertEquals(ch.toString(), HexadokuGeometry.valueToSymbol(value))
            assertEquals(value, HexadokuGeometry.charToValueOrNull(ch))
            if (ch in 'A'..'G') {
                assertEquals(value, HexadokuGeometry.charToValueOrNull(ch.lowercaseChar()))
            }
        }
        assertNull(HexadokuGeometry.charToValueOrNull('H'))
        assertNull(HexadokuGeometry.charToValueOrNull('Z'))
        assertNull(HexadokuGeometry.charToValueOrNull('?'))
        assertNull(HexadokuGeometry.charToValueOrNull(' '))
    }

    @Test
    fun grid_immutabilitySerializationAndConflicts_workIncludingLettersAToG() {
        val solved = canonicalSolvedGrid()
        assertTrue(solved.isSolved)
        assertFalse(solved.hasConflicts)
        assertEquals(256, solved.filledCount)
        assertEquals(0, solved.emptyCount)

        // Defensive copy immutability & structural equality.
        val raw = solved.toIntArrayCopy()
        val copyGrid = SudokuGrid16x16.fromIntArray(raw)
        assertEquals(solved, copyGrid)
        assertEquals(solved.hashCode(), copyGrid.hashCode())
        raw[0] = 0
        assertEquals(1, copyGrid[0])
        val anotherCopy = copyGrid.toIntArrayCopy()
        anotherCopy[255] = 0
        assertEquals(solved[255], copyGrid[255])

        // 256-char serialization with '0', '1'..'9', 'A'..'G' and lowercase/dot decoding.
        val serialized = solved.toSerializedString()
        assertEquals(256, serialized.length)
        assertTrue('A' in serialized && 'G' in serialized)
        assertEquals(solved, SudokuGrid16x16.fromString(serialized))
        assertEquals(solved, SudokuGrid16x16.fromString(serialized.lowercase()))

        val withDots = solved.withValue(0, 0).withValue(15, 0).toSerializedString().replace('0', '.')
        assertEquals(solved.withValue(0, 0).withValue(15, 0), SudokuGrid16x16.fromString(withDots))

        assertNull(SudokuGrid16x16.fromStringOrNull(null))
        assertNull(SudokuGrid16x16.fromStringOrNull(""))
        assertNull(SudokuGrid16x16.fromStringOrNull("12345"))
        assertNull(SudokuGrid16x16.fromStringOrNull(serialized + "0"))
        assertNull(SudokuGrid16x16.fromStringOrNull("H" + serialized.substring(1)))

        // Valid candidates & canPlace on cleared letter cell (0, 15) = 16 ('G').
        val clearedG = solved.withValue(0, 15, 0)
        assertFalse(clearedG.isSolved)
        assertTrue(clearedG.canPlace(HexadokuGeometry.indexOf(0, 15), 16))
        assertFalse(clearedG.canPlace(HexadokuGeometry.indexOf(0, 15), 10))
        assertEquals(HexadokuGeometry.symbolBit(16), clearedG.validCandidatesMask(HexadokuGeometry.indexOf(0, 15)))
        assertEquals(setOf(16), clearedG.validCandidates(HexadokuGeometry.indexOf(0, 15)))

        // Row, column, and 4x4 box conflicts with letter symbols A..G.
        val rowConflict = SudokuGrid16x16.EMPTY.withValue(0, 0, 10).withValue(0, 15, 10)
        assertTrue(rowConflict.hasConflicts)
        assertEquals(
            setOf(HexadokuGeometry.indexOf(0, 0), HexadokuGeometry.indexOf(0, 15)),
            rowConflict.findConflictingIndices(),
        )

        val colConflict = SudokuGrid16x16.EMPTY.withValue(1, 5, 14).withValue(15, 5, 14)
        assertTrue(colConflict.hasConflicts)
        assertEquals(
            setOf(HexadokuGeometry.indexOf(1, 5), HexadokuGeometry.indexOf(15, 5)),
            colConflict.findConflictingIndices(),
        )

        val boxConflict = SudokuGrid16x16.EMPTY.withValue(12, 12, 16).withValue(15, 15, 16)
        assertTrue(boxConflict.hasConflicts)
        assertEquals(
            setOf(HexadokuGeometry.indexOf(12, 12), HexadokuGeometry.indexOf(15, 15)),
            boxConflict.findConflictingIndices(),
        )
    }

    @Test
    fun solver_generateSolvedGrid_isValidCompleteAndDeterministic() {
        val gridA = solver.generateSolvedGrid(Random(2026L))
        val gridB = solver.generateSolvedGrid(Random(2026L))
        val gridC = solver.generateSolvedGrid(Random(7777L))

        assertTrue(gridA.isSolved)
        assertEquals(gridA, gridB)
        assertTrue(gridC.isSolved)
        assertNotEquals(gridA, gridC)

        val expectedSet = (1..16).toSet()
        for (index in 0 until HexadokuGeometry.GRID_SIZE) {
            assertEquals(expectedSet, HexadokuGeometry.rowCells[index].map { gridA[it] }.toSet())
            assertEquals(expectedSet, HexadokuGeometry.colCells[index].map { gridA[it] }.toSet())
            assertEquals(expectedSet, HexadokuGeometry.boxCells[index].map { gridA[it] }.toSet())
        }
    }

    @Test
    fun solver_solveAndBoundedCountSolutions_respectConflictsBudgetAndImmutability() {
        val generated = generator.generate(Random(17L), maxTimeMillis = Long.MAX_VALUE)
        val solved = solver.solve(generated.puzzle)
        assertEquals(generated.solution, solved)

        // Caller's IntArray must not be mutated.
        val raw = generated.puzzle.toIntArrayCopy()
        val rawBefore = raw.copyOf()
        val countResult = solver.countSolutions(raw, limit = 2, maxNodes = 25_000)
        assertEquals(HexadokuSearchStatus.EXACT, countResult.status)
        assertEquals(1, countResult.count)
        assertTrue(countResult.isProvenUnique)
        assertTrue(rawBefore.contentEquals(raw))

        // Conflicting board returns null / EXACT 0.
        val conflicting = SudokuGrid16x16.EMPTY.withValue(0, 0, 12).withValue(0, 1, 12)
        assertNull(solver.solve(conflicting))
        val conflictCount = solver.countSolutions(conflicting, limit = 2)
        assertEquals(HexadokuSearchStatus.EXACT, conflictCount.status)
        assertEquals(0, conflictCount.count)
        assertFalse(conflictCount.isProvenUnique)

        // Unsolvable non-conflicting board: cell (0,0) blocked from all 16 symbols.
        var unsolvable = SudokuGrid16x16.EMPTY
        for (col in 1..15) {
            unsolvable = unsolvable.withValue(0, col, col) // blocks 1..15
        }
        unsolvable = unsolvable.withValue(1, 0, 16) // blocks 16 ('G')
        assertFalse(unsolvable.hasConflicts)
        assertNull(solver.solve(unsolvable))

        // Node budget enforcement: maxNodes = 1 on empty board must report BUDGET_EXCEEDED.
        val budgetResult = solver.countSolutions(SudokuGrid16x16.EMPTY, limit = 2, maxNodes = 1)
        assertEquals(HexadokuSearchStatus.BUDGET_EXCEEDED, budgetResult.status)
        assertFalse(budgetResult.isProvenUnique)
    }

    @Test
    fun generator_isDeterministicAndProducesValidUniquePuzzlesAcrossSeeds() {
        val first = generator.generate(Random(42L), maxTimeMillis = Long.MAX_VALUE)
        val second = generator.generate(Random(42L), maxTimeMillis = Long.MAX_VALUE)
        assertEquals(first, second)

        val seeds = listOf(1L, 7L, 42L, 123L, 999L)
        for (seed in seeds) {
            val result = generator.generate(Random(seed), maxTimeMillis = Long.MAX_VALUE)
            assertTrue("Solution for seed $seed must be solved", result.solution.isSolved)
            assertEquals(result.clueCount, result.puzzle.filledCount)
            assertTrue(
                "Seed $seed clueCount=${result.clueCount} outside 112..128",
                result.clueCount in HexadokuPuzzleGenerator.DEFAULT_MIN_CLUES..HexadokuPuzzleGenerator.DEFAULT_MAX_CLUES,
            )
            assertTrue(
                "Puzzle for seed $seed must have unique solution",
                solver.hasUniqueSolution(result.puzzle, maxNodes = 25_000),
            )
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val clue = result.puzzle[index]
                if (clue != 0) {
                    assertEquals(result.solution[index], clue)
                }
            }
        }
    }

    @Test
    fun generator_defaultWallClockBudget_completesValidUniquePuzzleWithoutHang() {
        val result = generator.generate(Random(99L))
        assertTrue(result.solution.isSolved)
        assertEquals(result.clueCount, result.puzzle.filledCount)
        assertTrue(result.clueCount < HexadokuGeometry.CELL_COUNT)
        assertTrue(solver.hasUniqueSolution(result.puzzle, maxNodes = 25_000))
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val clue = result.puzzle[index]
            if (clue != 0) {
                assertEquals(result.solution[index], clue)
            }
        }
    }

    @Test
    fun smartHint_handlesConflictsMismatchSolvedAndUnsolvableBoards() {
        val solved = canonicalSolvedGrid()

        assertEquals(
            HexadokuSmartHintResult.BoardAlreadySolved,
            hintEngine.findNextStepHint(solved, solved),
        )

        // Direct box conflict with letter 'F' (15).
        val directConflict = SudokuGrid16x16.EMPTY.withValue(0, 0, 15).withValue(3, 3, 15)
        val directResult = hintEngine.findNextStepHint(directConflict)
        assertTrue(directResult is HexadokuSmartHintResult.BoardHasConflicts)
        assertEquals(
            setOf(HexadokuGeometry.indexOf(0, 0), HexadokuGeometry.indexOf(3, 3)),
            (directResult as HexadokuSmartHintResult.BoardHasConflicts).conflictingIndices,
        )

        // Mismatch against knownSolution (no direct board conflict).
        val mismatchedBoard = SudokuGrid16x16.EMPTY.withValue(0, 0, 16) // solution[0] == 1
        val mismatchResult = hintEngine.findNextStepHint(mismatchedBoard, solved)
        assertTrue(mismatchResult is HexadokuSmartHintResult.BoardHasConflicts)
        assertEquals(
            setOf(HexadokuGeometry.indexOf(0, 0)),
            (mismatchResult as HexadokuSmartHintResult.BoardHasConflicts).conflictingIndices,
        )

        // Unsolvable non-conflicting board.
        var unsolvable = SudokuGrid16x16.EMPTY
        for (col in 1..15) {
            unsolvable = unsolvable.withValue(0, col, col)
        }
        unsolvable = unsolvable.withValue(1, 0, 16)
        assertEquals(
            HexadokuSmartHintResult.NoValidSolution,
            hintEngine.findNextStepHint(unsolvable),
        )
    }

    @Test
    fun smartHint_findsNakedSingleForLetterSymbolAndHiddenSingleWithoutNakedSingles() {
        val solved = canonicalSolvedGrid()

        // Naked Single on letter symbol: (0, 15) has solution value 16 ('G').
        val nakedBoard = solved.withValue(0, 15, 0)
        val nakedResult = hintEngine.findNextStepHint(nakedBoard, solved)
        assertTrue(nakedResult is HexadokuSmartHintResult.Found)
        val nakedHint = (nakedResult as HexadokuSmartHintResult.Found).hint
        assertEquals(HexadokuLogicTechnique.NAKED_SINGLE, nakedHint.technique)
        assertEquals(HexadokuHintActionType.PLACE_SYMBOL, nakedHint.actionType)
        assertEquals(HexadokuCellCoord(0, 15), nakedHint.targetCell)
        assertEquals(16, nakedHint.suggestedValue)
        assertTrue(nakedHint.explanation.contains("G"))
        assertTrue(nakedHint.explanation.contains("R1C16"))

        // Hidden Single with ZERO Naked Singles:
        // Clear 9 cells forming {2, 10} rectangles plus (0,0)=1 so every empty cell has >= 2 candidates,
        // while symbol 1 in Row 1 can only go at R1C1.
        val hiddenBoard = solved
            .withValue(0, 0, 0)
            .withValue(0, 1, 0)
            .withValue(0, 9, 0)
            .withValue(2, 1, 0)
            .withValue(2, 9, 0)
            .withValue(4, 0, 0)
            .withValue(4, 8, 0)
            .withValue(6, 0, 0)
            .withValue(6, 8, 0)

        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            if (hiddenBoard.isEmpty(index)) {
                assertTrue(
                    "Empty cell $index should have >= 2 candidates",
                    hiddenBoard.validCandidates(index).size >= 2,
                )
            }
        }

        val hiddenResult = hintEngine.findNextStepHint(hiddenBoard, solved)
        assertTrue(hiddenResult is HexadokuSmartHintResult.Found)
        val hiddenHint = (hiddenResult as HexadokuSmartHintResult.Found).hint
        assertEquals(HexadokuLogicTechnique.HIDDEN_SINGLE, hiddenHint.technique)
        assertEquals(HexadokuHintActionType.PLACE_SYMBOL, hiddenHint.actionType)
        assertEquals(HexadokuCellCoord(0, 0), hiddenHint.targetCell)
        assertEquals(1, hiddenHint.suggestedValue)
        assertEquals(listOf(HexadokuUnit(HexadokuUnitType.ROW, 0)), hiddenHint.relatedUnits)
        assertTrue(hiddenHint.explanation.contains("R1C1"))
    }

    @Test
    fun smartHint_onGeneratedPuzzles_isAlwaysConsistentWithSolution() {
        val seeds = listOf(5L, 19L, 88L)
        for (seed in seeds) {
            val generated = generator.generate(Random(seed), maxTimeMillis = Long.MAX_VALUE)
            val result = hintEngine.findNextStepHint(generated.puzzle, generated.solution)
            assertTrue("Expected Found hint for seed $seed", result is HexadokuSmartHintResult.Found)
            val hint = (result as HexadokuSmartHintResult.Found).hint
            assertTrue(hint.title.isNotBlank())
            assertTrue(hint.explanation.isNotBlank())

            when (hint.actionType) {
                HexadokuHintActionType.PLACE_SYMBOL -> {
                    val suggested = hint.suggestedValue
                    assertNotNull(suggested)
                    assertEquals(generated.solution[hint.targetCell], suggested)
                }

                HexadokuHintActionType.ELIMINATE_CANDIDATES -> {
                    assertTrue(hint.eliminations.isNotEmpty())
                    for (elimination in hint.eliminations) {
                        val trueValue = generated.solution[elimination.cell]
                        assertFalse(
                            "Elimination must never remove true symbol value $trueValue at ${elimination.cell.label}",
                            trueValue in elimination.values,
                        )
                    }
                }
            }
        }
    }
}
