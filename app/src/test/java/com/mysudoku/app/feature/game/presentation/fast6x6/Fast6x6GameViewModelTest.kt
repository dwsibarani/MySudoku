package com.mysudoku.app.feature.game.presentation.fast6x6

import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6BitmaskSolver
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6HintActionType
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6PuzzleGenerator
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SessionSerializer
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHintEngine
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6UndoEntry
import com.mysudoku.app.feature.game.domain.fast6x6.GeneratedFast6x6Puzzle
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class Fast6x6GameViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val solver = Fast6x6BitmaskSolver()
    private val generator = Fast6x6PuzzleGenerator(solver)
    private val hintEngine = Fast6x6SmartHintEngine(solver)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startup_cellFirstPrompt_correctPlacementPeerAutoCleanAndAutoSave() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(42L))
        val repository = FakeFast6x6SessionRepository()
        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            computeDispatcher = testDispatcher,
            clockMillis = { 1_700_000_000_000L },
        )
        runCurrent()

        assertEquals(SpecialGameStatus.PLAYING, viewModel.uiState.value.status)
        assertNotNull(repository.activeSession)
        assertEquals(GameMode.FAST_6X6.name, repository.activeSession?.mode)
        assertNull(repository.activeSession?.difficulty)
        val initialSaveCount = repository.savedSessions.size
        assertEquals(1, initialSaveCount)

        // Pressing a digit in CELL_FIRST without selecting a cell shows prompt without mistake.
        viewModel.onDigitPressed(1)
        assertEquals("Select an empty cell first", viewModel.uiState.value.bannerMessage)
        assertEquals(0, viewModel.uiState.value.mistakes)

        // Pick an empty cell that also has an empty peer so we can verify 12-peer auto-clean notes.
        val targetCell = (0 until Fast6x6Geometry.CELL_COUNT).first { idx ->
            fixture.puzzle.isEmpty(idx) &&
                Fast6x6Geometry.peersOf[idx].any { peer -> fixture.puzzle.isEmpty(peer) }
        }
        val emptyPeer = Fast6x6Geometry.peersOf[targetCell].first { fixture.puzzle.isEmpty(it) }
        val expectedDigit = fixture.solution[targetCell]
        val expectedBit = Fast6x6Geometry.digitBit(expectedDigit)

        // Add note of expectedDigit on the empty peer.
        viewModel.togglePencilMode()
        viewModel.onCellSelected(emptyPeer)
        viewModel.onDigitPressed(expectedDigit)
        assertTrue((viewModel.uiState.value.notes[emptyPeer] and expectedBit) != 0)

        // Turn off pencil mode and place correct digit on targetCell.
        viewModel.togglePencilMode()
        val remainingBefore = viewModel.uiState.value.remainingDigitCounts[expectedDigit - 1]
        val savesBeforePlace = repository.savedSessions.size

        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(expectedDigit)

        val state = viewModel.uiState.value
        assertEquals(expectedDigit, state.board[targetCell])
        assertEquals(0, state.notes[emptyPeer] and expectedBit)
        assertEquals(remainingBefore - 1, state.remainingDigitCounts[expectedDigit - 1])
        assertTrue(state.progressPercent > 0)
        assertEquals(savesBeforePlace + 1, repository.savedSessions.size)
        assertEquals(state.board.toSerializedString(), repository.activeSession?.boardState)

        viewModel.pauseGame()
    }

    @Test
    fun numberFirst_pencil_fastPencil_undoAndErase_workCorrectly() = runTest(testDispatcher) {
        val solution = solver.generateSolvedGrid(Random(101L))
        // Keep only 2 empty cells sharing digit 1 so we can easily test auto-unlock on quota exhaustion.
        val cellsWithDigit1 = (0 until Fast6x6Geometry.CELL_COUNT).filter { solution[it] == 1 }
        val empty1 = cellsWithDigit1[0]
        val empty2 = cellsWithDigit1[1]
        val extraEmpty = (0 until Fast6x6Geometry.CELL_COUNT).first { solution[it] == 2 }
        val puzzle = solution
            .withValue(empty1, 0)
            .withValue(empty2, 0)
            .withValue(extraEmpty, 0)
        val fixture = GeneratedFast6x6Puzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = puzzle.filledCount,
        )

        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        // Fast Pencil fills valid candidates and 1 Undo reverts completely.
        viewModel.onFastPencilPressed()
        assertTrue(viewModel.uiState.value.notes[empty1] != 0)
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.onUndoPressed()
        assertEquals(Fast6x6GameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)
        assertFalse(viewModel.uiState.value.canUndo)

        // Erase on given cell shows prompt.
        val givenCell = (0 until Fast6x6Geometry.CELL_COUNT).first { !puzzle.isEmpty(it) }
        viewModel.onCellSelected(givenCell)
        viewModel.onErasePressed()
        assertEquals("Given cells cannot be edited", viewModel.uiState.value.bannerMessage)

        // Toggle to NUMBER_FIRST, lock digit 1, fill both empty cells for digit 1 -> auto-unlocks!
        viewModel.toggleInputMode()
        assertEquals(InputMode.NUMBER_FIRST, viewModel.uiState.value.inputMode)
        viewModel.onDigitPressed(1)
        assertEquals(1, viewModel.uiState.value.lockedDigit)

        viewModel.onCellSelected(empty1)
        assertEquals(1, viewModel.uiState.value.board[empty1])
        assertEquals(1, viewModel.uiState.value.lockedDigit)

        viewModel.onCellSelected(empty2)
        assertEquals(1, viewModel.uiState.value.board[empty2])
        assertEquals(0, viewModel.uiState.value.remainingDigitCounts[0])
        assertNull(viewModel.uiState.value.lockedDigit)

        // Erase editable cell clears its value.
        viewModel.toggleInputMode()
        viewModel.onCellSelected(empty2)
        viewModel.onErasePressed()
        assertEquals(0, viewModel.uiState.value.board[empty2])

        viewModel.pauseGame()
    }

    @Test
    fun strictMistakes_gameOver_antiDoubleRecordFinalizeAndRestart() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(77L))
        val repository = FakeFast6x6SessionRepository()
        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            computeDispatcher = testDispatcher,
            clockMillis = { 1_700_000_005_000L },
        )
        runCurrent()

        val emptyCell = (0 until Fast6x6Geometry.CELL_COUNT).first { fixture.puzzle.isEmpty(it) }
        val correctDigit = fixture.solution[emptyCell]
        val wrongDigits = (1..6).filter { it != correctDigit }

        viewModel.onCellSelected(emptyCell)

        // 1st mistake
        viewModel.onDigitPressed(wrongDigits[0])
        assertEquals(1, viewModel.uiState.value.mistakes)

        // Pressing the SAME wrong digit on the SAME cell does not double-count mistakes.
        viewModel.onDigitPressed(wrongDigits[0])
        assertEquals(1, viewModel.uiState.value.mistakes)

        // 2nd mistake
        viewModel.onDigitPressed(wrongDigits[1])
        assertEquals(2, viewModel.uiState.value.mistakes)
        assertEquals(SpecialGameStatus.PLAYING, viewModel.uiState.value.status)

        // 3rd mistake -> GAME_OVER + finalizeSession once
        advanceTimeBy(3_000L)
        runCurrent()
        viewModel.onDigitPressed(wrongDigits[2])

        assertEquals(3, viewModel.uiState.value.mistakes)
        assertEquals(SpecialGameStatus.GAME_OVER, viewModel.uiState.value.status)
        assertNull(repository.activeSession)
        assertEquals(1, repository.recordedHistory.size)

        val history = repository.recordedHistory.single()
        assertEquals(GameMode.FAST_6X6.name, history.mode)
        assertNull(history.difficulty)
        assertFalse(history.completed)
        assertEquals(3, history.mistakes)
        assertEquals(3L, history.durationSeconds)

        // Restart resets board, mistakes, elapsedSeconds, and returns to PLAYING.
        viewModel.restartGame()
        assertEquals(SpecialGameStatus.PLAYING, viewModel.uiState.value.status)
        assertEquals(fixture.puzzle, viewModel.uiState.value.board)
        assertEquals(0, viewModel.uiState.value.mistakes)
        assertEquals(0L, viewModel.elapsedSeconds.value)
        assertNotNull(repository.activeSession)

        viewModel.pauseGame()
    }

    @Test
    fun victory_stopsTimerAndRecordsSingleHistoryEntry() = runTest(testDispatcher) {
        val solution = solver.generateSolvedGrid(Random(202L))
        val lastEmpty = Fast6x6Geometry.indexOf(row = 2, col = 4)
        val puzzle = solution.withValue(lastEmpty, 0)
        val fixture = GeneratedFast6x6Puzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = puzzle.filledCount,
        )

        val repository = FakeFast6x6SessionRepository()
        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            computeDispatcher = testDispatcher,
            clockMillis = { 1_700_000_010_000L },
        )
        runCurrent()

        advanceTimeBy(4_000L)
        runCurrent()
        assertEquals(4L, viewModel.elapsedSeconds.value)

        viewModel.onCellSelected(lastEmpty)
        viewModel.onDigitPressed(solution[lastEmpty])

        assertEquals(SpecialGameStatus.VICTORY, viewModel.uiState.value.status)
        assertNull(repository.activeSession)
        assertEquals(1, repository.recordedHistory.size)

        val history = repository.recordedHistory.single()
        assertEquals(GameMode.FAST_6X6.name, history.mode)
        assertNull(history.difficulty)
        assertTrue(history.completed)
        assertEquals(4L, history.durationSeconds)
        assertEquals(0, history.mistakes)

        // Advancing time after victory does not increment elapsedSeconds.
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(4L, viewModel.elapsedSeconds.value)
    }

    @Test
    fun continueSession_restoresValidSessionAndFallsBackOnCorruptSession() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(303L))
        val emptyCells = (0 until Fast6x6Geometry.CELL_COUNT).filter { fixture.puzzle.isEmpty(it) }
        val filledCell = emptyCells[0]
        val noteCell = emptyCells[1]

        val savedBoard = fixture.puzzle.withValue(filledCell, fixture.solution[filledCell])
        val savedNotes = Fast6x6GameUiState.EMPTY_NOTES.toMutableList().apply {
            this[noteCell] = Fast6x6Geometry.digitBit(2) or Fast6x6Geometry.digitBit(5)
        }.toList()
        val savedUndo = listOf(
            Fast6x6UndoEntry(board = fixture.puzzle, notes = Fast6x6GameUiState.EMPTY_NOTES),
        )
        val validEntity = Fast6x6SessionSerializer.toEntity(
            initialBoard = fixture.puzzle,
            board = savedBoard,
            solution = fixture.solution,
            notes = savedNotes,
            undoStack = savedUndo,
            elapsedSeconds = 87L,
            mistakes = 1,
            updatedAtEpochMs = 1_700_000_020_000L,
        )

        val validRepo = FakeFast6x6SessionRepository(initialSession = validEntity)
        val restoredVm = Fast6x6GameViewModel(
            isContinuingSession = true,
            puzzleProvider = { error("Should not generate when restoring valid session") },
            smartHintEngine = hintEngine,
            sessionRepository = validRepo,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        assertEquals(SpecialGameStatus.PLAYING, restoredVm.uiState.value.status)
        assertEquals(savedBoard, restoredVm.uiState.value.board)
        assertEquals(savedNotes, restoredVm.uiState.value.notes)
        assertTrue(restoredVm.uiState.value.canUndo)
        assertEquals(1, restoredVm.uiState.value.mistakes)
        assertEquals(87L, restoredVm.elapsedSeconds.value)
        restoredVm.pauseGame()

        // Corrupt session (non-null difficulty) triggers deleteActiveSession and fresh generation.
        val corruptEntity = validEntity.copy(difficulty = Difficulty.MEDIUM.name)
        val corruptRepo = FakeFast6x6SessionRepository(initialSession = corruptEntity)
        val fallbackVm = Fast6x6GameViewModel(
            isContinuingSession = true,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = corruptRepo,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        assertEquals(1, corruptRepo.deleteCalls)
        assertEquals(SpecialGameStatus.PLAYING, fallbackVm.uiState.value.status)
        assertEquals(fixture.puzzle, fallbackVm.uiState.value.board)
        assertEquals(0L, fallbackVm.elapsedSeconds.value)
        fallbackVm.pauseGame()
    }

    @Test
    fun isolatedTimer_periodicAutoSaveAtFiveSeconds_andBackgroundAutoPause() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(404L))
        val repository = FakeFast6x6SessionRepository()
        val backgroundEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            appBackgroundEvents = backgroundEvents,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        val stateBeforeTicks = viewModel.uiState.value
        val savesBeforeTicks = repository.savedSessions.size

        advanceTimeBy(5_000L)
        runCurrent()

        // Timer updates independently without mutating uiState, and triggers periodic auto-save at 5s.
        assertEquals(5L, viewModel.elapsedSeconds.value)
        assertEquals(stateBeforeTicks, viewModel.uiState.value)
        assertEquals(savesBeforeTicks + 1, repository.savedSessions.size)
        assertEquals(5L, repository.activeSession?.elapsedSeconds)

        // Emitting appBackgroundEvents auto-pauses, flushes session, and stops the timer.
        val savesBeforeBackground = repository.savedSessions.size
        backgroundEvents.tryEmit(Unit)
        runCurrent()

        assertEquals(SpecialGameStatus.PAUSED, viewModel.uiState.value.status)
        assertEquals(savesBeforeBackground + 1, repository.savedSessions.size)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(5L, viewModel.elapsedSeconds.value)
    }

    @Test
    fun liveGameplayPreferences_andSmartHintApply_workCorrectly() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(505L))
        val prefsStore = FakeFast6x6GameplayPreferencesStore(
            GameplayPreferences(
                hapticFeedbackEnabled = false,
                autoCleanNotesEnabled = false,
                highlightPeersEnabled = false,
                highlightSameNumbersEnabled = false,
                defaultInputMode = InputMode.NUMBER_FIRST,
            ),
        )
        val viewModel = Fast6x6GameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            gameplayPreferencesStore = prefsStore,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        // Initial preferences applied to state including defaultInputMode.
        assertEquals(InputMode.NUMBER_FIRST, viewModel.uiState.value.inputMode)
        assertFalse(viewModel.uiState.value.hapticFeedbackEnabled)
        assertFalse(viewModel.uiState.value.highlightPeersEnabled)
        assertFalse(viewModel.uiState.value.highlightSameNumbersEnabled)

        // With autoCleanNotesEnabled == false, peer notes remain intact after correct placement.
        val targetCell = (0 until Fast6x6Geometry.CELL_COUNT).first { idx ->
            fixture.puzzle.isEmpty(idx) &&
                Fast6x6Geometry.peersOf[idx].any { peer -> fixture.puzzle.isEmpty(peer) }
        }
        val emptyPeer = Fast6x6Geometry.peersOf[targetCell].first { fixture.puzzle.isEmpty(it) }
        val expectedDigit = fixture.solution[targetCell]
        val expectedBit = Fast6x6Geometry.digitBit(expectedDigit)

        viewModel.setInputMode(InputMode.CELL_FIRST)
        viewModel.togglePencilMode()
        viewModel.onCellSelected(emptyPeer)
        viewModel.onDigitPressed(expectedDigit)
        viewModel.togglePencilMode()

        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(expectedDigit)
        assertTrue((viewModel.uiState.value.notes[emptyPeer] and expectedBit) != 0)

        // Live preference update reflects in uiState.
        prefsStore.setHighlightPeersEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.highlightPeersEnabled)

        // Request and apply Smart Hint.
        viewModel.onRequestSmartHint()
        runCurrent()
        val activeHint = viewModel.uiState.value.activeHint
        assertNotNull(activeHint)
        val boardBeforeHint = viewModel.uiState.value.board
        val notesBeforeHint = viewModel.uiState.value.notes

        viewModel.onApplyActiveHint()
        assertNull(viewModel.uiState.value.activeHint)
        when (activeHint!!.actionType) {
            Fast6x6HintActionType.PLACE_DIGIT -> {
                assertEquals(
                    activeHint.suggestedDigit,
                    viewModel.uiState.value.board[activeHint.targetCell.index],
                )
                assertNotEquals(boardBeforeHint, viewModel.uiState.value.board)
            }

            Fast6x6HintActionType.ELIMINATE_CANDIDATES -> {
                assertNotEquals(notesBeforeHint, viewModel.uiState.value.notes)
            }
        }

        viewModel.pauseGame()
    }

    private class FakeFast6x6SessionRepository(
        initialSession: GameSessionEntity? = null,
    ) : GameSessionRepository {
        var activeSession: GameSessionEntity? = initialSession
        val savedSessions = mutableListOf<GameSessionEntity>()
        val recordedHistory = mutableListOf<GameHistoryEntity>()
        var deleteCalls: Int = 0

        override suspend fun loadActiveSession(): GameSessionEntity? = activeSession

        override fun saveActiveSession(entity: GameSessionEntity) {
            activeSession = entity
            savedSessions.add(entity)
        }

        override fun deleteActiveSession() {
            deleteCalls++
            activeSession = null
        }

        override fun finalizeSession(history: GameHistoryEntity) {
            activeSession = null
            recordedHistory.add(history)
        }
    }

    private class FakeFast6x6GameplayPreferencesStore(
        initial: GameplayPreferences = GameplayPreferences(),
    ) : GameplayPreferencesStore {
        private val state = MutableStateFlow(initial)
        override val gameplayPreferences: Flow<GameplayPreferences> = state

        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
            state.update { it.copy(hapticFeedbackEnabled = enabled) }
        }

        override suspend fun setAutoCleanNotesEnabled(enabled: Boolean) {
            state.update { it.copy(autoCleanNotesEnabled = enabled) }
        }

        override suspend fun setHighlightPeersEnabled(enabled: Boolean) {
            state.update { it.copy(highlightPeersEnabled = enabled) }
        }

        override suspend fun setHighlightSameNumbersEnabled(enabled: Boolean) {
            state.update { it.copy(highlightSameNumbersEnabled = enabled) }
        }

        override suspend fun setDefaultInputMode(mode: InputMode) {
            state.update { it.copy(defaultInputMode = mode) }
        }
    }
}
