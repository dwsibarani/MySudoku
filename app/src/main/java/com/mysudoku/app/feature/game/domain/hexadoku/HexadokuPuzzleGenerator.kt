package com.mysudoku.app.feature.game.domain.hexadoku

import kotlin.random.Random
import kotlin.time.TimeSource

class HexadokuPuzzleGenerator(
    private val bitmaskSolver: HexadokuBitmaskSolver = HexadokuBitmaskSolver(),
) {

    fun generate(
        random: Random = Random.Default,
        maxTimeMillis: Long = DEFAULT_MAX_TIME_MILLIS,
        cellCheckMaxNodes: Int = DEFAULT_CELL_CHECK_MAX_NODES,
    ): GeneratedHexadokuPuzzle {
        require(maxTimeMillis > 0L) {
            "maxTimeMillis must be positive, was $maxTimeMillis"
        }
        require(cellCheckMaxNodes >= 1) {
            "cellCheckMaxNodes must be at least 1, was $cellCheckMaxNodes"
        }

        val solution = bitmaskSolver.generateSolvedGrid(random)
        val targetClues = random.nextInt(DEFAULT_MIN_CLUES, DEFAULT_MAX_CLUES + 1)

        val cells = solution.toIntArrayCopy()
        val rowMask = IntArray(HexadokuGeometry.GRID_SIZE) { HexadokuGeometry.ALL_SYMBOLS_MASK }
        val colMask = IntArray(HexadokuGeometry.GRID_SIZE) { HexadokuGeometry.ALL_SYMBOLS_MASK }
        val boxMask = IntArray(HexadokuGeometry.GRID_SIZE) { HexadokuGeometry.ALL_SYMBOLS_MASK }

        val order = IntArray(HexadokuGeometry.CELL_COUNT) { it }
        shuffleInPlace(order, random)

        val timeMark = if (maxTimeMillis != Long.MAX_VALUE) {
            TimeSource.Monotonic.markNow()
        } else {
            null
        }

        var currentClues = HexadokuGeometry.CELL_COUNT
        for (pos in 0 until HexadokuGeometry.CELL_COUNT) {
            if (currentClues <= targetClues) break
            if (timeMark != null && timeMark.elapsedNow().inWholeMilliseconds >= maxTimeMillis) {
                break
            }

            val idx = order[pos]
            val savedValue = cells[idx]
            val bit = HexadokuGeometry.symbolBit(savedValue)
            val row = HexadokuGeometry.rowOf[idx]
            val col = HexadokuGeometry.colOf[idx]
            val box = HexadokuGeometry.boxOf[idx]

            cells[idx] = 0
            rowMask[row] = rowMask[row] xor bit
            colMask[col] = colMask[col] xor bit
            boxMask[box] = boxMask[box] xor bit

            val isProvenUnique = isImmediateSingle(
                idx = idx,
                row = row,
                col = col,
                box = box,
                bit = bit,
                cells = cells,
                rowMask = rowMask,
                colMask = colMask,
                boxMask = boxMask,
            ) || bitmaskSolver.hasUniqueSolution(
                cells = cells,
                maxNodes = cellCheckMaxNodes,
            )

            if (isProvenUnique) {
                currentClues--
            } else {
                cells[idx] = savedValue
                rowMask[row] = rowMask[row] or bit
                colMask[col] = colMask[col] or bit
                boxMask[box] = boxMask[box] or bit
            }
        }

        val puzzle = SudokuGrid16x16.fromIntArray(cells)
        return GeneratedHexadokuPuzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = currentClues,
        )
    }

    private fun isImmediateSingle(
        idx: Int,
        row: Int,
        col: Int,
        box: Int,
        bit: Int,
        cells: IntArray,
        rowMask: IntArray,
        colMask: IntArray,
        boxMask: IntArray,
    ): Boolean {
        val avail = HexadokuGeometry.ALL_SYMBOLS_MASK and
            (rowMask[row] or colMask[col] or boxMask[box]).inv()
        if (avail == bit) {
            return true
        }

        return isHiddenSingleInUnit(HexadokuGeometry.rowCells[row], idx, bit, cells, rowMask, colMask, boxMask) ||
            isHiddenSingleInUnit(HexadokuGeometry.colCells[col], idx, bit, cells, rowMask, colMask, boxMask) ||
            isHiddenSingleInUnit(HexadokuGeometry.boxCells[box], idx, bit, cells, rowMask, colMask, boxMask)
    }

    private fun isHiddenSingleInUnit(
        unitCells: IntArray,
        targetIdx: Int,
        bit: Int,
        cells: IntArray,
        rowMask: IntArray,
        colMask: IntArray,
        boxMask: IntArray,
    ): Boolean {
        for (cell in unitCells) {
            if (cell == targetIdx || cells[cell] != 0) continue
            val used = rowMask[HexadokuGeometry.rowOf[cell]] or
                colMask[HexadokuGeometry.colOf[cell]] or
                boxMask[HexadokuGeometry.boxOf[cell]]
            if ((used and bit) == 0) {
                return false
            }
        }
        return true
    }

    private fun shuffleInPlace(array: IntArray, random: Random) {
        for (i in array.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val temp = array[i]
            array[i] = array[j]
            array[j] = temp
        }
    }

    companion object {
        const val DEFAULT_MIN_CLUES: Int = 112
        const val DEFAULT_MAX_CLUES: Int = 128
        const val DEFAULT_CELL_CHECK_MAX_NODES: Int = 2_500
        const val DEFAULT_MAX_TIME_MILLIS: Long = 450L
    }
}
