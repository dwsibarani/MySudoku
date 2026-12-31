package com.mysudoku.app.feature.game.presentation.hexadoku

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.feature.game.domain.hexadoku.GeneratedHexadokuPuzzle
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuHintActionType
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuPuzzleGenerator
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSessionSerializer
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHintEngine
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHintResult
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUndoEntry
import com.mysudoku.app.feature.game.domain.hexadoku.SudokuGrid16x16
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

class HexadokuGameViewModel internal constructor(
    private val isContinuingSession: Boolean = false,
    private val puzzleProvider: () -> GeneratedHexadokuPuzzle,
    private val smartHintEngine: HexadokuSmartHintEngine = HexadokuSmartHintEngine(),
    private val sessionRepository: GameSessionRepository? = null,
    private val gameplayPreferencesStore: GameplayPreferencesStore? = null,
    private val appBackgroundEvents: Flow<Unit> = emptyFlow(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    constructor(
        isContinuingSession: Boolean = false,
        puzzleGenerator: HexadokuPuzzleGenerator,
        smartHintEngine: HexadokuSmartHintEngine = HexadokuSmartHintEngine(),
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
        HexadokuGameUiState(status = SpecialGameStatus.LOADING),
    )
    val uiState: StateFlow<HexadokuGameUiState> = _uiState.asStateFlow()

    private val _elapsedSeconds = MutableStateFlow(0L)
    val elapsedSeconds: StateFlow<Long> = _elapsedSeconds.asStateFlow()

    private val undoStack = ArrayDeque<HexadokuUndoEntry>()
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

        _uiState.value = HexadokuGameUiState(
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

        _uiState.value = HexadokuGameUiState(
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
            val restored = entity?.let { HexadokuSessionSerializer.fromEntityOrNull(it) }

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
                _uiState.value = HexadokuGameUiState(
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
                    remainingSymbolCounts = derived.remainingSymbolCounts,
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
        _uiState.value = HexadokuGameUiState(
            status = SpecialGameStatus.PLAYING,
            initialBoard = initialBoard,
            board = initialBoard,
            solution = solution,
            notes = HexadokuGameUiState.EMPTY_NOTES,
            inputMode = preferredDefaultInputMode,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingSymbolCounts = derived.remainingSymbolCounts,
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
            notes = HexadokuGameUiState.EMPTY_NOTES,
            selectedCellIndex = null,
            inputMode = preferredDefaultInputMode,
            lockedValue = null,
            isPencilMode = false,
            mistakes = 0,
            canUndo = false,
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingSymbolCounts = derived.remainingSymbolCounts,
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
        val nextLockedValue = when (mode) {
            InputMode.CELL_FIRST -> null
            InputMode.NUMBER_FIRST -> {
                if (state.inputMode == InputMode.NUMBER_FIRST) {
                    state.lockedValue
                } else {
                    state.selectedCellIndex
                        ?.takeIf { it in 0 until HexadokuGeometry.CELL_COUNT }
                        ?.let { state.board[it] }
                        ?.takeIf { value ->
                            value in 1..HexadokuGeometry.GRID_SIZE &&
                                state.remainingSymbolCounts[value - 1] > 0
                        }
                }
            }
        }

        _uiState.update { current ->
            current.copy(
                inputMode = mode,
                lockedValue = nextLockedValue,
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
        if (!state.isInteractive || index !in 0 until HexadokuGeometry.CELL_COUNT) return

        val lockedValue = state.lockedValue
        if (state.inputMode == InputMode.NUMBER_FIRST && lockedValue != null) {
            if (!state.isGivenCell(index)) {
                applySymbolToCell(
                    cellIndex = index,
                    value = lockedValue,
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

    fun onSymbolPressed(value: Int) {
        val state = _uiState.value
        if (!state.isInteractive || value !in 1..HexadokuGeometry.GRID_SIZE) return

        if (state.inputMode == InputMode.NUMBER_FIRST) {
            if (state.remainingSymbolCounts[value - 1] <= 0) return
            _uiState.update { current ->
                current.copy(
                    lockedValue = if (current.lockedValue == value) null else value,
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

        applySymbolToCell(
            cellIndex = selectedIndex,
            value = value,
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
        val nextLockedValue = state.lockedValue?.takeIf { value ->
            derived.remainingSymbolCounts[value - 1] > 0
        }

        _uiState.value = state.copy(
            board = snapshot.board,
            notes = snapshot.notes,
            lockedValue = nextLockedValue,
            canUndo = undoStack.isNotEmpty(),
            activeHint = null,
            isComputingHint = false,
            bannerMessage = null,
            wrongCellIndices = derived.wrongCellIndices,
            conflictingCellIndices = derived.conflictingCellIndices,
            remainingSymbolCounts = derived.remainingSymbolCounts,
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
            remainingSymbolCounts = derived.remainingSymbolCounts,
            progressPercent = derived.progressPercent,
        )
        persistActiveSession()
    }

    fun onFastPencilPressed() {
        val state = _uiState.value
        if (!state.isInteractive) return

        val filledNotes = List(HexadokuGeometry.CELL_COUNT) { index ->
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
                is HexadokuSmartHintResult.Found -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = result.hint,
                            selectedCellIndex = result.hint.targetCell.index,
                            isComputingHint = false,
                            bannerMessage = null,
                        )
                    }
                }

                is HexadokuSmartHintResult.BoardHasConflicts -> {
                    _uiState.update { current ->
                        current.copy(
                            activeHint = null,
                            isComputingHint = false,
                            bannerMessage = "Fix highlighted conflicts before using a hint.",
                        )
                    }
                }

                HexadokuSmartHintResult.BoardAlreadySolved -> {
                    _uiState.update { current ->
                        current.copy(isComputingHint = false)
                    }
                }

                HexadokuSmartHintResult.NoValidSolution -> {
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
            HexadokuHintActionType.PLACE_SYMBOL -> {
                val value = hint.suggestedValue ?: return
                val targetIndex = hint.targetCell.index
                if (state.isGivenCell(targetIndex) || state.board[targetIndex] == value) {
                    _uiState.update { current -> current.copy(activeHint = null) }
                    return
                }
                applyValuePlacement(
                    cellIndex = targetIndex,
                    value = value,
                    targetSelectedIndex = targetIndex,
                )
            }

            HexadokuHintActionType.ELIMINATE_CANDIDATES -> {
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
                    for (value in elimination.values) {
                        removeMask = removeMask or HexadokuGeometry.symbolBit(value)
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
                lockedValue = if (shouldApplyInitialInputMode && prefs.defaultInputMode == InputMode.CELL_FIRST) {
                    null
                } else {
                    current.lockedValue
                },
                highlightPeersEnabled = prefs.highlightPeersEnabled,
                highlightSameNumbersEnabled = prefs.highlightSameNumbersEnabled,
                hapticFeedbackEnabled = prefs.hapticFeedbackEnabled,
            )
        }
    }

    private fun applySymbolToCell(
        cellIndex: Int,
        value: Int,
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

            val bit = HexadokuGeometry.symbolBit(value)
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

        if (state.board[cellIndex] == value) {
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
            value = value,
            targetSelectedIndex = targetSelectedIndex,
        )
    }

    private fun applyValuePlacement(
        cellIndex: Int,
        value: Int,
        targetSelectedIndex: Int,
    ) {
        val state = _uiState.value
        cancelHintComputation()
        pushUndoSnapshot(state.board, state.notes)

        val newBoard = state.board.withValue(cellIndex, value)
        val isCorrect = value == state.solution[cellIndex]

        val updatedNotes = state.notes.toMutableList().apply {
            this[cellIndex] = 0
            if (isCorrect && autoCleanNotesEnabled) {
                val clearBit = HexadokuGeometry.symbolBit(value).inv()
                for (peer in HexadokuGeometry.peersOf[cellIndex]) {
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

            val nextLockedValue = when {
                isVictory -> null
                state.inputMode == InputMode.NUMBER_FIRST &&
                    state.lockedValue == value &&
                    derived.remainingSymbolCounts[value - 1] == 0 -> null

                else -> state.lockedValue
            }

            _uiState.value = state.copy(
                status = if (isVictory) SpecialGameStatus.VICTORY else SpecialGameStatus.PLAYING,
                board = newBoard,
                notes = updatedNotes,
                selectedCellIndex = if (isVictory) null else targetSelectedIndex,
                lockedValue = nextLockedValue,
                canUndo = undoStack.isNotEmpty(),
                activeHint = null,
                isComputingHint = false,
                bannerMessage = null,
                wrongCellIndices = derived.wrongCellIndices,
                conflictingCellIndices = derived.conflictingCellIndices,
                remainingSymbolCounts = derived.remainingSymbolCounts,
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
                remainingSymbolCounts = derived.remainingSymbolCounts,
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

        val entity = HexadokuSessionSerializer.toEntity(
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
                mode = GameMode.HEXADOKU_16X16.name,
                difficulty = null,
                completed = completed,
                durationSeconds = _elapsedSeconds.value.coerceAtLeast(0L),
                mistakes = mistakes.coerceAtLeast(0),
                completedAtEpochMs = clockMillis(),
            ),
        )
    }

    private fun pushUndoSnapshot(board: SudokuGrid16x16, notes: List<Int>) {
        if (undoStack.size >= MAX_UNDO_STACK_SIZE) {
            undoStack.removeFirst()
        }
        undoStack.addLast(HexadokuUndoEntry(board = board, notes = notes))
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
        initialBoard: SudokuGrid16x16,
        board: SudokuGrid16x16,
        solution: SudokuGrid16x16,
    ): DerivedBoardMetrics {
        val wrongCells = LinkedHashSet<Int>()
        val correctSymbolCounts = IntArray(HexadokuGeometry.GRID_SIZE)
        var totalEditableCells = 0
        var correctEditableCells = 0

        for (index in 0 until HexadokuGeometry.CELL_COUNT) {
            val current = board[index]
            val expected = solution[index]
            val isEditable = initialBoard[index] == 0

            if (isEditable) {
                totalEditableCells++
            }

            if (current != 0) {
                if (current == expected) {
                    if (current in 1..HexadokuGeometry.GRID_SIZE) {
                        correctSymbolCounts[current - 1]++
                    }
                    if (isEditable) {
                        correctEditableCells++
                    }
                } else {
                    wrongCells.add(index)
                }
            }
        }

        val remainingCounts = List(HexadokuGeometry.GRID_SIZE) { symbolIndex ->
            (HexadokuGeometry.GRID_SIZE - correctSymbolCounts[symbolIndex]).coerceAtLeast(0)
        }

        val progress = if (totalEditableCells == 0) {
            100
        } else {
            (correctEditableCells * 100) / totalEditableCells
        }

        return DerivedBoardMetrics(
            wrongCellIndices = wrongCells,
            conflictingCellIndices = board.findConflictingIndices(),
            remainingSymbolCounts = remainingCounts,
            progressPercent = progress,
        )
    }

    private data class DerivedBoardMetrics(
        val wrongCellIndices: Set<Int>,
        val conflictingCellIndices: Set<Int>,
        val remainingSymbolCounts: List<Int>,
        val progressPercent: Int,
    )

    companion object {
        const val MAX_UNDO_STACK_SIZE: Int = 100
        const val PERIODIC_SAVE_INTERVAL_SECONDS: Long = 5L
        private const val TIMER_TICK_INTERVAL_MS: Long = 1_000L

        fun provideFactory(
            isContinuingSession: Boolean,
            puzzleGenerator: HexadokuPuzzleGenerator,
            smartHintEngine: HexadokuSmartHintEngine,
            sessionRepository: GameSessionRepository,
            gameplayPreferencesStore: GameplayPreferencesStore,
            appBackgroundEvents: Flow<Unit>,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(HexadokuGameViewModel::class.java)) {
                    return HexadokuGameViewModel(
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
