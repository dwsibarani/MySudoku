package com.mysudoku.app.feature.game.presentation.fast6x6

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6CellCoord
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6HintActionType
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6LogicTechnique
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHint
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Unit
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6UnitType
import com.mysudoku.app.feature.game.domain.fast6x6.SudokuGrid6x6
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
import com.mysudoku.app.feature.game.presentation.common.SpecialModeActionBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeBannerHost
import com.mysudoku.app.feature.game.presentation.common.SpecialModeGameOverDialog
import com.mysudoku.app.feature.game.presentation.common.SpecialModeGameTopBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeLiveTimer
import com.mysudoku.app.feature.game.presentation.common.SpecialModePausedBoardOverlay
import com.mysudoku.app.feature.game.presentation.common.SpecialModeRestartConfirmDialog
import com.mysudoku.app.feature.game.presentation.common.SpecialModeStatusBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeTimerLabel
import com.mysudoku.app.feature.game.presentation.common.SpecialModeVictoryDialog
import com.mysudoku.app.feature.game.presentation.fast6x6.components.Fast6x6NumberPad
import com.mysudoku.app.feature.game.presentation.fast6x6.components.Fast6x6SudokuBoard
import com.mysudoku.app.feature.help.HowToPlayBottomSheet
import kotlinx.coroutines.flow.StateFlow

@Composable
fun Fast6x6GameScreen(
    uiState: Fast6x6GameUiState,
    elapsedSecondsFlow: StateFlow<Long>?,
    themeMode: ThemeMode,
    onNavigateBack: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onTogglePause: () -> Unit,
    onResume: () -> Unit,
    onRestartGame: () -> Unit,
    onStartNewGame: () -> Unit,
    onCellSelected: (Int) -> Unit,
    onDigitPressed: (Int) -> Unit,
    onToggleInputMode: () -> Unit,
    onUndo: () -> Unit,
    onErase: () -> Unit,
    onTogglePencil: () -> Unit,
    onFastPencil: () -> Unit,
    onRequestSmartHint: () -> Unit,
    onApplyActiveHint: () -> Unit,
    onDismissHint: () -> Unit,
    onDismissBannerMessage: () -> Unit,
    previewElapsedSeconds: Long = 0L,
    modifier: Modifier = Modifier,
) {
    var showRestartDialog by rememberSaveable { mutableStateOf(false) }
    var showHowToPlaySheet by rememberSaveable { mutableStateOf(false) }

    val haptic = LocalHapticFeedback.current
    val isInspection = LocalInspectionMode.current
    val canPerformHaptic = uiState.hapticFeedbackEnabled && !isInspection

    var previousMistakes by remember { mutableIntStateOf(uiState.mistakes) }
    var previousStatus by remember { mutableStateOf(uiState.status) }

    LaunchedEffect(uiState.mistakes, uiState.status) {
        if (canPerformHaptic &&
            previousStatus == SpecialGameStatus.PLAYING &&
            uiState.mistakes > previousMistakes
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        previousMistakes = uiState.mistakes
        previousStatus = uiState.status
    }

    val isPaused = uiState.status == SpecialGameStatus.PAUSED
    val canPause = uiState.status == SpecialGameStatus.PLAYING || isPaused
    val canRestart = canPause

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SpecialModeGameTopBar(
                title = GameMode.FAST_6X6.displayName,
                themeMode = themeMode,
                isPaused = isPaused,
                canPause = canPause,
                canRestart = canRestart,
                onNavigateBack = onNavigateBack,
                onOpenHowToPlay = { showHowToPlaySheet = true },
                onCycleThemeMode = onCycleThemeMode,
                onRequestRestart = {
                    if (canRestart) {
                        showRestartDialog = true
                    }
                },
                onTogglePause = onTogglePause,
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SpecialModeStatusBar(
                    subtitle = "2×3 Boxes",
                    progressPercent = uiState.progressPercent,
                    mistakes = uiState.mistakes,
                    maxMistakes = uiState.maxMistakes,
                    timerContent = {
                        if (elapsedSecondsFlow != null && !isInspection) {
                            SpecialModeLiveTimer(
                                elapsedSecondsFlow = elapsedSecondsFlow,
                                isPaused = isPaused,
                            )
                        } else {
                            SpecialModeTimerLabel(
                                elapsedSeconds = previewElapsedSeconds,
                                isPaused = isPaused,
                            )
                        }
                    },
                )

                if (uiState.status == SpecialGameStatus.LOADING) {
                    Fast6x6LoadingBoardPlaceholder(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                    )
                } else {
                    val boardShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .aspectRatio(1f),
                    ) {
                        Fast6x6SudokuBoard(
                            initialBoard = uiState.initialBoard,
                            board = uiState.board,
                            notes = uiState.notes,
                            selectedCellIndex = uiState.selectedCellIndex,
                            highlightedDigit = uiState.highlightedDigit,
                            wrongCellIndices = uiState.wrongCellIndices,
                            conflictingCellIndices = uiState.conflictingCellIndices,
                            activeHint = uiState.activeHint,
                            isInteractive = uiState.isInteractive,
                            onCellTapped = { index ->
                                if (canPerformHaptic && uiState.isInteractive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onCellSelected(index)
                            },
                            highlightPeersEnabled = uiState.highlightPeersEnabled,
                            highlightSameNumbersEnabled = uiState.highlightSameNumbersEnabled,
                            modifier = Modifier.fillMaxSize(),
                        )

                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.status == SpecialGameStatus.PAUSED,
                            enter = fadeIn(animationSpec = tween(160)),
                            exit = fadeOut(animationSpec = tween(130)),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(boardShape),
                        ) {
                            SpecialModePausedBoardOverlay(
                                onResume = onResume,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                SpecialModeBannerHost(
                    activeHint = uiState.activeHintDisplay,
                    bannerMessage = uiState.bannerMessage,
                    onApplyHint = onApplyActiveHint,
                    onDismissHint = onDismissHint,
                    onDismissMessage = onDismissBannerMessage,
                )

                SpecialModeActionBar(
                    inputMode = uiState.inputMode,
                    isPencilMode = uiState.isPencilMode,
                    canUndo = uiState.canUndo,
                    isComputingHint = uiState.isComputingHint,
                    isInteractive = uiState.isInteractive,
                    onToggleInputMode = onToggleInputMode,
                    onUndo = onUndo,
                    onErase = onErase,
                    onTogglePencil = onTogglePencil,
                    onFastPencil = onFastPencil,
                    onRequestSmartHint = onRequestSmartHint,
                )

                Fast6x6NumberPad(
                    remainingDigitCounts = uiState.remainingDigitCounts,
                    inputMode = uiState.inputMode,
                    lockedDigit = uiState.lockedDigit,
                    isPencilMode = uiState.isPencilMode,
                    isInteractive = uiState.isInteractive,
                    onDigitPressed = { digit ->
                        if (canPerformHaptic && uiState.isInteractive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onDigitPressed(digit)
                    },
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showRestartDialog) {
        SpecialModeRestartConfirmDialog(
            onConfirmRestart = {
                showRestartDialog = false
                onRestartGame()
            },
            onDismiss = { showRestartDialog = false },
        )
    }

    if (showHowToPlaySheet) {
        HowToPlayBottomSheet(
            onDismiss = { showHowToPlaySheet = false },
        )
    }

    if (uiState.isGameOver) {
        val finalElapsedSeconds = elapsedSecondsFlow?.value ?: previewElapsedSeconds
        SpecialModeGameOverDialog(
            modeName = GameMode.FAST_6X6.displayName,
            progressPercent = uiState.progressPercent,
            elapsedSeconds = finalElapsedSeconds,
            mistakes = uiState.mistakes,
            maxMistakes = uiState.maxMistakes,
            onRestartPuzzle = onRestartGame,
            onNewGame = onStartNewGame,
            onBackToHome = onNavigateBack,
        )
    }

    if (uiState.isVictory) {
        val finalElapsedSeconds = elapsedSecondsFlow?.value ?: previewElapsedSeconds
        SpecialModeVictoryDialog(
            modeName = GameMode.FAST_6X6.displayName,
            elapsedSeconds = finalElapsedSeconds,
            mistakes = uiState.mistakes,
            maxMistakes = uiState.maxMistakes,
            onNewGame = onStartNewGame,
            onBackToHome = onNavigateBack,
        )
    }
}

@Composable
private fun Fast6x6LoadingBoardPlaceholder(
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    Surface(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(12.dp),
        color = boardColors.boardBackground,
        border = BorderStroke(2.25.dp, boardColors.thickGridLine),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Generating puzzle...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val ScreenPreviewFastInitial: SudokuGrid6x6 = SudokuGrid6x6.fromString(
    "103050" +
        "050103" +
        "200504" +
        "064030" +
        "302040" +
        "040302",
)

private val ScreenPreviewFastCurrent: SudokuGrid6x6 = ScreenPreviewFastInitial
    .withValue(row = 0, col = 1, digit = 2)
    .withValue(row = 1, col = 0, digit = 4)

private val ScreenPreviewFastNotes: List<Int> = Fast6x6GameUiState.EMPTY_NOTES.toMutableList().apply {
    this[Fast6x6Geometry.indexOf(row = 0, col = 3)] =
        Fast6x6Geometry.digitBit(4) or Fast6x6Geometry.digitBit(6)
    this[Fast6x6Geometry.indexOf(row = 2, col = 1)] =
        Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(3)
}.toList()

private val ScreenPreviewFastHint = Fast6x6SmartHint(
    technique = Fast6x6LogicTechnique.NAKED_SINGLE,
    actionType = Fast6x6HintActionType.PLACE_DIGIT,
    targetCell = Fast6x6CellCoord(row = 0, col = 3),
    suggestedDigit = 4,
    relatedCells = listOf(Fast6x6CellCoord(row = 0, col = 3)),
    relatedUnits = listOf(Fast6x6Unit(Fast6x6UnitType.BOX, 1)),
    title = Fast6x6LogicTechnique.NAKED_SINGLE.displayName,
    explanation = "Only digit 4 can be placed at R1C4 based on its row, column, and box.",
)

@Preview(name = "Fast 6x6 Screen Light")
@Composable
private fun Fast6x6GameScreenLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Fast6x6GameScreen(
            uiState = Fast6x6GameUiState(
                status = SpecialGameStatus.PLAYING,
                initialBoard = ScreenPreviewFastInitial,
                board = ScreenPreviewFastCurrent,
                notes = ScreenPreviewFastNotes,
                selectedCellIndex = Fast6x6Geometry.indexOf(row = 0, col = 3),
                inputMode = InputMode.CELL_FIRST,
                isPencilMode = false,
                mistakes = 1,
                canUndo = true,
                activeHint = ScreenPreviewFastHint,
                remainingDigitCounts = listOf(4, 2, 2, 3, 4, 5),
                progressPercent = 28,
            ),
            elapsedSecondsFlow = null,
            themeMode = ThemeMode.LIGHT,
            onNavigateBack = {},
            onCycleThemeMode = {},
            onTogglePause = {},
            onResume = {},
            onRestartGame = {},
            onStartNewGame = {},
            onCellSelected = {},
            onDigitPressed = {},
            onToggleInputMode = {},
            onUndo = {},
            onErase = {},
            onTogglePencil = {},
            onFastPencil = {},
            onRequestSmartHint = {},
            onApplyActiveHint = {},
            onDismissHint = {},
            onDismissBannerMessage = {},
            previewElapsedSeconds = 75L,
        )
    }
}

@Preview(name = "Fast 6x6 Screen AMOLED Paused")
@Composable
private fun Fast6x6GameScreenAmoledPausedPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Fast6x6GameScreen(
            uiState = Fast6x6GameUiState(
                status = SpecialGameStatus.PAUSED,
                initialBoard = ScreenPreviewFastInitial,
                board = ScreenPreviewFastCurrent,
                notes = ScreenPreviewFastNotes,
                selectedCellIndex = null,
                inputMode = InputMode.NUMBER_FIRST,
                lockedDigit = 4,
                isPencilMode = true,
                mistakes = 0,
                canUndo = true,
                remainingDigitCounts = listOf(4, 2, 2, 3, 4, 5),
                progressPercent = 45,
            ),
            elapsedSecondsFlow = null,
            themeMode = ThemeMode.AMOLED,
            onNavigateBack = {},
            onCycleThemeMode = {},
            onTogglePause = {},
            onResume = {},
            onRestartGame = {},
            onStartNewGame = {},
            onCellSelected = {},
            onDigitPressed = {},
            onToggleInputMode = {},
            onUndo = {},
            onErase = {},
            onTogglePencil = {},
            onFastPencil = {},
            onRequestSmartHint = {},
            onApplyActiveHint = {},
            onDismissHint = {},
            onDismissBannerMessage = {},
            previewElapsedSeconds = 75L,
        )
    }
}
