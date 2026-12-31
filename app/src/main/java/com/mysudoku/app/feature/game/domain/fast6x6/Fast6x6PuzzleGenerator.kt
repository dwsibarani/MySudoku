package com.mysudoku.app.feature.game.domain.fast6x6

import kotlin.random.Random

class Fast6x6PuzzleGenerator(
    private val bitmaskSolver: Fast6x6BitmaskSolver = Fast6x6BitmaskSolver(),
) {

    fun generate(random: Random = Random.Default): GeneratedFast6x6Puzzle {
        val solution = bitmaskSolver.generateSolvedGrid(random)
        val targetClues = random.nextInt(DEFAULT_MIN_CLUES, DEFAULT_MAX_CLUES + 1)

        val cells = solution.toIntArrayCopy()
        val order = IntArray(Fast6x6Geometry.CELL_COUNT) { it }
        shuffleInPlace(order, random)

        var currentClues = Fast6x6Geometry.CELL_COUNT
        for (pos in 0 until Fast6x6Geometry.CELL_COUNT) {
            if (currentClues <= targetClues) break

            val cellIndex = order[pos]
            val backup = cells[cellIndex]
            cells[cellIndex] = 0

            if (bitmaskSolver.hasUniqueSolution(cells)) {
                currentClues--
            } else {
                cells[cellIndex] = backup
            }
        }

        val puzzle = SudokuGrid6x6.fromIntArray(cells)
        return GeneratedFast6x6Puzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = currentClues,
        )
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
        const val DEFAULT_MIN_CLUES: Int = 12
        const val DEFAULT_MAX_CLUES: Int = 15
    }
}
