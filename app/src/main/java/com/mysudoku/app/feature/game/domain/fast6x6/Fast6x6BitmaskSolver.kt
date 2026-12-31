package com.mysudoku.app.feature.game.domain.fast6x6

import kotlin.random.Random

class Fast6x6BitmaskSolver {

    fun solve(grid: SudokuGrid6x6): SudokuGrid6x6? {
        val state = buildState(grid.toIntArrayCopy()) ?: return null
        return if (solveDeterministic(state, depth = 0)) {
            SudokuGrid6x6.fromIntArray(state.board)
        } else {
            null
        }
    }

    fun solveRandomized(
        grid: SudokuGrid6x6,
        random: Random = Random.Default,
    ): SudokuGrid6x6? {
        val state = buildState(grid.toIntArrayCopy()) ?: return null
        val candidateScratch = IntArray(state.emptyCount * Fast6x6Geometry.GRID_SIZE)
        return if (solveRandomizedBacktrack(state, depth = 0, random = random, candidateScratch = candidateScratch)) {
            SudokuGrid6x6.fromIntArray(state.board)
        } else {
            null
        }
    }

    fun generateSolvedGrid(random: Random = Random.Default): SudokuGrid6x6 {
        val board = IntArray(Fast6x6Geometry.CELL_COUNT)
        val digits = IntArray(Fast6x6Geometry.GRID_SIZE) { it + 1 }

        for (boxIndex in DISJOINT_BOX_INDICES) {
            shuffleInPlace(digits, startOffset = 0, length = Fast6x6Geometry.GRID_SIZE, random = random)
            val boxCells = Fast6x6Geometry.boxCells[boxIndex]
            for (offset in 0 until Fast6x6Geometry.GRID_SIZE) {
                board[boxCells[offset]] = digits[offset]
            }
        }

        val state = checkNotNull(buildState(board)) {
            "Disjoint box initialization unexpectedly produced an invalid 6x6 board"
        }
        val candidateScratch = IntArray(state.emptyCount * Fast6x6Geometry.GRID_SIZE)
        val solved = solveRandomizedBacktrack(
            state = state,
            depth = 0,
            random = random,
            candidateScratch = candidateScratch,
        )
        check(solved) { "Failed to complete solved Fast 6x6 Sudoku grid" }
        return SudokuGrid6x6.fromIntArray(state.board)
    }

    fun countSolutions(grid: SudokuGrid6x6, limit: Int = 2): Int {
        require(limit >= 1) { "Solution limit must be at least 1, was $limit" }
        val state = buildState(grid.toIntArrayCopy()) ?: return 0
        return countBacktrack(state, depth = 0, limit = limit, foundSoFar = 0)
    }

    fun countSolutions(cells: IntArray, limit: Int = 2): Int {
        require(cells.size == Fast6x6Geometry.CELL_COUNT) {
            "Sudoku 6x6 board requires exactly 36 cells, was ${cells.size}"
        }
        require(limit >= 1) { "Solution limit must be at least 1, was $limit" }
        val state = buildState(cells) ?: return 0
        return countBacktrack(state, depth = 0, limit = limit, foundSoFar = 0)
    }

    fun hasUniqueSolution(grid: SudokuGrid6x6): Boolean =
        countSolutions(grid, limit = 2) == 1

    fun hasUniqueSolution(cells: IntArray): Boolean =
        countSolutions(cells, limit = 2) == 1

    private fun buildState(source: IntArray): SolverState? {
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val value = source[index]
            require(value in 0..Fast6x6Geometry.GRID_SIZE) {
                "Cell value at index $index must be in 0..6, was $value"
            }
        }

        val board = IntArray(Fast6x6Geometry.CELL_COUNT)
        val rowMask = IntArray(Fast6x6Geometry.GRID_SIZE)
        val colMask = IntArray(Fast6x6Geometry.GRID_SIZE)
        val boxMask = IntArray(Fast6x6Geometry.GRID_SIZE)
        val emptyCells = IntArray(Fast6x6Geometry.CELL_COUNT)
        var emptyCount = 0

        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val value = source[index]
            board[index] = value
            if (value == 0) {
                emptyCells[emptyCount++] = index
            } else {
                val bit = Fast6x6Geometry.digitBit(value)
                val row = Fast6x6Geometry.rowOf[index]
                val col = Fast6x6Geometry.colOf[index]
                val box = Fast6x6Geometry.boxOf[index]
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
        )
    }

    private fun solveDeterministic(state: SolverState, depth: Int): Boolean {
        if (depth == state.emptyCount) return true

        val bestPos = selectMrvPosition(state, depth)
        if (bestPos < 0) return false

        val emptyCells = state.emptyCells
        val cell = emptyCells[bestPos]
        emptyCells[bestPos] = emptyCells[depth]
        emptyCells[depth] = cell

        val row = Fast6x6Geometry.rowOf[cell]
        val col = Fast6x6Geometry.colOf[cell]
        val box = Fast6x6Geometry.boxOf[cell]
        var remaining = availableMask(state, row, col, box)

        while (remaining != 0) {
            val bit = remaining and -remaining
            val digit = bit.countTrailingZeroBits() + 1
            remaining = remaining xor bit

            state.board[cell] = digit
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

    private fun solveRandomizedBacktrack(
        state: SolverState,
        depth: Int,
        random: Random,
        candidateScratch: IntArray,
    ): Boolean {
        if (depth == state.emptyCount) return true

        val bestPos = selectMrvPosition(state, depth)
        if (bestPos < 0) return false

        val emptyCells = state.emptyCells
        val cell = emptyCells[bestPos]
        emptyCells[bestPos] = emptyCells[depth]
        emptyCells[depth] = cell

        val row = Fast6x6Geometry.rowOf[cell]
        val col = Fast6x6Geometry.colOf[cell]
        val box = Fast6x6Geometry.boxOf[cell]
        var remaining = availableMask(state, row, col, box)

        val offset = depth * Fast6x6Geometry.GRID_SIZE
        var candidateCount = 0
        while (remaining != 0) {
            val bit = remaining and -remaining
            candidateScratch[offset + candidateCount] = bit.countTrailingZeroBits() + 1
            candidateCount++
            remaining = remaining xor bit
        }

        if (candidateCount > 1) {
            shuffleInPlace(candidateScratch, offset, candidateCount, random)
        }

        for (i in 0 until candidateCount) {
            val digit = candidateScratch[offset + i]
            val bit = Fast6x6Geometry.digitBit(digit)

            state.board[cell] = digit
            state.rowMask[row] = state.rowMask[row] or bit
            state.colMask[col] = state.colMask[col] or bit
            state.boxMask[box] = state.boxMask[box] or bit

            if (solveRandomizedBacktrack(state, depth + 1, random, candidateScratch)) {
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

        val bestPos = selectMrvPosition(state, depth)
        if (bestPos < 0) return foundSoFar

        val emptyCells = state.emptyCells
        val cell = emptyCells[bestPos]
        emptyCells[bestPos] = emptyCells[depth]
        emptyCells[depth] = cell

        val row = Fast6x6Geometry.rowOf[cell]
        val col = Fast6x6Geometry.colOf[cell]
        val box = Fast6x6Geometry.boxOf[cell]
        var remaining = availableMask(state, row, col, box)
        var totalFound = foundSoFar

        while (remaining != 0 && totalFound < limit) {
            val bit = remaining and -remaining
            val digit = bit.countTrailingZeroBits() + 1
            remaining = remaining xor bit

            state.board[cell] = digit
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
                row = Fast6x6Geometry.rowOf[cell],
                col = Fast6x6Geometry.colOf[cell],
                box = Fast6x6Geometry.boxOf[cell],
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
        return Fast6x6Geometry.ALL_DIGITS_MASK and used.inv()
    }

    private fun shuffleInPlace(array: IntArray, startOffset: Int, length: Int, random: Random) {
        for (i in length - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val a = startOffset + i
            val b = startOffset + j
            val temp = array[a]
            array[a] = array[b]
            array[b] = temp
        }
    }

    private class SolverState(
        val board: IntArray,
        val rowMask: IntArray,
        val colMask: IntArray,
        val boxMask: IntArray,
        val emptyCells: IntArray,
        val emptyCount: Int,
    )

    private companion object {
        // Box 0 (rows 0..1, cols 0..2) and Box 5 (rows 4..5, cols 3..5) share no rows or columns.
        val DISJOINT_BOX_INDICES: IntArray = intArrayOf(0, 5)
    }
}
