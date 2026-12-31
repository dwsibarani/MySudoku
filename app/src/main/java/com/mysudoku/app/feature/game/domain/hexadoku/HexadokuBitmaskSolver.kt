package com.mysudoku.app.feature.game.domain.hexadoku

import kotlin.random.Random

class HexadokuBitmaskSolver {

    fun generateSolvedGrid(random: Random = Random.Default): SudokuGrid16x16 {
        val symbolMap = IntArray(HexadokuGeometry.GRID_SIZE) { it + 1 }
        shuffleInPlace(symbolMap, random)

        val rowMap = buildBandPermutedOrder(random)
        val colMap = buildBandPermutedOrder(random)
        val transpose = random.nextBoolean()

        val result = IntArray(HexadokuGeometry.CELL_COUNT)
        for (row in 0 until HexadokuGeometry.GRID_SIZE) {
            val baseRow = rowMap[row]
            val bandShift = (baseRow % HexadokuGeometry.BOX_SIZE) * HexadokuGeometry.BOX_SIZE +
                (baseRow / HexadokuGeometry.BOX_SIZE)
            for (col in 0 until HexadokuGeometry.GRID_SIZE) {
                val baseCol = colMap[col]
                val canonicalZeroBased = (bandShift + baseCol) and 0xF
                val value = symbolMap[canonicalZeroBased]
                val targetIndex = if (transpose) {
                    col * HexadokuGeometry.GRID_SIZE + row
                } else {
                    row * HexadokuGeometry.GRID_SIZE + col
                }
                result[targetIndex] = value
            }
        }
        return SudokuGrid16x16.fromIntArray(result)
    }

    fun solve(
        grid: SudokuGrid16x16,
        maxNodes: Int = DEFAULT_SOLVE_MAX_NODES,
    ): SudokuGrid16x16? {
        require(maxNodes >= 1) {
            "maxNodes must be at least 1, was $maxNodes"
        }
        val state = buildState(grid.toIntArrayCopy(), maxNodes) ?: return null
        return if (solveDeterministic(state, depth = 0)) {
            SudokuGrid16x16.fromIntArray(state.board)
        } else {
            null
        }
    }

    fun countSolutions(
        cells: IntArray,
        limit: Int = 2,
        maxNodes: Int = DEFAULT_COUNT_MAX_NODES,
    ): HexadokuSolutionCountResult {
        require(cells.size == HexadokuGeometry.CELL_COUNT) {
            "Hexadoku 16x16 board requires exactly 256 cells, was ${cells.size}"
        }
        require(limit >= 1) {
            "Solution limit must be at least 1, was $limit"
        }
        require(maxNodes >= 1) {
            "maxNodes must be at least 1, was $maxNodes"
        }

        val state = buildState(cells, maxNodes)
            ?: return HexadokuSolutionCountResult(count = 0, status = HexadokuSearchStatus.EXACT)

        val found = countBacktrack(state, depth = 0, limit = limit, foundSoFar = 0)
        val status = if (state.budgetExceeded) {
            HexadokuSearchStatus.BUDGET_EXCEEDED
        } else {
            HexadokuSearchStatus.EXACT
        }
        return HexadokuSolutionCountResult(count = found, status = status)
    }

    fun countSolutions(
        grid: SudokuGrid16x16,
        limit: Int = 2,
        maxNodes: Int = DEFAULT_COUNT_MAX_NODES,
    ): HexadokuSolutionCountResult =
        countSolutions(grid.toIntArrayCopy(), limit = limit, maxNodes = maxNodes)

    fun hasUniqueSolution(
        cells: IntArray,
        maxNodes: Int = DEFAULT_COUNT_MAX_NODES,
    ): Boolean = countSolutions(cells, limit = 2, maxNodes = maxNodes).isProvenUnique

    fun hasUniqueSolution(
        grid: SudokuGrid16x16,
        maxNodes: Int = DEFAULT_COUNT_MAX_NODES,
    ): Boolean = countSolutions(grid, limit = 2, maxNodes = maxNodes).isProvenUnique

    private fun buildState(source: IntArray, maxNodes: Int): SolverState? {
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val value = source[index]
            require(value in 0..HexadokuGeometry.GRID_SIZE) {
                "Cell value at index $index must be in 0..16, was $value"
            }
        }

        val board = IntArray(HexadokuGeometry.CELL_COUNT)
        val rowMask = IntArray(HexadokuGeometry.GRID_SIZE)
        val colMask = IntArray(HexadokuGeometry.GRID_SIZE)
        val boxMask = IntArray(HexadokuGeometry.GRID_SIZE)
        val emptyCells = IntArray(HexadokuGeometry.CELL_COUNT)
        var emptyCount = 0

        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val value = source[index]
            board[index] = value
            if (value == 0) {
                emptyCells[emptyCount++] = index
            } else {
                val bit = 1 shl (value - 1)
                val row = HexadokuGeometry.rowOf[index]
                val col = HexadokuGeometry.colOf[index]
                val box = HexadokuGeometry.boxOf[index]
                if (((rowMask[row] or colMask[col] or boxMask[box]) and bit) != 0) {
                    return null
                }
                rowMask[row] = rowMask[row] or bit
                colMask[col] = colMask[col] or bit
                boxMask[box] = boxMask[box] or bit
            }
        }

        return SolverState(
            board = board,
            rowMask = rowMask,
            colMask = colMask,
            boxMask = boxMask,
            emptyCells = emptyCells,
            emptyCount = emptyCount,
            maxNodes = maxNodes,
        )
    }

    private fun solveDeterministic(state: SolverState, depth: Int): Boolean {
        if (depth == state.emptyCount) return true

        state.nodesVisited++
        if (state.nodesVisited > state.maxNodes) {
            state.budgetExceeded = true
            return false
        }

        val bestPos = selectMrvPosition(state, depth)
        if (bestPos < 0) return false

        val emptyCells = state.emptyCells
        val cell = emptyCells[bestPos]
        emptyCells[bestPos] = emptyCells[depth]
        emptyCells[depth] = cell

        val row = HexadokuGeometry.rowOf[cell]
        val col = HexadokuGeometry.colOf[cell]
        val box = HexadokuGeometry.boxOf[cell]
        var remaining = availableMask(state, row, col, box)

        while (remaining != 0 && !state.budgetExceeded) {
            val bit = remaining and -remaining
            val value = bit.countTrailingZeroBits() + 1
            remaining = remaining xor bit

            state.board[cell] = value
            state.rowMask[row] = state.rowMask[row] or bit
            state.colMask[col] = state.colMask[col] or bit
            state.boxMask[box] = state.boxMask[box] or bit

            if (solveDeterministic(state, depth + 1)) {
                return true
            }

            state.rowMask[row] = state.rowMask[row] xor bit
            state.colMask[col] = state.colMask[col] xor bit
            state.boxMask[box] = state.boxMask[box] xor bit
            state.board[cell] = 0
        }

        emptyCells[depth] = emptyCells[bestPos]
        emptyCells[bestPos] = cell
        return false
    }

    private fun countBacktrack(
        state: SolverState,
        depth: Int,
        limit: Int,
        foundSoFar: Int,
    ): Int {
        if (depth == state.emptyCount) return foundSoFar + 1

        state.nodesVisited++
        if (state.nodesVisited > state.maxNodes) {
            state.budgetExceeded = true
            return foundSoFar
        }

        val bestPos = selectMrvPosition(state, depth)
        if (bestPos < 0) return foundSoFar

        val emptyCells = state.emptyCells
        val cell = emptyCells[bestPos]
        emptyCells[bestPos] = emptyCells[depth]
        emptyCells[depth] = cell

        val row = HexadokuGeometry.rowOf[cell]
        val col = HexadokuGeometry.colOf[cell]
        val box = HexadokuGeometry.boxOf[cell]
        var remaining = availableMask(state, row, col, box)
        var totalFound = foundSoFar

        while (remaining != 0 && totalFound < limit && !state.budgetExceeded) {
            val bit = remaining and -remaining
            val value = bit.countTrailingZeroBits() + 1
            remaining = remaining xor bit

            state.board[cell] = value
            state.rowMask[row] = state.rowMask[row] or bit
            state.colMask[col] = state.colMask[col] or bit
            state.boxMask[box] = state.boxMask[box] or bit

            totalFound = countBacktrack(state, depth + 1, limit, totalFound)

            state.rowMask[row] = state.rowMask[row] xor bit
            state.colMask[col] = state.colMask[col] xor bit
            state.boxMask[box] = state.boxMask[box] xor bit
            state.board[cell] = 0
        }

        emptyCells[depth] = emptyCells[bestPos]
        emptyCells[bestPos] = cell
        return totalFound
    }

    private fun selectMrvPosition(state: SolverState, depth: Int): Int {
        val emptyCells = state.emptyCells
        val emptyCount = state.emptyCount
        var bestPos = -1
        var bestCount = Int.MAX_VALUE

        for (pos in depth until emptyCount) {
            val cell = emptyCells[pos]
            val mask = availableMask(
                state = state,
                row = HexadokuGeometry.rowOf[cell],
                col = HexadokuGeometry.colOf[cell],
                box = HexadokuGeometry.boxOf[cell],
            )
            if (mask == 0) return -1

            val candidateCount = mask.countOneBits()
            if (candidateCount < bestCount) {
                bestCount = candidateCount
                bestPos = pos
                if (candidateCount == 1) break
            }
        }
        return bestPos
    }

    private fun availableMask(state: SolverState, row: Int, col: Int, box: Int): Int {
        val used = state.rowMask[row] or state.colMask[col] or state.boxMask[box]
        return HexadokuGeometry.ALL_SYMBOLS_MASK and used.inv()
    }

    private fun buildBandPermutedOrder(random: Random): IntArray {
        val bands = IntArray(HexadokuGeometry.BOX_SIZE) { it }
        shuffleInPlace(bands, random)

        val inner = IntArray(HexadokuGeometry.BOX_SIZE)
        val result = IntArray(HexadokuGeometry.GRID_SIZE)
        var cursor = 0
        for (band in bands) {
            for (offset in 0 until HexadokuGeometry.BOX_SIZE) {
                inner[offset] = offset
            }
            shuffleInPlace(inner, random)
            val bandStart = band * HexadokuGeometry.BOX_SIZE
            for (offset in 0 until HexadokuGeometry.BOX_SIZE) {
                result[cursor++] = bandStart + inner[offset]
            }
        }
        return result
    }

    private fun shuffleInPlace(array: IntArray, random: Random) {
        for (i in array.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val temp = array[i]
            array[i] = array[j]
            array[j] = temp
        }
    }

    private class SolverState(
        val board: IntArray,
        val rowMask: IntArray,
        val colMask: IntArray,
        val boxMask: IntArray,
        val emptyCells: IntArray,
        val emptyCount: Int,
        val maxNodes: Int,
        var nodesVisited: Int = 0,
        var budgetExceeded: Boolean = false,
    )

    companion object {
        const val DEFAULT_SOLVE_MAX_NODES: Int = 100_000
        const val DEFAULT_COUNT_MAX_NODES: Int = 2_500
    }
}
