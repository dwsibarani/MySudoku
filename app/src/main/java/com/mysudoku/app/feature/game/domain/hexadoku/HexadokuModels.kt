package com.mysudoku.app.feature.game.domain.hexadoku

data class HexadokuCellCoord(
    val row: Int,
    val col: Int,
) {
    init {
        require(row in 0 until HexadokuGeometry.GRID_SIZE) {
            "Row must be in 0..15, was $row"
        }
        require(col in 0 until HexadokuGeometry.GRID_SIZE) {
            "Column must be in 0..15, was $col"
        }
    }

    val index: Int
        get() = row * HexadokuGeometry.GRID_SIZE + col

    val box: Int
        get() = (row / HexadokuGeometry.BOX_SIZE) * HexadokuGeometry.BOX_SIZE +
            (col / HexadokuGeometry.BOX_SIZE)

    val label: String
        get() = "R${row + 1}C${col + 1}"

    companion object {
        fun fromIndex(index: Int): HexadokuCellCoord {
            require(index in 0 until HexadokuGeometry.CELL_COUNT) {
                "Cell index must be in 0..255, was $index"
            }
            return HexadokuCellCoord(
                row = index / HexadokuGeometry.GRID_SIZE,
                col = index % HexadokuGeometry.GRID_SIZE,
            )
        }
    }
}

enum class HexadokuUnitType {
    ROW,
    COLUMN,
    BOX,
}

data class HexadokuUnit(
    val type: HexadokuUnitType,
    val index: Int,
) {
    init {
        require(index in 0 until HexadokuGeometry.GRID_SIZE) {
            "Unit index must be in 0..15, was $index"
        }
    }

    val label: String
        get() = when (type) {
            HexadokuUnitType.ROW -> "Row ${index + 1}"
            HexadokuUnitType.COLUMN -> "Column ${index + 1}"
            HexadokuUnitType.BOX -> "Box ${index + 1}"
        }
}

enum class HexadokuLogicTechnique(
    val displayName: String,
) {
    NAKED_SINGLE(displayName = "Naked Single"),
    HIDDEN_SINGLE(displayName = "Hidden Single"),
    LOCKED_CANDIDATES(displayName = "Locked Candidates"),
    NAKED_PAIR(displayName = "Naked Pair"),
    LOGICAL_DEDUCTION(displayName = "Logical Deduction"),
}

enum class HexadokuHintActionType {
    PLACE_SYMBOL,
    ELIMINATE_CANDIDATES,
}

data class HexadokuCandidateElimination(
    val cell: HexadokuCellCoord,
    val values: Set<Int>,
) {
    init {
        require(values.isNotEmpty()) {
            "Eliminated values must not be empty"
        }
        require(values.all { it in 1..HexadokuGeometry.GRID_SIZE }) {
            "All eliminated values must be in 1..16, was $values"
        }
    }
}

data class HexadokuSmartHint(
    val technique: HexadokuLogicTechnique,
    val actionType: HexadokuHintActionType,
    val targetCell: HexadokuCellCoord,
    val suggestedValue: Int? = null,
    val eliminations: List<HexadokuCandidateElimination> = emptyList(),
    val relatedCells: List<HexadokuCellCoord> = emptyList(),
    val relatedUnits: List<HexadokuUnit> = emptyList(),
    val title: String,
    val explanation: String,
) {
    init {
        if (suggestedValue != null) {
            require(suggestedValue in 1..HexadokuGeometry.GRID_SIZE) {
                "Suggested value must be in 1..16, was $suggestedValue"
            }
        }
        when (actionType) {
            HexadokuHintActionType.PLACE_SYMBOL -> {
                require(suggestedValue != null) {
                    "PLACE_SYMBOL hint requires a non-null suggestedValue in 1..16"
                }
            }

            HexadokuHintActionType.ELIMINATE_CANDIDATES -> {
                require(eliminations.isNotEmpty()) {
                    "ELIMINATE_CANDIDATES hint requires at least one elimination"
                }
            }
        }
        require(title.isNotBlank()) { "Hint title must not be blank" }
        require(explanation.isNotBlank()) { "Hint explanation must not be blank" }
    }
}

sealed interface HexadokuSmartHintResult {
    data class Found(val hint: HexadokuSmartHint) : HexadokuSmartHintResult
    data class BoardHasConflicts(val conflictingIndices: Set<Int>) : HexadokuSmartHintResult
    data object BoardAlreadySolved : HexadokuSmartHintResult
    data object NoValidSolution : HexadokuSmartHintResult
}

data class GeneratedHexadokuPuzzle(
    val puzzle: SudokuGrid16x16,
    val solution: SudokuGrid16x16,
    val clueCount: Int,
) {
    init {
        require(clueCount in 0..HexadokuGeometry.CELL_COUNT) {
            "Clue count must be in 0..256, was $clueCount"
        }
    }
}

enum class HexadokuSearchStatus {
    EXACT,
    BUDGET_EXCEEDED,
}

data class HexadokuSolutionCountResult(
    val count: Int,
    val status: HexadokuSearchStatus,
) {
    init {
        require(count >= 0) {
            "Solution count must be non-negative, was $count"
        }
    }

    val isProvenUnique: Boolean
        get() = status == HexadokuSearchStatus.EXACT && count == 1
}
