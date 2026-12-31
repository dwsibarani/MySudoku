package com.mysudoku.app.feature.game.presentation.fast6x6.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6CandidateElimination
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6CellCoord
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6HintActionType
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6LogicTechnique
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHint
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Unit
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6UnitType
import com.mysudoku.app.feature.game.domain.fast6x6.SudokuGrid6x6
import com.mysudoku.app.feature.game.presentation.fast6x6.Fast6x6GameUiState

private val FastBoardCornerRadius = 12.dp
private val FastThinGridStrokeWidth = 1.dp
private val FastThickGridStrokeWidth = 2.25.dp
private val FastHintTargetStrokeWidth = 2.5.dp
private val FastHintRelatedStrokeWidth = 1.5.dp
private val FastSelectedStrokeWidth = 2.dp

@Composable
fun Fast6x6SudokuBoard(
    initialBoard: SudokuGrid6x6,
    board: SudokuGrid6x6,
    notes: List<Int>,
    selectedCellIndex: Int?,
    highlightedDigit: Int?,
    wrongCellIndices: Set<Int>,
    conflictingCellIndices: Set<Int>,
    activeHint: Fast6x6SmartHint?,
    isInteractive: Boolean,
    onCellTapped: (Int) -> Unit,
    highlightPeersEnabled: Boolean = true,
    highlightSameNumbersEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val boardShape = RoundedCornerShape(FastBoardCornerRadius)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics {
                contentDescription = "Fast 6 by 6 Sudoku board"
            },
        shape = boardShape,
        color = boardColors.boardBackground,
        border = BorderStroke(
            width = FastThickGridStrokeWidth,
            color = boardColors.thickGridLine,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(boardShape),
        ) {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val boardWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val cellSizePx = boardWidthPx / Fast6x6Geometry.GRID_SIZE
            val cellSizeKey = cellSizePx.toInt().coerceAtLeast(1)

            val glyphCache = remember(cellSizeKey, density.fontScale, textMeasurer, boardColors) {
                val mainFontSizeSp = with(density) { (cellSizePx * 0.54f).toSp() }
                val noteFontSizeSp = with(density) { (cellSizePx * 0.24f).toSp() }

                val givenStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = mainFontSizeSp,
                    textAlign = TextAlign.Center,
                )
                val userStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = mainFontSizeSp,
                    textAlign = TextAlign.Center,
                )
                val errorStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = mainFontSizeSp,
                    textAlign = TextAlign.Center,
                )
                val noteRegularStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Medium,
                    fontSize = noteFontSizeSp,
                    textAlign = TextAlign.Center,
                )
                val noteBoldStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = noteFontSizeSp,
                    textAlign = TextAlign.Center,
                )

                Fast6x6GlyphCache(
                    givenDigits = List(Fast6x6Geometry.GRID_SIZE) { index ->
                        textMeasurer.measure(text = (index + 1).toString(), style = givenStyle)
                    },
                    userDigits = List(Fast6x6Geometry.GRID_SIZE) { index ->
                        textMeasurer.measure(text = (index + 1).toString(), style = userStyle)
                    },
                    errorDigits = List(Fast6x6Geometry.GRID_SIZE) { index ->
                        textMeasurer.measure(text = (index + 1).toString(), style = errorStyle)
                    },
                    noteRegularDigits = List(Fast6x6Geometry.GRID_SIZE) { index ->
                        textMeasurer.measure(text = (index + 1).toString(), style = noteRegularStyle)
                    },
                    noteBoldDigits = List(Fast6x6Geometry.GRID_SIZE) { index ->
                        textMeasurer.measure(text = (index + 1).toString(), style = noteBoldStyle)
                    },
                )
            }

            val hintVisualData = remember(activeHint) {
                activeHint?.let { hint ->
                    val relatedUnitCells = LinkedHashSet<Int>()
                    for (unit in hint.relatedUnits) {
                        for (cell in Fast6x6Geometry.unitCells(unit)) {
                            relatedUnitCells.add(cell)
                        }
                    }
                    val relatedCells = hint.relatedCells.mapTo(LinkedHashSet()) { it.index }
                    val eliminationsByCell = HashMap<Int, Set<Int>>()
                    for (elimination in hint.eliminations) {
                        eliminationsByCell[elimination.cell.index] = elimination.digits
                    }
                    Fast6x6HintVisualData(
                        targetIndex = hint.targetCell.index,
                        relatedUnitCells = relatedUnitCells,
                        relatedCells = relatedCells,
                        eliminationsByCell = eliminationsByCell,
                    )
                }
            }

            val currentOnCellTapped by rememberUpdatedState(onCellTapped)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isInteractive) {
                        if (!isInteractive) return@pointerInput
                        detectTapGestures { offset ->
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            if (width <= 0f || height <= 0f) return@detectTapGestures
                            val col = ((offset.x / width) * Fast6x6Geometry.GRID_SIZE)
                                .toInt()
                                .coerceIn(0, Fast6x6Geometry.GRID_SIZE - 1)
                            val row = ((offset.y / height) * Fast6x6Geometry.GRID_SIZE)
                                .toInt()
                                .coerceIn(0, Fast6x6Geometry.GRID_SIZE - 1)
                            currentOnCellTapped(row * Fast6x6Geometry.GRID_SIZE + col)
                        }
                    },
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val cellWidth = canvasWidth / Fast6x6Geometry.GRID_SIZE
                val cellHeight = canvasHeight / Fast6x6Geometry.GRID_SIZE

                // 1. Base board background
                drawRect(
                    color = boardColors.boardBackground,
                    topLeft = Offset.Zero,
                    size = size,
                )

                val validSelected = selectedCellIndex?.takeIf { it in 0 until Fast6x6Geometry.CELL_COUNT }
                val selectedRow = validSelected?.let { Fast6x6Geometry.rowOf[it] }
                val selectedCol = validSelected?.let { Fast6x6Geometry.colOf[it] }
                val selectedBox = validSelected?.let { Fast6x6Geometry.boxOf[it] }
                val effectiveHighlightedDigit = if (highlightSameNumbersEnabled) {
                    highlightedDigit
                } else {
                    null
                }

                // 2. Cell background fills ordered by visual priority
                for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                    val row = Fast6x6Geometry.rowOf[index]
                    val col = Fast6x6Geometry.colOf[index]
                    val box = Fast6x6Geometry.boxOf[index]

                    val isSelected = validSelected == index
                    val isPeer = highlightPeersEnabled &&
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
                        isError -> boardColors.errorCell
                        isHintTarget -> boardColors.hintHighlight
                        isSameNumber -> boardColors.sameNumberCell
                        isHintRelated -> boardColors.hintRelatedCell
                        isPeer -> boardColors.relatedCell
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

                // 3. Grid lines: thin inner dividers, then thick 2x3 box dividers
                val thinStrokePx = FastThinGridStrokeWidth.toPx()
                val thickStrokePx = FastThickGridStrokeWidth.toPx()

                for (colLine in 1 until Fast6x6Geometry.GRID_SIZE) {
                    if (colLine % Fast6x6Geometry.BOX_COLS == 0) continue
                    val x = colLine * cellWidth
                    drawLine(
                        color = boardColors.thinGridLine,
                        start = Offset(x, 0f),
                        end = Offset(x, canvasHeight),
                        strokeWidth = thinStrokePx,
                    )
                }
                for (rowLine in 1 until Fast6x6Geometry.GRID_SIZE) {
                    if (rowLine % Fast6x6Geometry.BOX_ROWS == 0) continue
                    val y = rowLine * cellHeight
                    drawLine(
                        color = boardColors.thinGridLine,
                        start = Offset(0f, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = thinStrokePx,
                    )
                }

                // Thick vertical divider at col == 3 (2x3 boxes: 3 columns wide)
                for (colBoxLine in Fast6x6Geometry.BOX_COLS until Fast6x6Geometry.GRID_SIZE step Fast6x6Geometry.BOX_COLS) {
                    val x = colBoxLine * cellWidth
                    drawLine(
                        color = boardColors.thickGridLine,
                        start = Offset(x, 0f),
                        end = Offset(x, canvasHeight),
                        strokeWidth = thickStrokePx,
                    )
                }
                // Thick horizontal dividers at row == 2 and row == 4 (2x3 boxes: 2 rows tall)
                for (rowBoxLine in Fast6x6Geometry.BOX_ROWS until Fast6x6Geometry.GRID_SIZE step Fast6x6Geometry.BOX_ROWS) {
                    val y = rowBoxLine * cellHeight
                    drawLine(
                        color = boardColors.thickGridLine,
                        start = Offset(0f, y),
                        end = Offset(canvasWidth, y),
                        strokeWidth = thickStrokePx,
                    )
                }

                // 3b. Smart Hint outlines & selected cell focus ring
                if (hintVisualData != null) {
                    val relatedStrokePx = FastHintRelatedStrokeWidth.toPx()
                    val relatedInset = relatedStrokePx * 0.75f
                    for (relatedIndex in hintVisualData.relatedCells) {
                        if (relatedIndex == hintVisualData.targetIndex) continue
                        val rRow = Fast6x6Geometry.rowOf[relatedIndex]
                        val rCol = Fast6x6Geometry.colOf[relatedIndex]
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

                    val targetStrokePx = FastHintTargetStrokeWidth.toPx()
                    val targetInset = targetStrokePx * 0.65f
                    val tRow = Fast6x6Geometry.rowOf[hintVisualData.targetIndex]
                    val tCol = Fast6x6Geometry.colOf[hintVisualData.targetIndex]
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

                if (selectedRow != null && selectedCol != null) {
                    val focusStrokePx = FastSelectedStrokeWidth.toPx()
                    val focusInset = focusStrokePx * 0.85f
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

                // 4. Digits and 2x3 mini-grid pencil notes
                val noteInsetX = cellWidth * 0.06f
                val noteInsetY = cellHeight * 0.10f
                val subCellWidth = (cellWidth - noteInsetX * 2f) / Fast6x6Geometry.BOX_COLS
                val subCellHeight = (cellHeight - noteInsetY * 2f) / Fast6x6Geometry.BOX_ROWS

                for (index in 0 until Fast6x6Geometry.CELL_COUNT) {
                    val row = Fast6x6Geometry.rowOf[index]
                    val col = Fast6x6Geometry.colOf[index]
                    val cellLeft = col * cellWidth
                    val cellTop = row * cellHeight
                    val digit = board[index]

                    if (digit in 1..Fast6x6Geometry.GRID_SIZE) {
                        val isGiven = initialBoard[index] != 0
                        val isError = index in wrongCellIndices || index in conflictingCellIndices

                        val layout = when {
                            isError -> glyphCache.errorDigits[digit - 1]
                            isGiven -> glyphCache.givenDigits[digit - 1]
                            else -> glyphCache.userDigits[digit - 1]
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
                            for (candidate in 1..Fast6x6Geometry.GRID_SIZE) {
                                val bit = 1 shl (candidate - 1)
                                if ((noteMask and bit) == 0) continue

                                val noteRow = (candidate - 1) / Fast6x6Geometry.BOX_COLS
                                val noteCol = (candidate - 1) % Fast6x6Geometry.BOX_COLS
                                val subLeft = cellLeft + noteInsetX + noteCol * subCellWidth
                                val subTop = cellTop + noteInsetY + noteRow * subCellHeight

                                val isEliminated = eliminatedDigits != null && candidate in eliminatedDigits
                                val isHighlightedCandidate = effectiveHighlightedDigit == candidate

                                if (isEliminated) {
                                    drawRoundRect(
                                        color = boardColors.errorCell,
                                        topLeft = Offset(subLeft + 1f, subTop + 1f),
                                        size = Size(
                                            width = (subCellWidth - 2f).coerceAtLeast(0f),
                                            height = (subCellHeight - 2f).coerceAtLeast(0f),
                                        ),
                                        cornerRadius = CornerRadius(4f, 4f),
                                    )
                                }

                                val layout = if (isEliminated || isHighlightedCandidate) {
                                    glyphCache.noteBoldDigits[candidate - 1]
                                } else {
                                    glyphCache.noteRegularDigits[candidate - 1]
                                }
                                val noteColor = when {
                                    isEliminated -> boardColors.errorNumber
                                    isHighlightedCandidate -> boardColors.userNumber
                                    else -> boardColors.notesText
                                }

                                val textX = subLeft + (subCellWidth - layout.size.width) / 2f
                                val textY = subTop + (subCellHeight - layout.size.height) / 2f
                                drawText(
                                    textLayoutResult = layout,
                                    color = noteColor,
                                    topLeft = Offset(textX, textY),
                                )

                                if (isEliminated) {
                                    val midY = subTop + subCellHeight / 2f
                                    drawLine(
                                        color = boardColors.errorNumber,
                                        start = Offset(subLeft + subCellWidth * 0.18f, midY),
                                        end = Offset(subLeft + subCellWidth * 0.82f, midY),
                                        strokeWidth = thinStrokePx * 1.1f,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Immutable
private data class Fast6x6GlyphCache(
    val givenDigits: List<TextLayoutResult>,
    val userDigits: List<TextLayoutResult>,
    val errorDigits: List<TextLayoutResult>,
    val noteRegularDigits: List<TextLayoutResult>,
    val noteBoldDigits: List<TextLayoutResult>,
)

@Immutable
private data class Fast6x6HintVisualData(
    val targetIndex: Int,
    val relatedUnitCells: Set<Int>,
    val relatedCells: Set<Int>,
    val eliminationsByCell: Map<Int, Set<Int>>,
)

private val PreviewFastInitialBoard: SudokuGrid6x6 = SudokuGrid6x6.fromString(
    "103050" +
        "050103" +
        "200504" +
        "064030" +
        "302040" +
        "040302",
)

private val PreviewFastCurrentBoard: SudokuGrid6x6 = PreviewFastInitialBoard
    .withValue(row = 0, col = 1, digit = 2)
    .withValue(row = 1, col = 0, digit = 4)
    .withValue(row = 0, col = 3, digit = 3) // intentional conflict with (0,2)=3

private val PreviewFastSampleNotes: List<Int> = Fast6x6GameUiState.EMPTY_NOTES.toMutableList().apply {
    this[Fast6x6Geometry.indexOf(row = 0, col = 5)] =
        Fast6x6Geometry.digitBit(4) or Fast6x6Geometry.digitBit(6)
    this[Fast6x6Geometry.indexOf(row = 2, col = 1)] =
        Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(3) or Fast6x6Geometry.digitBit(6)
    this[Fast6x6Geometry.indexOf(row = 4, col = 3)] =
        Fast6x6Geometry.digitBit(1) or Fast6x6Geometry.digitBit(5) or Fast6x6Geometry.digitBit(6)
}.toList()

private val PreviewFastEliminationHint = Fast6x6SmartHint(
    technique = Fast6x6LogicTechnique.LOCKED_CANDIDATES,
    actionType = Fast6x6HintActionType.ELIMINATE_CANDIDATES,
    targetCell = Fast6x6CellCoord(row = 2, col = 1),
    suggestedDigit = 3,
    eliminations = listOf(
        Fast6x6CandidateElimination(
            cell = Fast6x6CellCoord(row = 2, col = 1),
            digits = setOf(3),
        ),
    ),
    relatedCells = listOf(
        Fast6x6CellCoord(row = 0, col = 5),
        Fast6x6CellCoord(row = 2, col = 1),
    ),
    relatedUnits = listOf(Fast6x6Unit(Fast6x6UnitType.BOX, 2)),
    title = Fast6x6LogicTechnique.LOCKED_CANDIDATES.displayName,
    explanation = "Digit 3 can be eliminated from R3C2.",
)

@Preview(name = "Fast 6x6 Board Light")
@Composable
private fun Fast6x6SudokuBoardLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Fast6x6SudokuBoard(
            initialBoard = PreviewFastInitialBoard,
            board = PreviewFastCurrentBoard,
            notes = PreviewFastSampleNotes,
            selectedCellIndex = Fast6x6Geometry.indexOf(row = 0, col = 1),
            highlightedDigit = 2,
            wrongCellIndices = setOf(Fast6x6Geometry.indexOf(row = 0, col = 3)),
            conflictingCellIndices = setOf(
                Fast6x6Geometry.indexOf(row = 0, col = 2),
                Fast6x6Geometry.indexOf(row = 0, col = 3),
            ),
            activeHint = null,
            isInteractive = true,
            onCellTapped = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Preview(name = "Fast 6x6 Board AMOLED Hint")
@Composable
private fun Fast6x6SudokuBoardAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Fast6x6SudokuBoard(
            initialBoard = PreviewFastInitialBoard,
            board = PreviewFastCurrentBoard,
            notes = PreviewFastSampleNotes,
            selectedCellIndex = Fast6x6Geometry.indexOf(row = 2, col = 1),
            highlightedDigit = 6,
            wrongCellIndices = emptySet(),
            conflictingCellIndices = emptySet(),
            activeHint = PreviewFastEliminationHint,
            isInteractive = true,
            onCellTapped = {},
            modifier = Modifier.padding(12.dp),
        )
    }
}
