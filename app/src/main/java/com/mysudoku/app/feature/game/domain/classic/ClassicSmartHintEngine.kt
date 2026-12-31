package com.mysudoku.app.feature.game.domain.classic

class ClassicSmartHintEngine(
    private val humanSolver: ClassicHumanSolver = ClassicHumanSolver(),
    private val fastSolver: FastBitmaskSolver = FastBitmaskSolver(),
) {

    fun findNextStepHint(
        currentBoard: SudokuGrid9x9,
        knownSolution: SudokuGrid9x9? = null,
    ): SmartHintResult {
        val validation = validateAndResolveSolution(currentBoard, knownSolution)
        if (validation is ValidationOutcome.Terminal) {
            return validation.result
        }
        val resolvedSolution = (validation as ValidationOutcome.Ready).solution

        val board = currentBoard.toIntArrayCopy()
        val candidates = humanSolver.buildCandidateMasks(board)
        val step = humanSolver.findNextTechniqueStep(board, candidates)
        if (step != null) {
            return SmartHintResult.Found(step)
        }

        val fallback = buildAdvancedDeductionHint(board, candidates, resolvedSolution)
            ?: return SmartHintResult.NoValidSolution
        return SmartHintResult.Found(fallback)
    }

    fun findNextPlacementHint(
        currentBoard: SudokuGrid9x9,
        knownSolution: SudokuGrid9x9? = null,
    ): SmartHintResult {
        val validation = validateAndResolveSolution(currentBoard, knownSolution)
        if (validation is ValidationOutcome.Terminal) {
            return validation.result
        }
        val resolvedSolution = (validation as ValidationOutcome.Ready).solution

        val board = currentBoard.toIntArrayCopy()
        val candidates = humanSolver.buildCandidateMasks(board)
        var keyEliminationStep: SmartHint? = null

        var steps = 0
        while (steps < MAX_PLACEMENT_ELIMINATION_STEPS) {
            steps++
            val step = humanSolver.findNextTechniqueStep(board, candidates) ?: break
            when (step.actionType) {
                HintActionType.PLACE_DIGIT -> {
                    val elimination = keyEliminationStep
                        ?: return SmartHintResult.Found(step)

                    val digit = requireNotNull(step.suggestedDigit)
                    val dominantTechnique = if (elimination.technique.ordinal >= step.technique.ordinal) {
                        elimination.technique
                    } else {
                        step.technique
                    }
                    val combinedCells = (elimination.relatedCells + step.relatedCells).distinct()
                    val combinedUnits = (elimination.relatedUnits + step.relatedUnits).distinct()

                    return SmartHintResult.Found(
                        SmartHint(
                            technique = dominantTechnique,
                            actionType = HintActionType.PLACE_DIGIT,
                            targetCell = step.targetCell,
                            suggestedDigit = digit,
                            eliminations = elimination.eliminations,
                            relatedCells = combinedCells,
                            relatedUnits = combinedUnits,
                            title = dominantTechnique.displayName,
                            explanation = "Using ${dominantTechnique.displayName}, candidates narrow down so digit $digit can only go in ${step.targetCell.label}.",
                        ),
                    )
                }

                HintActionType.ELIMINATE_CANDIDATES -> {
                    val changed = humanSolver.applyEliminations(candidates, step.eliminations)
                    if (!changed) break
                    if (keyEliminationStep == null ||
                        step.technique.ordinal > keyEliminationStep.technique.ordinal
                    ) {
                        keyEliminationStep = step
                    }
                }
            }
        }

        val fallback = buildAdvancedDeductionHint(board, candidates, resolvedSolution)
            ?: return SmartHintResult.NoValidSolution
        return SmartHintResult.Found(fallback)
    }

    private fun validateAndResolveSolution(
        currentBoard: SudokuGrid9x9,
        knownSolution: SudokuGrid9x9?,
    ): ValidationOutcome {
        val directConflicts = currentBoard.findConflictingIndices()
        if (directConflicts.isNotEmpty()) {
            return ValidationOutcome.Terminal(SmartHintResult.BoardHasConflicts(directConflicts))
        }

        if (currentBoard.isSolved) {
            return ValidationOutcome.Terminal(SmartHintResult.BoardAlreadySolved)
        }

        if (knownSolution != null) {
            val mismatches = LinkedHashSet<Int>()
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val value = currentBoard[index]
                if (value != 0 && value != knownSolution[index]) {
                    mismatches.add(index)
                }
            }
            if (mismatches.isNotEmpty()) {
                return ValidationOutcome.Terminal(SmartHintResult.BoardHasConflicts(mismatches))
            }
        }

        val resolvedSolution = knownSolution ?: fastSolver.solve(currentBoard)
            ?: return ValidationOutcome.Terminal(SmartHintResult.NoValidSolution)

        if (!resolvedSolution.isSolved) {
            return ValidationOutcome.Terminal(SmartHintResult.NoValidSolution)
        }

        return ValidationOutcome.Ready(resolvedSolution)
    }

    private fun buildAdvancedDeductionHint(
        board: IntArray,
        candidates: IntArray,
        solution: SudokuGrid9x9,
    ): SmartHint? {
        val mrvCell = humanSolver.findMrvEmptyCell(board, candidates)
        if (mrvCell < 0) return null

        val digit = solution[mrvCell]
        if (digit !in 1..ClassicGeometry.GRID_SIZE) return null

        val coord = CellCoord.fromIndex(mrvCell)
        return SmartHint(
            technique = LogicTechnique.ADVANCED_DEDUCTION,
            actionType = HintActionType.PLACE_DIGIT,
            targetCell = coord,
            suggestedDigit = digit,
            relatedCells = listOf(coord),
            relatedUnits = listOf(
                SudokuUnit(UnitType.ROW, coord.row),
                SudokuUnit(UnitType.COLUMN, coord.col),
                SudokuUnit(UnitType.BOX, coord.box),
            ),
            title = LogicTechnique.ADVANCED_DEDUCTION.displayName,
            explanation = "Advanced candidate elimination shows digit $digit must be placed at ${coord.label}.",
        )
    }

    private sealed interface ValidationOutcome {
        data class Ready(val solution: SudokuGrid9x9) : ValidationOutcome
        data class Terminal(val result: SmartHintResult) : ValidationOutcome
    }

    private companion object {
        const val MAX_PLACEMENT_ELIMINATION_STEPS: Int = 64
    }
}
