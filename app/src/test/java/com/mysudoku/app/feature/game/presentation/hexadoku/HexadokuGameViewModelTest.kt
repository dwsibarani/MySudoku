package com.mysudoku.app.feature.game.presentation.hexadoku

import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.hexadoku.GeneratedHexadokuPuzzle
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuBitmaskSolver
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuHintActionType
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuPuzzleGenerator
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSessionSerializer
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHintEngine
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUndoEntry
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
class HexadokuGameViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val solver = HexadokuBitmaskSolver()
    private val generator = HexadokuPuzzleGenerator(solver)
    private val hintEngine = HexadokuSmartHintEngine(solver)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun startup_letterSymbolPlacement_39PeerAutoCleanAndAutoSave() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(42L), maxTimeMillis = Long.MAX_VALUE)
        val repository = FakeHexadokuSessionRepository()
        val viewModel = HexadokuGameViewModel(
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
        assertEquals(GameMode.HEXADOKU_16X16.name, repository.activeSession?.mode)
        assertNull(repository.activeSession?.difficulty)
        assertEquals(1, repository.savedSessions.size)

        // Pick an empty cell whose true solution is a letter symbol (10..16 / A..G) and has an empty peer.
        val targetCell = (0 until HexadokuGeometry.CELL_COUNT).first { idx ->
            fixture.puzzle.isEmpty(idx) &&
                fixture.solution[idx] in 10..16 &&
                HexadokuGeometry.peersOf[idx].any { peer -> fixture.puzzle.isEmpty(peer) }
        }
        val emptyPeer = HexadokuGeometry.peersOf[targetCell].first { fixture.puzzle.isEmpty(it) }
        val expectedLetterValue = fixture.solution[targetCell]
        val expectedBit = HexadokuGeometry.symbolBit(expectedLetterValue)

        // Add candidate note on empty peer.
        viewModel.togglePencilMode()
        viewModel.onCellSelected(emptyPeer)
        viewModel.onSymbolPressed(expectedLetterValue)
        assertTrue((viewModel.uiState.value.notes[emptyPeer] and expectedBit) != 0)

        // Place correct letter symbol on targetCell -> auto-cleans 39 peers, updates counts & auto-saves.
        viewModel.togglePencilMode()
        val remainingBefore = viewModel.uiState.value.remainingSymbolCounts[expectedLetterValue - 1]
        val savesBeforePlace = repository.savedSessions.size

        viewModel.onCellSelected(targetCell)
        viewModel.onSymbolPressed(expectedLetterValue)

        val state = viewModel.uiState.value
        assertEquals(expectedLetterValue, state.board[targetCell])
        assertEquals(0, state.notes[emptyPeer] and expectedBit)
        assertEquals(remainingBefore - 1, state.remainingSymbolCounts[expectedLetterValue - 1])
        assertTrue(state.progressPercent >= 0)
        assertEquals(savesBeforePlace + 1, repository.savedSessions.size)
        assertEquals(state.board.toSerializedString(), repository.activeSession?.boardState)

        viewModel.pauseGame()
    }

    @Test
    fun numberFirstLockedLetter_fastPencil_selectedCellNotesMaskAndUndo() = runTest(testDispatcher) {
        val solution = solver.generateSolvedGrid(Random(111L))
        // Leave 2 cells for 'A' (10) and 1 cell for 'B' (11) empty so locking 'A' exhausts cleanly.
        val cellsWithA = (0 until HexadokuGeometry.CELL_COUNT).filter { solution[it] == 10 }
        val emptyA1 = cellsWithA[0]
        val emptyA2 = cellsWithA[1]
        val emptyB = (0 until HexadokuGeometry.CELL_COUNT).first { solution[it] == 11 }
        val puzzle = solution
            .withValue(emptyA1, 0)
            .withValue(emptyA2, 0)
            .withValue(emptyB, 0)
        val fixture = GeneratedHexadokuPuzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = puzzle.filledCount,
        )

        val viewModel = HexadokuGameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        // Fast Pencil fills 16-bit valid candidates, exposed via selectedCellNotesMask, and 1 Undo reverts.
        viewModel.onCellSelected(emptyA1)
        viewModel.onFastPencilPressed()
        val expectedMaskA1 = puzzle.validCandidatesMask(emptyA1)
        assertEquals(expectedMaskA1, viewModel.uiState.value.selectedCellNotesMask)
        assertTrue((expectedMaskA1 and HexadokuGeometry.symbolBit(10)) != 0)
        assertTrue(viewModel.uiState.value.canUndo)

        viewModel.onUndoPressed()
        assertEquals(0, viewModel.uiState.value.selectedCellNotesMask)
        assertEquals(HexadokuGameUiState.EMPTY_NOTES, viewModel.uiState.value.notes)
        assertFalse(viewModel.uiState.value.canUndo)

        // NUMBER_FIRST locks letter 'A' (10), places it into both cells, then auto-unlocks when remaining hits 0.
        viewModel.toggleInputMode()
        assertEquals(InputMode.NUMBER_FIRST, viewModel.uiState.value.inputMode)
        viewModel.onSymbolPressed(10)
        assertEquals(10, viewModel.uiState.value.lockedValue)

        viewModel.onCellSelected(emptyA1)
        assertEquals(10, viewModel.uiState.value.board[emptyA1])
        assertEquals(10, viewModel.uiState.value.lockedValue)

        viewModel.onCellSelected(emptyA2)
        assertEquals(10, viewModel.uiState.value.board[emptyA2])
        assertEquals(0, viewModel.uiState.value.remainingSymbolCounts[9])
        assertNull(viewModel.uiState.value.lockedValue)

        viewModel.pauseGame()
    }

    @Test
    fun strictMistakes_gameOver_antiDoubleRecordFinalizeAndRestart() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(222L), maxTimeMillis = Long.MAX_VALUE)
        val repository = FakeHexadokuSessionRepository()
        val viewModel = HexadokuGameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            computeDispatcher = testDispatcher,
            clockMillis = { 1_700_000_050_000L },
        )
        runCurrent()

        val emptyCell = (0 until HexadokuGeometry.CELL_COUNT).first { fixture.puzzle.isEmpty(it) }
        val correctValue = fixture.solution[emptyCell]
        val wrongValues = (1..16).filter { it != correctValue }

        viewModel.onCellSelected(emptyCell)

        // 1st mistake
        viewModel.onSymbolPressed(wrongValues[0])
        assertEquals(1, viewModel.uiState.value.mistakes)

        // Repeating same wrong symbol on same cell must NOT double-count mistakes.
        viewModel.onSymbolPressed(wrongValues[0])
        assertEquals(1, viewModel.uiState.value.mistakes)

        // 2nd mistake
        viewModel.onSymbolPressed(wrongValues[1])
        assertEquals(2, viewModel.uiState.value.mistakes)
        assertEquals(SpecialGameStatus.PLAYING, viewModel.uiState.value.status)

        // 3rd mistake -> GAME_OVER + single finalizeSession call
        advanceTimeBy(6_000L)
        runCurrent()
        viewModel.onSymbolPressed(wrongValues[2])

        assertEquals(3, viewModel.uiState.value.mistakes)
        assertEquals(SpecialGameStatus.GAME_OVER, viewModel.uiState.value.status)
        assertNull(repository.activeSession)
        assertEquals(1, repository.recordedHistory.size)

        val history = repository.recordedHistory.single()
        assertEquals(GameMode.HEXADOKU_16X16.name, history.mode)
        assertNull(history.difficulty)
        assertFalse(history.completed)
        assertEquals(3, history.mistakes)
        assertEquals(6L, history.durationSeconds)

        // Restart resets board, mistakes, timer, and resumes PLAYING.
        viewModel.restartGame()
        assertEquals(SpecialGameStatus.PLAYING, viewModel.uiState.value.status)
        assertEquals(fixture.puzzle, viewModel.uiState.value.board)
        assertEquals(0, viewModel.uiState.value.mistakes)
        assertEquals(0L, viewModel.elapsedSeconds.value)
        assertNotNull(repository.activeSession)

        viewModel.pauseGame()
    }

    @Test
    fun victory_onFinalLetterSymbol_stopsTimerAndRecordsSingleHistoryEntry() = runTest(testDispatcher) {
        val solution = solver.generateSolvedGrid(Random(333L))
        // Pick the cell whose true solution is 'G' (value 16).
        val lastEmpty = (0 until HexadokuGeometry.CELL_COUNT).first { solution[it] == 16 }
        val puzzle = solution.withValue(lastEmpty, 0)
        val fixture = GeneratedHexadokuPuzzle(
            puzzle = puzzle,
            solution = solution,
            clueCount = puzzle.filledCount,
        )

        val repository = FakeHexadokuSessionRepository()
        val viewModel = HexadokuGameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            sessionRepository = repository,
            computeDispatcher = testDispatcher,
            clockMillis = { 1_700_000_090_000L },
        )
        runCurrent()

        advanceTimeBy(7_000L)
        runCurrent()
        assertEquals(7L, viewModel.elapsedSeconds.value)

        viewModel.onCellSelected(lastEmpty)
        viewModel.onSymbolPressed(16) // 'G'

        assertEquals(SpecialGameStatus.VICTORY, viewModel.uiState.value.status)
        assertNull(repository.activeSession)
        assertEquals(1, repository.recordedHistory.size)

        val history = repository.recordedHistory.single()
        assertEquals(GameMode.HEXADOKU_16X16.name, history.mode)
        assertNull(history.difficulty)
        assertTrue(history.completed)
        assertEquals(7L, history.durationSeconds)
        assertEquals(0, history.mistakes)

        // Timer stays stopped after victory.
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(7L, viewModel.elapsedSeconds.value)
    }

    @Test
    fun continueSession_restoresAdaptiveNotesAndDeltaUndo_andFallsBackOnCorrupt() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(444L), maxTimeMillis = Long.MAX_VALUE)
        val emptyCells = (0 until HexadokuGeometry.CELL_COUNT).filter { fixture.puzzle.isEmpty(it) }
        val filledCell = emptyCells[0]
        val noteCell = emptyCells[1]

        val savedBoard = fixture.puzzle.withValue(filledCell, fixture.solution[filledCell])
        val savedNotes = HexadokuGameUiState.EMPTY_NOTES.toMutableList().apply {
            this[noteCell] = HexadokuGeometry.symbolBit(10) or HexadokuGeometry.symbolBit(16)
        }.toList()
        val savedUndo = listOf(
            HexadokuUndoEntry(board = fixture.puzzle, notes = HexadokuGameUiState.EMPTY_NOTES),
            HexadokuUndoEntry(board = savedBoard, notes = HexadokuGameUiState.EMPTY_NOTES),
        )
        val validEntity = HexadokuSessionSerializer.toEntity(
            initialBoard = fixture.puzzle,
            board = savedBoard,
            solution = fixture.solution,
            notes = savedNotes,
            undoStack = savedUndo,
            elapsedSeconds = 215L,
            mistakes = 2,
            updatedAtEpochMs = 1_700_000_120_000L,
        )

        val validRepo = FakeHexadokuSessionRepository(initialSession = validEntity)
        val restoredVm = HexadokuGameViewModel(
            isContinuingSession = true,
            puzzleProvider = { error("Should not generate when restoring valid Hexadoku session") },
            smartHintEngine = hintEngine,
            sessionRepository = validRepo,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        assertEquals(SpecialGameStatus.PLAYING, restoredVm.uiState.value.status)
        assertEquals(savedBoard, restoredVm.uiState.value.board)
        assertEquals(savedNotes, restoredVm.uiState.value.notes)
        assertTrue(restoredVm.uiState.value.canUndo)
        assertEquals(2, restoredVm.uiState.value.mistakes)
        assertEquals(215L, restoredVm.elapsedSeconds.value)
        restoredVm.pauseGame()

        // Corrupt session (wrong mode or non-null difficulty) triggers deleteActiveSession & fallback.
        val corruptEntity = validEntity.copy(
            mode = GameMode.FAST_6X6.name,
            difficulty = Difficulty.HARD.name,
        )
        val corruptRepo = FakeHexadokuSessionRepository(initialSession = corruptEntity)
        val fallbackVm = HexadokuGameViewModel(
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
        val fixture = generator.generate(Random(555L), maxTimeMillis = Long.MAX_VALUE)
        val repository = FakeHexadokuSessionRepository()
        val backgroundEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val viewModel = HexadokuGameViewModel(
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

        assertEquals(5L, viewModel.elapsedSeconds.value)
        assertEquals(stateBeforeTicks, viewModel.uiState.value)
        assertEquals(savesBeforeTicks + 1, repository.savedSessions.size)
        assertEquals(5L, repository.activeSession?.elapsedSeconds)

        // Emit background event -> auto-pauses, saves snapshot, stops timer.
        val savesBeforeBg = repository.savedSessions.size
        backgroundEvents.tryEmit(Unit)
        runCurrent()

        assertEquals(SpecialGameStatus.PAUSED, viewModel.uiState.value.status)
        assertEquals(savesBeforeBg + 1, repository.savedSessions.size)

        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(5L, viewModel.elapsedSeconds.value)
    }

    @Test
    fun liveGameplayPreferences_andSmartHintApply_workCorrectly() = runTest(testDispatcher) {
        val fixture = generator.generate(Random(666L), maxTimeMillis = Long.MAX_VALUE)
        val prefsStore = FakeHexadokuGameplayPreferencesStore(
            GameplayPreferences(
                hapticFeedbackEnabled = false,
                autoCleanNotesEnabled = false,
                highlightPeersEnabled = false,
                highlightSameNumbersEnabled = false,
                defaultInputMode = InputMode.CELL_FIRST,
            ),
        )
        val viewModel = HexadokuGameViewModel(
            isContinuingSession = false,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            gameplayPreferencesStore = prefsStore,
            computeDispatcher = testDispatcher,
        )
        runCurrent()

        // With autoCleanNotesEnabled == false, peer notes remain intact after correct symbol placement.
        val targetCell = (0 until HexadokuGeometry.CELL_COUNT).first { idx ->
            fixture.puzzle.isEmpty(idx) &&
                HexadokuGeometry.peersOf[idx].any { peer -> fixture.puzzle.isEmpty(peer) }
        }
        val emptyPeer = HexadokuGeometry.peersOf[targetCell].first { fixture.puzzle.isEmpty(it) }
        val expectedValue = fixture.solution[targetCell]
        val expectedBit = HexadokuGeometry.symbolBit(expectedValue)

        viewModel.togglePencilMode()
        viewModel.onCellSelected(emptyPeer)
        viewModel.onSymbolPressed(expectedValue)
        viewModel.togglePencilMode()

        viewModel.onCellSelected(targetCell)
        viewModel.onSymbolPressed(expectedValue)
        assertTrue((viewModel.uiState.value.notes[emptyPeer] and expectedBit) != 0)

        prefsStore.setHighlightSameNumbersEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.highlightSameNumbersEnabled)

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
            HexadokuHintActionType.PLACE_SYMBOL -> {
                assertEquals(
                    activeHint.suggestedValue,
                    viewModel.uiState.value.board[activeHint.targetCell.index],
                )
                assertNotEquals(boardBeforeHint, viewModel.uiState.value.board)
            }

            HexadokuHintActionType.ELIMINATE_CANDIDATES -> {
                assertNotEquals(notesBeforeHint, viewModel.uiState.value.notes)
            }
        }

        viewModel.pauseGame()
    }

    private class FakeHexadokuSessionRepository(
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

    private class FakeHexadokuGameplayPreferencesStore(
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
