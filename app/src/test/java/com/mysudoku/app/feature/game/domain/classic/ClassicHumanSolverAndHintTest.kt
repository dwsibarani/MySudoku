package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.model.Difficulty
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicHumanSolverAndHintTest {

    private val fastSolver = FastBitmaskSolver()
    private val humanSolver = ClassicHumanSolver(fastSolver)
    private val hintEngine = ClassicSmartHintEngine(humanSolver, fastSolver)

    @Test
    fun detectsNakedSingle() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val target = CellCoord(2, 3)
        candidates[target.index] = ClassicGeometry.digitBit(7)

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.NAKED_SINGLE, hint!!.technique)
        assertEquals(HintActionType.PLACE_DIGIT, hint.actionType)
        assertEquals(target, hint.targetCell)
        assertEquals(7, hint.suggestedDigit)
        assertTrue(hint.title.isNotBlank())
        assertTrue(hint.explanation.contains(target.label))
    }

    @Test
    fun detectsHiddenSingle() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val target = CellCoord(1, 2)
        val bit4 = ClassicGeometry.digitBit(4)

        for (cell in ClassicGeometry.boxCells[0]) {
            if (cell != target.index) {
                candidates[cell] = candidates[cell] and bit4.inv()
            }
        }

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.HIDDEN_SINGLE, hint!!.technique)
        assertEquals(HintActionType.PLACE_DIGIT, hint.actionType)
        assertEquals(target, hint.targetCell)
        assertEquals(4, hint.suggestedDigit)
        assertEquals(listOf(SudokuUnit(UnitType.BOX, 0)), hint.relatedUnits)
        assertTrue(hint.explanation.contains("Box 1"))
    }

    @Test
    fun detectsPointingPairTriple() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val bit5 = ClassicGeometry.digitBit(5)
        val keep = setOf(CellCoord(0, 0).index, CellCoord(0, 1).index)

        for (cell in ClassicGeometry.boxCells[0]) {
            if (cell !in keep) {
                candidates[cell] = candidates[cell] and bit5.inv()
            }
        }

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.POINTING_PAIR_TRIPLE, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(5, hint.suggestedDigit)
        assertEquals(listOf(CellCoord(0, 0), CellCoord(0, 1)), hint.relatedCells)
        assertEquals(
            listOf(SudokuUnit(UnitType.BOX, 0), SudokuUnit(UnitType.ROW, 0)),
            hint.relatedUnits,
        )
        assertEquals((3..8).map { CellCoord(0, it) }, hint.eliminations.map { it.cell })
        assertTrue(hint.eliminations.all { it.digits == setOf(5) })
    }

    @Test
    fun detectsBoxLineReduction() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val bit6 = ClassicGeometry.digitBit(6)

        for (col in 3 until ClassicGeometry.GRID_SIZE) {
            val cell = ClassicGeometry.indexOf(0, col)
            candidates[cell] = candidates[cell] and bit6.inv()
        }

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.BOX_LINE_REDUCTION, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(6, hint.suggestedDigit)
        assertEquals(
            listOf(CellCoord(0, 0), CellCoord(0, 1), CellCoord(0, 2)),
            hint.relatedCells,
        )
        assertEquals(
            listOf(SudokuUnit(UnitType.ROW, 0), SudokuUnit(UnitType.BOX, 0)),
            hint.relatedUnits,
        )
        val expectedEliminated = listOf(
            CellCoord(1, 0),
            CellCoord(1, 1),
            CellCoord(1, 2),
            CellCoord(2, 0),
            CellCoord(2, 1),
            CellCoord(2, 2),
        )
        assertEquals(expectedEliminated, hint.eliminations.map { it.cell })
        assertTrue(hint.eliminations.all { it.digits == setOf(6) })
    }

    @Test
    fun detectsNakedPair() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val pairMask = maskOf(2, 9)
        val c1 = CellCoord(0, 0)
        val c2 = CellCoord(0, 4)
        candidates[c1.index] = pairMask
        candidates[c2.index] = pairMask

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.NAKED_PAIR, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(listOf(c1, c2), hint.relatedCells)
        assertEquals(listOf(SudokuUnit(UnitType.ROW, 0)), hint.relatedUnits)
        val expectedCells = listOf(1, 2, 3, 5, 6, 7, 8).map { CellCoord(0, it) }
        assertEquals(expectedCells, hint.eliminations.map { it.cell })
        assertTrue(hint.eliminations.all { it.digits == setOf(2, 9) })
    }

    @Test
    fun detectsHiddenPair() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val c1 = CellCoord(0, 0)
        val c2 = CellCoord(0, 5)
        val removeMask = maskOf(3, 8).inv()

        for (col in 0 until ClassicGeometry.GRID_SIZE) {
            val idx = ClassicGeometry.indexOf(0, col)
            if (idx != c1.index && idx != c2.index) {
                candidates[idx] = candidates[idx] and removeMask
            }
        }

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.HIDDEN_PAIR, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(listOf(c1, c2), hint.relatedCells)
        assertEquals(listOf(SudokuUnit(UnitType.ROW, 0)), hint.relatedUnits)
        assertEquals(listOf(c1, c2), hint.eliminations.map { it.cell })
        assertTrue(hint.eliminations.all { it.digits == setOf(1, 2, 4, 5, 6, 7, 9) })
    }

    @Test
    fun detectsNakedTriple() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val c1 = CellCoord(0, 0)
        val c2 = CellCoord(0, 4)
        val c3 = CellCoord(0, 8)
        candidates[c1.index] = maskOf(1, 2)
        candidates[c2.index] = maskOf(2, 3)
        candidates[c3.index] = maskOf(1, 3)

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.NAKED_TRIPLE, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(listOf(c1, c2, c3), hint.relatedCells)
        assertEquals(listOf(SudokuUnit(UnitType.ROW, 0)), hint.relatedUnits)
        val expectedCells = listOf(1, 2, 3, 5, 6, 7).map { CellCoord(0, it) }
        assertEquals(expectedCells, hint.eliminations.map { it.cell })
        assertTrue(hint.eliminations.all { it.digits == setOf(1, 2, 3) })
    }

    @Test
    fun detectsXWing() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val bit7 = ClassicGeometry.digitBit(7)

        for (row in listOf(1, 6)) {
            for (col in 0 until ClassicGeometry.GRID_SIZE) {
                if (col != 2 && col != 7) {
                    val idx = ClassicGeometry.indexOf(row, col)
                    candidates[idx] = candidates[idx] and bit7.inv()
                }
            }
        }

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.X_WING, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(7, hint.suggestedDigit)
        assertEquals(
            listOf(CellCoord(1, 2), CellCoord(1, 7), CellCoord(6, 2), CellCoord(6, 7)),
            hint.relatedCells,
        )
        assertEquals(14, hint.eliminations.size)
        assertTrue(hint.eliminations.all { it.digits == setOf(7) })
        assertTrue(hint.eliminations.all { it.cell.col == 2 || it.cell.col == 7 })
        assertTrue(hint.eliminations.none { it.cell.row == 1 || it.cell.row == 6 })
    }

    @Test
    fun detectsXyWing() {
        val board = IntArray(ClassicGeometry.CELL_COUNT)
        val candidates = fullCandidateArray()
        val pivot = CellCoord(0, 0)
        val pincerA = CellCoord(0, 4)
        val pincerB = CellCoord(4, 0)
        val commonPeer = CellCoord(4, 4)

        candidates[pivot.index] = maskOf(1, 2)
        candidates[pincerA.index] = maskOf(1, 5)
        candidates[pincerB.index] = maskOf(2, 5)

        val hint = humanSolver.findNextTechniqueStep(board, candidates)
        assertNotNull(hint)
        assertEquals(LogicTechnique.XY_WING, hint!!.technique)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint.actionType)
        assertEquals(5, hint.suggestedDigit)
        assertEquals(listOf(pivot, pincerA, pincerB), hint.relatedCells)
        assertEquals(listOf(CandidateElimination(commonPeer, setOf(5))), hint.eliminations)
    }

    @Test
    fun solveAndGradeSolvesValidPuzzlesAndRejectsConflictingBoards() {
        val easyPuzzle = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val easyReport = humanSolver.solveAndGrade(easyPuzzle)
        assertTrue(easyReport.solved)
        assertEquals(SudokuGrid9x9.fromString(CLASSIC_SOLUTION), easyReport.solvedGrid)
        assertEquals(easyPuzzle.filledCount, easyReport.clueCount)
        assertTrue(easyReport.totalScore > 0)
        assertTrue(easyReport.techniqueCounts.isNotEmpty())

        val extremePuzzle = SudokuGrid9x9.fromString(EXTREME_PUZZLE)
        val extremeReport = humanSolver.solveAndGrade(extremePuzzle)
        assertTrue(extremeReport.solved)
        assertNotNull(extremeReport.solvedGrid)
        assertTrue(extremeReport.solvedGrid!!.isSolved)
        assertEquals(Difficulty.EXTREME, extremeReport.estimatedDifficulty)
        assertEquals(LogicTechnique.ADVANCED_DEDUCTION, extremeReport.maxTechnique)

        val conflicting = easyPuzzle.withValue(0, 2, 5)
        val conflictReport = humanSolver.solveAndGrade(conflicting)
        assertFalse(conflictReport.solved)
        assertNull(conflictReport.solvedGrid)
        assertEquals(Difficulty.EXTREME, conflictReport.estimatedDifficulty)
    }

    @Test
    fun hintEngineHandlesConflictsWrongEntriesSolvedAndUnsolvableBoards() {
        val puzzle = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)

        // Direct peer conflict
        val directConflict = puzzle.withValue(0, 2, 5)
        val conflictResult = hintEngine.findNextStepHint(directConflict, solution)
        assertTrue(conflictResult is SmartHintResult.BoardHasConflicts)
        val conflictIndices = (conflictResult as SmartHintResult.BoardHasConflicts).conflictingIndices
        assertTrue(0 in conflictIndices)
        assertTrue(2 in conflictIndices)

        // Wrong digit without direct peer conflict: (0, 2) solution is 4, valid candidates include 1 & 2
        val wrongDigitIndex = ClassicGeometry.indexOf(0, 2)
        val wrongDigitBoard = puzzle.withValue(wrongDigitIndex, 1)
        assertFalse(wrongDigitBoard.hasConflicts)
        val mismatchResult = hintEngine.findNextPlacementHint(wrongDigitBoard, solution)
        assertTrue(mismatchResult is SmartHintResult.BoardHasConflicts)
        assertEquals(
            setOf(wrongDigitIndex),
            (mismatchResult as SmartHintResult.BoardHasConflicts).conflictingIndices,
        )

        // Already solved
        assertEquals(SmartHintResult.BoardAlreadySolved, hintEngine.findNextStepHint(solution, solution))
        assertEquals(SmartHintResult.BoardAlreadySolved, hintEngine.findNextPlacementHint(solution, solution))

        // Conflict-free but unsolvable
        val unsolvable = SudokuGrid9x9.fromString(
            "123456780" +
                "000000009" +
                "0".repeat(63),
        )
        assertFalse(unsolvable.hasConflicts)
        assertEquals(SmartHintResult.NoValidSolution, hintEngine.findNextStepHint(unsolvable))
        assertEquals(SmartHintResult.NoValidSolution, hintEngine.findNextPlacementHint(unsolvable))
    }

    @Test
    fun hintEngineFindsValidStepAndPlacementHintsIncludingAfterElimination() {
        val puzzle = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)

        val stepResult = hintEngine.findNextStepHint(puzzle, solution)
        assertTrue(stepResult is SmartHintResult.Found)
        val stepHint = (stepResult as SmartHintResult.Found).hint
        assertTrue(stepHint.title.isNotBlank())
        assertTrue(stepHint.explanation.isNotBlank())
        if (stepHint.actionType == HintActionType.PLACE_DIGIT) {
            assertEquals(solution[stepHint.targetCell.index], stepHint.suggestedDigit)
        }

        val placementResult = hintEngine.findNextPlacementHint(puzzle, solution)
        assertTrue(placementResult is SmartHintResult.Found)
        val placementHint = (placementResult as SmartHintResult.Found).hint
        assertEquals(HintActionType.PLACE_DIGIT, placementHint.actionType)
        assertEquals(solution[placementHint.targetCell.index], placementHint.suggestedDigit)

        // Deterministic board that requires candidate elimination before placement opens
        val generator = ClassicPuzzleGenerator(fastSolver, humanSolver)
        val medium = generator.generate(
            difficulty = Difficulty.MEDIUM,
            random = Random(42L),
            budget = GenerationBudget(maxBoardAttempts = 40, maxTimeMillis = Long.MAX_VALUE),
        )
        var current = medium.puzzle
        var eliminationBoard: SudokuGrid9x9? = null
        var safety = 0
        while (!current.isSolved && safety < 81) {
            safety++
            val next = hintEngine.findNextStepHint(current, medium.solution)
            if (next is SmartHintResult.Found) {
                if (next.hint.actionType == HintActionType.ELIMINATE_CANDIDATES) {
                    eliminationBoard = current
                    break
                }
                current = current.withValue(next.hint.targetCell.index, next.hint.suggestedDigit!!)
            } else {
                break
            }
        }

        assertNotNull("Expected MEDIUM puzzle to reach an elimination step", eliminationBoard)
        val elimStep = hintEngine.findNextStepHint(eliminationBoard!!, medium.solution)
        assertTrue(elimStep is SmartHintResult.Found)
        assertEquals(
            HintActionType.ELIMINATE_CANDIDATES,
            (elimStep as SmartHintResult.Found).hint.actionType,
        )

        val derivedPlacement = hintEngine.findNextPlacementHint(eliminationBoard, medium.solution)
        assertTrue(derivedPlacement is SmartHintResult.Found)
        val derivedHint = (derivedPlacement as SmartHintResult.Found).hint
        assertEquals(HintActionType.PLACE_DIGIT, derivedHint.actionType)
        assertEquals(medium.solution[derivedHint.targetCell.index], derivedHint.suggestedDigit)
        assertTrue(derivedHint.technique.ordinal >= LogicTechnique.POINTING_PAIR_TRIPLE.ordinal)
        assertTrue(derivedHint.explanation.contains(derivedHint.targetCell.label))

        // Extreme puzzle fallback also yields a valid PLACE_DIGIT hint
        val extreme = SudokuGrid9x9.fromString(EXTREME_PUZZLE)
        val extremeSolution = fastSolver.solve(extreme)!!
        val extremeHintResult = hintEngine.findNextPlacementHint(extreme, extremeSolution)
        assertTrue(extremeHintResult is SmartHintResult.Found)
        val extremeHint = (extremeHintResult as SmartHintResult.Found).hint
        assertEquals(HintActionType.PLACE_DIGIT, extremeHint.actionType)
        assertEquals(extremeSolution[extremeHint.targetCell.index], extremeHint.suggestedDigit)
    }

    private fun fullCandidateArray(): IntArray =
        IntArray(ClassicGeometry.CELL_COUNT) { ClassicGeometry.ALL_DIGITS_MASK }

    private fun maskOf(vararg digits: Int): Int {
        var mask = 0
        for (digit in digits) {
            mask = mask or ClassicGeometry.digitBit(digit)
        }
        return mask
    }

    private companion object {
        const val CLASSIC_PUZZLE =
            "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
        const val CLASSIC_SOLUTION =
            "534678912672195348198342567859761423426853791713924856961537284287419635345286179"
        const val EXTREME_PUZZLE =
            "800000000003600000070090200050007000000045700000100030001000068008500010090000400"
    }
}
