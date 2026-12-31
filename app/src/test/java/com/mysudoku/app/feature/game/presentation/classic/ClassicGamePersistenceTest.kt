package com.mysudoku.app.feature.game.presentation.classic

import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.ClassicHumanSolver
import com.mysudoku.app.feature.game.domain.classic.ClassicSessionSerializer
import com.mysudoku.app.feature.game.domain.classic.ClassicSmartHintEngine
import com.mysudoku.app.feature.game.domain.classic.ClassicUndoEntry
import com.mysudoku.app.feature.game.domain.classic.FastBitmaskSolver
import com.mysudoku.app.feature.game.domain.classic.GeneratedClassicPuzzle
import com.mysudoku.app.feature.game.domain.classic.LogicTechnique
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClassicGamePersistenceTest {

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
    fun autoSavesOnStartMovesAndEveryFiveSecondsOfTimer() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val repository = FakeGameSessionRepository()
        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.MEDIUM,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            continueSession = false,
            sessionRepository = repository,
            clockMillisProvider = { 1_700_000_000_000L },
        )
        runCurrent()

        // 1. Initial puzzle start saves immediately
        assertEquals(GameStatus.PLAYING, viewModel.uiState.value.status)
        assertNotNull(repository.activeSession)
        val savesAfterStart = repository.savedSessions.size
        assertEquals(1, savesAfterStart)

        // 2. Digit placement saves updated board
        val targetCell = ClassicGeometry.indexOf(row = 0, col = 2)
        val expectedDigit = fixture.solution[targetCell]
        viewModel.onCellSelected(targetCell)
        viewModel.onDigitPressed(expectedDigit)
        assertEquals(savesAfterStart + 1, repository.savedSessions.size)
        assertEquals(
            viewModel.uiState.value.board.toSerializedString(),
            repository.activeSession?.boardState,
        )

        // 3. Pencil note saves updated notes
        val noteCell = ClassicGeometry.indexOf(row = 0, col = 3)
        viewModel.togglePencilMode()
        viewModel.onCellSelected(noteCell)
        viewModel.onDigitPressed(6)
        assertEquals(savesAfterStart + 2, repository.savedSessions.size)
        assertTrue(repository.activeSession?.notesState?.isNotEmpty() == true)

        // 4. Undo saves restored board/notes
        viewModel.onUndoPressed()
        assertEquals(savesAfterStart + 3, repository.savedSessions.size)
        assertEquals("", repository.activeSession?.notesState)

        // 5. Advancing timer by 5 seconds triggers periodic auto-save
        val savesBeforeTimer = repository.savedSessions.size
        advanceTimeBy(5_000L)
        runCurrent()
        assertEquals(savesBeforeTimer + 1, repository.savedSessions.size)
        assertEquals(5L, repository.activeSession?.elapsedSeconds)

        viewModel.pauseGame()
    }

    @Test
    fun continueSessionRestoresValidSessionWithoutRegenerating() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val filledCell = ClassicGeometry.indexOf(row = 0, col = 2)
        val noteCell = ClassicGeometry.indexOf(row = 0, col = 3)
        val progressedBoard = fixture.puzzle.withValue(filledCell, fixture.solution[filledCell])
        val savedNotes = MutableList(ClassicGeometry.CELL_COUNT) { 0 }.apply {
            this[noteCell] = ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(6)
        }
        val savedUndo = listOf(
            ClassicUndoEntry(
                board = fixture.puzzle,
                notes = ClassicGameUiState.EMPTY_NOTES,
            ),
        )

        val storedEntity = ClassicSessionSerializer.toEntity(
            difficulty = Difficulty.EXPERT,
            initialBoard = fixture.puzzle,
            board = progressedBoard,
            solution = fixture.solution,
            notes = savedNotes,
            undoStack = savedUndo,
            elapsedSeconds = 142L,
            mistakes = 2,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        val repository = FakeGameSessionRepository(initialSession = storedEntity)
        var providerInvocations = 0
        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.EASY,
            puzzleProvider = {
                providerInvocations++
                fixture
            },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            continueSession = true,
            sessionRepository = repository,
        )
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(0, providerInvocations)
        assertEquals(GameStatus.PLAYING, state.status)
        assertEquals(Difficulty.EXPERT, state.difficulty)
        assertEquals(progressedBoard, state.board)
        assertEquals(savedNotes, state.notes)
        assertTrue(state.canUndo)
        assertEquals(142L, state.elapsedSeconds)
        assertEquals(2, state.mistakes)

        viewModel.pauseGame()
    }

    @Test
    fun continueSessionDeletesCorruptSessionAndFallsBackToNewPuzzle() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val corruptEntity = GameSessionEntity(
            id = GameSessionEntity.ACTIVE_SESSION_ID,
            mode = GameMode.CLASSIC_9X9.name,
            difficulty = Difficulty.HARD.name,
            initialBoardState = CLASSIC_PUZZLE,
            boardState = "BROKEN_BOARD_STATE",
            solutionState = CLASSIC_SOLUTION,
            elapsedSeconds = 99L,
            mistakes = 1,
            updatedAtEpochMs = 1_700_000_000_000L,
        )

        val repository = FakeGameSessionRepository(initialSession = corruptEntity)
        var providerInvocations = 0
        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.HARD,
            puzzleProvider = {
                providerInvocations++
                fixture
            },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            continueSession = true,
            sessionRepository = repository,
        )
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1, providerInvocations)
        assertTrue(repository.deleteCount >= 1)
        assertEquals(GameStatus.PLAYING, state.status)
        assertEquals(fixture.puzzle, state.board)
        assertEquals(0L, state.elapsedSeconds)
        assertEquals(0, state.mistakes)
        assertNotNull(repository.activeSession)

        viewModel.pauseGame()
    }

    @Test
    fun victoryDeletesActiveSessionAndRecordsSingleCompletedHistory() = runTest(testDispatcher) {
        val solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION)
        val lastCell = ClassicGeometry.indexOf(row = 8, col = 8)
        val oneMoveLeftBoard = solution.withValue(lastCell, 0)
        val fixture = createFixtureFrom(
            puzzle = oneMoveLeftBoard,
            solution = solution,
            difficulty = Difficulty.EXPERT,
        )

        val repository = FakeGameSessionRepository()
        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.EXPERT,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            sessionRepository = repository,
            clockMillisProvider = { 1_700_000_123_456L },
        )
        runCurrent()

        advanceTimeBy(7_000L)
        runCurrent()

        viewModel.onCellSelected(lastCell)
        viewModel.onDigitPressed(solution[lastCell])

        assertEquals(GameStatus.VICTORY, viewModel.uiState.value.status)
        assertNull(repository.activeSession)
        assertEquals(1, repository.finalizedHistories.size)

        val recorded = repository.finalizedHistories.single()
        assertEquals(GameMode.CLASSIC_9X9.name, recorded.mode)
        assertEquals(Difficulty.EXPERT.name, recorded.difficulty)
        assertTrue(recorded.completed)
        assertEquals(7L, recorded.durationSeconds)
        assertEquals(0, recorded.mistakes)
        assertEquals(1_700_000_123_456L, recorded.completedAtEpochMs)

        // Subsequent inputs after victory must not duplicate history or re-save session
        viewModel.onCellSelected(lastCell)
        viewModel.onDigitPressed(solution[lastCell])
        assertNull(repository.activeSession)
        assertEquals(1, repository.finalizedHistories.size)
    }

    @Test
    fun gameOverDeletesActiveSessionAndRecordsSingleIncompleteHistory() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val repository = FakeGameSessionRepository()
        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.MEDIUM,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            sessionRepository = repository,
            clockMillisProvider = { 1_700_000_555_000L },
        )
        runCurrent()

        val emptyCell = ClassicGeometry.indexOf(row = 0, col = 2) // expected 4
        val wrongDigits = listOf(1, 2, 9)
        viewModel.onCellSelected(emptyCell)
        for (wrongDigit in wrongDigits) {
            viewModel.onDigitPressed(wrongDigit)
        }

        assertEquals(GameStatus.GAME_OVER, viewModel.uiState.value.status)
        assertEquals(3, viewModel.uiState.value.mistakes)
        assertNull(repository.activeSession)
        assertEquals(1, repository.finalizedHistories.size)

        val recorded = repository.finalizedHistories.single()
        assertEquals(GameMode.CLASSIC_9X9.name, recorded.mode)
        assertEquals(Difficulty.MEDIUM.name, recorded.difficulty)
        assertFalse(recorded.completed)
        assertEquals(3, recorded.mistakes)
        assertEquals(1_700_000_555_000L, recorded.completedAtEpochMs)

        // Extra wrong press after Game Over does not duplicate history
        viewModel.onDigitPressed(8)
        assertNull(repository.activeSession)
        assertEquals(1, repository.finalizedHistories.size)
    }

    @Test
    fun backgroundSignalPausesPlayingGameStopsTimerAndSavesSnapshot() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val repository = FakeGameSessionRepository()
        val backgroundEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.MEDIUM,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            sessionRepository = repository,
            appBackgroundEvents = backgroundEvents,
        )
        runCurrent()

        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(3L, viewModel.uiState.value.elapsedSeconds)

        val savesBeforeBackground = repository.savedSessions.size
        backgroundEvents.tryEmit(Unit)
        runCurrent()

        assertEquals(GameStatus.PAUSED, viewModel.uiState.value.status)
        assertEquals(savesBeforeBackground + 1, repository.savedSessions.size)
        assertEquals(3L, repository.activeSession?.elapsedSeconds)

        // Timer remains stopped while paused
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(3L, viewModel.uiState.value.elapsedSeconds)
    }

    @Test
    fun gameplayPreferencesControlDefaultInputModeAutoCleanNotesAndLiveUiFlags() = runTest(testDispatcher) {
        val fixture = createClassicFixture()
        val prefsStore = FakeGameplayPreferencesStore(
            initial = GameplayPreferences(
                hapticFeedbackEnabled = false,
                autoCleanNotesEnabled = false,
                highlightPeersEnabled = true,
                highlightSameNumbersEnabled = false,
                defaultInputMode = InputMode.NUMBER_FIRST,
            ),
        )

        val viewModel = ClassicGameViewModel(
            initialDifficulty = Difficulty.MEDIUM,
            puzzleProvider = { fixture },
            smartHintEngine = hintEngine,
            computeDispatcher = testDispatcher,
            gameplayPreferencesStore = prefsStore,
        )
        runCurrent()

        // 1. Default input mode & initial UI flags applied at start
        val initialState = viewModel.uiState.value
        assertEquals(InputMode.NUMBER_FIRST, initialState.inputMode)
        assertFalse(initialState.hapticFeedbackEnabled)
        assertTrue(initialState.highlightPeersEnabled)
        assertFalse(initialState.highlightSameNumbersEnabled)

        // Switch to Cell-First to place a peer note and verify autoCleanNotesEnabled = false
        viewModel.setInputMode(InputMode.CELL_FIRST)
        val placementCell = ClassicGeometry.indexOf(row = 0, col = 2) // expected digit 4
        val peerCell = ClassicGeometry.indexOf(row = 0, col = 3) // same row peer
        val digit4 = fixture.solution[placementCell]

        viewModel.togglePencilMode()
        viewModel.onCellSelected(peerCell)
        viewModel.onDigitPressed(digit4)
        assertTrue((viewModel.uiState.value.notes[peerCell] and ClassicGeometry.digitBit(digit4)) != 0)

        // Place correct digit 4 with autoCleanNotesEnabled = false -> peer note preserved
        viewModel.togglePencilMode()
        viewModel.onCellSelected(placementCell)
        viewModel.onDigitPressed(digit4)
        assertEquals(digit4, viewModel.uiState.value.board[placementCell])
        assertTrue((viewModel.uiState.value.notes[peerCell] and ClassicGeometry.digitBit(digit4)) != 0)

        // Enable autoCleanNotesEnabled live, undo, and place again -> peer note cleaned
        prefsStore.setAutoCleanNotesEnabled(true)
        prefsStore.setHighlightPeersEnabled(false)
        prefsStore.setHighlightSameNumbersEnabled(true)
        prefsStore.setHapticFeedbackEnabled(true)
        runCurrent()

        val updatedFlagState = viewModel.uiState.value
        assertFalse(updatedFlagState.highlightPeersEnabled)
        assertTrue(updatedFlagState.highlightSameNumbersEnabled)
        assertTrue(updatedFlagState.hapticFeedbackEnabled)

        viewModel.onUndoPressed()
        viewModel.onCellSelected(placementCell)
        viewModel.onDigitPressed(digit4)
        assertEquals(0, viewModel.uiState.value.notes[peerCell] and ClassicGeometry.digitBit(digit4))

        viewModel.pauseGame()
    }

    private fun createClassicFixture(): GeneratedClassicPuzzle = createFixtureFrom(
        puzzle = SudokuGrid9x9.fromString(CLASSIC_PUZZLE),
        solution = SudokuGrid9x9.fromString(CLASSIC_SOLUTION),
        difficulty = Difficulty.MEDIUM,
    )

    private fun createFixtureFrom(
        puzzle: SudokuGrid9x9,
        solution: SudokuGrid9x9,
        difficulty: Difficulty = Difficulty.MEDIUM,
    ): GeneratedClassicPuzzle = GeneratedClassicPuzzle(
        puzzle = puzzle,
        solution = solution,
        requestedDifficulty = difficulty,
        actualDifficulty = difficulty,
        maxTechnique = LogicTechnique.NAKED_SINGLE,
        clueCount = puzzle.filledCount,
        score = 100,
    )

    private class FakeGameSessionRepository(
        initialSession: GameSessionEntity? = null,
    ) : GameSessionRepository {
        var activeSession: GameSessionEntity? = initialSession
            private set

        val savedSessions: MutableList<GameSessionEntity> = mutableListOf()
        var deleteCount: Int = 0
            private set
        val finalizedHistories: MutableList<GameHistoryEntity> = mutableListOf()

        override suspend fun loadActiveSession(): GameSessionEntity? = activeSession

        override fun saveActiveSession(entity: GameSessionEntity) {
            activeSession = entity
            savedSessions.add(entity)
        }

        override fun deleteActiveSession() {
            activeSession = null
            deleteCount++
        }

        override fun finalizeSession(history: GameHistoryEntity) {
            activeSession = null
            deleteCount++
            finalizedHistories.add(history)
        }
    }

    private class FakeGameplayPreferencesStore(
        initial: GameplayPreferences = GameplayPreferences(),
    ) : GameplayPreferencesStore {
        private val stateFlow = MutableStateFlow(initial)

        override val gameplayPreferences: Flow<GameplayPreferences> = stateFlow

        override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
            stateFlow.update { it.copy(hapticFeedbackEnabled = enabled) }
        }

        override suspend fun setAutoCleanNotesEnabled(enabled: Boolean) {
            stateFlow.update { it.copy(autoCleanNotesEnabled = enabled) }
        }

        override suspend fun setHighlightPeersEnabled(enabled: Boolean) {
            stateFlow.update { it.copy(highlightPeersEnabled = enabled) }
        }

        override suspend fun setHighlightSameNumbersEnabled(enabled: Boolean) {
            stateFlow.update { it.copy(highlightSameNumbersEnabled = enabled) }
        }

        override suspend fun setDefaultInputMode(mode: InputMode) {
            stateFlow.update { it.copy(defaultInputMode = mode) }
        }
    }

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
    }
}
