package com.mysudoku.app.feature.game.presentation.classic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.ClassicPuzzleGenerator
import com.mysudoku.app.feature.game.domain.classic.ClassicSessionSerializer
import com.mysudoku.app.feature.game.domain.classic.ClassicSmartHintEngine
import com.mysudoku.app.feature.game.domain.classic.ClassicUndoEntry
import com.mysudoku.app.feature.game.domain.classic.GeneratedClassicPuzzle
import com.mysudoku.app.feature.game.domain.classic.HintActionType
import com.mysudoku.app.feature.game.domain.classic.SmartHintResult
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ClassicGameViewModel internal constructor(
    private val initialDifficulty: Difficulty,
    private val puzzleProvider: (Difficulty) -> GeneratedClassicPuzzle,
    private val smartHintEngine: ClassicSmartHintEngine,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val continueSession: Boolean = false,
    private val sessionRepository: GameSessionRepository? = null,
    private val gameplayPreferencesStore: GameplayPreferencesStore? = null,
    private val appBackgroundEvents: Flow<Unit> = emptyFlow(),
    private val clockMillisProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    constructor(
        initialDifficulty: Difficulty,
        puzzleGenerator: ClassicPuzzleGenerator,
        smartHintEngine: ClassicSmartHintEngine,
        computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
        continueSession: Boolean = false,
        sessionRepository: GameSessionRepository? = null,
        gameplayPreferencesStore: GameplayPreferencesStore? = null,
        appBackgroundEvents: Flow<Unit> = emptyFlow(),
    ) : this(
        initialDifficulty = initialDifficulty,
        puzzleProvider = { difficulty -> puzzleGenerator.generate(difficulty) },
        smartHintEngine = smartHintEngine,
        computeDispatcher = computeDispatcher,
        continueSession = continueSession,
        sessionRepository = sessionRepository,
        gameplayPreferencesStore = gameplayPreferencesStore,
        appBackgroundEvents = appBackgroundEvents,
    )

    private val _uiState = MutableStateFlow(
        ClassicGameUiState(
            difficulty = initialDifficulty,
            status = GameStatus.LOADING,
        ),
    )
    val uiState: StateFlow<ClassicGameUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ClassicUndoSnapshot>()
    private var generationJob: Job? = null
    private var hintJob: Job? = null
    private var timerJob: Job? = null

    private var currentPreferences: GameplayPreferences = GameplayPreferences()
    private var autoCleanNotesEnabled: Boolean = true
    private var defaultInputMode: InputMode = InputMode.CELL_FIRST
    private var hasRecordedOutcomeForCurrentGame: Boolean = false

    init {
        if (gameplayPreferencesStore != null) {
            viewModelScope.launch {
                gameplayPreferencesStore.gameplayPreferences.collect { prefs ->
                    applyPreferences(prefs)
                }
            }
        }

        viewModelScope.launch {
            appBackgroundEvents.collect {
                when (_uiState.value.status) {
                    GameStatus.PLAYING -> pauseGame()
                    GameStatus.PAUSED -> persistCurrentSessionIfActive()
                    else -> Unit
                }
            }
        }

        if (continueSession && sessionRepository != null) {
            restoreOrStartSession()
        } else {
            startNewGame(initialDifficulty)
        }
    }

    fun startNewGame(difficulty: Difficulty = _uiState.value.difficulty) {
        generationJob?.cancel()
        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        hasRecordedOutcomeForCurrentGame = false

        _uiState.value = ClassicGameUiState(
            difficulty = difficulty,
            status = GameStatus.LOADING,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )

        generationJob = viewModelScope.launch {
            loadGeneratedPuzzle(difficulty)
        }
    }

    private fun restoreOrStartSession() {
        generationJob?.cancel()
        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        hasRecordedOutcomeForCurrentGame = false

        _uiState.value = ClassicGameUiState(
            difficulty = initialDifficulty,
            status = GameStatus.LOADING,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )

        generationJob = viewModelScope.launch {
            gameplayPreferencesStore?.gameplayPreferences?.firstOrNull()?.let { prefs ->
                applyPreferences(prefs)
            }

            val entity = sessionRepository?.loadActiveSession()
            val restored = entity?.let { ClassicSessionSerializer.fromEntityOrNull(it) }

            if (restored != null) {
                undoStack.clear()
                for (entry in restored.undoStack) {
                    undoStack.addLast(
                        ClassicUndoSnapshot(
                            board = entry.board,
                            notes = entry.notes,
                        ),
                    )
                }

                val derived = computeDerivedMetrics(
                    initialBoard = restored.initialBoard,
                    board = restored.board,
                    solution = restored.solution,
                )

                _uiState.value = ClassicGameUiState(
                    difficulty = restored.difficulty,
                    status = GameStatus.PLAYING,
                    initialBoard = restored.initialBoard,
                    board = restored.board,
                    solution = restored.solution,
                    notes = restored.notes,
                    inputMode = defaultInputMode,
                    mistakes = restored.mistakes,
                    elapsedSeconds = restored.elapsedSeconds,
                    canUndo = undoStack.isNotEmpty(),
                    wrongCellIndices = derived.wrongCellIndices,
                    conflictingCellIndices = derived.conflictingCellIndices,
                    remainingDigitCounts = derived.remainingDigitCounts,
                    progressPercent = derived.progressPercent,
                    highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
                    highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
                    hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
                )
                persistCurrentSessionIfActive()
                startTimer()
            } else {
                if (entity != null) {
                    sessionRepository.deleteActiveSession()
                }
                loadGeneratedPuzzle(initialDifficulty)
            }
        }
    }

    private suspend fun loadGeneratedPuzzle(difficulty: Difficulty) {
        gameplayPreferencesStore?.gameplayPreferences?.firstOrNull()?.let { prefs ->
            applyPreferences(prefs)
        }

        val generated = withContext(computeDispatcher) {
            puzzleProvider(difficulty)
        }
        val initialBoard = generated.puzzle
        val solution = generated.solution
        val derived = computeDerivedMetrics(
            initialBoard = initialBoard,
            board = initialBoard,
            solution = solution,
        )

        _uiState.value = ClassicGameUiState(
            difficulty = difficulty,
            status = GameStatus.PLAYING,
            initialBoard = initialBoard,
            board = initialBoard,
            solution = solution,
            notes = ClassicGameUiState.EMPTY_NOTES,
            inputMode = defaultInputMode,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )
        persistCurrentSessionIfActive()
        startTimer()
    }

    fun restartGame() {
        val state = _uiState.value
        if (state.status == GameStatus.LOADING || state.initialBoard == SudokuGrid9x9.EMPTY) {
            return
        }

        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        hasRecordedOutcomeForCurrentGame = false

        val derived = computeDerivedMetrics(
            initialBoard = state.initialBoard,
            board = state.initialBoard,
            solution = state.solution,
        )

        _uiState.value = state.copy(
            status = GameStatus.PLAYING,
            board = state.initialBoard,
            notes = ClassicGameUiState.EMPTY_NOTES,
            selectedCellIndex = null,
            inputMode = defaultInputMode,
            lockedDigit = null,
            isPencilMode = false,
            mistakes = 0,
            elapsedSeconds = 0L,
            canUndo = false,
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
        )
        persistCurrentSessionIfActive()
        startTimer()
    }

    fun pauseGame() {
        if (_uiState.value.status != GameStatus.PLAYING) return
        cancelHintComputation()
        stopTimer()
        _uiState.update { current ->
            current.copy(
                status = GameStatus.PAUSED,
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
            )
        }
        persistCurrentSessionIfActive()
    }

    fun resumeGame() {
        if (_uiState.value.status != GameStatus.PAUSED) return
        _uiState.update { current ->
            current.copy(status = GameStatus.PLAYING)
        }
        startTimer()
    }

    fun togglePause() {
        when (_uiState.value.status) {
            GameStatus.PLAYING -> pauseGame()
            GameStatus.PAUSED -> resumeGame()
            else -> Unit
        }
    }

    fun toggleInputMode() {
        val nextMode = if (_uiState.value.inputMode == InputMode.CELL_FIRST) {
            InputMode.NUMBER_FIRST
        } else {
            InputMode.CELL_FIRST
        }
        setInputMode(nextMode)
    }

    fun setInputMode(mode: InputMode) {
        val state = _uiState.value
        if (!state.isPlaying) return

        val nextLockedDigit = when (mode) {
            InputMode.CELL_FIRST -> null
            InputMode.NUMBER_FIRST -> {
                if (state.inputMode == InputMode.NUMBER_FIRST) {
                    state.lockedDigit
                } else {
                    state.selectedCellIndex
                        ?.takeIf { it in 0 until ClassicGeometry.CELL_COUNT }
                        ?.let { state.board[it] }
                        ?.takeIf { digit ->
                            digit in 1..ClassicGeometry.GRID_SIZE &&
                                state.remainingDigitCounts[digit - 1] > 0
                        }
                }
            }
        }

        _uiState.update { current ->
            current.copy(
                inputMode = mode,
                lockedDigit = nextLockedDigit,
                bannerMessage = null,
            )
        }
    }

    fun togglePencilMode() {
        if (!_uiState.value.isPlaying) return
        _uiState.update { current ->
            current.copy(
                isPencilMode = !current.isPencilMode,
                bannerMessage = null,
            )
        }
    }

    fun onCellSelected(index: Int) {
        val state = _uiState.value
        if (!state.isPlaying || index !in 0 until ClassicGeometry.CELL_COUNT) return

        val lockedDigit = state.lockedDigit
        if (state.inputMode == InputMode.NUMBER_FIRST && lockedDigit != null) {
            if (!state.isGivenCell(index)) {
                applyDigitToCell(
                    cellIndex = index,
                    digit = lockedDigit,
                    targetSelectedIndex = index,
                )
            } else {
                _uiState.update { current ->
                    current.copy(
                        selectedCellIndex = index,
                        bannerMessage = null,
                    )
                }
            }
            return
        }

        _uiState.update { current ->
            current.copy(
                selectedCellIndex = index,
                bannerMessage = null,
            )
        }
    }

    fun onDigitPressed(digit: Int) {
        val state = _uiState.value
        if (!state.isPlaying || digit !in 1..ClassicGeometry.GRID_SIZE) return
        if (state.remainingDigitCounts[digit - 1] <= 0) return

        if (state.inputMode == InputMode.NUMBER_FIRST) {
            _uiState.update { current ->
                current.copy(
                    lockedDigit = if (current.lockedDigit == digit) null else digit,
                    bannerMessage = null,
                )
            }
            return
        }

        val selectedIndex = state.selectedCellIndex
        if (selectedIndex == null) {
            _uiState.update { current ->
                current.copy(bannerMessage = "Select an empty cell first")
            }
            return
        }
        if (state.isGivenCell(selectedIndex)) {
            _uiState.update { current ->
                current.copy(bannerMessage = "Given cells cannot be edited")
            }
            return
        }

        applyDigitToCell(
            cellIndex = selectedIndex,
            digit = digit,
            targetSelectedIndex = selectedIndex,
        )
    }

    fun onUndoPressed() {
        val state = _uiState.value
        if (!state.isPlaying || undoStack.isEmpty()) return

        cancelHintComputation()
        val snapshot = undoStack.removeLast()
        val derived = computeDerivedMetrics(
            initialBoard = state.initialBoard,
            board = snapshot.board,
            solution = state.solution,
        )
        val nextLockedDigit = state.lockedDigit?.takeIf { digit ->
            derived.remainingDigitCounts[digit - 1] > 0
        }

        _uiState.value = state.copy(
            board = snapshot.board,
            notes = snapshot.notes,
            lockedDigit = nextLockedDigit,
            canUndo = undoStack.isNotEmpty(),
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
        )
        persistCurrentSessionIfActive()
    }

    fun onErasePressed() {
        val state = _uiState.value
        if (!state.isPlaying) return

        val selectedIndex = state.selectedCellIndex
        if (selectedIndex == null) {
            _uiState.update { current ->
                current.copy(bannerMessage = "Select a cell to erase")
            }
            return
        }
        if (state.isGivenCell(selectedIndex)) {
            _uiState.update { current ->
                current.copy(bannerMessage = "Given cells cannot be erased")
            }
            return
        }
        if (state.board[selectedIndex] == 0 && state.notes[selectedIndex] == 0) {
            return
        }

        cancelHintComputation()
        pushUndoSnapshot(state.board, state.notes)

        val newBoard = state.board.withValue(selectedIndex, 0)
        val updatedNotes = state.notes.toMutableList().apply {
            this[selectedIndex] = 0
        }.toList()
        val derived = computeDerivedMetrics(
            initialBoard = state.initialBoard,
            board = newBoard,
            solution = state.solution,
        )

        _uiState.value = state.copy(
            board = newBoard,
            notes = updatedNotes,
            canUndo = undoStack.isNotEmpty(),
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
        )
        persistCurrentSessionIfActive()
    }

    fun onFastPencilPressed() {
        val state = _uiState.value
        if (!state.isPlaying) return

        val filledNotes = List(ClassicGeometry.CELL_COUNT) { index ->
            if (state.board[index] == 0) {
                state.board.validCandidatesMask(index)
            } else {
                0
            }
        }

        if (filledNotes == state.notes) {
            _uiState.update { current ->
                current.copy(bannerMessage = "All valid candidates are already filled")
            }
            return
        }

        cancelHintComputation()
        pushUndoSnapshot(state.board, state.notes)

        _uiState.value = state.copy(
            notes = filledNotes,
            canUndo = undoStack.isNotEmpty(),
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
        )
        persistCurrentSessionIfActive()
    }

    fun onRequestSmartHint() {
        val state = _uiState.value
        if (!state.isPlaying || state.isComputingHint) return

        val snapshotBoard = state.board
        val snapshotSolution = state.solution

        _uiState.update { current ->
            current.copy(
                isComputingHint = true,
                bannerMessage = null,
            )
        }

        hintJob?.cancel()
        hintJob = viewModelScope.launch {
            val result = withContext(computeDispatcher) {
                smartHintEngine.findNextStepHint(
                    currentBoard = snapshotBoard,
                    knownSolution = snapshotSolution,
                )
            }

            val latest = _uiState.value
            if (!latest.isPlaying || latest.board != snapshotBoard) {
                _uiState.update { current ->
                    current.copy(isComputingHint = false)
                }
                return@launch
            }

            when (result) {
                is SmartHintResult.Found -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = result.hint,
                            selectedCellIndex = result.hint.targetCell.index,
                            isComputingHint = false,
                            bannerMessage = null,
                        )
                    }
                }

                is SmartHintResult.BoardHasConflicts -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = null,
                            isComputingHint = false,
                            bannerMessage = "Fix highlighted mistakes before using Smart Hint",
                        )
                    }
                }

                SmartHintResult.BoardAlreadySolved -> {
                    _uiState.update { current ->
                        current.copy(isComputingHint = false)
                    }
                }

                SmartHintResult.NoValidSolution -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = null,
                            isComputingHint = false,
                            bannerMessage = "No valid hint available for this board",
                        )
                    }
                }
            }
        }
    }

    fun onApplyActiveHint() {
        val state = _uiState.value
        if (!state.isPlaying) return
        val hint = state.activeHint ?: return

        when (hint.actionType) {
            HintActionType.PLACE_DIGIT -> {
                val digit = hint.suggestedDigit ?: return
                val targetIndex = hint.targetCell.index
                if (state.isGivenCell(targetIndex) || state.board[targetIndex] == digit) {
                    _uiState.update { current -> current.copy(activeHint = null) }
                    return
                }
                applyValuePlacement(
                    cellIndex = targetIndex,
                    digit = digit,
                    targetSelectedIndex = targetIndex,
                )
            }

            HintActionType.ELIMINATE_CANDIDATES -> {
                val updatedNotes = state.notes.toMutableList()
                for (elimination in hint.eliminations) {
                    val idx = elimination.cell.index
                    if (state.board[idx] != 0) continue

                    val baseMask = if (updatedNotes[idx] == 0) {
                        state.board.validCandidatesMask(idx)
                    } else {
                        updatedNotes[idx]
                    }

                    var removeMask = 0
                    for (digit in elimination.digits) {
                        removeMask = removeMask or ClassicGeometry.digitBit(digit)
                    }
                    updatedNotes[idx] = baseMask and removeMask.inv()
                }

                val finalNotes = updatedNotes.toList()
                if (finalNotes != state.notes) {
                    pushUndoSnapshot(state.board, state.notes)
                }

                _uiState.value = state.copy(
                    notes = finalNotes,
                    canUndo = undoStack.isNotEmpty(),
                    activeHint = null,
                    isComputingHint = false,
                    bannerMessage = "Applied ${hint.technique.displayName}",
                )
                persistCurrentSessionIfActive()
            }
        }
    }

    fun onDismissHint() {
        _uiState.update { current ->
            current.copy(activeHint = null)
        }
    }

    fun onDismissBannerMessage() {
        _uiState.update { current ->
            current.copy(bannerMessage = null)
        }
    }

    override fun onCleared() {
        persistCurrentSessionIfActive()
        generationJob?.cancel()
        cancelHintComputation()
        stopTimer()
        super.onCleared()
    }

    private fun applyPreferences(prefs: GameplayPreferences) {
        currentPreferences = prefs
        autoCleanNotesEnabled = prefs.autoCleanNotesEnabled
        defaultInputMode = prefs.defaultInputMode
        _uiState.update { current ->
            current.copy(
                highlightPeersEnabled = prefs.highlightPeersEnabled,
                highlightSameNumbersEnabled = prefs.highlightSameNumbersEnabled,
                hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            )
        }
    }

    private fun persistCurrentSessionIfActive() {
        val repository = sessionRepository ?: return
        val state = _uiState.value
        if (state.status != GameStatus.PLAYING && state.status != GameStatus.PAUSED) return
        if (state.initialBoard == SudokuGrid9x9.EMPTY || !state.solution.isSolved) return

        val undoEntries = undoStack.map { snapshot ->
            ClassicUndoEntry(
                board = snapshot.board,
                notes = snapshot.notes,
            )
        }
        val entity = ClassicSessionSerializer.toEntity(
            difficulty = state.difficulty,
            initialBoard = state.initialBoard,
            board = state.board,
            solution = state.solution,
            notes = state.notes,
            undoStack = undoEntries,
            elapsedSeconds = state.elapsedSeconds,
            mistakes = state.mistakes,
            updatedAtEpochMs = clockMillisProvider(),
        )
        repository.saveActiveSession(entity)
    }

    private fun recordTerminalOutcome(
        completed: Boolean,
        difficulty: Difficulty,
        durationSeconds: Long,
        mistakes: Int,
    ) {
        if (hasRecordedOutcomeForCurrentGame) return
        hasRecordedOutcomeForCurrentGame = true
        sessionRepository?.finalizeSession(
            GameHistoryEntity(
                mode = GameMode.CLASSIC_9X9.name,
                difficulty = difficulty.name,
                completed = completed,
                durationSeconds = durationSeconds.coerceAtLeast(0L),
                mistakes = mistakes.coerceAtLeast(0),
                completedAtEpochMs = clockMillisProvider(),
            ),
        )
    }

    private fun applyDigitToCell(
        cellIndex: Int,
        digit: Int,
        targetSelectedIndex: Int,
    ) {
        val state = _uiState.value
        if (state.isPencilMode) {
            if (state.board[cellIndex] != 0) {
                _uiState.update { current ->
                    current.copy(
                        selectedCellIndex = targetSelectedIndex,
                        bannerMessage = "Erase the cell first to add notes",
                    )
                }
                return
            }

            cancelHintComputation()
            pushUndoSnapshot(state.board, state.notes)

            val bit = ClassicGeometry.digitBit(digit)
            val updatedNotes = state.notes.toMutableList().apply {
                this[cellIndex] = this[cellIndex] xor bit
            }.toList()

            _uiState.value = state.copy(
                notes = updatedNotes,
                selectedCellIndex = targetSelectedIndex,
                canUndo = undoStack.isNotEmpty(),
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
            )
            persistCurrentSessionIfActive()
            return
        }

        if (state.board[cellIndex] == digit) {
            if (state.selectedCellIndex != targetSelectedIndex || state.bannerMessage != null) {
                _uiState.update { current ->
                    current.copy(
                        selectedCellIndex = targetSelectedIndex,
                        bannerMessage = null,
                    )
                }
            }
            return
        }

        applyValuePlacement(
            cellIndex = cellIndex,
            digit = digit,
            targetSelectedIndex = targetSelectedIndex,
        )
    }

    private fun applyValuePlacement(
        cellIndex: Int,
        digit: Int,
        targetSelectedIndex: Int,
    ) {
        val state = _uiState.value
        cancelHintComputation()
        pushUndoSnapshot(state.board, state.notes)

        val newBoard = state.board.withValue(cellIndex, digit)
        val isCorrect = digit == state.solution[cellIndex]

        val updatedNotes = state.notes.toMutableList().apply {
            this[cellIndex] = 0
            if (isCorrect && autoCleanNotesEnabled) {
                val clearBit = ClassicGeometry.digitBit(digit).inv()
                for (peer in ClassicGeometry.peersOf[cellIndex]) {
                    this[peer] = this[peer] and clearBit
                }
            }
        }.toList()

        val derived = computeDerivedMetrics(
            initialBoard = state.initialBoard,
            board = newBoard,
            solution = state.solution,
        )

        if (isCorrect) {
            val isVictory = newBoard == state.solution
            if (isVictory) {
                stopTimer()
            }

            val nextLockedDigit = when {
                isVictory -> null
                state.inputMode == InputMode.NUMBER_FIRST &&
                    state.lockedDigit == digit &&
                    derived.remainingDigitCounts[digit - 1] == 0 -> null

                else -> state.lockedDigit
            }

            _uiState.value = state.copy(
                status = if (isVictory) GameStatus.VICTORY else GameStatus.PLAYING,
                board = newBoard,
                notes = updatedNotes,
                selectedCellIndex = if (isVictory) null else targetSelectedIndex,
                lockedDigit = nextLockedDigit,
                canUndo = undoStack.isNotEmpty(),
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
                wrongCellIndices = derived.wrongCellIndices,
                conflictingCellIndices = derived.conflictingCellIndices,
                remainingDigitCounts = derived.remainingDigitCounts,
                progressPercent = derived.progressPercent,
            )

            if (isVictory) {
                recordTerminalOutcome(
                    completed = true,
                    difficulty = state.difficulty,
                    durationSeconds = state.elapsedSeconds,
                    mistakes = state.mistakes,
                )
            } else {
                persistCurrentSessionIfActive()
            }
        } else {
            val newMistakes = state.mistakes + 1
            val isGameOver = newMistakes >= state.maxMistakes
            if (isGameOver) {
                stopTimer()
            }

            _uiState.value = state.copy(
                status = if (isGameOver) GameStatus.GAME_OVER else GameStatus.PLAYING,
                board = newBoard,
                notes = updatedNotes,
                selectedCellIndex = targetSelectedIndex,
                mistakes = newMistakes,
                canUndo = undoStack.isNotEmpty(),
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
                wrongCellIndices = derived.wrongCellIndices,
                conflictingCellIndices = derived.conflictingCellIndices,
                remainingDigitCounts = derived.remainingDigitCounts,
                progressPercent = derived.progressPercent,
            )

            if (isGameOver) {
                recordTerminalOutcome(
                    completed = false,
                    difficulty = state.difficulty,
                    durationSeconds = state.elapsedSeconds,
                    mistakes = newMistakes,
                )
            } else {
                persistCurrentSessionIfActive()
            }
        }
    }

    private fun pushUndoSnapshot(board: SudokuGrid9x9, notes: List<Int>) {
        if (undoStack.size >= MAX_UNDO_STACK_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(ClassicUndoSnapshot(board = board, notes = notes))
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(TIMER_TICK_INTERVAL_MS)
                var updatedSecondsToPersist = -1L
                _uiState.update { current ->
                    if (current.status == GameStatus.PLAYING) {
                        val updatedSeconds = current.elapsedSeconds + 1L
                        updatedSecondsToPersist = updatedSeconds
                        current.copy(elapsedSeconds = updatedSeconds)
                    } else {
                        updatedSecondsToPersist = -1L
                        current
                    }
                }
                if (updatedSecondsToPersist > 0L && updatedSecondsToPersist % PERIODIC_AUTO_SAVE_SECONDS == 0L) {
                    persistCurrentSessionIfActive()
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun cancelHintComputation() {
        hintJob?.cancel()
        hintJob = null
    }

    private fun computeDerivedMetrics(
        initialBoard: SudokuGrid9x9,
        board: SudokuGrid9x9,
        solution: SudokuGrid9x9,
    ): DerivedBoardMetrics {
        val wrongCells = LinkedHashSet<Int>()
        val correctDigitCounts = IntArray(ClassicGeometry.GRID_SIZE)
        var totalEditableCells = 0
        var correctEditableCells = 0

        for (index in 0 until ClassicGeometry.CELL_COUNT) {
            val current = board[index]
            val expected = solution[index]
            val isEditable = initialBoard[index] == 0

            if (isEditable) {
                totalEditableCells++
            }

            if (current != 0) {
                if (current == expected) {
                    if (current in 1..ClassicGeometry.GRID_SIZE) {
                        correctDigitCounts[current - 1]++
                    }
                    if (isEditable) {
                        correctEditableCells++
                    }
                } else {
                    wrongCells.add(index)
                }
            }
        }

        val remainingCounts = List(ClassicGeometry.GRID_SIZE) { digitIndex ->
            (ClassicGeometry.GRID_SIZE - correctDigitCounts[digitIndex]).coerceAtLeast(0)
        }

        val progress = if (totalEditableCells == 0) {
            100
        } else {
            (correctEditableCells * 100) / totalEditableCells
        }

        return DerivedBoardMetrics(
            wrongCellIndices = wrongCells,
            conflictingCellIndices = board.findConflictingIndices(),
            remainingDigitCounts = remainingCounts,
            progressPercent = progress,
        )
    }

    private data class DerivedBoardMetrics(
        val wrongCellIndices: Set<Int>,
        val conflictingCellIndices: Set<Int>,
        val remainingDigitCounts: List<Int>,
        val progressPercent: Int,
    )

    companion object {
        const val MAX_UNDO_STACK_SIZE: Int = 200
        private const val TIMER_TICK_INTERVAL_MS: Long = 1_000L
        private const val PERIODIC_AUTO_SAVE_SECONDS: Long = 5L

        fun provideFactory(
            initialDifficulty: Difficulty,
            puzzleGenerator: ClassicPuzzleGenerator,
            smartHintEngine: ClassicSmartHintEngine,
            continueSession: Boolean = false,
            sessionRepository: GameSessionRepository? = null,
            gameplayPreferencesStore: GameplayPreferencesStore? = null,
            appBackgroundEvents: Flow<Unit> = emptyFlow(),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(ClassicGameViewModel::class.java)) {
                    return ClassicGameViewModel(
                        initialDifficulty = initialDifficulty,
                        puzzleGenerator = puzzleGenerator,
                        smartHintEngine = smartHintEngine,
                        continueSession = continueSession,
                        sessionRepository = sessionRepository,
                        gameplayPreferencesStore = gameplayPreferencesStore,
                        appBackgroundEvents = appBackgroundEvents,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
