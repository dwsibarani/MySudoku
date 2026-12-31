package com.mysudoku.app.feature.game.presentation.classic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.game.domain.classic.CellCoord
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.HintActionType
import com.mysudoku.app.feature.game.domain.classic.LogicTechnique
import com.mysudoku.app.feature.game.domain.classic.SmartHint
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9
import com.mysudoku.app.feature.game.domain.classic.SudokuUnit
import com.mysudoku.app.feature.game.domain.classic.UnitType
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicActionBar
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicGameOverDialog
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicGameStatusBar
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicGameTopBar
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicHintBanner
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicNewGameDifficultyDialog
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicNumberPad
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicRestartConfirmDialog
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicSudokuBoard
import com.mysudoku.app.feature.game.presentation.classic.components.ClassicVictoryDialog
import com.mysudoku.app.feature.help.HowToPlayBottomSheet

@Composable
fun ClassicGameScreen(
    uiState: ClassicGameUiState,
    themeMode: ThemeMode,
    onBackClick: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onTogglePause: () -> Unit,
    onResumeClick: () -> Unit,
    onRestartConfirmed: () -> Unit,
    onStartNewGame: (Difficulty) -> Unit,
    onCellTap: (Int) -> Unit,
    onDigitClick: (Int) -> Unit,
    onSetInputMode: (InputMode) -> Unit,
    onUndoClick: () -> Unit,
    onEraseClick: () -> Unit,
    onTogglePencilMode: () -> Unit,
    onFastPencilClick: () -> Unit,
    onSmartHintClick: () -> Unit,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRestartConfirmDialog by rememberSaveable { mutableStateOf(false) }
    var showNewGameDifficultyDialog by rememberSaveable { mutableStateOf(false) }
    var showHowToPlaySheet by rememberSaveable { mutableStateOf(false) }

    val hapticFeedback = LocalHapticFeedback.current
    val isInspectionMode = LocalInspectionMode.current
    val canPerformHaptic = uiState.hapticFeedbackEnabled && !isInspectionMode

    var previousMistakes by remember { mutableIntStateOf(uiState.mistakes) }
    var previousStatus by remember { mutableStateOf(uiState.status) }

    LaunchedEffect(uiState.mistakes, uiState.status) {
        if (canPerformHaptic &&
            previousStatus == GameStatus.PLAYING &&
            uiState.mistakes > previousMistakes
        ) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousMistakes = uiState.mistakes
        previousStatus = uiState.status
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ClassicGameTopBar(
                difficulty = uiState.difficulty,
                themeMode = themeMode,
                onBackClick = onBackClick,
                onCycleThemeMode = onCycleThemeMode,
                onRestartClick = {
                    if (uiState.isPlaying || uiState.isPaused) {
                        showRestartConfirmDialog = true
                    }
                },
                onHelpClick = { showHowToPlaySheet = true },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ClassicGameStatusBar(
                    mistakes = uiState.mistakes,
                    maxMistakes = uiState.maxMistakes,
                    formattedTime = uiState.formattedElapsedTime(),
                    status = uiState.status,
                    onTogglePause = onTogglePause,
                )

                ClassicSudokuBoard(
                    initialBoard = uiState.initialBoard,
                    board = uiState.board,
                    notes = uiState.notes,
                    selectedCellIndex = uiState.selectedCellIndex,
                    highlightedDigit = uiState.highlightedDigit,
                    wrongCellIndices = uiState.wrongCellIndices,
                    conflictingCellIndices = uiState.conflictingCellIndices,
                    activeHint = uiState.activeHint,
                    status = uiState.status,
                    onCellTap = { index ->
                        if (canPerformHaptic && uiState.isPlaying) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onCellTap(index)
                    },
                    onResumeClick = onResumeClick,
                    onRestartClick = { showRestartConfirmDialog = true },
                    highlightPeersEnabled = uiState.highlightPeersEnabled,
                    highlightSameNumbersEnabled = uiState.highlightSameNumbersEnabled,
                )

                ClassicHintBanner(
                    activeHint = uiState.activeHint,
                    bannerMessage = uiState.bannerMessage,
                    onApplyHint = onApplyHint,
                    onDismissHint = onDismissHint,
                    onDismissBanner = onDismissBanner,
                )

                ClassicActionBar(
                    inputMode = uiState.inputMode,
                    isPencilMode = uiState.isPencilMode,
                    canUndo = uiState.canUndo,
                    isComputingHint = uiState.isComputingHint,
                    enabled = uiState.isPlaying,
                    onSetInputMode = onSetInputMode,
                    onUndoClick = onUndoClick,
                    onEraseClick = onEraseClick,
                    onTogglePencilMode = onTogglePencilMode,
                    onFastPencilClick = onFastPencilClick,
                    onSmartHintClick = onSmartHintClick,
                )

                ClassicNumberPad(
                    remainingDigitCounts = uiState.remainingDigitCounts,
                    inputMode = uiState.inputMode,
                    lockedDigit = uiState.lockedDigit,
                    isPencilMode = uiState.isPencilMode,
                    enabled = uiState.isPlaying,
                    onDigitClick = { digit ->
                        if (canPerformHaptic && uiState.isPlaying) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onDigitClick(digit)
                    },
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showRestartConfirmDialog) {
        ClassicRestartConfirmDialog(
            onConfirmRestart = {
                showRestartConfirmDialog = false
                onRestartConfirmed()
            },
            onDismiss = { showRestartConfirmDialog = false },
        )
    }

    if (showNewGameDifficultyDialog) {
        ClassicNewGameDifficultyDialog(
            currentDifficulty = uiState.difficulty,
            onSelectDifficulty = { selectedDifficulty ->
                showNewGameDifficultyDialog = false
                onStartNewGame(selectedDifficulty)
            },
            onDismiss = { showNewGameDifficultyDialog = false },
        )
    }

    if (showHowToPlaySheet) {
        HowToPlayBottomSheet(
            onDismiss = { showHowToPlaySheet = false },
        )
    }

    if (uiState.isGameOver && !showNewGameDifficultyDialog) {
        ClassicGameOverDialog(
            difficulty = uiState.difficulty,
            progressPercent = uiState.progressPercent,
            mistakes = uiState.mistakes,
            maxMistakes = uiState.maxMistakes,
            formattedTime = uiState.formattedElapsedTime(),
            onRestartClick = onRestartConfirmed,
            onNewGameClick = { showNewGameDifficultyDialog = true },
            onBackHomeClick = onBackClick,
        )
    }

    if (uiState.isVictory && !showNewGameDifficultyDialog) {
        ClassicVictoryDialog(
            difficulty = uiState.difficulty,
            formattedTime = uiState.formattedElapsedTime(),
            mistakes = uiState.mistakes,
            maxMistakes = uiState.maxMistakes,
            onNewGameClick = { showNewGameDifficultyDialog = true },
            onBackHomeClick = onBackClick,
        )
    }
}

private val ScreenPreviewInitialBoard: SudokuGrid9x9 = SudokuGrid9x9.fromString(
    "530070000" +
        "600195000" +
        "098000060" +
        "800060003" +
        "400803001" +
        "700020006" +
        "060000280" +
        "000419005" +
        "000080079",
)

private val ScreenPreviewCurrentBoard: SudokuGrid9x9 = ScreenPreviewInitialBoard
    .withValue(row = 0, col = 2, digit = 4)
    .withValue(row = 1, col = 1, digit = 7)

private val ScreenPreviewNotes: List<Int> = ClassicGameUiState.EMPTY_NOTES.toMutableList().apply {
    this[ClassicGeometry.indexOf(row = 0, col = 3)] =
        ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(6)
    this[ClassicGeometry.indexOf(row = 4, col = 4)] =
        ClassicGeometry.digitBit(5) or ClassicGeometry.digitBit(9)
    this[ClassicGeometry.indexOf(row = 6, col = 2)] =
        ClassicGeometry.digitBit(1) or ClassicGeometry.digitBit(4) or ClassicGeometry.digitBit(5)
}.toList()

private val ScreenPreviewHint = SmartHint(
    technique = LogicTechnique.NAKED_SINGLE,
    actionType = HintActionType.PLACE_DIGIT,
    targetCell = CellCoord(row = 4, col = 4),
    suggestedDigit = 5,
    relatedCells = listOf(CellCoord(row = 4, col = 4)),
    relatedUnits = listOf(SudokuUnit(UnitType.BOX, 4)),
    title = LogicTechnique.NAKED_SINGLE.displayName,
    explanation = "Only digit 5 can be placed at R5C5 based on its row, column, and box.",
)

@Preview(name = "Classic Game Screen Light")
@Composable
private fun ClassicGameScreenLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        ClassicGameScreen(
            uiState = ClassicGameUiState(
                difficulty = Difficulty.MEDIUM,
                status = GameStatus.PLAYING,
                initialBoard = ScreenPreviewInitialBoard,
                board = ScreenPreviewCurrentBoard,
                notes = ScreenPreviewNotes,
                selectedCellIndex = ClassicGeometry.indexOf(row = 4, col = 4),
                inputMode = InputMode.CELL_FIRST,
                isPencilMode = false,
                mistakes = 1,
                elapsedSeconds = 272L,
                canUndo = true,
                activeHint = ScreenPreviewHint,
                remainingDigitCounts = listOf(6, 7, 6, 6, 5, 5, 6, 5, 5),
                progressPercent = 18,
            ),
            themeMode = ThemeMode.LIGHT,
            onBackClick = {},
            onCycleThemeMode = {},
            onTogglePause = {},
            onResumeClick = {},
            onRestartConfirmed = {},
            onStartNewGame = {},
            onCellTap = {},
            onDigitClick = {},
            onSetInputMode = {},
            onUndoClick = {},
            onEraseClick = {},
            onTogglePencilMode = {},
            onFastPencilClick = {},
            onSmartHintClick = {},
            onApplyHint = {},
            onDismissHint = {},
            onDismissBanner = {},
        )
    }
}

@Preview(name = "Classic Game Screen AMOLED Number-First")
@Composable
private fun ClassicGameScreenAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        ClassicGameScreen(
            uiState = ClassicGameUiState(
                difficulty = Difficulty.HARD,
                status = GameStatus.PLAYING,
                initialBoard = ScreenPreviewInitialBoard,
                board = ScreenPreviewCurrentBoard,
                notes = ScreenPreviewNotes,
                selectedCellIndex = ClassicGeometry.indexOf(row = 0, col = 2),
                inputMode = InputMode.NUMBER_FIRST,
                lockedDigit = 4,
                isPencilMode = true,
                mistakes = 2,
                elapsedSeconds = 615L,
                canUndo = true,
                remainingDigitCounts = listOf(6, 7, 6, 6, 0, 5, 6, 5, 5),
                progressPercent = 35,
            ),
            themeMode = ThemeMode.AMOLED,
            onBackClick = {},
            onCycleThemeMode = {},
            onTogglePause = {},
            onResumeClick = {},
            onRestartConfirmed = {},
            onStartNewGame = {},
            onCellTap = {},
            onDigitClick = {},
            onSetInputMode = {},
            onUndoClick = {},
            onEraseClick = {},
            onTogglePencilMode = {},
            onFastPencilClick = {},
            onSmartHintClick = {},
            onApplyHint = {},
            onDismissHint = {},
            onDismissBanner = {},
        )
    }
}
