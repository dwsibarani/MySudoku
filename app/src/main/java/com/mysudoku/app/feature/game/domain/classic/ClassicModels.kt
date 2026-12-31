package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.model.Difficulty

data class CellCoord(
    val row: Int,
    val col: Int,
) {
    init {
        require(row in 0 until ClassicGeometry.GRID_SIZE) {
            "Row must be in 0..8, was $row"
        }
        require(col in 0 until ClassicGeometry.GRID_SIZE) {
            "Column must be in 0..8, was $col"
        }
    }

    val index: Int
        get() = row * ClassicGeometry.GRID_SIZE + col

    val box: Int
        get() = (row / ClassicGeometry.BOX_SIZE) * ClassicGeometry.BOX_SIZE +
            (col / ClassicGeometry.BOX_SIZE)

    val label: String
        get() = "R${row + 1}C${col + 1}"

    companion object {
        fun fromIndex(index: Int): CellCoord {
            require(index in 0 until ClassicGeometry.CELL_COUNT) {
                "Cell index must be in 0..80, was $index"
            }
            return CellCoord(
                row = index / ClassicGeometry.GRID_SIZE,
                col = index % ClassicGeometry.GRID_SIZE,
            )
        }
    }
}

enum class UnitType {
    ROW,
    COLUMN,
    BOX,
}

data class SudokuUnit(
    val type: UnitType,
    val index: Int,
) {
    init {
        require(index in 0 until ClassicGeometry.GRID_SIZE) {
            "Unit index must be in 0..8, was $index"
        }
    }

    val label: String
        get() = when (type) {
            UnitType.ROW -> "Row ${index + 1}"
            UnitType.COLUMN -> "Column ${index + 1}"
            UnitType.BOX -> "Box ${index + 1}"
        }
}

enum class LogicTechnique(
    val displayName: String,
    val weight: Int,
    val tier: Int,
) {
    NAKED_SINGLE(displayName = "Naked Single", weight = 10, tier = 1),
    HIDDEN_SINGLE(displayName = "Hidden Single", weight = 15, tier = 2),
    POINTING_PAIR_TRIPLE(displayName = "Pointing Pair/Triple", weight = 35, tier = 3),
    BOX_LINE_REDUCTION(displayName = "Box-Line Reduction", weight = 40, tier = 4),
    NAKED_PAIR(displayName = "Naked Pair", weight = 50, tier = 5),
    HIDDEN_PAIR(displayName = "Hidden Pair", weight = 60, tier = 6),
    NAKED_TRIPLE(displayName = "Naked Triple", weight = 70, tier = 7),
    X_WING(displayName = "X-Wing", weight = 90, tier = 8),
    XY_WING(displayName = "XY-Wing", weight = 110, tier = 9),
    ADVANCED_DEDUCTION(displayName = "Advanced Deduction", weight = 160, tier = 10),
}

enum class HintActionType {
    PLACE_DIGIT,
    ELIMINATE_CANDIDATES,
}

data class CandidateElimination(
    val cell: CellCoord,
    val digits: Set<Int>,
) {
    init {
        require(digits.isNotEmpty()) {
            "Eliminated digits must not be empty"
        }
        require(digits.all { it in 1..ClassicGeometry.GRID_SIZE }) {
            "All eliminated digits must be in 1..9, was $digits"
        }
    }
}

data class SmartHint(
    val technique: LogicTechnique,
    val actionType: HintActionType,
    val targetCell: CellCoord,
    val suggestedDigit: Int? = null,
    val eliminations: List<CandidateElimination> = emptyList(),
    val relatedCells: List<CellCoord> = emptyList(),
    val relatedUnits: List<SudokuUnit> = emptyList(),
    val title: String,
    val explanation: String,
) {
    init {
        if (suggestedDigit != null) {
            require(suggestedDigit in 1..ClassicGeometry.GRID_SIZE) {
                "Suggested digit must be in 1..9, was $suggestedDigit"
            }
        }
        when (actionType) {
            HintActionType.PLACE_DIGIT -> {
                require(suggestedDigit != null) {
                    "PLACE_DIGIT hint requires a non-null suggestedDigit in 1..9"
                }
            }

            HintActionType.ELIMINATE_CANDIDATES -> {
                require(eliminations.isNotEmpty()) {
                    "ELIMINATE_CANDIDATES hint requires at least one elimination"
                }
            }
        }
        require(title.isNotBlank()) { "Hint title must not be blank" }
        require(explanation.isNotBlank()) { "Hint explanation must not be blank" }
    }
}

sealed interface SmartHintResult {
    data class Found(val hint: SmartHint) : SmartHintResult
    data class BoardHasConflicts(val conflictingIndices: Set<Int>) : SmartHintResult
    data object BoardAlreadySolved : SmartHintResult
    data object NoValidSolution : SmartHintResult
}

data class ClassicSolveReport(
    val solved: Boolean,
    val solvedGrid: SudokuGrid9x9?,
    val clueCount: Int,
    val maxTechnique: LogicTechnique?,
    val techniqueCounts: Map<LogicTechnique, Int>,
    val totalScore: Int,
    val estimatedDifficulty: Difficulty,
)

data class GeneratedClassicPuzzle(
    val puzzle: SudokuGrid9x9,
    val solution: SudokuGrid9x9,
    val requestedDifficulty: Difficulty,
    val actualDifficulty: Difficulty,
    val maxTechnique: LogicTechnique?,
    val clueCount: Int,
    val score: Int,
) {
    val isExactDifficultyMatch: Boolean
        get() = requestedDifficulty == actualDifficulty
}
