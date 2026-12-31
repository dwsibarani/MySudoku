package com.mysudoku.app.feature.game.presentation.hexadoku

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuCellCoord
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuHintActionType
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuLogicTechnique
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHint
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUnit
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUnitType
import com.mysudoku.app.feature.game.domain.hexadoku.SudokuGrid16x16
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
import com.mysudoku.app.feature.game.presentation.common.SpecialModeActionBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeGameOverDialog
import com.mysudoku.app.feature.game.presentation.common.SpecialModeGameTopBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeHintBanner
import com.mysudoku.app.feature.game.presentation.common.SpecialModeLiveTimer
import com.mysudoku.app.feature.game.presentation.common.SpecialModeMessageBanner
import com.mysudoku.app.feature.game.presentation.common.SpecialModePausedBoardOverlay
import com.mysudoku.app.feature.game.presentation.common.SpecialModeRestartConfirmDialog
import com.mysudoku.app.feature.game.presentation.common.SpecialModeStatusBar
import com.mysudoku.app.feature.game.presentation.common.SpecialModeTimerLabel
import com.mysudoku.app.feature.game.presentation.common.SpecialModeVictoryDialog
import com.mysudoku.app.feature.game.presentation.hexadoku.components.HexadokuNumberPad
import com.mysudoku.app.feature.game.presentation.hexadoku.components.HexadokuSudokuBoard
import com.mysudoku.app.feature.game.presentation.hexadoku.components.rememberHexadokuBoardViewportState
import com.mysudoku.app.feature.help.HowToPlayBottomSheet
import kotlinx.coroutines.flow.StateFlow

@Composable
fun HexadokuGameScreen(
    uiState: HexadokuGameUiState,
    elapsedSecondsFlow: StateFlow<Long>?,
    themeMode: ThemeMode,
    onNavigateBack: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onTogglePause: () -> Unit,
    onResume: () -> Unit,
    onRestartGame: () -> Unit,
    onStartNewGame: () -> Unit,
    onCellSelected: (Int) -> Unit,
    onSymbolPressed: (Int) -> Unit,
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

    val viewportState = rememberHexadokuBoardViewportState()
    var boardSizePx by remember { mutableFloatStateOf(0f) }

    val haptic = LocalHapticFeedback.current
    val isInspection = LocalInspectionMode.current
    val canPerformHaptic = uiState.hapticFeedbackEnabled && !isInspection

    var previousMistakes by remember { mutableIntStateOf(uiState.mistakes) }
    var previousStatus by remember { mutableStateOf(uiState.status) }

    LaunchedEffect(uiState.status) {
        if (uiState.status != SpecialGameStatus.PLAYING) {
            viewportState.reset()
        }
    }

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
                title = GameMode.HEXADOKU_16X16.displayName,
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
                    .widthIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SpecialModeStatusBar(
                    subtitle = "4×4 Boxes • 1–9 & A–G",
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
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                if (uiState.status == SpecialGameStatus.LOADING) {
                    HexadokuLoadingBoardPlaceholder(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 500.dp),
                    )
                } else {
                    val boardShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 500.dp)
                            .aspectRatio(1f)
                            .onSizeChanged { size ->
                                boardSizePx = size.width.toFloat()
                            },
                    ) {
                        HexadokuSudokuBoard(
                            initialBoard = uiState.initialBoard,
                            board = uiState.board,
                            notes = uiState.notes,
                            selectedCellIndex = uiState.selectedCellIndex,
                            highlightedValue = uiState.highlightedValue,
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
                            viewportState = viewportState,
                            highlightPeersEnabled = uiState.highlightPeersEnabled,
                            highlightSameNumbersEnabled = uiState.highlightSameNumbersEnabled,
                            modifier = Modifier.fillMaxSize(),
                        )

                        if (isPaused) {
                            SpecialModePausedBoardOverlay(
                                onResume = onResume,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(boardShape),
                            )
                        }
                    }
                }

                HexadokuCellInspectorStrip(
                    selectedCoord = uiState.selectedCellCoord,
                    selectedValue = uiState.selectedCellIndex
                        ?.takeIf { it in 0 until HexadokuGeometry.CELL_COUNT }
                        ?.let { uiState.board[it] }
                        ?: 0,
                    isSelectedGiven = uiState.selectedCellIndex?.let(uiState::isGivenCell) == true,
                    selectedNotesMask = uiState.selectedCellNotesMask,
                    isZoomed = viewportState.isZoomed,
                    canToggleZoom = uiState.isInteractive && boardSizePx > 0f,
                    onToggleZoom = {
                        viewportState.toggleQuickZoom(
                            boardSizePx = boardSizePx,
                            focusCellIndex = uiState.selectedCellIndex,
                        )
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                val hintDisplay = uiState.activeHintDisplay
                when {
                    hintDisplay != null -> {
                        SpecialModeHintBanner(
                            hint = hintDisplay,
                            onApplyHint = onApplyActiveHint,
                            onDismiss = onDismissHint,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    !uiState.bannerMessage.isNullOrBlank() -> {
                        SpecialModeMessageBanner(
                            message = uiState.bannerMessage,
                            onDismiss = onDismissBannerMessage,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }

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
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                HexadokuNumberPad(
                    remainingSymbolCounts = uiState.remainingSymbolCounts,
                    inputMode = uiState.inputMode,
                    lockedValue = uiState.lockedValue,
                    isPencilMode = uiState.isPencilMode,
                    isInteractive = uiState.isInteractive,
                    onSymbolPressed = { value ->
                        if (canPerformHaptic && uiState.isInteractive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSymbolPressed(value)
                    },
                    modifier = Modifier.padding(horizontal = 4.dp),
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
            modeName = GameMode.HEXADOKU_16X16.displayName,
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
            modeName = GameMode.HEXADOKU_16X16.displayName,
            elapsedSeconds = finalElapsedSeconds,
            mistakes = uiState.mistakes,
            maxMistakes = uiState.maxMistakes,
            onNewGame = onStartNewGame,
            onBackToHome = onNavigateBack,
        )
    }
}

@Composable
private fun HexadokuCellInspectorStrip(
    selectedCoord: HexadokuCellCoord?,
    selectedValue: Int,
    isSelectedGiven: Boolean,
    selectedNotesMask: Int,
    isZoomed: Boolean,
    canToggleZoom: Boolean,
    onToggleZoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val notesText = remember(selectedNotesMask) {
        if (selectedNotesMask == 0) {
            ""
        } else {
            HexadokuGeometry.maskToValues(selectedNotesMask)
                .joinToString(separator = " ") { HexadokuGeometry.valueToSymbol(it) }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    selectedCoord == null -> {
                        Text(
                            text = "Tap a cell to inspect • Pinch or 2× to zoom",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    selectedValue in 1..HexadokuGeometry.GRID_SIZE -> {
                        val symbol = HexadokuGeometry.valueToSymbol(selectedValue)
                        val suffix = if (isSelectedGiven) " (Given)" else ""
                        Text(
                            text = "${selectedCoord.label} • Symbol $symbol$suffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }

                    selectedNotesMask != 0 -> {
                        Text(
                            text = "${selectedCoord.label} • Notes: ",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            text = notesText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                            maxLines = 1,
                        )
                    }

                    else -> {
                        Text(
                            text = "${selectedCoord.label} • Empty cell",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            Surface(
                onClick = onToggleZoom,
                enabled = canToggleZoom,
                shape = RoundedCornerShape(8.dp),
                color = if (isZoomed) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                contentColor = if (isZoomed) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isZoomed) {
                        colorScheme.primary
                    } else {
                        colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isZoomed) Icons.Outlined.ZoomOut else Icons.Outlined.ZoomIn,
                        contentDescription = if (isZoomed) "Reset zoom to 1x" else "Zoom in to 2x",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (isZoomed) "1×" else "2×",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun HexadokuLoadingBoardPlaceholder(
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    Surface(
        modifier = modifier.aspectRatio(1f),
        shape = RoundedCornerShape(12.dp),
        color = boardColors.boardBackground,
        border = BorderStroke(2.dp, boardColors.thickGridLine),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Generating 16×16 puzzle...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun buildScreenPreviewHexInitial(): SudokuGrid16x16 {
    val cells = IntArray(HexadokuGeometry.CELL_COUNT) { index ->
        val r = index / 16
        val c = index % 16
        if ((r + c) % 2 == 0) ((r % 4) * 4 + (r / 4) + c) % 16 + 1 else 0
    }
    return SudokuGrid16x16.fromIntArray(cells)
}

private val ScreenPreviewHexInitial: SudokuGrid16x16 = buildScreenPreviewHexInitial()

private val ScreenPreviewHexCurrent: SudokuGrid16x16 = ScreenPreviewHexInitial
    .withValue(row = 0, col = 1, value = 2)
    .withValue(row = 0, col = 9, value = 10)
    .withValue(row = 0, col = 15, value = 16)

private val ScreenPreviewHexNotes: List<Int> = HexadokuGameUiState.EMPTY_NOTES.toMutableList().apply {
    this[HexadokuGeometry.indexOf(row = 1, col = 2)] =
        HexadokuGeometry.symbolBit(1) or
            HexadokuGeometry.symbolBit(4) or
            HexadokuGeometry.symbolBit(9) or
            HexadokuGeometry.symbolBit(11) or
            HexadokuGeometry.symbolBit(15)
}.toList()

private val ScreenPreviewHexHint = HexadokuSmartHint(
    technique = HexadokuLogicTechnique.NAKED_SINGLE,
    actionType = HexadokuHintActionType.PLACE_SYMBOL,
    targetCell = HexadokuCellCoord(row = 1, col = 2),
    suggestedValue = 15,
    relatedCells = listOf(HexadokuCellCoord(row = 1, col = 2)),
    relatedUnits = listOf(HexadokuUnit(HexadokuUnitType.BOX, 0)),
    title = HexadokuLogicTechnique.NAKED_SINGLE.displayName,
    explanation = "Only symbol F can be placed at R2C3 based on its row, column, and box.",
)

@Preview(name = "Hexadoku Screen Light")
@Composable
private fun HexadokuGameScreenLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        HexadokuGameScreen(
            uiState = HexadokuGameUiState(
                status = SpecialGameStatus.PLAYING,
                initialBoard = ScreenPreviewHexInitial,
                board = ScreenPreviewHexCurrent,
                notes = ScreenPreviewHexNotes,
                selectedCellIndex = HexadokuGeometry.indexOf(row = 1, col = 2),
                inputMode = InputMode.CELL_FIRST,
                isPencilMode = false,
                mistakes = 1,
                canUndo = true,
                remainingSymbolCounts = listOf(8, 7, 8, 8, 8, 8, 8, 8, 8, 7, 8, 8, 8, 8, 8, 7),
                progressPercent = 24,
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
            onSymbolPressed = {},
            onToggleInputMode = {},
            onUndo = {},
            onErase = {},
            onTogglePencil = {},
            onFastPencil = {},
            onRequestSmartHint = {},
            onApplyActiveHint = {},
            onDismissHint = {},
            onDismissBannerMessage = {},
            previewElapsedSeconds = 195L,
        )
    }
}

@Preview(name = "Hexadoku Screen AMOLED Hint")
@Composable
private fun HexadokuGameScreenAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        HexadokuGameScreen(
            uiState = HexadokuGameUiState(
                status = SpecialGameStatus.PLAYING,
                initialBoard = ScreenPreviewHexInitial,
                board = ScreenPreviewHexCurrent,
                notes = ScreenPreviewHexNotes,
                selectedCellIndex = HexadokuGeometry.indexOf(row = 1, col = 2),
                inputMode = InputMode.NUMBER_FIRST,
                lockedValue = 15,
                isPencilMode = false,
                mistakes = 0,
                canUndo = true,
                activeHint = ScreenPreviewHexHint,
                remainingSymbolCounts = listOf(8, 7, 8, 8, 8, 8, 8, 8, 8, 7, 8, 8, 8, 8, 8, 7),
                progressPercent = 36,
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
            onSymbolPressed = {},
            onToggleInputMode = {},
            onUndo = {},
            onErase = {},
            onTogglePencil = {},
            onFastPencil = {},
            onRequestSmartHint = {},
            onApplyActiveHint = {},
            onDismissHint = {},
            onDismissBannerMessage = {},
            previewElapsedSeconds = 195L,
        )
    }
}
