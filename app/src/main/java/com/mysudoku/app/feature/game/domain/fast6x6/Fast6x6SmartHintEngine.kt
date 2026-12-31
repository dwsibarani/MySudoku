package com.mysudoku.app.feature.game.domain.fast6x6

class Fast6x6SmartHintEngine(
    private val bitmaskSolver: Fast6x6BitmaskSolver = Fast6x6BitmaskSolver(),
) {

    fun findNextStepHint(
        currentBoard: SudokuGrid6x6,
        knownSolution: SudokuGrid6x6? = null,
    ): Fast6x6SmartHintResult {
        val directConflicts = currentBoard.findConflictingIndices()
        if (directConflicts.isNotEmpty()) {
            return Fast6x6SmartHintResult.BoardHasConflicts(directConflicts)
        }

        if (currentBoard.isSolved) {
            return Fast6x6SmartHintResult.BoardAlreadySolved
        }

        val resolvedSolution = if (knownSolution != null) {
            if (!knownSolution.isSolved) {
                return Fast6x6SmartHintResult.NoValidSolution
            }
            val mismatched = LinkedHashSet<Int>()
            for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                val value = currentBoard[index]
                if (value != 0 && value != knownSolution[index]) {
                    mismatched.add(index)
                }
            }
            if (mismatched.isNotEmpty()) {
                return Fast6x6SmartHintResult.BoardHasConflicts(mismatched)
            }
            knownSolution
        } else {
            val solved = bitmaskSolver.solve(currentBoard)
                ?: return Fast6x6SmartHintResult.NoValidSolution
            if (!solved.isSolved) {
                return Fast6x6SmartHintResult.NoValidSolution
            }
            solved
        }

        val candidateMasks = IntArray(Fast6x6Geometry.CELL_COUNT) { idx ->
            currentBoard.validCandidatesMask(idx)
        }
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            if (currentBoard[index] == 0 && candidateMasks[index] == 0) {
                return Fast6x6SmartHintResult.NoValidSolution
            }
        }

        findNakedSingle(currentBoard, candidateMasks)?.let { hint ->
            return Fast6x6SmartHintResult.Found(hint)
        }
        findHiddenSingle(currentBoard, candidateMasks)?.let { hint ->
            return Fast6x6SmartHintResult.Found(hint)
        }
        findLockedCandidates(currentBoard, candidateMasks)?.let { hint ->
            return Fast6x6SmartHintResult.Found(hint)
        }
        findNakedPair(currentBoard, candidateMasks)?.let { hint ->
            return Fast6x6SmartHintResult.Found(hint)
        }

        val fallback = buildLogicalDeductionFallback(currentBoard, candidateMasks, resolvedSolution)
            ?: return Fast6x6SmartHintResult.NoValidSolution
        return Fast6x6SmartHintResult.Found(fallback)
    }

    private fun findNakedSingle(
        board: SudokuGrid6x6,
        candidateMasks: IntArray,
    ): Fast6x6SmartHint? {
        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val mask = candidateMasks[index]
            if (mask.countOneBits() == 1) {
                val digit = mask.countTrailingZeroBits() + 1
                val coord = Fast6x6CellCoord.fromIndex(index)
                return Fast6x6SmartHint(
                    technique = Fast6x6LogicTechnique.NAKED_SINGLE,
                    actionType = Fast6x6HintActionType.PLACE_DIGIT,
                    targetCell = coord,
                    suggestedDigit = digit,
                    relatedCells = listOf(coord),
                    relatedUnits = listOf(
                        Fast6x6Unit(Fast6x6UnitType.ROW, coord.row),
                        Fast6x6Unit(Fast6x6UnitType.COLUMN, coord.col),
                        Fast6x6Unit(Fast6x6UnitType.BOX, coord.box),
                    ),
                    title = Fast6x6LogicTechnique.NAKED_SINGLE.displayName,
                    explanation = "Only digit $digit can be placed at ${coord.label} based on its row, column, and box.",
                )
            }
        }
        return null
    }

    private fun findHiddenSingle(
        board: SudokuGrid6x6,
        candidateMasks: IntArray,
    ): Fast6x6SmartHint? {
        for (unit in ALL_UNITS) {
            val cells = Fast6x6Geometry.unitCells(unit)
            for (digit in 1..Fast6x6Geometry.GRID_SIZE) {
                val bit = Fast6x6Geometry.digitBit(digit)
                var matchCell = -1
                var matchCount = 0
                for (cell in cells) {
                    if (board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        matchCell = cell
                        matchCount++
                        if (matchCount > 1) break
                    }
                }
                if (matchCount == 1) {
                    val coord = Fast6x6CellCoord.fromIndex(matchCell)
                    return Fast6x6SmartHint(
                        technique = Fast6x6LogicTechnique.HIDDEN_SINGLE,
                        actionType = Fast6x6HintActionType.PLACE_DIGIT,
                        targetCell = coord,
                        suggestedDigit = digit,
                        relatedCells = listOf(coord),
                        relatedUnits = listOf(unit),
                        title = Fast6x6LogicTechnique.HIDDEN_SINGLE.displayName,
                        explanation = "Digit $digit can only be placed at ${coord.label} within ${unit.label}.",
                    )
                }
            }
        }
        return null
    }

    private fun findLockedCandidates(
        board: SudokuGrid6x6,
        candidateMasks: IntArray,
    ): Fast6x6SmartHint? {
        // Pointing: candidates for a digit inside a 2x3 box are confined to a single row or column.
        for (box in 0 until Fast6x6Geometry.GRID_SIZE) {
            val boxCells = Fast6x6Geometry.boxCells[box]
            val boxUnit = Fast6x6Unit(Fast6x6UnitType.BOX, box)

            for (digit in 1..Fast6x6Geometry.GRID_SIZE) {
                val bit = Fast6x6Geometry.digitBit(digit)
                val triggerCells = ArrayList<Int>(3)
                var commonRow = -1
                var sameRow = true
                var commonCol = -1
                var sameCol = true

                for (cell in boxCells) {
                    if (board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        triggerCells.add(cell)
                        val r = Fast6x6Geometry.rowOf[cell]
                        val c = Fast6x6Geometry.colOf[cell]
                        if (commonRow == -1) {
                            commonRow = r
                        } else if (commonRow != r) {
                            sameRow = false
                        }
                        if (commonCol == -1) {
                            commonCol = c
                        } else if (commonCol != c) {
                            sameCol = false
                        }
                    }
                }

                if (triggerCells.size < 2) continue

                if (sameRow && commonRow >= 0) {
                    val eliminations = ArrayList<Fast6x6CandidateElimination>()
                    for (cell in Fast6x6Geometry.rowCells[commonRow]) {
                        if (Fast6x6Geometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidateMasks[cell] and bit) != 0
                        ) {
                            eliminations.add(
                                Fast6x6CandidateElimination(
                                    cell = Fast6x6CellCoord.fromIndex(cell),
                                    digits = setOf(digit),
                                ),
                            )
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val rowUnit = Fast6x6Unit(Fast6x6UnitType.ROW, commonRow)
                        return Fast6x6SmartHint(
                            technique = Fast6x6LogicTechnique.LOCKED_CANDIDATES,
                            actionType = Fast6x6HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = triggerCells.map { Fast6x6CellCoord.fromIndex(it) },
                            relatedUnits = listOf(boxUnit, rowUnit),
                            title = Fast6x6LogicTechnique.LOCKED_CANDIDATES.displayName,
                            explanation = "Digit $digit in ${boxUnit.label} is locked to ${rowUnit.label}, so it can be eliminated from other cells in ${rowUnit.label}.",
                        )
                    }
                }

                if (sameCol && commonCol >= 0) {
                    val eliminations = ArrayList<Fast6x6CandidateElimination>()
                    for (cell in Fast6x6Geometry.colCells[commonCol]) {
                        if (Fast6x6Geometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidateMasks[cell] and bit) != 0
                        ) {
                            eliminations.add(
                                Fast6x6CandidateElimination(
                                    cell = Fast6x6CellCoord.fromIndex(cell),
                                    digits = setOf(digit),
                                ),
                            )
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val colUnit = Fast6x6Unit(Fast6x6UnitType.COLUMN, commonCol)
                        return Fast6x6SmartHint(
                            technique = Fast6x6LogicTechnique.LOCKED_CANDIDATES,
                            actionType = Fast6x6HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = triggerCells.map { Fast6x6CellCoord.fromIndex(it) },
                            relatedUnits = listOf(boxUnit, colUnit),
                            title = Fast6x6LogicTechnique.LOCKED_CANDIDATES.displayName,
                            explanation = "Digit $digit in ${boxUnit.label} is locked to ${colUnit.label}, so it can be eliminated from other cells in ${colUnit.label}.",
                        )
                    }
                }
            }
        }

        // Box-Line / Claiming: candidates for a digit inside a row or column are confined to a single box.
        for (lineUnit in LINE_UNITS) {
            val lineCells = Fast6x6Geometry.unitCells(lineUnit)
            for (digit in 1..Fast6x6Geometry.GRID_SIZE) {
                val bit = Fast6x6Geometry.digitBit(digit)
                val triggerCells = ArrayList<Int>(3)
                var commonBox = -1
                var sameBox = true

                for (cell in lineCells) {
                    if (board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        triggerCells.add(cell)
                        val b = Fast6x6Geometry.boxOf[cell]
                        if (commonBox == -1) {
                            commonBox = b
                        } else if (commonBox != b) {
                            sameBox = false
                        }
                    }
                }

                if (triggerCells.size < 2 || !sameBox || commonBox < 0) continue

                val eliminations = ArrayList<Fast6x6CandidateElimination>()
                for (cell in Fast6x6Geometry.boxCells[commonBox]) {
                    val isInLine = when (lineUnit.type) {
                        Fast6x6UnitType.ROW -> Fast6x6Geometry.rowOf[cell] == lineUnit.index
                        Fast6x6UnitType.COLUMN -> Fast6x6Geometry.colOf[cell] == lineUnit.index
                        Fast6x6UnitType.BOX -> true
                    }
                    if (!isInLine && board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        eliminations.add(
                            Fast6x6CandidateElimination(
                                cell = Fast6x6CellCoord.fromIndex(cell),
                                digits = setOf(digit),
                            ),
                        )
                    }
                }

                if (eliminations.isNotEmpty()) {
                    val boxUnit = Fast6x6Unit(Fast6x6UnitType.BOX, commonBox)
                    return Fast6x6SmartHint(
                        technique = Fast6x6LogicTechnique.LOCKED_CANDIDATES,
                        actionType = Fast6x6HintActionType.ELIMINATE_CANDIDATES,
                        targetCell = eliminations.first().cell,
                        suggestedDigit = digit,
                        eliminations = eliminations,
                        relatedCells = triggerCells.map { Fast6x6CellCoord.fromIndex(it) },
                        relatedUnits = listOf(lineUnit, boxUnit),
                        title = Fast6x6LogicTechnique.LOCKED_CANDIDATES.displayName,
                        explanation = "Digit $digit in ${lineUnit.label} must lie inside ${boxUnit.label}, so it can be eliminated from other cells in ${boxUnit.label}.",
                    )
                }
            }
        }

        return null
    }

    private fun findNakedPair(
        board: SudokuGrid6x6,
        candidateMasks: IntArray,
    ): Fast6x6SmartHint? {
        for (unit in ALL_UNITS) {
            val cells = Fast6x6Geometry.unitCells(unit)
            val biValueCells = ArrayList<Int>(Fast6x6Geometry.GRID_SIZE)
            for (cell in cells) {
                if (board[cell] == 0 && candidateMasks[cell].countOneBits() == 2) {
                    biValueCells.add(cell)
                }
            }
            if (biValueCells.size < 2) continue

            for (i in 0 until biValueCells.size - 1) {
                val firstCell = biValueCells[i]
                val pairMask = candidateMasks[firstCell]
                for (j in i + 1 until biValueCells.size) {
                    val secondCell = biValueCells[j]
                    if (candidateMasks[secondCell] != pairMask) continue

                    val eliminations = ArrayList<Fast6x6CandidateElimination>()
                    for (cell in cells) {
                        if (cell == firstCell || cell == secondCell || board[cell] != 0) continue
                        val overlap = candidateMasks[cell] and pairMask
                        if (overlap != 0) {
                            eliminations.add(
                                Fast6x6CandidateElimination(
                                    cell = Fast6x6CellCoord.fromIndex(cell),
                                    digits = Fast6x6Geometry.maskToDigits(overlap),
                                ),
                            )
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val firstCoord = Fast6x6CellCoord.fromIndex(firstCell)
                        val secondCoord = Fast6x6CellCoord.fromIndex(secondCell)
                        val pairDigits = Fast6x6Geometry.maskToDigits(pairMask)
                            .joinToString(separator = " and ")
                        return Fast6x6SmartHint(
                            technique = Fast6x6LogicTechnique.NAKED_PAIR,
                            actionType = Fast6x6HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = null,
                            eliminations = eliminations,
                            relatedCells = listOf(firstCoord, secondCoord),
                            relatedUnits = listOf(unit),
                            title = Fast6x6LogicTechnique.NAKED_PAIR.displayName,
                            explanation = "${firstCoord.label} and ${secondCoord.label} form a Naked Pair ($pairDigits) in ${unit.label}, eliminating those candidates from other cells in ${unit.label}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun buildLogicalDeductionFallback(
        board: SudokuGrid6x6,
        candidateMasks: IntArray,
        solution: SudokuGrid6x6,
    ): Fast6x6SmartHint? {
        var bestCell = -1
        var bestCount = Int.MAX_VALUE

        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val count = candidateMasks[index].countOneBits()
            if (count in 1 until bestCount) {
                bestCount = count
                bestCell = index
                if (count == 1) break
            }
        }
        if (bestCell < 0) return null

        val digit = solution[bestCell]
        if (digit !in 1..Fast6x6Geometry.GRID_SIZE) return null

        val coord = Fast6x6CellCoord.fromIndex(bestCell)
        return Fast6x6SmartHint(
            technique = Fast6x6LogicTechnique.LOGICAL_DEDUCTION,
            actionType = Fast6x6HintActionType.PLACE_DIGIT,
            targetCell = coord,
            suggestedDigit = digit,
            relatedCells = listOf(coord),
            relatedUnits = listOf(
                Fast6x6Unit(Fast6x6UnitType.ROW, coord.row),
                Fast6x6Unit(Fast6x6UnitType.COLUMN, coord.col),
                Fast6x6Unit(Fast6x6UnitType.BOX, coord.box),
            ),
            title = Fast6x6LogicTechnique.LOGICAL_DEDUCTION.displayName,
            explanation = "Logical candidate elimination shows digit $digit must be placed at ${coord.label}.",
        )
    }

    private companion object {
        val LINE_UNITS: List<Fast6x6Unit> = buildList(Fast6x6Geometry.GRID_SIZE * 2) {
            for (index in 0 until Fast6x6Geometry.GRID_SIZE) {
                add(Fast6x6Unit(Fast6x6UnitType.ROW, index))
            }
            for (index in 0 until Fast6x6Geometry.GRID_SIZE) {
                add(Fast6x6Unit(Fast6x6UnitType.COLUMN, index))
            }
        }

        val ALL_UNITS: List<Fast6x6Unit> = buildList(Fast6x6Geometry.GRID_SIZE * 3) {
            addAll(LINE_UNITS)
            for (index in 0 until Fast6x6Geometry.GRID_SIZE) {
                add(Fast6x6Unit(Fast6x6UnitType.BOX, index))
            }
        }
    }
}
