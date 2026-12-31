package com.mysudoku.app.feature.game.presentation.classic

import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.ClassicHumanSolver
import com.mysudoku.app.feature.game.domain.classic.ClassicSmartHintEngine
import com.mysudoku.app.feature.game.domain.classic.FastBitmaskSolver
import com.mysudoku.app.feature.game.domain.classic.GeneratedClassicPuzzle
import com.mysudoku.app.feature.game.domain.classic.HintActionType
import com.mysudoku.app.feature.game.domain.classic.LogicTechnique
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClassicGameViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val fastSolver = FastBitmaskSolver()
    private val humanSolver = ClassicHumanSolver(fastSolver)
    private val hintEngine = ClassicSmartHintEngine(humanSolver, fastSolver)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadTransitionsToPlayingAndTimerRespectsPauseAndResume() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        val initialState = viewModel.uiState.value
        assertEquals(GameStatus.PLAYING, initialState.status)
        assertEquals(fixture.puzzle, initialState.board)
        assertEquals(0L, initialState.elapsedSeconds)

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(3L, viewModel.uiState.value.elapsedSeconds)

        // Request a hint first to verify pauseGame() also clears activeHint
        viewModel.onRequestSmartHint()
        runCurrent()
        assertNotNull(viewModel.uiState.value.activeHint)

        viewModel.pauseGame()
        assertEquals(GameStatus.PAUSED, viewModel.uiState.value.status)
        assertNull(viewModel.uiState.value.activeHint)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(3L, viewModel.uiState.value.elapsedSeconds)

        viewModel.resumeGame()
        assertEquals(GameStatus.PLAYING, viewModel.uiState.value.status)

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(5L, viewModel.uiState.value.elapsedSeconds)

        viewModel.pauseGame()
    }

    @Test
    fun cellFirstModeValidatesSelectionAndPlacesCorrectDigit() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        // Pressing a digit with no cell selected shows guidance banner
        viewModel.onDigitPressed(4)
        assertEquals("Select an empty cell first", viewModel.uiState.value.bannerMessage)
        assertEquals(fixture.puzzle, viewModel.uiState.value.board)
        assertEquals(0, viewModel.uiState.value.mistakes)

        // Pressing a digit on a given cell shows immutable cell banner
        val givenIndex = ClassicGeometry.indexOf(row = 0, col = 0)
        viewModel.onCellSelected(givenIndex)
        viewModel.onDigitPressed(4)
        assertEquals("Given cells cannot be edited", viewModel.uiState.value.bannerMessage)
        assertEquals(fixture.puzzle, viewModel.uiState.value.board)
        assertEquals(0, viewModel.uiState.value.mistakes)

        // Selecting an empty cell and pressing its solution digit succeeds
        val emptyIndex = ClassicGeometry.indexOf(row = 0, col = 2)
        val expectedDigit = fixture.solution[emptyIndex] // 4
        val remainingBefore = viewModel.uiState.value.remainingDigitCounts[expectedDigit - 1]

        viewModel.onCellSelected(emptyIndex)
        viewModel.onDigitPressed(expectedDigit)

        val state = viewModel.uiState.value
        assertEquals(expectedDigit, state.board[emptyIndex])
        assertEquals(remainingBefore - 1, state.remainingDigitCounts[expectedDigit - 1])
        assertTrue(state.progressPercent > 0)
        assertEquals(0, state.mistakes)
        assertNull(state.bannerMessage)

        viewModel.pauseGame()
    }

    @Test
    fun numberFirstModeAppliesLockedDigitAndAutoReleasesWhenCompleted() = runTest(testDispatcher) {
        // Almost-solved fixture missing only two occurrences of digit 4: (0,2)=4 and (2,4)=4
        val cellA = ClassicGeometry.indexOf(row = 0, col = 2)
        val cellB = ClassicGeometry.indexOf(row = 2, col = 4)
        val extraEmpty = ClassicGeometry.indexOf(row = 0, col = 3) // digit 6, keeps game PLAYING
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)
        val puzzle = solution
            .withValue(cellA, 0)
            .withValue(cellB, 0)
            .withValue(extraEmpty, 0)

        val viewModel = createViewModel(createFixtureFrom(puzzle, solution))
        runCurrent()

        viewModel.setInputMode(InputMode.NUMBER_FIRST)
        viewModel.onDigitPressed(4)
        assertEquals(4, viewModel.uiState.value.lockedDigit)

        // Verify Pencil mode works consecutively in Number-First
        viewModel.togglePencilMode()
        viewModel.onCellSelected(cellA)
        viewModel.onCellSelected(cellB)
        assertTrue((viewModel.uiState.value.notes[cellA] and ClassicGeometry.digitBit(4)) != 0)
        assertTrue((viewModel.uiState.value.notes[cellB] and ClassicGeometry.digitBit(4)) != 0)

        // Switch back to Value mode and fill both 4s consecutively
        viewModel.togglePencilMode()
        viewModel.onCellSelected(cellA)
        assertEquals(4, viewModel.uiState.value.board[cellA])
        assertEquals(1, viewModel.uiState.value.remainingDigitCounts[4 - 1])
        assertEquals(4, viewModel.uiState.value.lockedDigit)

        // Filling the last remaining 4 automatically unlocks lockedDigit
        viewModel.onCellSelected(cellB)
        val state = viewModel.uiState.value
        assertEquals(4, state.board[cellB])
        assertEquals(0, state.remainingDigitCounts[4 - 1])
        assertNull(state.lockedDigit)
        assertEquals(GameStatus.PLAYING, state.status)

        viewModel.pauseGame()
    }

    @Test
    fun strictMistakesPreventsDoubleCountAndTriggersGameOverAtThree() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        advanceTimeBy(4_000L)
        runCurrent()
        assertEquals(4L, viewModel.uiState.value.elapsedSeconds)

        val targetCell = ClassicGeometry.indexOf(row = 0, col = 2) // solution is 4
        viewModel.onCellSelected(targetCell)

        // 1st mistake
        viewModel.onDigitPressed(9)
        assertEquals(1, viewModel.uiState.value.mistakes)
        assertTrue(targetCell in viewModel.uiState.value.wrongCellIndices)
        assertEquals(GameStatus.PLAYING, viewModel.uiState.value.status)

        // Repeating the exact same wrong digit on the same cell must NOT double-count
        viewModel.onDigitPressed(9)
        assertEquals(1, viewModel.uiState.value.mistakes)

        // 2nd mistake (different wrong digit)
        viewModel.onDigitPressed(8)
        assertEquals(2, viewModel.uiState.value.mistakes)
        assertEquals(GameStatus.PLAYING, viewModel.uiState.value.status)

        // 3rd mistake triggers GAME_OVER and stops timer
        viewModel.onDigitPressed(7)
        val gameOverState = viewModel.uiState.value
        assertEquals(3, gameOverState.mistakes)
        assertEquals(GameStatus.GAME_OVER, gameOverState.status)
        assertNull(gameOverState.activeHint)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(4L, viewModel.uiState.value.elapsedSeconds)
    }

    @Test
    fun restartGameResetsStateFromGameOverAndRestartsTimer() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        advanceTimeBy(3_000L)
        runCurrent()

        val targetCell = ClassicGeometry.indexOf(row = 0, col = 2) // solution is 4
        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(9)
        viewModel.onDigitPressed(8)
        viewModel.onDigitPressed(7)
        assertEquals(GameStatus.GAME_OVER, viewModel.uiState.value.status)

        viewModel.restartGame()
        val resetState = viewModel.uiState.value
        assertEquals(GameStatus.PLAYING, resetState.status)
        assertEquals(fixture.puzzle, resetState.board)
        assertEquals(ClassicGameUiState.EMPTY_NOTES, resetState.notes)
        assertEquals(0, resetState.mistakes)
        assertEquals(0L, resetState.elapsedSeconds)
        assertFalse(resetState.canUndo)
        assertNull(resetState.selectedCellIndex)

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(2L, viewModel.uiState.value.elapsedSeconds)

        viewModel.pauseGame()
    }

    @Test
    fun completingFinalEmptyCellTriggersVictoryAndStopsTimer() = runTest(testDispatcher) {
        val cellA = ClassicGeometry.indexOf(row = 0, col = 2) // 4
        val cellB = ClassicGeometry.indexOf(row = 0, col = 3) // 6
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)
        val puzzle = solution.withValue(cellA, 0).withValue(cellB, 0)

        val viewModel = createViewModel(createFixtureFrom(puzzle, solution))
        runCurrent()

        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(2L, viewModel.uiState.value.elapsedSeconds)

        viewModel.onCellSelected(cellA)
        viewModel.onDigitPressed(solution[cellA])
        assertEquals(GameStatus.PLAYING, viewModel.uiState.value.status)
        assertEquals(50, viewModel.uiState.value.progressPercent)

        viewModel.onCellSelected(cellB)
        viewModel.onDigitPressed(solution[cellB])

        val victoryState = viewModel.uiState.value
        assertEquals(GameStatus.VICTORY, victoryState.status)
        assertEquals(100, victoryState.progressPercent)
        assertEquals(solution, victoryState.board)
        assertNull(victoryState.selectedCellIndex)
        assertNull(victoryState.lockedDigit)

        // Timer stays stopped after Victory
        advanceTimeBy(4_000L)
        runCurrent()
        assertEquals(2L, viewModel.uiState.value.elapsedSeconds)
    }

    @Test
    fun pencilAutoCleanUndoAndEraseBehaveStrictly() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        val targetCell = ClassicGeometry.indexOf(row = 0, col = 2) // solution = 4
        val rowPeer = ClassicGeometry.indexOf(row = 0, col = 3) // empty peer in Row 0
        val boxPeer = ClassicGeometry.indexOf(row = 1, col = 1) // empty peer in Box 0
        val bit4 = ClassicGeometry.digitBit(4)
        val bit6 = ClassicGeometry.digitBit(6)

        // Add notes on target cell and peers
        viewModel.togglePencilMode()
        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(4)
        viewModel.onCellSelected(rowPeer)
        viewModel.onDigitPressed(4)
        viewModel.onDigitPressed(6)
        viewModel.onCellSelected(boxPeer)
        viewModel.onDigitPressed(4)

        assertEquals(bit4 or bit6, viewModel.uiState.value.notes[rowPeer])
        assertEquals(bit4, viewModel.uiState.value.notes[boxPeer])

        // Place correct digit 4 in targetCell -> auto-cleans 4 from peers, keeps 6 in rowPeer
        viewModel.togglePencilMode()
        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(4)

        assertEquals(4, viewModel.uiState.value.board[targetCell])
        assertEquals(0, viewModel.uiState.value.notes[targetCell])
        assertEquals(bit6, viewModel.uiState.value.notes[rowPeer])
        assertEquals(0, viewModel.uiState.value.notes[boxPeer])

        // Undo restores both board and peer notes prior to auto-clean
        viewModel.onUndoPressed()
        assertEquals(0, viewModel.uiState.value.board[targetCell])
        assertEquals(bit4, viewModel.uiState.value.notes[targetCell])
        assertEquals(bit4 or bit6, viewModel.uiState.value.notes[rowPeer])
        assertEquals(bit4, viewModel.uiState.value.notes[boxPeer])

        // Wrong placement + Undo must NOT decrement mistakes
        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(9)
        assertEquals(1, viewModel.uiState.value.mistakes)
        viewModel.onUndoPressed()
        assertEquals(0, viewModel.uiState.value.board[targetCell])
        assertEquals(1, viewModel.uiState.value.mistakes)

        // Erase clears editable notes/digits and rejects given cells
        viewModel.onCellSelected(rowPeer)
        viewModel.onErasePressed()
        assertEquals(0, viewModel.uiState.value.notes[rowPeer])

        val givenCell = ClassicGeometry.indexOf(row = 0, col = 0)
        viewModel.onCellSelected(givenCell)
        viewModel.onErasePressed()
        assertEquals("Given cells cannot be erased", viewModel.uiState.value.bannerMessage)
        assertEquals(fixture.puzzle[givenCell], viewModel.uiState.value.board[givenCell])

        viewModel.pauseGame()
    }

    @Test
    fun fastPencilFillsValidCandidatesAndUndoesInOneStep() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        assertEquals(ClassicGameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)
        assertFalse(viewModel.uiState.value.canUndo)

        viewModel.onFastPencilPressed()
        val afterFastPencil = viewModel.uiState.value
        assertTrue(afterFastPencil.canUndo)
        assertNull(afterFastPencil.bannerMessage)

        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val expectedMask = if (fixture.puzzle[index] == 0) {
                fixture.puzzle.validCandidatesMask(index)
            } else {
                0
            }
            assertEquals(expectedMask, afterFastPencil.notes[index])
        }

        // Pressing Fast Pencil again when already filled shows banner and pushes no extra undo
        viewModel.onFastPencilPressed()
        assertEquals(
            "All valid candidates are already filled",
            viewModel.uiState.value.bannerMessage,
        )

        // A single Undo reverts the entire Fast Pencil operation
        viewModel.onUndoPressed()
        assertEquals(ClassicGameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)
        assertFalse(viewModel.uiState.value.canUndo)

        viewModel.pauseGame()
    }

    @Test
    fun smartHintBlocksConflictingBoardAndAppliesPlacementHintWithUndo() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val viewModel = createViewModel(fixture)
        runCurrent()

        // Introduce a wrong digit first
        val wrongCell = ClassicGeometry.indexOf(row = 0, col = 2) // solution = 4
        viewModel.onCellSelected(wrongCell)
        viewModel.onDigitPressed(1)

        viewModel.onRequestSmartHint()
        runCurrent()
        assertNull(viewModel.uiState.value.activeHint)
        assertFalse(viewModel.uiState.value.isComputingHint)
        assertEquals(
            "Fix highlighted mistakes before using Smart Hint",
            viewModel.uiState.value.bannerMessage,
        )

        // Undo the mistake, then request Smart Hint on clean board
        viewModel.onUndoPressed()
        viewModel.onRequestSmartHint()
        runCurrent()

        val hint = viewModel.uiState.value.activeHint
        assertNotNull(hint)
        assertEquals(HintActionType.PLACE_DIGIT, hint!!.actionType)
        val targetIndex = hint.targetCell.index
        val suggestedDigit = requireNotNull(hint.suggestedDigit)
        assertEquals(fixture.solution[targetIndex], suggestedDigit)
        assertEquals(targetIndex, viewModel.uiState.value.selectedCellIndex)

        // Apply hint and verify placement + Undo
        viewModel.onApplyActiveHint()
        assertNull(viewModel.uiState.value.activeHint)
        assertEquals(suggestedDigit, viewModel.uiState.value.board[targetIndex])
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.onUndoPressed()
        assertEquals(0, viewModel.uiState.value.board[targetIndex])

        viewModel.pauseGame()
    }

    @Test
    fun smartHintEliminationInitializesTrimsNotesAndUndoesInOneStep() = runTest(testDispatcher) {
        val eliminationFixture = createPointingPairEliminationFixture()
        val viewModel = createViewModel(eliminationFixture)
        runCurrent()

        assertEquals(ClassicGameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)

        viewModel.onRequestSmartHint()
        runCurrent()

        val hint = viewModel.uiState.value.activeHint
        assertNotNull(hint)
        assertEquals(HintActionType.ELIMINATE_CANDIDATES, hint!!.actionType)
        assertTrue(hint.eliminations.isNotEmpty())

        viewModel.onApplyActiveHint()
        val afterApply = viewModel.uiState.value
        assertNull(afterApply.activeHint)
        assertEquals("Applied ${hint.technique.displayName}", afterApply.bannerMessage)
        assertTrue(afterApply.canUndo)

        for (elimination in hint.eliminations) {
            val idx = elimination.cell.index
            val baseCandidates = eliminationFixture.puzzle.validCandidatesMask(idx)
            var removedMask = 0
            for (digit in elimination.digits) {
                removedMask = removedMask or ClassicGeometry.digitBit(digit)
            }
            val expectedMask = baseCandidates and removedMask.inv()
            assertEquals(expectedMask, afterApply.notes[idx])
            assertTrue(expectedMask != baseCandidates)
        }

        // Single Undo restores empty notes
        viewModel.onUndoPressed()
        assertEquals(ClassicGameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)
        assertFalse(viewModel.uiState.value.canUndo)

        viewModel.pauseGame()
    }

    private fun createViewModel(
        fixture: GeneratedClassicPuzzle,
        difficulty: Difficulty = fixture.requestedDifficulty,
    ): ClassicGameViewModel = ClassicGameViewModel(
        initialDifficulty = difficulty,
        puzzleProvider = { fixture },
        smartHintEngine = hintEngine,
        computeDispatcher = testDispatcher,
    )

    private fun createClassicFixture(): GeneratedClassicPuzzle = createFixtureFrom(
        puzzle = SudokuGrid9x9.fromString(CLASSIC_PUZZLE),
        solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION),
        difficulty = Difficulty.MEDIUM,
    )

    private fun createPointingPairEliminationFixture(): GeneratedClassicPuzzle {
        val solution = SudokuGrid9x9.fromString(CYCLIC_SOLUTION)
        val clearedCoords = listOf(
            // Box 0 / Row 0 pointing pair for digits 1 and 2 + {4,5} cycles (no singles anywhere)
            0 to 0, 0 to 1, 1 to 0, 1 to 1,
            0 to 3, 0 to 4, 2 to 3, 2 to 4,
            3 to 0, 3 to 1, 4 to 0, 4 to 2,
            3 to 3, 3 to 5, 5 to 3, 5 to 5,
            6 to 0, 6 to 1, 7 to 1, 7 to 2,
            6 to 4, 6 to 5, 8 to 4, 8 to 5,
        )
        var puzzle = solution
        for ((row, col) in clearedCoords) {
            puzzle = puzzle.withValue(row = row, col = col, digit = 0)
        }
        return createFixtureFrom(
            puzzle = puzzle,
            solution = solution,
            difficulty = Difficulty.HARD,
            maxTechnique = LogicTechnique.POINTING_PAIR_TRIPLE,
        )
    }

    private fun createFixtureFrom(
        puzzle: SudokuGrid9x9,
        solution: SudokuGrid9x9,
        difficulty: Difficulty = Difficulty.MEDIUM,
        maxTechnique: LogicTechnique? = LogicTechnique.NAKED_SINGLE,
    ): GeneratedClassicPuzzle = GeneratedClassicPuzzle(
        puzzle = puzzle,
        solution = solution,
        requestedDifficulty = difficulty,
        actualDifficulty = difficulty,
        maxTechnique = maxTechnique,
        clueCount = puzzle.filledCount,
        score = 100,
    )

    private companion object {
        const val CLASSIC_PUZZLE =
            "530070000" +
                "600195000" +
                "098000060" +
                "800060003" +
                "400803001" +
                "700020006" +
                "060000280" +
                "000419005" +
                "000080079"

        const val CLASSIC_SOLUTION =
            "534678912" +
                "672195348" +
                "198342567" +
                "859761423" +
                "426853791" +
                "713924856" +
                "961537284" +
                "287419635" +
                "345286179"

        const val CYCLIC_SOLUTION =
            "123456789" +
                "456789123" +
                "789123456" +
                "231564897" +
                "564897231" +
                "897231564" +
                "312645978" +
                "645978312" +
                "978312645"
    }
}
