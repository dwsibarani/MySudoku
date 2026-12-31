package com.mysudoku.app.feature.game.presentation.classic.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.domain.classic.CandidateElimination
import com.mysudoku.app.feature.game.domain.classic.CellCoord
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.HintActionType
import com.mysudoku.app.feature.game.domain.classic.LogicTechnique
import com.mysudoku.app.feature.game.domain.classic.SmartHint
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9
import com.mysudoku.app.feature.game.domain.classic.SudokuUnit
import com.mysudoku.app.feature.game.domain.classic.UnitType
import com.mysudoku.app.feature.game.presentation.classic.ClassicGameUiState
import com.mysudoku.app.feature.game.presentation.classic.GameStatus

private val BoardCornerRadius = 12.dp
private val ThinGridStrokeWidth = 1.dp
private val ThickGridStrokeWidth = 2.25.dp
private val HintTargetStrokeWidth = 2.5.dp
private val HintRelatedStrokeWidth = 1.5.dp
private val SelectedOverlapStrokeWidth = 2.dp

private enum class ClassicBoardVisualState {
    LOADING,
    PAUSED,
    ACTIVE,
}

@Composable
fun ClassicSudokuBoard(
    initialBoard: SudokuGrid9x9,
    board: SudokuGrid9x9,
    notes: List<Int>,
    selectedCellIndex: Int?,
    highlightedDigit: Int?,
    wrongCellIndices: Set<Int>,
    conflictingCellIndices: Set<Int>,
    activeHint: SmartHint?,
    status: GameStatus,
    onCellTap: (Int) -> Unit,
    onResumeClick: () -> Unit,
    onRestartClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightPeersEnabled: Boolean = true,
    highlightSameNumbersEnabled: Boolean = true,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val boardShape = RoundedCornerShape(BoardCornerRadius)
    val boardVisualState = when (status) {
        GameStatus.LOADING -> ClassicBoardVisualState.LOADING
        GameStatus.PAUSED -> ClassicBoardVisualState.PAUSED
        GameStatus.PLAYING,
        GameStatus.GAME_OVER,
        GameStatus.VICTORY,
        -> ClassicBoardVisualState.ACTIVE
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics {
                contentDescription = when (status) {
                    GameStatus.LOADING -> "Generating Classic 9 by 9 Sudoku puzzle"
                    GameStatus.PAUSED -> "Classic 9 by 9 Sudoku board paused"
                    else -> "Classic 9 by 9 Sudoku board"
                }
            },
        shape = boardShape,
        color = boardColors.boardBackground,
        border = BorderStroke(
            width = ThickGridStrokeWidth,
            color = boardColors.thickGridLine,
        ),
    ) {
        Crossfade(
            targetState = boardVisualState,
            animationSpec = tween(durationMillis = 160),
            label = "classic_board_state",
            modifier = Modifier.fillMaxSize(),
        ) { visualState ->
            when (visualState) {
                ClassicBoardVisualState.LOADING -> {
                    BoardLoadingOverlay(modifier = Modifier.fillMaxSize())
                }

                ClassicBoardVisualState.PAUSED -> {
                    BoardPausedOverlay(
                        onResumeClick = onResumeClick,
                        onRestartClick = onRestartClick,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                ClassicBoardVisualState.ACTIVE -> {
                    ClassicBoardCanvas(
                        initialBoard = initialBoard,
                        board = board,
                        notes = notes,
                        selectedCellIndex = selectedCellIndex,
                        highlightedDigit = highlightedDigit,
                        wrongCellIndices = wrongCellIndices,
                        conflictingCellIndices = conflictingCellIndices,
                        activeHint = activeHint,
                        isInteractive = status == GameStatus.PLAYING,
                        highlightPeersEnabled = highlightPeersEnabled,
                        highlightSameNumbersEnabled = highlightSameNumbersEnabled,
                        onCellTap = onCellTap,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(boardShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun ClassicBoardCanvas(
    initialBoard: SudokuGrid9x9,
    board: SudokuGrid9x9,
    notes: List<Int>,
    selectedCellIndex: Int?,
    highlightedDigit: Int?,
    wrongCellIndices: Set<Int>,
    conflictingCellIndices: Set<Int>,
    activeHint: SmartHint?,
    isInteractive: Boolean,
    highlightPeersEnabled: Boolean,
    highlightSameNumbersEnabled: Boolean,
    onCellTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 40)
    val currentOnCellTap by rememberUpdatedState(onCellTap)

    val hintVisualData = remember(activeHint) {
        activeHint?.let { hint ->
            val unitCells = LinkedHashSet<Int>()
            for (unit in hint.relatedUnits) {
                for (index in ClassicGeometry.unitCells(unit)) {
                    unitCells.add(index)
                }
            }

            val relatedCells = LinkedHashSet<Int>(hint.relatedCells.size)
            for (coord in hint.relatedCells) {
                relatedCells.add(coord.index)
            }

            val eliminations = LinkedHashMap<Int, MutableSet<Int>>()
            for (elimination in hint.eliminations) {
                val targetSet = eliminations.getOrPut(elimination.cell.index) { LinkedHashSet() }
                targetSet.addAll(elimination.digits)
            }

            HintVisualData(
                targetIndex = hint.targetCell.index,
                relatedUnitCells = unitCells,
                relatedCells = relatedCells,
                eliminationsByCell = eliminations,
            )
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val boardSizePx = with(density) {
            minOf(maxWidth.toPx(), maxHeight.toPx()).coerceAtLeast(1f)
        }
        val cellSizePx = boardSizePx / ClassicGeometry.GRID_SIZE

        val glyphCache = remember(
            cellSizePx,
            density.density,
            density.fontScale,
            textMeasurer,
        ) {
            val mainFontSize = with(density) { (cellSizePx * 0.56f).toSp() }
            val noteFontSize = with(density) { (cellSizePx * 0.25f).toSp() }

            val givenStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = mainFontSize,
            )
            val userStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = mainFontSize,
            )
            val noteRegularStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = noteFontSize,
            )
            val noteBoldStyle = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = noteFontSize,
            )

            DigitGlyphCache(
                givenDigits = List(ClassicGeometry.GRID_SIZE) { i ->
                    textMeasurer.measure(text = (i + 1).toString(), style = givenStyle)
                },
                userDigits = List(ClassicGeometry.GRID_SIZE) { i ->
                    textMeasurer.measure(text = (i + 1).toString(), style = userStyle)
                },
                noteRegularDigits = List(ClassicGeometry.GRID_SIZE) { i ->
                    textMeasurer.measure(text = (i + 1).toString(), style = noteRegularStyle)
                },
                noteBoldDigits = List(ClassicGeometry.GRID_SIZE) { i ->
                    textMeasurer.measure(text = (i + 1).toString(), style = noteBoldStyle)
                },
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isInteractive) {
                    if (!isInteractive) return@pointerInput
                    detectTapGestures { offset ->
                        if (size.width <= 0 || size.height <= 0) return@detectTapGestures
                        val col = ((offset.x / size.width) * ClassicGeometry.GRID_SIZE)
                            .toInt()
                            .coerceIn(0, ClassicGeometry.GRID_SIZE - 1)
                        val row = ((offset.y / size.height) * ClassicGeometry.GRID_SIZE)
                            .toInt()
                            .coerceIn(0, ClassicGeometry.GRID_SIZE - 1)
                        currentOnCellTap(row * ClassicGeometry.GRID_SIZE + col)
                    }
                },
        ) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val cellWidth = canvasWidth / ClassicGeometry.GRID_SIZE
            val cellHeight = canvasHeight / ClassicGeometry.GRID_SIZE

            // 1. Board background
            drawRect(
                color = boardColors.boardBackground,
                topLeft = Offset.Zero,
                size = size,
            )

            val selectedRow = selectedCellIndex
                ?.takeIf { it in 0 until ClassicGeometry.CELL_COUNT }
                ?.let { ClassicGeometry.rowOf[it] }
            val selectedCol = selectedCellIndex
                ?.takeIf { it in 0 until ClassicGeometry.CELL_COUNT }
                ?.let { ClassicGeometry.colOf[it] }
            val selectedBox = selectedCellIndex
                ?.takeIf { it in 0 until ClassicGeometry.CELL_COUNT }
                ?.let { ClassicGeometry.boxOf[it] }

            val effectiveHighlightedDigit = if (highlightSameNumbersEnabled) {
                highlightedDigit
            } else {
                null
            }

            var selectedNeedsFocusRing = false

            // 2. Cell background highlights (ordered by visual priority)
            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val row = ClassicGeometry.rowOf[index]
                val col = ClassicGeometry.colOf[index]
                val box = ClassicGeometry.boxOf[index]

                val isSelected = selectedCellIndex == index
                val isSelectedPeer = highlightPeersEnabled &&
                    selectedRow != null &&
                    !isSelected &&
                    (row == selectedRow || col == selectedCol || box == selectedBox)
                val isHintTarget = hintVisualData != null && hintVisualData.targetIndex == index
                val isHintRelated = hintVisualData != null &&
                    !isHintTarget &&
                    (index in hintVisualData.relatedCells || index in hintVisualData.relatedUnitCells)
                val isSameNumber = effectiveHighlightedDigit != null &&
                    board[index] == effectiveHighlightedDigit
                val isError = index in wrongCellIndices || index in conflictingCellIndices

                val cellFill = when {
                    isSelected && !isError && !isHintTarget -> boardColors.selectedCell
                    isHintTarget -> {
                        if (isSelected) selectedNeedsFocusRing = true
                        boardColors.hintHighlight
                    }

                    isError -> {
                        if (isSelected) selectedNeedsFocusRing = true
                        boardColors.errorCell
                    }

                    isSameNumber -> boardColors.sameNumberCell
                    isHintRelated -> boardColors.hintRelatedCell
                    isSelectedPeer -> boardColors.relatedCell
                    else -> null
                }

                if (cellFill != null) {
                    drawRect(
                        color = cellFill,
                        topLeft = Offset(col * cellWidth, row * cellHeight),
                        size = Size(cellWidth, cellHeight),
                    )
                }
            }

            // 3. Grid lines (thin inner lines, then thick 3x3 box dividers)
            val thinStrokePx = ThinGridStrokeWidth.toPx()
            val thickStrokePx = ThickGridStrokeWidth.toPx()

            for (line in 1 until ClassicGeometry.GRID_SIZE) {
                if (line % ClassicGeometry.BOX_SIZE == 0) continue
                val x = line * cellWidth
                val y = line * cellHeight
                drawLine(
                    color = boardColors.thinGridLine,
                    start = Offset(x, 0f),
                    end = Offset(x, canvasHeight),
                    strokeWidth = thinStrokePx,
                )
                drawLine(
                    color = boardColors.thinGridLine,
                    start = Offset(0f, y),
                    end = Offset(canvasWidth, y),
                    strokeWidth = thinStrokePx,
                )
            }

            for (boxLine in ClassicGeometry.BOX_SIZE until ClassicGeometry.GRID_SIZE step ClassicGeometry.BOX_SIZE) {
                val x = boxLine * cellWidth
                val y = boxLine * cellHeight
                drawLine(
                    color = boardColors.thickGridLine,
                    start = Offset(x, 0f),
                    end = Offset(x, canvasHeight),
                    strokeWidth = thickStrokePx,
                )
                drawLine(
                    color = boardColors.thickGridLine,
                    start = Offset(0f, y),
                    end = Offset(canvasWidth, y),
                    strokeWidth = thickStrokePx,
                )
            }

            // 3b. Smart Hint accents and overlapped selection ring
            if (hintVisualData != null) {
                val relatedStrokePx = HintRelatedStrokeWidth.toPx()
                val relatedInset = relatedStrokePx * 0.75f
                for (relatedIndex in hintVisualData.relatedCells) {
                    if (relatedIndex == hintVisualData.targetIndex) continue
                    val rRow = ClassicGeometry.rowOf[relatedIndex]
                    val rCol = ClassicGeometry.colOf[relatedIndex]
                    drawRect(
                        color = boardColors.hintAccent.copy(alpha = 0.65f),
                        topLeft = Offset(
                            x = rCol * cellWidth + relatedInset,
                            y = rRow * cellHeight + relatedInset,
                        ),
                        size = Size(
                            width = (cellWidth - relatedInset * 2f).coerceAtLeast(0f),
                            height = (cellHeight - relatedInset * 2f).coerceAtLeast(0f),
                        ),
                        style = Stroke(width = relatedStrokePx),
                    )
                }

                val targetStrokePx = HintTargetStrokeWidth.toPx()
                val targetInset = targetStrokePx * 0.65f
                val tRow = ClassicGeometry.rowOf[hintVisualData.targetIndex]
                val tCol = ClassicGeometry.colOf[hintVisualData.targetIndex]
                drawRect(
                    color = boardColors.hintAccent,
                    topLeft = Offset(
                        x = tCol * cellWidth + targetInset,
                        y = tRow * cellHeight + targetInset,
                    ),
                    size = Size(
                        width = (cellWidth - targetInset * 2f).coerceAtLeast(0f),
                        height = (cellHeight - targetInset * 2f).coerceAtLeast(0f),
                    ),
                    style = Stroke(width = targetStrokePx),
                )
            }

            if (selectedNeedsFocusRing && selectedRow != null && selectedCol != null) {
                val focusStrokePx = SelectedOverlapStrokeWidth.toPx()
                val focusInset = focusStrokePx * 1.1f
                drawRect(
                    color = boardColors.userNumber,
                    topLeft = Offset(
                        x = selectedCol * cellWidth + focusInset,
                        y = selectedRow * cellHeight + focusInset,
                    ),
                    size = Size(
                        width = (cellWidth - focusInset * 2f).coerceAtLeast(0f),
                        height = (cellHeight - focusInset * 2f).coerceAtLeast(0f),
                    ),
                    style = Stroke(width = focusStrokePx),
                )
            }

            // 4. Cell contents (digits and 3x3 pencil notes)
            val noteInsetX = cellWidth * 0.05f
            val noteInsetY = cellHeight * 0.05f
            val subCellWidth = (cellWidth - noteInsetX * 2f) / ClassicGeometry.BOX_SIZE
            val subCellHeight = (cellHeight - noteInsetY * 2f) / ClassicGeometry.BOX_SIZE

            for (index in 0 until ClassicGeometry.CELL_COUNT) {
                val row = ClassicGeometry.rowOf[index]
                val col = ClassicGeometry.colOf[index]
                val cellLeft = col * cellWidth
                val cellTop = row * cellHeight
                val digit = board[index]

                if (digit in 1..ClassicGeometry.GRID_SIZE) {
                    val isGiven = initialBoard[index] != 0
                    val isError = index in wrongCellIndices || index in conflictingCellIndices

                    val layout = if (isGiven) {
                        glyphCache.givenDigits[digit - 1]
                    } else {
                        glyphCache.userDigits[digit - 1]
                    }
                    val digitColor = when {
                        isError -> boardColors.errorNumber
                        isGiven -> boardColors.givenNumber
                        else -> boardColors.userNumber
                    }

                    drawText(
                        textLayoutResult = layout,
                        color = digitColor,
                        topLeft = Offset(
                            x = cellLeft + (cellWidth - layout.size.width) / 2f,
                            y = cellTop + (cellHeight - layout.size.height) / 2f,
                        ),
                    )
                } else {
                    val noteMask = notes.getOrElse(index) { 0 }
                    if (noteMask != 0) {
                        val eliminatedDigits = hintVisualData?.eliminationsByCell?.get(index)
                        for (candidate in 1..ClassicGeometry.GRID_SIZE) {
                            if ((noteMask and ClassicGeometry.digitBit(candidate)) == 0) continue

                            val subRow = (candidate - 1) / ClassicGeometry.BOX_SIZE
                            val subCol = (candidate - 1) % ClassicGeometry.BOX_SIZE
                            val isEliminated = eliminatedDigits?.contains(candidate) == true
                            val isHighlighted = effectiveHighlightedDigit != null &&
                                candidate == effectiveHighlightedDigit

                            val layout = if (isEliminated || isHighlighted) {
                                glyphCache.noteBoldDigits[candidate - 1]
                            } else {
                                glyphCache.noteRegularDigits[candidate - 1]
                            }
                            val noteColor = when {
                                isEliminated -> boardColors.errorNumber
                                isHighlighted -> boardColors.userNumber
                                else -> boardColors.notesText
                            }

                            val subLeft = cellLeft + noteInsetX + subCol * subCellWidth
                            val subTop = cellTop + noteInsetY + subRow * subCellHeight
                            drawText(
                                textLayoutResult = layout,
                                color = noteColor,
                                topLeft = Offset(
                                    x = subLeft + (subCellWidth - layout.size.width) / 2f,
                                    y = subTop + (subCellHeight - layout.size.height) / 2f,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardLoadingOverlay(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 3.dp,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Generating puzzle...",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BoardPausedOverlay(
    onResumeClick: () -> Unit,
    onRestartClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 240.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.PauseCircleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Game Paused",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Board is hidden while the timer is paused.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onResumeClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(text = "Resume")
            }
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onRestartClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(text = "Restart")
            }
        }
    }
}

@Immutable
private data class DigitGlyphCache(
    val givenDigits: List<TextLayoutResult>,
    val userDigits: List<TextLayoutResult>,
    val noteRegularDigits: List<TextLayoutResult>,
    val noteBoldDigits: List<TextLayoutResult>,
)

@Immutable
private data class HintVisualData(
    val targetIndex: Int,
    val relatedUnitCells: Set<Int>,
    val relatedCells: Set<Int>,
    val eliminationsByCell: Map<Int, Set<Int>>,
)

private val PreviewInitialBoard: SudokuGrid9x9 = SudokuGrid9x9.fromString(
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

private val PreviewCurrentBoard: SudokuGrid9x9 = PreviewInitialBoard
    .withValue(row = 0, col = 2, digit = 4)
    .withValue(row = 1, col = 1, digit = 7)
    .withValue(row = 0, col = 3, digit = 5) // Intentional conflict with R1C1 (5)

private val PreviewSampleNotes: List<Int> = ClassicGameUiState.EMPTY_NOTES.toMutableList().apply {
    this[ClassicGeometry.indexOf(row = 0, col = 5)] =
        ClassicGeometry.digitBit(2) or ClassicGeometry.digitBit(6) or ClassicGeometry.digitBit(8)
    this[ClassicGeometry.indexOf(row = 2, col = 0)] =
        ClassicGeometry.digitBit(1) or ClassicGeometry.digitBit(2)
    this[ClassicGeometry.indexOf(row = 4, col = 4)] =
        ClassicGeometry.digitBit(5) or ClassicGeometry.digitBit(7) or ClassicGeometry.digitBit(9)
    this[ClassicGeometry.indexOf(row = 6, col = 2)] =
        ClassicGeometry.digitBit(1) or ClassicGeometry.digitBit(5) or ClassicGeometry.digitBit(9)
}.toList()

private val PreviewPlacementHint = SmartHint(
    technique = LogicTechnique.NAKED_SINGLE,
    actionType = HintActionType.PLACE_DIGIT,
    targetCell = CellCoord(row = 4, col = 4),
    suggestedDigit = 5,
    relatedCells = listOf(CellCoord(row = 4, col = 4)),
    relatedUnits = listOf(SudokuUnit(UnitType.BOX, 4)),
    title = LogicTechnique.NAKED_SINGLE.displayName,
    explanation = "Only digit 5 can be placed at R5C5.",
)

private val PreviewEliminationHint = SmartHint(
    technique = LogicTechnique.POINTING_PAIR_TRIPLE,
    actionType = HintActionType.ELIMINATE_CANDIDATES,
    targetCell = CellCoord(row = 0, col = 5),
    eliminations = listOf(
        CandidateElimination(
            cell = CellCoord(row = 0, col = 5),
            digits = setOf(2),
        ),
    ),
    relatedCells = listOf(
        CellCoord(row = 0, col = 5),
        CellCoord(row = 2, col = 0),
    ),
    relatedUnits = listOf(SudokuUnit(UnitType.ROW, 0)),
    title = LogicTechnique.POINTING_PAIR_TRIPLE.displayName,
    explanation = "Digit 2 can be eliminated from R1C6.",
)

@Preview(name = "Board Playing Light")
@Composable
private fun ClassicSudokuBoardLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        ClassicSudokuBoard(
            initialBoard = PreviewInitialBoard,
            board = PreviewCurrentBoard,
            notes = PreviewSampleNotes,
            selectedCellIndex = ClassicGeometry.indexOf(row = 4, col = 4),
            highlightedDigit = 5,
            wrongCellIndices = setOf(ClassicGeometry.indexOf(row = 0, col = 3)),
            conflictingCellIndices = setOf(
                ClassicGeometry.indexOf(row = 0, col = 0),
                ClassicGeometry.indexOf(row = 0, col = 3),
            ),
            activeHint = PreviewPlacementHint,
            status = GameStatus.PLAYING,
            onCellTap = {},
            onResumeClick = {},
            onRestartClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Preview(name = "Board Playing AMOLED")
@Composable
private fun ClassicSudokuBoardAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        ClassicSudokuBoard(
            initialBoard = PreviewInitialBoard,
            board = PreviewCurrentBoard,
            notes = PreviewSampleNotes,
            selectedCellIndex = ClassicGeometry.indexOf(row = 0, col = 2),
            highlightedDigit = 4,
            wrongCellIndices = emptySet(),
            conflictingCellIndices = emptySet(),
            activeHint = PreviewEliminationHint,
            status = GameStatus.PLAYING,
            onCellTap = {},
            onResumeClick = {},
            onRestartClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Preview(name = "Board Paused Dark")
@Composable
private fun ClassicSudokuBoardPausedDarkPreview() {
    SudokuTheme(themeMode = ThemeMode.DARK) {
        ClassicSudokuBoard(
            initialBoard = PreviewInitialBoard,
            board = PreviewCurrentBoard,
            notes = PreviewSampleNotes,
            selectedCellIndex = null,
            highlightedDigit = null,
            wrongCellIndices = emptySet(),
            conflictingCellIndices = emptySet(),
            activeHint = null,
            status = GameStatus.PAUSED,
            onCellTap = {},
            onResumeClick = {},
            onRestartClick = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}
