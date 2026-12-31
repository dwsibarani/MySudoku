package com.mysudoku.app.feature.game.domain.fast6x6

data class Fast6x6CellCoord(
    val row: Int,
    val col: Int,
) {
    init {
        require(row in 0 until Fast6x6Geometry.GRID_SIZE) {
            "Row must be in 0..5, was $row"
        }
        require(col in 0 until Fast6x6Geometry.GRID_SIZE) {
            "Column must be in 0..5, was $col"
        }
    }

    val index: Int
        get() = row * Fast6x6Geometry.GRID_SIZE + col

    val box: Int
        get() = (row / Fast6x6Geometry.BOX_ROWS) * 2 + (col / Fast6x6Geometry.BOX_COLS)

    val label: String
        get() = "R${row + 1}C${col + 1}"

    companion object {
        fun fromIndex(index: Int): Fast6x6CellCoord {
            require(index in 0 until Fast6x6Geometry.CELL_COUNT) {
                "Cell index must be in 0..35, was $index"
            }
            return Fast6x6CellCoord(
                row = index / Fast6x6Geometry.GRID_SIZE,
                col = index % Fast6x6Geometry.GRID_SIZE,
            )
        }
    }
}

enum class Fast6x6UnitType {
    ROW,
    COLUMN,
    BOX,
}

data class Fast6x6Unit(
    val type: Fast6x6UnitType,
    val index: Int,
) {
    init {
        require(index in 0 until Fast6x6Geometry.GRID_SIZE) {
            "Unit index must be in 0..5, was $index"
        }
    }

    val label: String
        get() = when (type) {
            Fast6x6UnitType.ROW -> "Row ${index + 1}"
            Fast6x6UnitType.COLUMN -> "Column ${index + 1}"
            Fast6x6UnitType.BOX -> "Box ${index + 1}"
        }
}

enum class Fast6x6LogicTechnique(
    val displayName: String,
) {
    NAKED_SINGLE(displayName = "Naked Single"),
    HIDDEN_SINGLE(displayName = "Hidden Single"),
    LOCKED_CANDIDATES(displayName = "Locked Candidates"),
    NAKED_PAIR(displayName = "Naked Pair"),
    LOGICAL_DEDUCTION(displayName = "Logical Deduction"),
}

enum class Fast6x6HintActionType {
    PLACE_DIGIT,
    ELIMINATE_CANDIDATES,
}

data class Fast6x6CandidateElimination(
    val cell: Fast6x6CellCoord,
    val digits: Set<Int>,
) {
    init {
        require(digits.isNotEmpty()) {
            "Eliminated digits must not be empty"
        }
        require(digits.all { it in 1..Fast6x6Geometry.GRID_SIZE }) {
            "All eliminated digits must be in 1..6, was $digits"
        }
    }
}

data class Fast6x6SmartHint(
    val technique: Fast6x6LogicTechnique,
    val actionType: Fast6x6HintActionType,
    val targetCell: Fast6x6CellCoord,
    val suggestedDigit: Int? = null,
    val eliminations: List<Fast6x6CandidateElimination> = emptyList(),
    val relatedCells: List<Fast6x6CellCoord> = emptyList(),
    val relatedUnits: List<Fast6x6Unit> = emptyList(),
    val title: String,
    val explanation: String,
) {
    init {
        if (suggestedDigit != null) {
            require(suggestedDigit in 1..Fast6x6Geometry.GRID_SIZE) {
                "Suggested digit must be in 1..6, was $suggestedDigit"
            }
        }
        when (actionType) {
            Fast6x6HintActionType.PLACE_DIGIT -> {
                require(suggestedDigit != null) {
                    "PLACE_DIGIT hint requires a non-null suggestedDigit in 1..6"
                }
            }

            Fast6x6HintActionType.ELIMINATE_CANDIDATES -> {
                require(eliminations.isNotEmpty()) {
                    "ELIMINATE_CANDIDATES hint requires at least one elimination"
                }
            }
        }
        require(title.isNotBlank()) { "Hint title must not be blank" }
        require(explanation.isNotBlank()) { "Hint explanation must not be blank" }
    }
}

sealed interface Fast6x6SmartHintResult {
    data class Found(val hint: Fast6x6SmartHint) : Fast6x6SmartHintResult
    data class BoardHasConflicts(val conflictingIndices: Set<Int>) : Fast6x6SmartHintResult
    data object BoardAlreadySolved : Fast6x6SmartHintResult
    data object NoValidSolution : Fast6x6SmartHintResult
}

data class GeneratedFast6x6Puzzle(
    val puzzle: SudokuGrid6x6,
    val solution: SudokuGrid6x6,
    val clueCount: Int,
) {
    init {
        require(clueCount in 0..Fast6x6Geometry.CELL_COUNT) {
            "Clue count must be in 0..36, was $clueCount"
        }
    }
}
