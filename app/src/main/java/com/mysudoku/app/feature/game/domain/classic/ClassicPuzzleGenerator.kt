package com.mysudoku.app.feature.game.domain.classic

import com.mysudoku.app.core.model.Difficulty
import kotlin.math.abs
import kotlin.random.Random

data class GenerationBudget(
    val maxBoardAttempts: Int,
    val maxTimeMillis: Long,
) {
    init {
        require(maxBoardAttempts >= 1) {
            "maxBoardAttempts must be at least 1, was $maxBoardAttempts"
        }
        require(maxTimeMillis >= 1L) {
            "maxTimeMillis must be at least 1 ms, was $maxTimeMillis"
        }
    }
}

class ClassicPuzzleGenerator(
    private val fastSolver: FastBitmaskSolver = FastBitmaskSolver(),
    private val humanSolver: ClassicHumanSolver = ClassicHumanSolver(fastSolver),
) {

    fun defaultBudgetFor(difficulty: Difficulty): GenerationBudget = when (difficulty) {
        Difficulty.BEGINNER -> GenerationBudget(maxBoardAttempts = 25, maxTimeMillis = 250L)
        Difficulty.EASY -> GenerationBudget(maxBoardAttempts = 30, maxTimeMillis = 300L)
        Difficulty.MEDIUM -> GenerationBudget(maxBoardAttempts = 40, maxTimeMillis = 400L)
        Difficulty.HARD -> GenerationBudget(maxBoardAttempts = 55, maxTimeMillis = 550L)
        Difficulty.EXPERT -> GenerationBudget(maxBoardAttempts = 80, maxTimeMillis = 750L)
        Difficulty.EXTREME -> GenerationBudget(maxBoardAttempts = 90, maxTimeMillis = 850L)
    }

    fun generate(
        difficulty: Difficulty,
        random: Random = Random.Default,
        budget: GenerationBudget = defaultBudgetFor(difficulty),
    ): GeneratedClassicPuzzle {
        val useWallClockBudget = budget.maxTimeMillis != Long.MAX_VALUE
        val startNanos = if (useWallClockBudget) System.nanoTime() else 0L
        val maxDurationNanos = if (useWallClockBudget) {
            budget.maxTimeMillis.coerceAtMost(Long.MAX_VALUE / NANOS_PER_MILLI) * NANOS_PER_MILLI
        } else {
            Long.MAX_VALUE
        }

        var bestCandidate: GeneratedClassicPuzzle? = null

        for (attempt in 0 until budget.maxBoardAttempts) {
            if (attempt > 0 && useWallClockBudget && (System.nanoTime() - startNanos) >= maxDurationNanos) {
                break
            }

            val solution = fastSolver.generateSolvedGrid(random)
            val attemptResult = digSingleBoard(
                solution = solution,
                difficulty = difficulty,
                random = random,
            )

            if (attemptResult.exactMatch != null) {
                return attemptResult.exactMatch
            }

            val candidate = attemptResult.bestCandidate
            if (isBetterCandidate(candidate, bestCandidate, difficulty)) {
                bestCandidate = candidate
            }
        }

        return checkNotNull(bestCandidate) {
            "Generator failed to produce any Classic 9x9 candidate puzzle"
        }
    }

    private fun digSingleBoard(
        solution: SudokuGrid9x9,
        difficulty: Difficulty,
        random: Random,
    ): AttemptResult {
        val cells = solution.toIntArrayCopy()
        val order = IntArray(ClassicGeometry.CELL_COUNT) { it }
        shuffleInPlace(order, random)

        val plan = createDigPlan(difficulty, random)
        var clues = ClassicGeometry.CELL_COUNT
        var lastGradedClues = -1
        var removalsSinceGrade = 0
        var attemptBest: GeneratedClassicPuzzle? = null

        for (pos in 0 until ClassicGeometry.CELL_COUNT) {
            val cellIndex = order[pos]
            val backup = cells[cellIndex]
            cells[cellIndex] = 0

            if (!fastSolver.hasUniqueSolution(cells)) {
                cells[cellIndex] = backup
                continue
            }

            clues--
            removalsSinceGrade++

            val shouldGrade = clues <= plan.checkpointStartClues && (
                lastGradedClues < 0 ||
                    removalsSinceGrade >= plan.checkpointInterval ||
                    clues <= plan.minClues
                )

            if (shouldGrade) {
                val candidate = gradeCandidate(cells, solution, difficulty)
                lastGradedClues = clues
                removalsSinceGrade = 0

                if (candidate.isExactDifficultyMatch) {
                    return AttemptResult(exactMatch = candidate, bestCandidate = candidate)
                }
                if (isBetterCandidate(candidate, attemptBest, difficulty)) {
                    attemptBest = candidate
                }
                if (plan.stopIfOvershot && candidate.actualDifficulty.ordinal > difficulty.ordinal) {
                    break
                }
            }

            if (clues <= plan.minClues) {
                break
            }
        }

        if (lastGradedClues != clues) {
            val candidate = gradeCandidate(cells, solution, difficulty)
            if (candidate.isExactDifficultyMatch) {
                return AttemptResult(exactMatch = candidate, bestCandidate = candidate)
            }
            if (isBetterCandidate(candidate, attemptBest, difficulty)) {
                attemptBest = candidate
            }
        }

        return AttemptResult(
            exactMatch = null,
            bestCandidate = checkNotNull(attemptBest),
        )
    }

    private fun createDigPlan(difficulty: Difficulty, random: Random): DigPlan = when (difficulty) {
        Difficulty.BEGINNER -> {
            val floor = random.nextInt(from = 38, until = 45)
            DigPlan(
                checkpointStartClues = floor,
                minClues = floor,
                checkpointInterval = 1,
                stopIfOvershot = true,
            )
        }

        Difficulty.EASY -> {
            val start = random.nextInt(from = 32, until = 38)
            DigPlan(
                checkpointStartClues = start,
                minClues = 30,
                checkpointInterval = 2,
                stopIfOvershot = true,
            )
        }

        Difficulty.MEDIUM -> DigPlan(
            checkpointStartClues = 33,
            minClues = 26,
            checkpointInterval = 2,
            stopIfOvershot = true,
        )

        Difficulty.HARD -> DigPlan(
            checkpointStartClues = 31,
            minClues = 23,
            checkpointInterval = 2,
            stopIfOvershot = true,
        )

        Difficulty.EXPERT -> DigPlan(
            checkpointStartClues = 30,
            minClues = MIN_POSSIBLE_CLUES,
            checkpointInterval = 2,
            stopIfOvershot = true,
        )

        Difficulty.EXTREME -> DigPlan(
            checkpointStartClues = 25,
            minClues = MIN_POSSIBLE_CLUES,
            checkpointInterval = 2,
            stopIfOvershot = false,
        )
    }

    private fun gradeCandidate(
        cells: IntArray,
        solution: SudokuGrid9x9,
        requested: Difficulty,
    ): GeneratedClassicPuzzle {
        val puzzle = SudokuGrid9x9.fromIntArray(cells)
        val report = humanSolver.solveAndGrade(puzzle)
        return GeneratedClassicPuzzle(
            puzzle = puzzle,
            solution = solution,
            requestedDifficulty = requested,
            actualDifficulty = report.estimatedDifficulty,
            maxTechnique = report.maxTechnique,
            clueCount = report.clueCount,
            score = report.totalScore,
        )
    }

    private fun isBetterCandidate(
        candidate: GeneratedClassicPuzzle,
        currentBest: GeneratedClassicPuzzle?,
        requested: Difficulty,
    ): Boolean {
        if (currentBest == null) return true

        val candidateDistance = abs(candidate.actualDifficulty.ordinal - requested.ordinal)
        val bestDistance = abs(currentBest.actualDifficulty.ordinal - requested.ordinal)
        if (candidateDistance != bestDistance) {
            return candidateDistance < bestDistance
        }

        return when (requested) {
            Difficulty.BEGINNER, Difficulty.EASY -> {
                if (candidate.actualDifficulty.ordinal != currentBest.actualDifficulty.ordinal) {
                    candidate.actualDifficulty.ordinal < currentBest.actualDifficulty.ordinal
                } else {
                    val idealClues = if (requested == Difficulty.BEGINNER) 41 else 35
                    abs(candidate.clueCount - idealClues) < abs(currentBest.clueCount - idealClues)
                }
            }

            Difficulty.MEDIUM -> {
                if (candidate.actualDifficulty.ordinal != currentBest.actualDifficulty.ordinal) {
                    candidate.actualDifficulty.ordinal > currentBest.actualDifficulty.ordinal
                } else {
                    abs(candidate.clueCount - 30) < abs(currentBest.clueCount - 30)
                }
            }

            Difficulty.HARD, Difficulty.EXPERT, Difficulty.EXTREME -> {
                if (candidate.actualDifficulty.ordinal != currentBest.actualDifficulty.ordinal) {
                    candidate.actualDifficulty.ordinal > currentBest.actualDifficulty.ordinal
                } else {
                    candidate.score > currentBest.score
                }
            }
        }
    }

    private fun shuffleInPlace(array: IntArray, random: Random) {
        for (i in array.size - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val temp = array[i]
            array[i] = array[j]
            array[j] = temp
        }
    }

    private data class DigPlan(
        val checkpointStartClues: Int,
        val minClues: Int,
        val checkpointInterval: Int,
        val stopIfOvershot: Boolean,
    )

    private data class AttemptResult(
        val exactMatch: GeneratedClassicPuzzle?,
        val bestCandidate: GeneratedClassicPuzzle,
    )

    private companion object {
        const val NANOS_PER_MILLI: Long = 1_000_000L
        const val MIN_POSSIBLE_CLUES: Int = 17
    }
}
