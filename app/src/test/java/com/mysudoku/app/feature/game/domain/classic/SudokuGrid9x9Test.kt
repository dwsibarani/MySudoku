package com.mysudoku.app.feature.game.domain.classic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuGrid9x9Test {

    @Test
    fun geometryPeersAndUnitsHaveValidStructure() {
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val peers = ClassicGeometry.peersOf[index]
            assertEquals("Cell $index should have 20 peers", 20, peers.size)
            assertEquals("Peers of cell $index must be unique", 20, peers.toSet().size)
            assertFalse("Cell $index must not be in its own peers", index in peers)

            val row = ClassicGeometry.rowOf[index]
            val col = ClassicGeometry.colOf[index]
            val box = ClassicGeometry.boxOf[index]
            for (peer in peers) {
                assertTrue(
                    "Peer $peer must share row, column, or box with cell $index",
                    ClassicGeometry.rowOf[peer] == row ||
                        ClassicGeometry.colOf[peer] == col ||
                        ClassicGeometry.boxOf[peer] == box,
                )
            }
        }

        assertEquals(9, ClassicGeometry.rowCells.size)
        assertEquals(9, ClassicGeometry.colCells.size)
        assertEquals(9, ClassicGeometry.boxCells.size)

        val allRowIndices = mutableSetOf<Int>()
        val allColIndices = mutableSetOf<Int>()
        val allBoxIndices = mutableSetOf<Int>()
        for (unitIndex in 0 until ClassicGeometry.GRID_SIZE) {
            assertEquals(9, ClassicGeometry.rowCells[unitIndex].toSet().size)
            assertEquals(9, ClassicGeometry.colCells[unitIndex].toSet().size)
            assertEquals(9, ClassicGeometry.boxCells[unitIndex].toSet().size)
            allRowIndices.addAll(ClassicGeometry.rowCells[unitIndex].toList())
            allColIndices.addAll(ClassicGeometry.colCells[unitIndex].toList())
            allBoxIndices.addAll(ClassicGeometry.boxCells[unitIndex].toList())
        }
        assertEquals((0..80).toSet(), allRowIndices)
        assertEquals((0..80).toSet(), allColIndices)
        assertEquals((0..80).toSet(), allBoxIndices)
    }

    @Test
    fun cellCoordAndSudokuUnitMappingAndValidationWork() {
        val topLeft = CellCoord.fromIndex(0)
        assertEquals(0, topLeft.row)
        assertEquals(0, topLeft.col)
        assertEquals(0, topLeft.box)
        assertEquals(0, topLeft.index)
        assertEquals("R1C1", topLeft.label)

        val center = CellCoord.fromIndex(40)
        assertEquals(4, center.row)
        assertEquals(4, center.col)
        assertEquals(4, center.box)
        assertEquals(40, center.index)
        assertEquals("R5C5", center.label)

        val bottomRight = CellCoord.fromIndex(80)
        assertEquals(8, bottomRight.row)
        assertEquals(8, bottomRight.col)
        assertEquals(8, bottomRight.box)
        assertEquals(80, bottomRight.index)
        assertEquals("R9C9", bottomRight.label)

        assertEquals("Row 1", SudokuUnit(UnitType.ROW, 0).label)
        assertEquals("Column 9", SudokuUnit(UnitType.COLUMN, 8).label)
        assertEquals("Box 5", SudokuUnit(UnitType.BOX, 4).label)

        assertThrows(IllegalArgumentException::class.java) { CellCoord(-1, 0) }
        assertThrows(IllegalArgumentException::class.java) { CellCoord(0, 9) }
        assertThrows(IllegalArgumentException::class.java) { CellCoord.fromIndex(-1) }
        assertThrows(IllegalArgumentException::class.java) { CellCoord.fromIndex(81) }
        assertThrows(IllegalArgumentException::class.java) { SudokuUnit(UnitType.BOX, 9) }
    }

    @Test
    fun serializationRoundTripSupportsZerosAndDots() {
        val dotPuzzle = CLASSIC_PUZZLE.replace('0', '.')
        val fromZero = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        val fromDot = SudokuGrid9x9.fromString(dotPuzzle)

        assertEquals(fromZero, fromDot)
        assertEquals(fromZero.hashCode(), fromDot.hashCode())
        assertEquals(CLASSIC_PUZZLE, fromDot.toSerializedString())
        assertEquals(fromZero, SudokuGrid9x9.fromString(fromZero.toSerializedString()))
        assertEquals(30, fromZero.filledCount)
        assertEquals(51, fromZero.emptyCount)
        assertFalse(fromZero.isFull)
        assertFalse(fromZero.isSolved)
    }

    @Test
    fun fromStringOrNullRejectsInvalidFormats() {
        assertNull(SudokuGrid9x9.fromStringOrNull(null))
        assertNull(SudokuGrid9x9.fromStringOrNull(""))
        assertNull(SudokuGrid9x9.fromStringOrNull("0".repeat(80)))
        assertNull(SudokuGrid9x9.fromStringOrNull("0".repeat(82)))
        assertNull(SudokuGrid9x9.fromStringOrNull("a" + "0".repeat(80)))
        assertNull(SudokuGrid9x9.fromStringOrNull(" " + "0".repeat(80)))

        assertThrows(IllegalArgumentException::class.java) {
            SudokuGrid9x9.fromString("0".repeat(10))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SudokuGrid9x9.fromString("x" + "0".repeat(80))
        }
    }

    @Test
    fun gridIsImmutableAndUsesValueBasedEquality() {
        val source = IntArray(ClassicGeometry.CELL_COUNT)
        source[0] = 5
        val grid = SudokuGrid9x9.fromIntArray(source)

        source[0] = 9
        assertEquals(5, grid[0])

        val copy = grid.toIntArrayCopy()
        copy[0] = 1
        assertEquals(5, grid[0])

        assertSame(grid, grid.withValue(0, 5))

        val updated = grid.withValue(0, 1, 7)
        assertEquals(0, grid[0, 1])
        assertEquals(7, updated[0, 1])
        assertNotEquals(grid, updated)

        val identical = SudokuGrid9x9.EMPTY.withValue(0, 5).withValue(0, 1, 7)
        assertEquals(updated, identical)
        assertEquals(updated.hashCode(), identical.hashCode())
    }

    @Test
    fun candidateAndCanPlaceCalculationsAreAccurate() {
        val grid = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)

        // Cell (0, 2) is empty: row 0 has {5,3,7}, col 2 has {8}, box 0 has {5,3,6,9,8} -> {1,2,4}
        val cellIndex = ClassicGeometry.indexOf(0, 2)
        assertEquals(setOf(1, 2, 4), grid.validCandidates(cellIndex))
        assertEquals(
            ClassicGeometry.digitBit(1) or ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(4),
            grid.validCandidatesMask(cellIndex),
        )
        assertTrue(grid.canPlace(cellIndex, 4))
        assertFalse(grid.canPlace(cellIndex, 5))
        assertFalse(grid.canPlace(cellIndex, 8))
        assertFalse(grid.canPlace(cellIndex, 9))

        // Filled cell (0, 0) has value 5 -> no candidates
        assertEquals(0, grid.validCandidatesMask(0))
        assertTrue(grid.validCandidates(0).isEmpty())
    }

    @Test
    fun conflictDetectionCatchesRowColumnAndBoxDuplicates() {
        val valid = SudokuGrid9x9.fromString(CLASSIC_PUZZLE)
        assertFalse(valid.hasConflicts)
        assertTrue(valid.findConflictingIndices().isEmpty())

        // Row conflict: (0, 0) = 5 and (0, 8) = 5
        val rowConflict = SudokuGrid9x9.EMPTY.withValue(0, 0, 5).withValue(0, 8, 5)
        assertTrue(rowConflict.hasConflicts)
        assertEquals(setOf(0, 8), rowConflict.findConflictingIndices())

        // Column conflict: (0, 3) = 4 and (8, 3) = 4
        val colConflict = SudokuGrid9x9.EMPTY.withValue(0, 3, 4).withValue(8, 3, 4)
        assertTrue(colConflict.hasConflicts)
        assertEquals(setOf(3, 75), colConflict.findConflictingIndices())

        // Box conflict: (3, 3) = 7 and (5, 5) = 7 (both in Box 4)
        val boxConflict = SudokuGrid9x9.EMPTY.withValue(3, 3, 7).withValue(5, 5, 7)
        assertTrue(boxConflict.hasConflicts)
        assertEquals(
            setOf(ClassicGeometry.indexOf(3, 3), ClassicGeometry.indexOf(5, 5)),
            boxConflict.findConflictingIndices(),
        )
    }

    @Test
    fun isSolvedRequiresFullConflictFreeGrid() {
        val solved = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)
        assertTrue(solved.isFull)
        assertFalse(solved.hasConflicts)
        assertTrue(solved.isSolved)

        val incomplete = solved.withValue(80, 0)
        assertFalse(incomplete.isFull)
        assertFalse(incomplete.hasConflicts)
        assertFalse(incomplete.isSolved)

        val fullWithConflict = solved.withValue(80, solved[79])
        assertTrue(fullWithConflict.isFull)
        assertTrue(fullWithConflict.hasConflicts)
        assertFalse(fullWithConflict.isSolved)
    }

    private companion object {
        const val CLASSIC_PUZZLE =
            "530070000600195000098000060800060003400803001700020006060000280000419005000080079"
        const val CLASSIC_SOLUTION =
            "534678912672195348198342567859761423426853791713924856961537284287419635345286179"
    }
}
