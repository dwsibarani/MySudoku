package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.model.Difficulty

class ClassicHumanSolver(
    private val fastSolver: FastBitmaskSolver = FastBitmaskSolver(),
) {

    fun solveAndGrade(grid: SudokuGrid9x9): ClassicSolveReport {
        val clueCount = grid.filledCount
        if (grid.hasConflicts) {
            return ClassicSolveReport(
                solved = false,
                solvedGrid = null,
                clueCount = clueCount,
                maxTechnique = null,
                techniqueCounts = emptyMap(),
                totalScore = 0,
                estimatedDifficulty = Difficulty.EXTREME,
            )
        }

        if (grid.isSolved) {
            return ClassicSolveReport(
                solved = true,
                solvedGrid = grid,
                clueCount = clueCount,
                maxTechnique = null,
                techniqueCounts = emptyMap(),
                totalScore = 0,
                estimatedDifficulty = Difficulty.BEGINNER,
            )
        }

        val board = grid.toIntArrayCopy()
        val candidates = buildCandidateMasks(board)
        val counts = LinkedHashMap<LogicTechnique, Int>()
        var filledCount = clueCount
        var maxTechnique: LogicTechnique? = null
        var totalScore = 0
        var cachedSolution: SudokuGrid9x9? = null
        var steps = 0

        fun recordTechnique(technique: LogicTechnique) {
            counts[technique] = (counts[technique] ?: 0) + 1
            if (maxTechnique == null || technique.ordinal > maxTechnique!!.ordinal) {
                maxTechnique = technique
            }
            totalScore += technique.weight
        }

        while (filledCount < ClassicGeometry.CELL_COUNT && steps < MAX_SOLVE_STEPS) {
            steps++
            if (hasEmptyCellWithoutCandidates(board, candidates)) {
                break
            }

            val step = findNextTechniqueStep(board, candidates)
            if (step != null) {
                when (step.actionType) {
                    HintActionType.PLACE_DIGIT -> {
                        val digit = requireNotNull(step.suggestedDigit)
                        applyPlacement(board, candidates, step.targetCell.index, digit)
                        filledCount++
                        recordTechnique(step.technique)
                    }

                    HintActionType.ELIMINATE_CANDIDATES -> {
                        val changed = applyEliminations(candidates, step.eliminations)
                        if (!changed) break
                        recordTechnique(step.technique)
                    }
                }
                continue
            }

            val contradictionEliminated = tryBoundedContradictionElimination(board, candidates)
            if (contradictionEliminated) {
                recordTechnique(LogicTechnique.ADVANCED_DEDUCTION)
                continue
            }

            val solution = cachedSolution ?: fastSolver.solve(SudokuGrid9x9.fromIntArray(board)).also {
                cachedSolution = it
            } ?: break

            val mrvCell = findMrvEmptyCell(board, candidates)
            if (mrvCell < 0) break

            val digit = solution[mrvCell]
            if (digit == 0 || (candidates[mrvCell] and ClassicGeometry.digitBit(digit)) == 0) {
                break
            }

            applyPlacement(board, candidates, mrvCell, digit)
            filledCount++
            recordTechnique(LogicTechnique.ADVANCED_DEDUCTION)
        }

        val finalGrid = if (filledCount == ClassicGeometry.CELL_COUNT) {
            SudokuGrid9x9.fromIntArray(board)
        } else {
            null
        }
        val solved = finalGrid != null && finalGrid.isSolved
        val difficulty = estimateDifficulty(
            solved = solved,
            clueCount = clueCount,
            maxTechnique = maxTechnique,
            techniqueCounts = counts,
            totalScore = totalScore,
        )

        return ClassicSolveReport(
            solved = solved,
            solvedGrid = if (solved) finalGrid else null,
            clueCount = clueCount,
            maxTechnique = maxTechnique,
            techniqueCounts = counts.toMap(),
            totalScore = totalScore,
            estimatedDifficulty = difficulty,
        )
    }

    internal fun buildCandidateMasks(board: IntArray): IntArray {
        val rowMask = IntArray(ClassicGeometry.GRID_SIZE)
        val colMask = IntArray(ClassicGeometry.GRID_SIZE)
        val boxMask = IntArray(ClassicGeometry.GRID_SIZE)

        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val value = board[index]
            if (value != 0) {
                val bit = ClassicGeometry.digitBit(value)
                rowMask[ClassicGeometry.rowOf[index]] = rowMask[ClassicGeometry.rowOf[index]] or bit
                colMask[ClassicGeometry.colOf[index]] = colMask[ClassicGeometry.colOf[index]] or bit
                boxMask[ClassicGeometry.boxOf[index]] = boxMask[ClassicGeometry.boxOf[index]] or bit
            }
        }

        val candidates = IntArray(ClassicGeometry.CELL_COUNT)
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (board[index] == 0) {
                val used = rowMask[ClassicGeometry.rowOf[index]] or
                    colMask[ClassicGeometry.colOf[index]] or
                    boxMask[ClassicGeometry.boxOf[index]]
                candidates[index] = ClassicGeometry.ALL_DIGITS_MASK and used.inv()
            }
        }
        return candidates
    }

    internal fun applyPlacement(
        board: IntArray,
        candidates: IntArray,
        cellIndex: Int,
        digit: Int,
    ) {
        board[cellIndex] = digit
        candidates[cellIndex] = 0
        val clearMask = ClassicGeometry.digitBit(digit).inv()
        for (peer in ClassicGeometry.peersOf[cellIndex]) {
            candidates[peer] = candidates[peer] and clearMask
        }
    }

    internal fun applyEliminations(
        candidates: IntArray,
        eliminations: List<CandidateElimination>,
    ): Boolean {
        var changed = false
        for (elimination in eliminations) {
            val index = elimination.cell.index
            var removeMask = 0
            for (digit in elimination.digits) {
                removeMask = removeMask or ClassicGeometry.digitBit(digit)
            }
            val before = candidates[index]
            val after = before and removeMask.inv()
            if (after != before) {
                candidates[index] = after
                changed = true
            }
        }
        return changed
    }

    internal fun findNextTechniqueStep(
        board: IntArray,
        candidates: IntArray,
    ): SmartHint? {
        findNakedSingle(board, candidates)?.let { return it }
        findHiddenSingle(board, candidates)?.let { return it }
        findPointingPairTriple(board, candidates)?.let { return it }
        findBoxLineReduction(board, candidates)?.let { return it }
        findNakedPair(board, candidates)?.let { return it }
        findHiddenPair(board, candidates)?.let { return it }
        findNakedTriple(board, candidates)?.let { return it }
        findXWing(board, candidates)?.let { return it }
        findXyWing(board, candidates)?.let { return it }
        return null
    }

    internal fun findMrvEmptyCell(board: IntArray, candidates: IntArray): Int {
        var bestCell = -1
        var bestCount = Int.MAX_VALUE
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val count = candidates[index].countOneBits()
            if (count in 1 until bestCount) {
                bestCount = count
                bestCell = index
                if (count == 1) break
            }
        }
        return bestCell
    }

    private fun findNakedSingle(board: IntArray, candidates: IntArray): SmartHint? {
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (board[index] != 0) continue
            val mask = candidates[index]
            if (mask.countOneBits() == 1) {
                val digit = mask.countTrailingZeroBits() + 1
                val coord = CellCoord.fromIndex(index)
                return SmartHint(
                    technique = LogicTechnique.NAKED_SINGLE,
                    actionType = HintActionType.PLACE_DIGIT,
                    targetCell = coord,
                    suggestedDigit = digit,
                    relatedCells = listOf(coord),
                    relatedUnits = listOf(
                        SudokuUnit(UnitType.ROW, coord.row),
                        SudokuUnit(UnitType.COLUMN, coord.col),
                        SudokuUnit(UnitType.BOX, coord.box),
                    ),
                    title = LogicTechnique.NAKED_SINGLE.displayName,
                    explanation = "${coord.label} can only be $digit because all other digits are eliminated by its peers.",
                )
            }
        }
        return null
    }

    private fun findHiddenSingle(board: IntArray, candidates: IntArray): SmartHint? {
        for (unit in HIDDEN_SINGLE_UNITS) {
            val cells = ClassicGeometry.unitCells(unit)
            for (digit in 1..ClassicGeometry.GRID_SIZE) {
                val bit = ClassicGeometry.digitBit(digit)
                var placed = false
                var soleCell = -1
                var count = 0

                for (cell in cells) {
                    val value = board[cell]
                    if (value == digit) {
                        placed = true
                        break
                    }
                    if (value == 0 && (candidates[cell] and bit) != 0) {
                        soleCell = cell
                        count++
                        if (count > 1) break
                    }
                }

                if (!placed && count == 1) {
                    val coord = CellCoord.fromIndex(soleCell)
                    return SmartHint(
                        technique = LogicTechnique.HIDDEN_SINGLE,
                        actionType = HintActionType.PLACE_DIGIT,
                        targetCell = coord,
                        suggestedDigit = digit,
                        relatedCells = listOf(coord),
                        relatedUnits = listOf(unit),
                        title = LogicTechnique.HIDDEN_SINGLE.displayName,
                        explanation = "Digit $digit can only go in ${coord.label} within ${unit.label}.",
                    )
                }
            }
        }
        return null
    }

    private fun findPointingPairTriple(board: IntArray, candidates: IntArray): SmartHint? {
        for (box in 0 until ClassicGeometry.GRID_SIZE) {
            val boxCells = ClassicGeometry.boxCells[box]
            val boxUnit = SudokuUnit(UnitType.BOX, box)

            for (digit in 1..ClassicGeometry.GRID_SIZE) {
                val bit = ClassicGeometry.digitBit(digit)
                var matchingCount = 0
                var firstRow = -1
                var firstCol = -1
                var sameRow = true
                var sameCol = true
                val matchingCells = IntArray(ClassicGeometry.GRID_SIZE)

                for (cell in boxCells) {
                    if (board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        matchingCells[matchingCount++] = cell
                        val r = ClassicGeometry.rowOf[cell]
                        val c = ClassicGeometry.colOf[cell]
                        if (matchingCount == 1) {
                            firstRow = r
                            firstCol = c
                        } else {
                            if (r != firstRow) sameRow = false
                            if (c != firstCol) sameCol = false
                        }
                    }
                }

                if (matchingCount !in 2..3) continue

                if (sameRow) {
                    val eliminations = mutableListOf<CandidateElimination>()
                    for (cell in ClassicGeometry.rowCells[firstRow]) {
                        if (ClassicGeometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidates[cell] and bit) != 0
                        ) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell), setOf(digit)))
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val rowUnit = SudokuUnit(UnitType.ROW, firstRow)
                        val title = if (matchingCount == 2) "Pointing Pair" else "Pointing Triple"
                        val related = List(matchingCount) { CellCoord.fromIndex(matchingCells[it]) }
                        return SmartHint(
                            technique = LogicTechnique.POINTING_PAIR_TRIPLE,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = related,
                            relatedUnits = listOf(boxUnit, rowUnit),
                            title = title,
                            explanation = "In ${boxUnit.label}, digit $digit is confined to ${rowUnit.label}, eliminating $digit from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }

                if (sameCol) {
                    val eliminations = mutableListOf<CandidateElimination>()
                    for (cell in ClassicGeometry.colCells[firstCol]) {
                        if (ClassicGeometry.boxOf[cell] != box &&
                            board[cell] == 0 &&
                            (candidates[cell] and bit) != 0
                        ) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell), setOf(digit)))
                        }
                    }
                    if (eliminations.isNotEmpty()) {
                        val colUnit = SudokuUnit(UnitType.COLUMN, firstCol)
                        val title = if (matchingCount == 2) "Pointing Pair" else "Pointing Triple"
                        val related = List(matchingCount) { CellCoord.fromIndex(matchingCells[it]) }
                        return SmartHint(
                            technique = LogicTechnique.POINTING_PAIR_TRIPLE,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = related,
                            relatedUnits = listOf(boxUnit, colUnit),
                            title = title,
                            explanation = "In ${boxUnit.label}, digit $digit is confined to ${colUnit.label}, eliminating $digit from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findBoxLineReduction(board: IntArray, candidates: IntArray): SmartHint? {
        for (lineUnit in LINE_UNITS) {
            val lineCells = ClassicGeometry.unitCells(lineUnit)

            for (digit in 1..ClassicGeometry.GRID_SIZE) {
                val bit = ClassicGeometry.digitBit(digit)
                var matchingCount = 0
                var sharedBox = -1
                var sameBox = true
                val matchingCells = IntArray(ClassicGeometry.GRID_SIZE)

                for (cell in lineCells) {
                    if (board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        matchingCells[matchingCount++] = cell
                        val box = ClassicGeometry.boxOf[cell]
                        if (matchingCount == 1) {
                            sharedBox = box
                        } else if (box != sharedBox) {
                            sameBox = false
                        }
                    }
                }

                if (matchingCount !in 2..3 || !sameBox) continue

                val eliminations = mutableListOf<CandidateElimination>()
                for (cell in ClassicGeometry.boxCells[sharedBox]) {
                    val inLine = when (lineUnit.type) {
                        UnitType.ROW -> ClassicGeometry.rowOf[cell] == lineUnit.index
                        UnitType.COLUMN -> ClassicGeometry.colOf[cell] == lineUnit.index
                        UnitType.BOX -> true
                    }
                    if (!inLine && board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        eliminations.add(CandidateElimination(CellCoord.fromIndex(cell), setOf(digit)))
                    }
                }

                if (eliminations.isNotEmpty()) {
                    val boxUnit = SudokuUnit(UnitType.BOX, sharedBox)
                    val related = List(matchingCount) { CellCoord.fromIndex(matchingCells[it]) }
                    return SmartHint(
                        technique = LogicTechnique.BOX_LINE_REDUCTION,
                        actionType = HintActionType.ELIMINATE_CANDIDATES,
                        targetCell = eliminations.first().cell,
                        suggestedDigit = digit,
                        eliminations = eliminations,
                        relatedCells = related,
                        relatedUnits = listOf(lineUnit, boxUnit),
                        title = LogicTechnique.BOX_LINE_REDUCTION.displayName,
                        explanation = "In ${lineUnit.label}, digit $digit is confined to ${boxUnit.label}, eliminating $digit from ${formatCells(eliminations.map { it.cell })}.",
                    )
                }
            }
        }
        return null
    }

    private fun findNakedPair(board: IntArray, candidates: IntArray): SmartHint? {
        for (unit in ALL_UNITS) {
            val cells = ClassicGeometry.unitCells(unit)
            val bivalueCells = IntArray(ClassicGeometry.GRID_SIZE)
            var bivalueCount = 0

            for (cell in cells) {
                if (board[cell] == 0 && candidates[cell].countOneBits() == 2) {
                    bivalueCells[bivalueCount++] = cell
                }
            }
            if (bivalueCount < 2) continue

            for (i in 0 until bivalueCount - 1) {
                val c1 = bivalueCells[i]
                val pairMask = candidates[c1]
                for (j in i + 1 until bivalueCount) {
                    val c2 = bivalueCells[j]
                    if (candidates[c2] != pairMask) continue

                    val eliminations = mutableListOf<CandidateElimination>()
                    for (other in cells) {
                        if (other == c1 || other == c2 || board[other] != 0) continue
                        val overlap = candidates[other] and pairMask
                        if (overlap != 0) {
                            eliminations.add(
                                CandidateElimination(
                                    cell = CellCoord.fromIndex(other),
                                    digits = ClassicGeometry.maskToDigits(overlap),
                                ),
                            )
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val coord1 = CellCoord.fromIndex(c1)
                        val coord2 = CellCoord.fromIndex(c2)
                        val digits = ClassicGeometry.maskToDigits(pairMask)
                        return SmartHint(
                            technique = LogicTechnique.NAKED_PAIR,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = null,
                            eliminations = eliminations,
                            relatedCells = listOf(coord1, coord2),
                            relatedUnits = listOf(unit),
                            title = LogicTechnique.NAKED_PAIR.displayName,
                            explanation = "${coord1.label} and ${coord2.label} form a Naked Pair for digits ${formatDigits(digits)} in ${unit.label}, eliminating those digits from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findHiddenPair(board: IntArray, candidates: IntArray): SmartHint? {
        val posMasks = IntArray(ClassicGeometry.GRID_SIZE + 1)
        for (unit in ALL_UNITS) {
            val cells = ClassicGeometry.unitCells(unit)
            for (digit in 1..ClassicGeometry.GRID_SIZE) {
                val bit = ClassicGeometry.digitBit(digit)
                var posMask = 0
                var placed = false
                for (offset in 0 until ClassicGeometry.GRID_SIZE) {
                    val cell = cells[offset]
                    if (board[cell] == digit) {
                        placed = true
                        break
                    }
                    if (board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        posMask = posMask or (1 shl offset)
                    }
                }
                posMasks[digit] = if (placed) 0 else posMask
            }

            for (d1 in 1 until ClassicGeometry.GRID_SIZE) {
                val mask1 = posMasks[d1]
                if (mask1.countOneBits() != 2) continue
                for (d2 in (d1 + 1)..ClassicGeometry.GRID_SIZE) {
                    if (posMasks[d2] != mask1) continue

                    val firstBit = mask1 and -mask1
                    val secondBit = mask1 xor firstBit
                    val c1 = cells[firstBit.countTrailingZeroBits()]
                    val c2 = cells[secondBit.countTrailingZeroBits()]
                    val pairMask = ClassicGeometry.digitBit(d1) or ClassicGeometry.digitBit(d2)

                    val extra1 = candidates[c1] and pairMask.inv()
                    val extra2 = candidates[c2] and pairMask.inv()
                    if ((extra1 or extra2) == 0) continue

                    val eliminations = mutableListOf<CandidateElimination>()
                    if (extra1 != 0) {
                        eliminations.add(
                            CandidateElimination(
                                cell = CellCoord.fromIndex(c1),
                                digits = ClassicGeometry.maskToDigits(extra1),
                            ),
                        )
                    }
                    if (extra2 != 0) {
                        eliminations.add(
                            CandidateElimination(
                                cell = CellCoord.fromIndex(c2),
                                digits = ClassicGeometry.maskToDigits(extra2),
                            ),
                        )
                    }

                    val coord1 = CellCoord.fromIndex(c1)
                    val coord2 = CellCoord.fromIndex(c2)
                    return SmartHint(
                        technique = LogicTechnique.HIDDEN_PAIR,
                        actionType = HintActionType.ELIMINATE_CANDIDATES,
                        targetCell = eliminations.first().cell,
                        suggestedDigit = null,
                        eliminations = eliminations,
                        relatedCells = listOf(coord1, coord2),
                        relatedUnits = listOf(unit),
                        title = LogicTechnique.HIDDEN_PAIR.displayName,
                        explanation = "Digits $d1 and $d2 can only appear in ${coord1.label} and ${coord2.label} within ${unit.label}, eliminating all other candidates from those cells.",
                    )
                }
            }
        }
        return null
    }

    private fun findNakedTriple(board: IntArray, candidates: IntArray): SmartHint? {
        for (unit in ALL_UNITS) {
            val cells = ClassicGeometry.unitCells(unit)
            val eligible = IntArray(ClassicGeometry.GRID_SIZE)
            var eligibleCount = 0

            for (cell in cells) {
                if (board[cell] == 0) {
                    val bits = candidates[cell].countOneBits()
                    if (bits in 2..3) {
                        eligible[eligibleCount++] = cell
                    }
                }
            }
            if (eligibleCount < 3) continue

            for (i in 0 until eligibleCount - 2) {
                val c1 = eligible[i]
                val m1 = candidates[c1]
                for (j in i + 1 until eligibleCount - 1) {
                    val c2 = eligible[j]
                    val m12 = m1 or candidates[c2]
                    if (m12.countOneBits() > 3) continue
                    for (k in j + 1 until eligibleCount) {
                        val c3 = eligible[k]
                        val tripleMask = m12 or candidates[c3]
                        if (tripleMask.countOneBits() != 3) continue

                        val eliminations = mutableListOf<CandidateElimination>()
                        for (other in cells) {
                            if (other == c1 || other == c2 || other == c3 || board[other] != 0) continue
                            val overlap = candidates[other] and tripleMask
                            if (overlap != 0) {
                                eliminations.add(
                                    CandidateElimination(
                                        cell = CellCoord.fromIndex(other),
                                        digits = ClassicGeometry.maskToDigits(overlap),
                                    ),
                                )
                            }
                        }

                        if (eliminations.isNotEmpty()) {
                            val coords = listOf(
                                CellCoord.fromIndex(c1),
                                CellCoord.fromIndex(c2),
                                CellCoord.fromIndex(c3),
                            )
                            val digits = ClassicGeometry.maskToDigits(tripleMask)
                            return SmartHint(
                                technique = LogicTechnique.NAKED_TRIPLE,
                                actionType = HintActionType.ELIMINATE_CANDIDATES,
                                targetCell = eliminations.first().cell,
                                suggestedDigit = null,
                                eliminations = eliminations,
                                relatedCells = coords,
                                relatedUnits = listOf(unit),
                                title = LogicTechnique.NAKED_TRIPLE.displayName,
                                explanation = "${formatCells(coords)} form a Naked Triple for digits ${formatDigits(digits)} in ${unit.label}, eliminating those digits from ${formatCells(eliminations.map { it.cell })}.",
                            )
                        }
                    }
                }
            }
        }
        return null
    }

    private fun findXWing(board: IntArray, candidates: IntArray): SmartHint? {
        val lineMasks = IntArray(ClassicGeometry.GRID_SIZE)

        for (digit in 1..ClassicGeometry.GRID_SIZE) {
            val bit = ClassicGeometry.digitBit(digit)

            // Row-based X-Wing
            for (row in 0 until ClassicGeometry.GRID_SIZE) {
                var colMask = 0
                for (col in 0 until ClassicGeometry.GRID_SIZE) {
                    val cell = row * ClassicGeometry.GRID_SIZE + col
                    if (board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        colMask = colMask or (1 shl col)
                    }
                }
                lineMasks[row] = colMask
            }

            for (r1 in 0 until ClassicGeometry.GRID_SIZE - 1) {
                val mask = lineMasks[r1]
                if (mask.countOneBits() != 2) continue
                for (r2 in (r1 + 1) until ClassicGeometry.GRID_SIZE) {
                    if (lineMasks[r2] != mask) continue

                    val firstBit = mask and -mask
                    val secondBit = mask xor firstBit
                    val c1 = firstBit.countTrailingZeroBits()
                    val c2 = secondBit.countTrailingZeroBits()

                    val eliminations = mutableListOf<CandidateElimination>()
                    for (row in 0 until ClassicGeometry.GRID_SIZE) {
                        if (row == r1 || row == r2) continue
                        val cell1 = row * ClassicGeometry.GRID_SIZE + c1
                        if (board[cell1] == 0 && (candidates[cell1] and bit) != 0) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell1), setOf(digit)))
                        }
                        val cell2 = row * ClassicGeometry.GRID_SIZE + c2
                        if (board[cell2] == 0 && (candidates[cell2] and bit) != 0) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell2), setOf(digit)))
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val corners = listOf(
                            CellCoord(r1, c1),
                            CellCoord(r1, c2),
                            CellCoord(r2, c1),
                            CellCoord(r2, c2),
                        )
                        val rowUnit1 = SudokuUnit(UnitType.ROW, r1)
                        val rowUnit2 = SudokuUnit(UnitType.ROW, r2)
                        val colUnit1 = SudokuUnit(UnitType.COLUMN, c1)
                        val colUnit2 = SudokuUnit(UnitType.COLUMN, c2)
                        return SmartHint(
                            technique = LogicTechnique.X_WING,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = corners,
                            relatedUnits = listOf(rowUnit1, rowUnit2, colUnit1, colUnit2),
                            title = LogicTechnique.X_WING.displayName,
                            explanation = "Digit $digit forms an X-Wing across ${rowUnit1.label} and ${rowUnit2.label} in ${colUnit1.label} and ${colUnit2.label}, eliminating $digit from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }
            }

            // Column-based X-Wing
            for (col in 0 until ClassicGeometry.GRID_SIZE) {
                var rowMask = 0
                for (row in 0 until ClassicGeometry.GRID_SIZE) {
                    val cell = row * ClassicGeometry.GRID_SIZE + col
                    if (board[cell] == 0 && (candidates[cell] and bit) != 0) {
                        rowMask = rowMask or (1 shl row)
                    }
                }
                lineMasks[col] = rowMask
            }

            for (c1 in 0 until ClassicGeometry.GRID_SIZE - 1) {
                val mask = lineMasks[c1]
                if (mask.countOneBits() != 2) continue
                for (c2 in (c1 + 1) until ClassicGeometry.GRID_SIZE) {
                    if (lineMasks[c2] != mask) continue

                    val firstBit = mask and -mask
                    val secondBit = mask xor firstBit
                    val r1 = firstBit.countTrailingZeroBits()
                    val r2 = secondBit.countTrailingZeroBits()

                    val eliminations = mutableListOf<CandidateElimination>()
                    for (col in 0 until ClassicGeometry.GRID_SIZE) {
                        if (col == c1 || col == c2) continue
                        val cell1 = r1 * ClassicGeometry.GRID_SIZE + col
                        if (board[cell1] == 0 && (candidates[cell1] and bit) != 0) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell1), setOf(digit)))
                        }
                        val cell2 = r2 * ClassicGeometry.GRID_SIZE + col
                        if (board[cell2] == 0 && (candidates[cell2] and bit) != 0) {
                            eliminations.add(CandidateElimination(CellCoord.fromIndex(cell2), setOf(digit)))
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val corners = listOf(
                            CellCoord(r1, c1),
                            CellCoord(r1, c2),
                            CellCoord(r2, c1),
                            CellCoord(r2, c2),
                        )
                        val colUnit1 = SudokuUnit(UnitType.COLUMN, c1)
                        val colUnit2 = SudokuUnit(UnitType.COLUMN, c2)
                        val rowUnit1 = SudokuUnit(UnitType.ROW, r1)
                        val rowUnit2 = SudokuUnit(UnitType.ROW, r2)
                        return SmartHint(
                            technique = LogicTechnique.X_WING,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = digit,
                            eliminations = eliminations,
                            relatedCells = corners,
                            relatedUnits = listOf(colUnit1, colUnit2, rowUnit1, rowUnit2),
                            title = LogicTechnique.X_WING.displayName,
                            explanation = "Digit $digit forms an X-Wing across ${colUnit1.label} and ${colUnit2.label} in ${rowUnit1.label} and ${rowUnit2.label}, eliminating $digit from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findXyWing(board: IntArray, candidates: IntArray): SmartHint? {
        for (pivot in 0 until ClassicGeometry.CELL_COUNT) {
            if (board[pivot] != 0) continue
            val pivotMask = candidates[pivot]
            if (pivotMask.countOneBits() != 2) continue

            val xBit = pivotMask and -pivotMask
            val yBit = pivotMask xor xBit
            val pivotPeers = ClassicGeometry.peersOf[pivot]

            val xPincers = IntArray(pivotPeers.size)
            var xCount = 0
            val yPincers = IntArray(pivotPeers.size)
            var yCount = 0

            for (peer in pivotPeers) {
                if (board[peer] != 0) continue
                val peerMask = candidates[peer]
                if (peerMask.countOneBits() != 2) continue
                val hasX = (peerMask and xBit) != 0
                val hasY = (peerMask and yBit) != 0
                if (hasX && !hasY) {
                    xPincers[xCount++] = peer
                } else if (hasY && !hasX) {
                    yPincers[yCount++] = peer
                }
            }

            if (xCount == 0 || yCount == 0) continue

            for (i in 0 until xCount) {
                val pincerA = xPincers[i]
                val zBitA = candidates[pincerA] xor xBit
                for (j in 0 until yCount) {
                    val pincerB = yPincers[j]
                    if (pincerA == pincerB) continue
                    val zBitB = candidates[pincerB] xor yBit
                    if (zBitA != zBitB) continue

                    val zDigit = zBitA.countTrailingZeroBits() + 1
                    val eliminations = mutableListOf<CandidateElimination>()
                    for (target in ClassicGeometry.peersOf[pincerA]) {
                        if (target == pivot || target == pincerB || board[target] != 0) continue
                        if ((candidates[target] and zBitA) != 0 && arePeers(target, pincerB)) {
                            eliminations.add(
                                CandidateElimination(
                                    cell = CellCoord.fromIndex(target),
                                    digits = setOf(zDigit),
                                ),
                            )
                        }
                    }

                    if (eliminations.isNotEmpty()) {
                        val pivotCoord = CellCoord.fromIndex(pivot)
                        val coordA = CellCoord.fromIndex(pincerA)
                        val coordB = CellCoord.fromIndex(pincerB)
                        return SmartHint(
                            technique = LogicTechnique.XY_WING,
                            actionType = HintActionType.ELIMINATE_CANDIDATES,
                            targetCell = eliminations.first().cell,
                            suggestedDigit = zDigit,
                            eliminations = eliminations,
                            relatedCells = listOf(pivotCoord, coordA, coordB),
                            relatedUnits = emptyList(),
                            title = LogicTechnique.XY_WING.displayName,
                            explanation = "Pivot ${pivotCoord.label} with pincers ${coordA.label} and ${coordB.label} forms an XY-Wing, eliminating digit $zDigit from ${formatCells(eliminations.map { it.cell })}.",
                        )
                    }
                }
            }
        }
        return null
    }

    private fun tryBoundedContradictionElimination(
        board: IntArray,
        candidates: IntArray,
    ): Boolean {
        val probeCells = collectProbeCells(board, candidates)
        for (cell in probeCells) {
            var remaining = candidates[cell]
            while (remaining != 0) {
                val bit = remaining and -remaining
                val digit = bit.countTrailingZeroBits() + 1
                remaining = remaining xor bit

                if (leadsToNakedSingleContradiction(board, candidates, cell, digit)) {
                    candidates[cell] = candidates[cell] and bit.inv()
                    return true
                }
            }
        }
        return false
    }

    private fun collectProbeCells(
        board: IntArray,
        candidates: IntArray,
    ): IntArray {
        val result = IntArray(MAX_CONTRADICTION_PROBE_CELLS)
        var count = 0
        for (targetBits in 2..ClassicGeometry.GRID_SIZE) {
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                if (board[index] == 0 && candidates[index].countOneBits() == targetBits) {
                    result[count++] = index
                    if (count == MAX_CONTRADICTION_PROBE_CELLS) return result
                }
            }
        }
        return result.copyOf(count)
    }

    private fun leadsToNakedSingleContradiction(
        board: IntArray,
        candidates: IntArray,
        guessCell: Int,
        guessDigit: Int,
    ): Boolean {
        val testBoard = board.copyOf()
        val testCandidates = candidates.copyOf()
        applyPlacement(testBoard, testCandidates, guessCell, guessDigit)

        var progressed = true
        while (progressed) {
            progressed = false
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                if (testBoard[index] != 0) continue
                val mask = testCandidates[index]
                if (mask == 0) return true
                if (mask.countOneBits() == 1) {
                    val digit = mask.countTrailingZeroBits() + 1
                    applyPlacement(testBoard, testCandidates, index, digit)
                    progressed = true
                }
            }
        }
        return false
    }

    private fun hasEmptyCellWithoutCandidates(board: IntArray, candidates: IntArray): Boolean {
        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            if (board[index] == 0 && candidates[index] == 0) return true
        }
        return false
    }

    private fun estimateDifficulty(
        solved: Boolean,
        clueCount: Int,
        maxTechnique: LogicTechnique?,
        techniqueCounts: Map<LogicTechnique, Int>,
        totalScore: Int,
    ): Difficulty {
        if (!solved) {
            return Difficulty.EXTREME
        }

        return when (maxTechnique) {
            null, LogicTechnique.NAKED_SINGLE -> Difficulty.BEGINNER

            LogicTechnique.HIDDEN_SINGLE -> {
                val hiddenCount = techniqueCounts[LogicTechnique.HIDDEN_SINGLE] ?: 0
                if (hiddenCount <= 6 && clueCount >= 38) {
                    Difficulty.BEGINNER
                } else {
                    Difficulty.EASY
                }
            }

            LogicTechnique.POINTING_PAIR_TRIPLE,
            LogicTechnique.BOX_LINE_REDUCTION -> Difficulty.MEDIUM

            LogicTechnique.NAKED_PAIR,
            LogicTechnique.HIDDEN_PAIR,
            LogicTechnique.NAKED_TRIPLE -> {
                val hardSteps = (techniqueCounts[LogicTechnique.NAKED_PAIR] ?: 0) +
                    (techniqueCounts[LogicTechnique.HIDDEN_PAIR] ?: 0) +
                    (techniqueCounts[LogicTechnique.NAKED_TRIPLE] ?: 0)
                val advancedSubsets = (techniqueCounts[LogicTechnique.HIDDEN_PAIR] ?: 0) +
                    (techniqueCounts[LogicTechnique.NAKED_TRIPLE] ?: 0)

                if ((hardSteps >= 3 && totalScore >= 240) ||
                    (advancedSubsets >= 2 && totalScore >= 200)
                ) {
                    Difficulty.EXPERT
                } else {
                    Difficulty.HARD
                }
            }

            LogicTechnique.X_WING,
            LogicTechnique.XY_WING -> Difficulty.EXPERT

            LogicTechnique.ADVANCED_DEDUCTION -> Difficulty.EXTREME
        }
    }

    private fun arePeers(a: Int, b: Int): Boolean =
        a != b && (
            ClassicGeometry.rowOf[a] == ClassicGeometry.rowOf[b] ||
                ClassicGeometry.colOf[a] == ClassicGeometry.colOf[b] ||
                ClassicGeometry.boxOf[a] == ClassicGeometry.boxOf[b]
            )

    private fun formatCells(cells: List<CellCoord>): String =
        cells.joinToString(separator = ", ") { it.label }

    private fun formatDigits(digits: Set<Int>): String =
        digits.sorted().joinToString(separator = ", ")

    private companion object {
        const val MAX_SOLVE_STEPS: Int = 500
        const val MAX_CONTRADICTION_PROBE_CELLS: Int = 12

        val HIDDEN_SINGLE_UNITS: List<SudokuUnit> = buildList(27) {
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.BOX, i))
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.ROW, i))
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.COLUMN, i))
        }

        val LINE_UNITS: List<SudokuUnit> = buildList(18) {
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.ROW, i))
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.COLUMN, i))
        }

        val ALL_UNITS: List<SudokuUnit> = buildList(27) {
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.ROW, i))
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.COLUMN, i))
            for (i in 0 until ClassicGeometry.GRID_SIZE) add(SudokuUnit(UnitType.BOX, i))
        }
    }
}
