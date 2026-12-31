package com.mysudoku.app.feature.game.domain.hexadoku

class HexadokuSmartHintEngine(
    private val bitmaskSolver: HexadokuBitmaskSolver = HexadokuBitmaskSolver(),
) {

    fun findNextStepHint(
        currentBoard: SudokuGrid16x16,
        knownSolution: SudokuGrid16x16? = null,
    ): HexadokuSmartHintResult {
        val directConflicts = currentBoard.findConflictingIndices()
        if (directConflicts.isNotEmpty()) {
            return HexadokuSmartHintResult.BoardHasConflicts(directConflicts)
        }

        if (currentBoard.isSolved) {
            return HexadokuSmartHintResult.BoardAlreadySolved
        }

        val resolvedSolution = if (knownSolution != null) {
            if (!knownSolution.isSolved) {
                return HexadokuSmartHintResult.NoValidSolution
            }
            val mismatched = LinkedHashSet<Int>()
            for (index in 0 until HexadokuGeometry.CELL_COUNT) {
                val value = currentBoard[index]
                if (value != 0 && value != knownSolution[index]) {
                    mismatched.add(index)
                }
            }
            if (mismatched.isNotEmpty()) {
                return HexadokuSmartHintResult.BoardHasConflicts(mismatched)
            }
            knownSolution
        } else {
            val solved = bitmaskSolver.solve(currentBoard)
                ?: return HexadokuSmartHintResult.NoValidSolution
            if (!solved.isSolved) {
                return HexadokuSmartHintResult.NoValidSolution
            }
            solved
        }

        val candidateMasks = IntArray(HexadokuGeometry.CELL_COUNT) { idx ->
            currentBoard.validCandidatesMask(idx)
        }
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            if (currentBoard[index] == 0 && candidateMasks[index] == 0) {
                return HexadokuSmartHintResult.NoValidSolution
            }
        }

        findNakedSingle(currentBoard, candidateMasks)?.let { hint ->
            return HexadokuSmartHintResult.Found(hint)
        }
        findHiddenSingle(currentBoard, candidateMasks)?.let { hint ->
            return HexadokuSmartHintResult.Found(hint)
        }
        findLockedCandidates(currentBoard, candidateMasks)?.let { hint ->
            return HexadokuSmartHintResult.Found(hint)
        }
        findNakedPair(currentBoard, candidateMasks)?.let { hint ->
            return HexadokuSmartHintResult.Found(hint)
        }

        val fallback = buildLogicalDeductionFallback(currentBoard, candidateMasks, resolvedSolution)
            ?: return HexadokuSmartHintResult.NoValidSolution
        return HexadokuSmartHintResult.Found(fallback)
    }

    private fun findNakedSingle(
        board: SudokuGrid16x16,
        candidateMasks: IntArray,
    ): HexadokuSmartHint? {
        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val mask = candidateMasks[index]
            if (mask.countOneBits() == 1) {
                val value = mask.countTrailingZeroBits() + 1
                val symbol = HexadokuGeometry.valueToSymbol(value)
                val coord = HexadokuCellCoord.fromIndex(index)
                return HexadokuSmartHint(
                    technique = HexadokuLogicTechnique.NAKED_SINGLE,
                    actionType = HexadokuHintActionType.PLACE_SYMBOL,
                    targetCell = coord,
                    suggestedValue = value,
                    relatedCells = listOf(coord),
                    relatedUnits = listOf(
                        HexadokuUnit(HexadokuUnitType.ROW, coord.row),
                        HexadokuUnit(HexadokuUnitType.COLUMN, coord.col),
                        HexadokuUnit(HexadokuUnitType.BOX, coord.box),
                    ),
                    title = HexadokuLogicTechnique.NAKED_SINGLE.displayName,
                    explanation = "Only symbol $symbol can be placed at ${coord.label} based on its row, column, and box.",
                )
            }
        }
        return null
    }

    private fun findHiddenSingle(
        board: SudokuGrid16x16,
        candidateMasks: IntArray,
    ): HexadokuSmartHint? {
        for (unit in ALL_UNITS) {
            val cells = HexadokuGeometry.unitCells(unit)
            for (value in 1..HexadokuGeometry.GRID_SIZE) {
                val bit = HexadokuGeometry.symbolBit(value)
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
                    val coord = HexadokuCellCoord.fromIndex(matchCell)
                    val symbol = HexadokuGeometry.valueToSymbol(value)
                    return HexadokuSmartHint(
                        technique = HexadokuLogicTechnique.HIDDEN_SINGLE,
                        actionType = HexadokuHintActionType.PLACE_SYMBOL,
                        targetCell = coord,
                        suggestedValue = value,
                        relatedCells = listOf(coord),
                        relatedUnits = listOf(unit),
                        title = HexadokuLogicTechnique.HIDDEN_SINGLE.displayName,
                        explanation = "Symbol $symbol can only be placed at ${coord.label} within ${unit.label}.",
                    )
                }
            }
        }
        return null
    }

    private fun findLockedCandidates(
        board: SudokuGrid16x16,
        candidateMasks: IntArray,
    ): HexadokuSmartHint? {
        // Pointing: candidates for a symbol inside a 4x4 box are confined to a single row or column.
        for (box in 0 until HexadokuGeometry.GRID_SIZE) {
            val boxCells = HexadokuGeometry.boxCells[box]
            val boxUnit = HexadokuUnit(HexadokuUnitType.BOX, box)

            for (value in 1..HexadokuGeometry.GRID_SIZE) {
                val bit = HexadokuGeometry.symbolBit(value)
                val triggerCells = ArrayList<Int>(HexadokuGeometry.BOX_SIZE)
                var commonRow = -1
                var sameRow = true
                var commonCol = -1
                var sameCol = true

                for (cell in boxCells) {
                    if (board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        triggerCells.add(cell)
                        val r = HexadokuGeometry.rowOf[cell]
                        val c = HexadokuGeometry.colOf[cell]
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
                val symbol = HexadokuGeometry.valueToSymbol(value)

                if (sameRow && commonRow >= 0) {
                    val eliminations = ArrayList<HexadokuCandidateElimination>()
                    for (cell in HexadokuGeometry.rowCells[commonRow]) {
                        if (HexadokuGeometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidateMasks[cell] and bit) != 0
                        ) {
                            eliminations.add(
                                HexadokuCandidateElimination(
                                    cell = HexadokuCellCoord.fromIndex(cell),
                                    values = setOf(value),
                                ),
                            )
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val rowUnit = HexadokuUnit(HexadokuUnitType.ROW, commonRow)
                        return HexadokuSmartHint(
                            technique = HexadokuLogicTechnique.LOCKED_CANDIDATES,
                            actionType = HexadokuHintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedValue = value,
                            eliminations = eliminations,
                            relatedCells = triggerCells.map { HexadokuCellCoord.fromIndex(it) },
                            relatedUnits = listOf(boxUnit, rowUnit),
                            title = HexadokuLogicTechnique.LOCKED_CANDIDATES.displayName,
                            explanation = "Symbol $symbol in ${boxUnit.label} is locked to ${rowUnit.label}, so it can be eliminated from other cells in ${rowUnit.label}.",
                        )
                    }
                }

                if (sameCol && commonCol >= 0) {
                    val eliminations = ArrayList<HexadokuCandidateElimination>()
                    for (cell in HexadokuGeometry.colCells[commonCol]) {
                        if (HexadokuGeometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidateMasks[cell] and bit) != 0
                        ) {
                            eliminations.add(
                                HexadokuCandidateElimination(
                                    cell = HexadokuCellCoord.fromIndex(cell),
                                    values = setOf(value),
                                ),
                            )
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val colUnit = HexadokuUnit(HexadokuUnitType.COLUMN, commonCol)
                        return HexadokuSmartHint(
                            technique = HexadokuLogicTechnique.LOCKED_CANDIDATES,
                            actionType = HexadokuHintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedValue = value,
                            eliminations = eliminations,
                            relatedCells = triggerCells.map { HexadokuCellCoord.fromIndex(it) },
                            relatedUnits = listOf(boxUnit, colUnit),
                            title = HexadokuLogicTechnique.LOCKED_CANDIDATES.displayName,
                            explanation = "Symbol $symbol in ${boxUnit.label} is locked to ${colUnit.label}, so it can be eliminated from other cells in ${colUnit.label}.",
                        )
                    }
                }
            }
        }

        // Box-Line / Claiming: candidates for a symbol inside a row or column are confined to a single box.
        for (lineUnit in LINE_UNITS) {
            val lineCells = HexadokuGeometry.unitCells(lineUnit)
            for (value in 1..HexadokuGeometry.GRID_SIZE) {
                val bit = HexadokuGeometry.symbolBit(value)
                val triggerCells = ArrayList<Int>(HexadokuGeometry.BOX_SIZE)
                var commonBox = -1
                var sameBox = true

                for (cell in lineCells) {
                    if (board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        triggerCells.add(cell)
                        val b = HexadokuGeometry.boxOf[cell]
                        if (commonBox == -1) {
                            commonBox = b
                        } else if (commonBox != b) {
                            sameBox = false
                        }
                    }
                }

                if (triggerCells.size < 2 || !sameBox || commonBox < 0) continue

                val eliminations = ArrayList<HexadokuCandidateElimination>()
                for (cell in HexadokuGeometry.boxCells[commonBox]) {
                    val isInLine = when (lineUnit.type) {
                        HexadokuUnitType.ROW -> HexadokuGeometry.rowOf[cell] == lineUnit.index
                        HexadokuUnitType.COLUMN -> HexadokuGeometry.colOf[cell] == lineUnit.index
                        HexadokuUnitType.BOX -> true
                    }
                    if (!isInLine && board[cell] == 0 && (candidateMasks[cell] and bit) != 0) {
                        eliminations.add(
                            HexadokuCandidateElimination(
                                cell = HexadokuCellCoord.fromIndex(cell),
                                values = setOf(value),
                            ),
                        )
                    }
                }

                if (eliminations.isNotEmpty()) {
                    val boxUnit = HexadokuUnit(HexadokuUnitType.BOX, commonBox)
                    val symbol = HexadokuGeometry.valueToSymbol(value)
                    return HexadokuSmartHint(
                        technique = HexadokuLogicTechnique.LOCKED_CANDIDATES,
                        actionType = HexadokuHintActionType.ELIMINATE_CANDIDATES,
                        targetCell = eliminations.first().cell,
                        suggestedValue = value,
                        eliminations = eliminations,
                        relatedCells = triggerCells.map { HexadokuCellCoord.fromIndex(it) },
                        relatedUnits = listOf(lineUnit, boxUnit),
                        title = HexadokuLogicTechnique.LOCKED_CANDIDATES.displayName,
                        explanation = "Symbol $symbol in ${lineUnit.label} must lie inside ${boxUnit.label}, so it can be eliminated from other cells in ${boxUnit.label}.",
                    )
                }
            }
        }

        return null
    }

    private fun findNakedPair(
        board: SudokuGrid16x16,
        candidateMasks: IntArray,
    ): HexadokuSmartHint? {
        for (unit in ALL_UNITS) {
            val cells = HexadokuGeometry.unitCells(unit)
            val biValueCells = ArrayList<Int>(HexadokuGeometry.GRID_SIZE)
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

                    val eliminations = ArrayList<HexadokuCandidateElimination>()
                    for (cell in cells) {
                        if (cell == firstCell || cell == secondCell || board[cell] != 0) continue
                        val overlap = candidateMasks[cell] and pairMask
                        if (overlap != 0) {
                            eliminations.add(
                                HexadokuCandidateElimination(
                                    cell = HexadokuCellCoord.fromIndex(cell),
                                    values = HexadokuGeometry.maskToValues(overlap),
                                ),
                            )
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val firstCoord = HexadokuCellCoord.fromIndex(firstCell)
                        val secondCoord = HexadokuCellCoord.fromIndex(secondCell)
                        val pairSymbols = HexadokuGeometry.maskToValues(pairMask)
                            .joinToString(separator = " and ") { HexadokuGeometry.valueToSymbol(it) }
                        return HexadokuSmartHint(
                            technique = HexadokuLogicTechnique.NAKED_PAIR,
                            actionType = HexadokuHintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedValue = null,
                            eliminations = eliminations,
                            relatedCells = listOf(firstCoord, secondCoord),
                            relatedUnits = listOf(unit),
                            title = HexadokuLogicTechnique.NAKED_PAIR.displayName,
                            explanation = "${firstCoord.label} and ${secondCoord.label} form a Naked Pair ($pairSymbols) in ${unit.label}, eliminating those candidates from other cells in ${unit.label}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun buildLogicalDeductionFallback(
        board: SudokuGrid16x16,
        candidateMasks: IntArray,
        solution: SudokuGrid16x16,
    ): HexadokuSmartHint? {
        var bestCell = -1
        var bestCount = Int.MAX_VALUE

        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val count = candidateMasks[index].countOneBits()
            if (count in 1 until bestCount) {
                bestCount = count
                bestCell = index
                if (count == 1) break
            }
        }
        if (bestCell < 0) return null

        val value = solution[bestCell]
        if (value !in 1..HexadokuGeometry.GRID_SIZE) return null

        val coord = HexadokuCellCoord.fromIndex(bestCell)
        val symbol = HexadokuGeometry.valueToSymbol(value)
        return HexadokuSmartHint(
            technique = HexadokuLogicTechnique.LOGICAL_DEDUCTION,
            actionType = HexadokuHintActionType.PLACE_SYMBOL,
            targetCell = coord,
            suggestedValue = value,
            relatedCells = listOf(coord),
            relatedUnits = listOf(
                HexadokuUnit(HexadokuUnitType.ROW, coord.row),
                HexadokuUnit(HexadokuUnitType.COLUMN, coord.col),
                HexadokuUnit(HexadokuUnitType.BOX, coord.box),
            ),
            title = HexadokuLogicTechnique.LOGICAL_DEDUCTION.displayName,
            explanation = "Logical candidate elimination shows symbol $symbol must be placed at ${coord.label}.",
        )
    }

    private companion object {
        val LINE_UNITS: List<HexadokuUnit> = buildList(HexadokuGeometry.GRID_SIZE * 2) {
            for (index in 0 until HexadokuGeometry.GRID_SIZE) {
                add(HexadokuUnit(HexadokuUnitType.ROW, index))
            }
            for (index in 0 until HexadokuGeometry.GRID_SIZE) {
                add(HexadokuUnit(HexadokuUnitType.COLUMN, index))
            }
        }

        val ALL_UNITS: List<HexadokuUnit> = buildList(HexadokuGeometry.GRID_SIZE * 3) {
            addAll(LINE_UNITS)
            for (index in 0 until HexadokuGeometry.GRID_SIZE) {
                add(HexadokuUnit(HexadokuUnitType.BOX, index))
            }
        }
    }
}
