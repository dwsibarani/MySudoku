package com.mysudoku.app.feature.game.presentation.fast6x6

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6HintActionType
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6PuzzleGenerator
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SessionSerializer
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHintEngine
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHintResult
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6UndoEntry
import com.mysudoku.app.feature.game.domain.fast6x6.GeneratedFast6x6Puzzle
import com.mysudoku.app.feature.game.domain.fast6x6.SudokuGrid6x6
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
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

class Fast6x6GameViewModel internal constructor(
    private val isContinuingSession: Boolean = false,
    private val puzzleProvider: () -> GeneratedFast6x6Puzzle,
    private val smartHintEngine: Fast6x6SmartHintEngine = Fast6x6SmartHintEngine(),
    private val sessionRepository: GameSessionRepository? = null,
    private val gameplayPreferencesStore: GameplayPreferencesStore? = null,
    private val appBackgroundEvents: Flow<Unit> = emptyFlow(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    constructor(
        isContinuingSession: Boolean = false,
        puzzleGenerator: Fast6x6PuzzleGenerator,
        smartHintEngine: Fast6x6SmartHintEngine = Fast6x6SmartHintEngine(),
        sessionRepository: GameSessionRepository? = null,
        gameplayPreferencesStore: GameplayPreferencesStore? = null,
        appBackgroundEvents: Flow<Unit> = emptyFlow(),
        computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) : this(
        isContinuingSession = isContinuingSession,
        puzzleProvider = { puzzleGenerator.generate() },
        smartHintEngine = smartHintEngine,
        sessionRepository = sessionRepository,
        gameplayPreferencesStore = gameplayPreferencesStore,
        appBackgroundEvents = appBackgroundEvents,
        computeDispatcher = computeDispatcher,
    )

    private val _uiState = MutableStateFlow(
        Fast6x6GameUiState(status = SpecialGameStatus.LOADING),
    )
    val uiState: StateFlow<Fast6x6GameUiState> = _uiState.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    private val undoStack = ArrayDeque<Fast6x6UndoEntry>()
    private var generationJob: Job? = null
    private var hintJob: Job? = null
    private var timerJob: Job? = null

    private var currentPreferences: GameplayPreferences = GameplayPreferences()
    private var autoCleanNotesEnabled: Boolean = true
    private var preferredDefaultInputMode: InputMode = InputMode.CELL_FIRST
    private var hasAppliedInitialDefaultInputMode: Boolean = false
    private var hasUserChangedInputModeManually: Boolean = false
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
                    SpecialGameStatus.PLAYING -> pauseGame()
                    SpecialGameStatus.PAUSED -> persistActiveSession()
                    else -> Unit
                }
            }
        }

        if (isContinuingSession && sessionRepository != null) {
            restoreOrStartSession()
        } else {
            startNewGame()
        }
    }

    fun startNewGame() {
        generationJob?.cancel()
        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        _elapsedSeconds.value = 0L
        hasRecordedOutcomeForCurrentGame = false
        hasUserChangedInputModeManually = false

        _uiState.value = Fast6x6GameUiState(
            status = SpecialGameStatus.LOADING,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )

        generationJob = viewModelScope.launch {
            loadGeneratedPuzzle()
        }
    }

    private fun restoreOrStartSession() {
        generationJob?.cancel()
        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        _elapsedSeconds.value = 0L
        hasRecordedOutcomeForCurrentGame = false
        hasUserChangedInputModeManually = false

        _uiState.value = Fast6x6GameUiState(
            status = SpecialGameStatus.LOADING,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )

        generationJob = viewModelScope.launch {
            gameplayPreferencesStore?.gameplayPreferences?.firstOrNull()?.let { prefs ->
                applyPreferences(prefs)
            }

            val entity = sessionRepository?.loadActiveSession()
            val restored = entity?.let { Fast6x6SessionSerializer.fromEntityOrNull(it) }

            if (restored != null) {
                undoStack.clear()
                for (entry in restored.undoStack) {
                    undoStack.addLast(entry)
                }

                val derived = computeDerivedMetrics(
                    initialBoard = restored.initialBoard,
                    board = restored.board,
                    solution = restored.solution,
                )

                _elapsedSeconds.value = restored.elapsedSeconds
                hasAppliedInitialDefaultInputMode = true
                _uiState.value = Fast6x6GameUiState(
                    status = SpecialGameStatus.PLAYING,
                    initialBoard = restored.initialBoard,
                    board = restored.board,
                    solution = restored.solution,
                    notes = restored.notes,
                    inputMode = preferredDefaultInputMode,
                    mistakes = restored.mistakes,
                    canUndo = undoStack.isNotEmpty(),
                    wrongCellIndices = derived.wrongCellIndices,
                    conflictingCellIndices = derived.conflictingCellIndices,
                    remainingDigitCounts = derived.remainingDigitCounts,
                    progressPercent = derived.progressPercent,
                    highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
                    highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
                    hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
                )
                persistActiveSession()
                startTimer()
            } else {
                if (entity != null) {
                    sessionRepository.deleteActiveSession()
                }
                loadGeneratedPuzzle()
            }
        }
    }

    private suspend fun loadGeneratedPuzzle() {
        gameplayPreferencesStore?.gameplayPreferences?.firstOrNull()?.let { prefs ->
            applyPreferences(prefs)
        }

        val generated = withContext(computeDispatcher) {
            puzzleProvider()
        }
        val initialBoard = generated.puzzle
        val solution = generated.solution
        val derived = computeDerivedMetrics(
            initialBoard = initialBoard,
            board = initialBoard,
            solution = solution,
        )

        _elapsedSeconds.value = 0L
        hasAppliedInitialDefaultInputMode = true
        _uiState.value = Fast6x6GameUiState(
            status = SpecialGameStatus.PLAYING,
            initialBoard = initialBoard,
            board = initialBoard,
            solution = solution,
            notes = Fast6x6GameUiState.EMPTY_NOTES,
            inputMode = preferredDefaultInputMode,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
            highlightPeersEnabled = currentPreferences.highlightPeersEnabled,
            highlightSameNumbersEnabled = currentPreferences.highlightSameNumbersEnabled,
            hapticFeedbackEnabled = currentPreferences.hapticFeedbackEnabled,
        )
        persistActiveSession()
        startTimer()
    }

    fun restartGame() {
        val state = _uiState.value
        if (state.status == SpecialGameStatus.LOADING || !state.solution.isSolved) {
            return
        }

        cancelHintComputation()
        stopTimer()
        undoStack.clear()
        _elapsedSeconds.value = 0L
        hasRecordedOutcomeForCurrentGame = false
        hasUserChangedInputModeManually = false

        val derived = computeDerivedMetrics(
            initialBoard = state.initialBoard,
            board = state.initialBoard,
            solution = state.solution,
        )

        _uiState.value = state.copy(
            status = SpecialGameStatus.PLAYING,
            board = state.initialBoard,
            notes = Fast6x6GameUiState.EMPTY_NOTES,
            selectedCellIndex = null,
            inputMode = preferredDefaultInputMode,
            lockedDigit = null,
            isPencilMode = false,
            mistakes = 0,
            canUndo = false,
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingDigitCounts = derived.remainingDigitCounts,
            progressPercent = derived.progressPercent,
        )
        persistActiveSession()
        startTimer()
    }

    fun pauseGame() {
        if (_uiState.value.status != SpecialGameStatus.PLAYING) return
        cancelHintComputation()
        stopTimer()
        _uiState.update { current ->
            current.copy(
                status = SpecialGameStatus.PAUSED,
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
            )
        }
        persistActiveSession()
    }

    fun resumeGame() {
        if (_uiState.value.status != SpecialGameStatus.PAUSED) return
        _uiState.update { current ->
            current.copy(status = SpecialGameStatus.PLAYING)
        }
        startTimer()
    }

    fun togglePause() {
        when (_uiState.value.status) {
            SpecialGameStatus.PLAYING -> pauseGame()
            SpecialGameStatus.PAUSED -> resumeGame()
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
        if (!state.isInteractive) return

        hasUserChangedInputModeManually = true
        val nextLockedDigit = when (mode) {
            InputMode.CELL_FIRST -> null
            InputMode.NUMBER_FIRST -> {
                if (state.inputMode == InputMode.NUMBER_FIRST) {
                    state.lockedDigit
                } else {
                    state.selectedCellIndex
                        ?.takeIf { it in 0 until Fast6x6Geometry.CELL_COUNT }
                        ?.let { state.board[it] }
                        ?.takeIf { digit ->
                            digit in 1..Fast6x6Geometry.GRID_SIZE &&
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
        if (!_uiState.value.isInteractive) return
        _uiState.update { current ->
            current.copy(
                isPencilMode = !current.isPencilMode,
                bannerMessage = null,
            )
        }
    }

    fun onCellSelected(index: Int) {
        val state = _uiState.value
        if (!state.isInteractive || index !in 0 until Fast6x6Geometry.CELL_COUNT) return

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
        if (!state.isInteractive || digit !in 1..Fast6x6Geometry.GRID_SIZE) return

        if (state.inputMode == InputMode.NUMBER_FIRST) {
            if (state.remainingDigitCounts[digit - 1] <= 0) return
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
        if (!state.isInteractive || undoStack.isEmpty()) return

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
        persistActiveSession()
    }

    fun onErasePressed() {
        val state = _uiState.value
        if (!state.isInteractive) return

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
        persistActiveSession()
    }

    fun onFastPencilPressed() {
        val state = _uiState.value
        if (!state.isInteractive) return

        val filledNotes = List(Fast6x6Geometry.CELL_COUNT) { index ->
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
        persistActiveSession()
    }

    fun onRequestSmartHint() {
        val state = _uiState.value
        if (!state.isInteractive || state.isComputingHint) return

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
            if (!latest.isInteractive || latest.board != snapshotBoard) {
                _uiState.update { current ->
                    current.copy(isComputingHint = false)
                }
                return@launch
            }

            when (result) {
                is Fast6x6SmartHintResult.Found -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = result.hint,
                            selectedCellIndex = result.hint.targetCell.index,
                            isComputingHint = false,
                            bannerMessage = null,
                        )
                    }
                }

                is Fast6x6SmartHintResult.BoardHasConflicts -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = null,
                            isComputingHint = false,
                            bannerMessage = "Fix highlighted conflicts before using a hint.",
                        )
                    }
                }

                Fast6x6SmartHintResult.BoardAlreadySolved -> {
                    _uiState.update { current ->
                        current.copy(isComputingHint = false)
                    }
                }

                Fast6x6SmartHintResult.NoValidSolution -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = null,
                            isComputingHint = false,
                            bannerMessage = "No valid hint available for this board.",
                        )
                    }
                }
            }
        }
    }

    fun onApplyActiveHint() {
        val state = _uiState.value
        if (!state.isInteractive) return
        val hint = state.activeHint ?: return

        when (hint.actionType) {
            Fast6x6HintActionType.PLACE_DIGIT -> {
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

            Fast6x6HintActionType.ELIMINATE_CANDIDATES -> {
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
                        removeMask = removeMask or Fast6x6Geometry.digitBit(digit)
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
                persistActiveSession()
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
        stopTimer()
        generationJob?.cancel()
        cancelHintComputation()
        persistActiveSession()
        super.onCleared()
    }

    private fun applyPreferences(prefs: GameplayPreferences) {
        currentPreferences = prefs
        autoCleanNotesEnabled = prefs.autoCleanNotesEnabled
        preferredDefaultInputMode = prefs.defaultInputMode

        val shouldApplyInitialInputMode =
            !hasAppliedInitialDefaultInputMode && !hasUserChangedInputModeManually
        if (shouldApplyInitialInputMode) {
            hasAppliedInitialDefaultInputMode = true
        }

        _uiState.update { current ->
            current.copy(
                inputMode = if (shouldApplyInitialInputMode) {
                    prefs.defaultInputMode
                } else {
                    current.inputMode
                },
                lockedDigit = if (shouldApplyInitialInputMode && prefs.defaultInputMode == InputMode.CELL_FIRST) {
                    null
                } else {
                    current.lockedDigit
                },
                highlightPeersEnabled = prefs.highlightPeersEnabled,
                highlightSameNumbersEnabled = prefs.highlightSameNumbersEnabled,
                hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            )
        }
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

            val bit = Fast6x6Geometry.digitBit(digit)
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
            persistActiveSession()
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
                val clearBit = Fast6x6Geometry.digitBit(digit).inv()
                for (peer in Fast6x6Geometry.peersOf[cellIndex]) {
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
                status = if (isVictory) SpecialGameStatus.VICTORY else SpecialGameStatus.PLAYING,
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
                recordOutcomeOnce(completed = true, mistakes = state.mistakes)
            } else {
                persistActiveSession()
            }
        } else {
            val newMistakes = state.mistakes + 1
            val isGameOver = newMistakes >= state.maxMistakes
            if (isGameOver) {
                stopTimer()
            }

            _uiState.value = state.copy(
                status = if (isGameOver) SpecialGameStatus.GAME_OVER else SpecialGameStatus.PLAYING,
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
                recordOutcomeOnce(completed = false, mistakes = newMistakes)
            } else {
                persistActiveSession()
            }
        }
    }

    private fun persistActiveSession() {
        val repository = sessionRepository ?: return
        val state = _uiState.value
        if (state.status != SpecialGameStatus.PLAYING && state.status != SpecialGameStatus.PAUSED) {
            return
        }
        if (!state.solution.isSolved || state.board == state.solution) {
            return
        }

        val entity = Fast6x6SessionSerializer.toEntity(
            initialBoard = state.initialBoard,
            board = state.board,
            solution = state.solution,
            notes = state.notes,
            undoStack = undoStack.toList(),
            elapsedSeconds = _elapsedSeconds.value,
            mistakes = state.mistakes,
            updatedAtEpochMs = clockMillis(),
        )
        repository.saveActiveSession(entity)
    }

    private fun recordOutcomeOnce(
        completed: Boolean,
        mistakes: Int,
    ) {
        if (hasRecordedOutcomeForCurrentGame) return
        hasRecordedOutcomeForCurrentGame = true
        sessionRepository?.finalizeSession(
            GameHistoryEntity(
                mode = GameMode.FAST_6X6.name,
                difficulty = null,
                completed = completed,
                durationSeconds = _elapsedSeconds.value.coerceAtLeast(0L),
                mistakes = mistakes.coerceAtLeast(0),
                completedAtEpochMs = clockMillis(),
            ),
        )
    }

    private fun pushUndoSnapshot(board: SudokuGrid6x6, notes: List<Int>) {
        if (undoStack.size >= MAX_UNDO_STACK_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(Fast6x6UndoEntry(board = board, notes = notes))
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(TIMER_TICK_INTERVAL_MS)
                if (_uiState.value.status == SpecialGameStatus.PLAYING) {
                    val updatedSeconds = _elapsedSeconds.value + 1L
                    _elapsedSeconds.value = updatedSeconds
                    if (updatedSeconds % PERIODIC_SAVE_INTERVAL_SECONDS == 0L) {
                        persistActiveSession()
                    }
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
        initialBoard: SudokuGrid6x6,
        board: SudokuGrid6x6,
        solution: SudokuGrid6x6,
    ): DerivedBoardMetrics {
        val wrongCells = LinkedHashSet<Int>()
        val correctDigitCounts = IntArray(Fast6x6Geometry.GRID_SIZE)
        var totalEditableCells = 0
        var correctEditableCells = 0

        for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
            val current = board[index]
            val expected = solution[index]
            val isEditable = initialBoard[index] == 0

            if (isEditable) {
                totalEditableCells++
            }

            if (current != 0) {
                if (current == expected) {
                    if (current in 1..Fast6x6Geometry.GRID_SIZE) {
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

        val remainingCounts = List(Fast6x6Geometry.GRID_SIZE) { digitIndex ->
            (Fast6x6Geometry.GRID_SIZE - correctDigitCounts[digitIndex]).coerceAtLeast(0)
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
        const val PERIODIC_SAVE_INTERVAL_SECONDS: Long = 5L
        private const val TIMER_TICK_INTERVAL_MS: Long = 1_000L

        fun provideFactory(
            isContinuingSession: Boolean,
            puzzleGenerator: Fast6x6PuzzleGenerator,
            smartHintEngine: Fast6x6SmartHintEngine,
            sessionRepository: GameSessionRepository,
            gameplayPreferencesStore: GameplayPreferencesStore,
            appBackgroundEvents: Flow<Unit>,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(Fast6x6GameViewModel::class.java)) {
                    return Fast6x6GameViewModel(
                        isContinuingSession = isContinuingSession,
                        puzzleGenerator = puzzleGenerator,
                        smartHintEngine = smartHintEngine,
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
