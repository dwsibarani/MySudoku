package com.mysudoku.app.feature.game.presentation.hexadoku.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuCandidateElimination
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuCellCoord
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuHintActionType
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuLogicTechnique
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHint
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUnit
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuUnitType
import com.mysudoku.app.feature.game.domain.hexadoku.SudokuGrid16x16
import com.mysudoku.app.feature.game.presentation.hexadoku.HexadokuGameUiState
import kotlin.math.sqrt

private val HexBoardCornerRadius = 12.dp
private val HexThinGridStrokeWidth = 0.75.dp
private val HexThickGridStrokeWidth = 2.dp
private val HexHintTargetStrokeWidth = 2.dp
private val HexHintRelatedStrokeWidth = 1.25.dp
private val HexSelectedStrokeWidth = 1.75.dp

@Stable
class HexadokuBoardViewportState {
    var scale: Float by mutableFloatStateOf(MIN_SCALE)
        private set

    var offset: Offset by mutableStateOf(Offset.Zero)
        private set

    val isZoomed: Boolean
        get() = scale > 1.02f

    fun clampOffset(
        rawOffset: Offset,
        targetScale: Float,
        boardSizePx: Float,
    ): Offset {
        if (boardSizePx <= 0f || targetScale <= MIN_SCALE) {
            return Offset.Zero
        }
        val minOffset = boardSizePx * (1f - targetScale)
        return Offset(
            x = rawOffset.x.coerceIn(minOffset, 0f),
            y = rawOffset.y.coerceIn(minOffset, 0f),
        )
    }

    fun applyTransform(
        centroid: Offset,
        pan: Offset,
        zoom: Float,
        boardSizePx: Float,
    ) {
        if (boardSizePx <= 0f) return
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        if (newScale <= 1.01f) {
            reset()
            return
        }
        val scaleRatio = newScale / scale
        val rawOffset = Offset(
            x = centroid.x + pan.x - (centroid.x - offset.x) * scaleRatio,
            y = centroid.y + pan.y - (centroid.y - offset.y) * scaleRatio,
        )
        scale = newScale
        offset = clampOffset(rawOffset, newScale, boardSizePx)
    }

    fun toggleQuickZoom(
        boardSizePx: Float,
        focusCellIndex: Int? = null,
    ) {
        if (isZoomed) {
            reset()
            return
        }
        if (boardSizePx <= 0f) return

        val targetScale = QUICK_ZOOM_SCALE
        val focusX: Float
        val focusY: Float
        if (focusCellIndex != null && focusCellIndex in 0 until HexadokuGeometry.CELL_COUNT) {
            val cellSize = boardSizePx / HexadokuGeometry.GRID_SIZE
            focusX = (HexadokuGeometry.colOf[focusCellIndex] + 0.5f) * cellSize
            focusY = (HexadokuGeometry.rowOf[focusCellIndex] + 0.5f) * cellSize
        } else {
            focusX = boardSizePx / 2f
            focusY = boardSizePx / 2f
        }

        val rawOffset = Offset(
            x = boardSizePx / 2f - focusX * targetScale,
            y = boardSizePx / 2f - focusY * targetScale,
        )
        scale = targetScale
        offset = clampOffset(rawOffset, targetScale, boardSizePx)
    }

    fun zoomAroundPoint(
        point: Offset,
        boardSizePx: Float,
    ) {
        if (isZoomed) {
            reset()
            return
        }
        if (boardSizePx <= 0f) return

        val targetScale = QUICK_ZOOM_SCALE
        val boardX = (point.x - offset.x) / scale
        val boardY = (point.y - offset.y) / scale
        val rawOffset = Offset(
            x = point.x - boardX * targetScale,
            y = point.y - boardY * targetScale,
        )
        scale = targetScale
        offset = clampOffset(rawOffset, targetScale, boardSizePx)
    }

    fun reset() {
        scale = MIN_SCALE
        offset = Offset.Zero
    }

    companion object {
        const val MIN_SCALE: Float = 1f
        const val MAX_SCALE: Float = 2.5f
        const val QUICK_ZOOM_SCALE: Float = 2f
        const val NOTES_GLYPH_LOD_THRESHOLD: Float = 1.55f
    }
}

@Composable
fun rememberHexadokuBoardViewportState(): HexadokuBoardViewportState =
    remember { HexadokuBoardViewportState() }

@Composable
fun HexadokuSudokuBoard(
    initialBoard: SudokuGrid16x16,
    board: SudokuGrid16x16,
    notes: List<Int>,
    selectedCellIndex: Int?,
    highlightedValue: Int?,
    wrongCellIndices: Set<Int>,
    conflictingCellIndices: Set<Int>,
    activeHint: HexadokuSmartHint?,
    isInteractive: Boolean,
    onCellTapped: (Int) -> Unit,
    viewportState: HexadokuBoardViewportState = rememberHexadokuBoardViewportState(),
    highlightPeersEnabled: Boolean = true,
    highlightSameNumbersEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val boardShape = RoundedCornerShape(HexBoardCornerRadius)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics {
                contentDescription = "16 by 16 Hexadoku board"
            },
        shape = boardShape,
        color = boardColors.boardBackground,
        border = BorderStroke(
            width = HexThickGridStrokeWidth,
            color = boardColors.thickGridLine,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clip(boardShape)
                .clipToBounds(),
        ) {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val boardWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val cellSizePx = boardWidthPx / HexadokuGeometry.GRID_SIZE
            val cellSizeKey = cellSizePx.toInt().coerceAtLeast(1)

            // Pre-measure & cache all 16 symbols once per board size / theme change (0 re-measure during pinch/pan).
            val glyphCache = remember(cellSizeKey, density.fontScale, textMeasurer, boardColors) {
                val mainFontSizeSp = with(density) { (cellSizePx * 0.62f).toSp() }
                val noteFontSizeSp = with(density) { (cellSizePx * 0.23f).toSp() }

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
                val noteEliminatedStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = noteFontSizeSp,
                    textAlign = TextAlign.Center,
                )

                val labels = HexadokuGeometry.ALL_SYMBOL_LABELS
                HexadokuGlyphCache(
                    givenSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = givenStyle)
                    },
                    userSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = userStyle)
                    },
                    errorSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = errorStyle)
                    },
                    noteRegularSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = noteRegularStyle)
                    },
                    noteBoldSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = noteBoldStyle)
                    },
                    noteEliminatedSymbols = List(HexadokuGeometry.GRID_SIZE) { i ->
                        textMeasurer.measure(text = labels[i], style = noteEliminatedStyle)
                    },
                )
            }

            val hintVisualData = remember(activeHint) {
                activeHint?.let { hint ->
                    val relatedUnitCells = LinkedHashSet<Int>()
                    for (unit in hint.relatedUnits) {
                        for (cell in HexadokuGeometry.unitCells(unit)) {
                            relatedUnitCells.add(cell)
                        }
                    }
                    val relatedCells = hint.relatedCells.mapTo(LinkedHashSet()) { it.index }
                    val eliminationsByCell = HashMap<Int, Set<Int>>()
                    for (elimination in hint.eliminations) {
                        eliminationsByCell[elimination.cell.index] = elimination.values
                    }
                    HexadokuHintVisualData(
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
                    .pointerInput(isInteractive, viewportState, boardWidthPx) {
                        if (!isInteractive) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            val touchSlop = viewConfiguration.touchSlop
                            var accumulatedPan = Offset.Zero
                            var pastSlop = false

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (zoom != 1f || pan != Offset.Zero) {
                                        viewportState.applyTransform(
                                            centroid = centroid,
                                            pan = pan,
                                            zoom = zoom,
                                            boardSizePx = boardWidthPx,
                                        )
                                    }
                                    event.changes.forEach { change ->
                                        if (change.pressed) change.consume()
                                    }
                                    pastSlop = true
                                } else if (pressedCount == 1 && viewportState.isZoomed) {
                                    val pan = event.calculatePan()
                                    if (!pastSlop) {
                                        accumulatedPan += pan
                                        if (accumulatedPan.getDistance() > touchSlop) {
                                            pastSlop = true
                                            viewportState.applyTransform(
                                                centroid = Offset.Zero,
                                                pan = accumulatedPan,
                                                zoom = 1f,
                                                boardSizePx = boardWidthPx,
                                            )
                                            event.changes.forEach { change ->
                                                if (change.pressed) change.consume()
                                            }
                                        }
                                    } else if (pan != Offset.Zero) {
                                        viewportState.applyTransform(
                                            centroid = Offset.Zero,
                                            pan = pan,
                                            zoom = 1f,
                                            boardSizePx = boardWidthPx,
                                        )
                                        event.changes.forEach { change ->
                                            if (change.pressed) change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(isInteractive, viewportState, boardWidthPx) {
                        if (!isInteractive) return@pointerInput
                        detectTapGestures(
                            onTap = { tapOffset ->
                                val width = size.width.toFloat()
                                val height = size.height.toFloat()
                                if (width <= 0f || height <= 0f) return@detectTapGestures
                                val currentScale = viewportState.scale
                                val currentOffset = viewportState.offset
                                val boardX = (tapOffset.x - currentOffset.x) / currentScale
                                val boardY = (tapOffset.y - currentOffset.y) / currentScale
                                val col = ((boardX / width) * HexadokuGeometry.GRID_SIZE)
                                    .toInt()
                                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)
                                val row = ((boardY / height) * HexadokuGeometry.GRID_SIZE)
                                    .toInt()
                                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)
                                currentOnCellTapped(row * HexadokuGeometry.GRID_SIZE + col)
                            },
                            onDoubleTap = { tapOffset ->
                                viewportState.zoomAroundPoint(
                                    point = tapOffset,
                                    boardSizePx = boardWidthPx,
                                )
                            },
                        )
                    },
            ) {
                val canvasWidth = size.width
                val canvasHeight = size.height
                val cellWidth = canvasWidth / HexadokuGeometry.GRID_SIZE
                val cellHeight = canvasHeight / HexadokuGeometry.GRID_SIZE

                val currentScale = viewportState.scale
                val currentOffset = viewportState.offset

                val firstVisibleCol = ((-currentOffset.x) / (cellWidth * currentScale))
                    .toInt()
                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)
                val lastVisibleCol = (((canvasWidth - currentOffset.x) / (cellWidth * currentScale)).toInt())
                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)
                val firstVisibleRow = ((-currentOffset.y) / (cellHeight * currentScale))
                    .toInt()
                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)
                val lastVisibleRow = (((canvasHeight - currentOffset.y) / (cellHeight * currentScale)).toInt())
                    .coerceIn(0, HexadokuGeometry.GRID_SIZE - 1)

                val validSelected = selectedCellIndex?.takeIf { it in 0 until HexadokuGeometry.CELL_COUNT }
                val selectedRow = validSelected?.let { HexadokuGeometry.rowOf[it] }
                val selectedCol = validSelected?.let { HexadokuGeometry.colOf[it] }
                val selectedBox = validSelected?.let { HexadokuGeometry.boxOf[it] }
                val effectiveHighlightedValue = if (highlightSameNumbersEnabled) {
                    highlightedValue
                } else {
                    null
                }

                val strokeScaleFactor = 1f / sqrt(currentScale.coerceAtLeast(1f))
                val thinStrokePx = HexThinGridStrokeWidth.toPx() * strokeScaleFactor
                val thickStrokePx = HexThickGridStrokeWidth.toPx() * strokeScaleFactor
                val useGlyphNotes = currentScale >= HexadokuBoardViewportState.NOTES_GLYPH_LOD_THRESHOLD

                withTransform({
                    translate(left = currentOffset.x, top = currentOffset.y)
                    scale(scaleX = currentScale, scaleY = currentScale, pivot = Offset.Zero)
                }) {
                    // 1. Base background
                    drawRect(
                        color = boardColors.boardBackground,
                        topLeft = Offset.Zero,
                        size = size,
                    )

                    // 2. Viewport-culled cell background highlights
                    for (row in firstVisibleRow..lastVisibleRow) {
                        val rowOffset = row * HexadokuGeometry.GRID_SIZE
                        val cellTop = row * cellHeight
                        for (col in firstVisibleCol..lastVisibleCol) {
                            val index = rowOffset + col
                            val box = HexadokuGeometry.boxOf[index]

                            val isSelected = validSelected == index
                            val isPeer = highlightPeersEnabled &&
                                selectedRow != null &&
                                !isSelected &&
                                (row == selectedRow || col == selectedCol || box == selectedBox)
                            val isHintTarget = hintVisualData != null && hintVisualData.targetIndex == index
                            val isHintRelated = hintVisualData != null &&
                                !isHintTarget &&
                                (index in hintVisualData.relatedCells || index in hintVisualData.relatedUnitCells)
                            val isSameNumber = effectiveHighlightedValue != null &&
                                board[index] == effectiveHighlightedValue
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
                                    topLeft = Offset(col * cellWidth, cellTop),
                                    size = Size(cellWidth, cellHeight),
                                )
                            }
                        }
                    }

                    // 3. Grid lines (thin inner lines, then thick 4x4 box dividers)
                    val visLeft = firstVisibleCol * cellWidth
                    val visRight = (lastVisibleCol + 1) * cellWidth
                    val visTop = firstVisibleRow * cellHeight
                    val visBottom = (lastVisibleRow + 1) * cellHeight

                    for (colLine in (firstVisibleCol + 1)..lastVisibleCol) {
                        if (colLine % HexadokuGeometry.BOX_SIZE == 0) continue
                        val x = colLine * cellWidth
                        drawLine(
                            color = boardColors.thinGridLine,
                            start = Offset(x, visTop),
                            end = Offset(x, visBottom),
                            strokeWidth = thinStrokePx,
                        )
                    }
                    for (rowLine in (firstVisibleRow + 1)..lastVisibleRow) {
                        if (rowLine % HexadokuGeometry.BOX_SIZE == 0) continue
                        val y = rowLine * cellHeight
                        drawLine(
                            color = boardColors.thinGridLine,
                            start = Offset(visLeft, y),
                            end = Offset(visRight, y),
                            strokeWidth = thinStrokePx,
                        )
                    }

                    for (boxLine in 0..HexadokuGeometry.GRID_SIZE step HexadokuGeometry.BOX_SIZE) {
                        val x = boxLine * cellWidth
                        drawLine(
                            color = boardColors.thickGridLine,
                            start = Offset(x, 0f),
                            end = Offset(x, canvasHeight),
                            strokeWidth = thickStrokePx,
                        )
                        val y = boxLine * cellHeight
                        drawLine(
                            color = boardColors.thickGridLine,
                            start = Offset(0f, y),
                            end = Offset(canvasWidth, y),
                            strokeWidth = thickStrokePx,
                        )
                    }

                    // 3b. Hint accents & selected cell outline
                    if (hintVisualData != null) {
                        val relatedStrokePx = HexHintRelatedStrokeWidth.toPx() * strokeScaleFactor
                        val relatedInset = relatedStrokePx * 0.7f
                        for (relatedIndex in hintVisualData.relatedCells) {
                            if (relatedIndex == hintVisualData.targetIndex) continue
                            val rRow = HexadokuGeometry.rowOf[relatedIndex]
                            val rCol = HexadokuGeometry.colOf[relatedIndex]
                            if (rRow !in firstVisibleRow..lastVisibleRow || rCol !in firstVisibleCol..lastVisibleCol) {
                                continue
                            }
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

                        val tRow = HexadokuGeometry.rowOf[hintVisualData.targetIndex]
                        val tCol = HexadokuGeometry.colOf[hintVisualData.targetIndex]
                        if (tRow in firstVisibleRow..lastVisibleRow && tCol in firstVisibleCol..lastVisibleCol) {
                            val targetStrokePx = HexHintTargetStrokeWidth.toPx() * strokeScaleFactor
                            val targetInset = targetStrokePx * 0.65f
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
                    }

                    if (selectedRow != null && selectedCol != null &&
                        selectedRow in firstVisibleRow..lastVisibleRow &&
                        selectedCol in firstVisibleCol..lastVisibleCol
                    ) {
                        val focusStrokePx = HexSelectedStrokeWidth.toPx() * strokeScaleFactor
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

                    // 4. Viewport-culled cell symbols & LOD 4x4 Pencil Notes
                    val noteInsetX = cellWidth * 0.06f
                    val noteInsetY = cellHeight * 0.06f
                    val subCellWidth = (cellWidth - noteInsetX * 2f) / HexadokuGeometry.BOX_SIZE
                    val subCellHeight = (cellHeight - noteInsetY * 2f) / HexadokuGeometry.BOX_SIZE
                    val baseDotRadius = (minOf(subCellWidth, subCellHeight) * 0.28f).coerceAtLeast(1f)
                    val accentDotRadius = (minOf(subCellWidth, subCellHeight) * 0.36f).coerceAtLeast(1.3f)

                    for (row in firstVisibleRow..lastVisibleRow) {
                        val rowOffset = row * HexadokuGeometry.GRID_SIZE
                        val cellTop = row * cellHeight
                        for (col in firstVisibleCol..lastVisibleCol) {
                            val index = rowOffset + col
                            val cellLeft = col * cellWidth
                            val value = board[index]

                            if (value in 1..HexadokuGeometry.GRID_SIZE) {
                                val isGiven = initialBoard[index] != 0
                                val isError = index in wrongCellIndices || index in conflictingCellIndices

                                val layout = when {
                                    isError -> glyphCache.errorSymbols[value - 1]
                                    isGiven -> glyphCache.givenSymbols[value - 1]
                                    else -> glyphCache.userSymbols[value - 1]
                                }
                                val symbolColor = when {
                                    isError -> boardColors.errorNumber
                                    isGiven -> boardColors.givenNumber
                                    else -> boardColors.userNumber
                                }

                                drawText(
                                    textLayoutResult = layout,
                                    color = symbolColor,
                                    topLeft = Offset(
                                        x = cellLeft + (cellWidth - layout.size.width) / 2f,
                                        y = cellTop + (cellHeight - layout.size.height) / 2f,
                                    ),
                                )
                            } else {
                                val noteMask = notes.getOrElse(index) { 0 } and HexadokuGeometry.ALL_SYMBOLS_MASK
                                if (noteMask != 0) {
                                    val eliminatedValues = hintVisualData?.eliminationsByCell?.get(index)
                                    var remainingBits = noteMask
                                    while (remainingBits != 0) {
                                        val bit = remainingBits and -remainingBits
                                        val candidate = bit.countTrailingZeroBits() + 1
                                        remainingBits = remainingBits xor bit

                                        val nr = (candidate - 1) / HexadokuGeometry.BOX_SIZE
                                        val nc = (candidate - 1) % HexadokuGeometry.BOX_SIZE
                                        val subLeft = cellLeft + noteInsetX + nc * subCellWidth
                                        val subTop = cellTop + noteInsetY + nr * subCellHeight

                                        val isEliminated = eliminatedValues != null && candidate in eliminatedValues
                                        val isHighlightedCandidate = effectiveHighlightedValue == candidate

                                        if (!useGlyphNotes) {
                                            val dotColor = when {
                                                isEliminated -> boardColors.errorNumber
                                                isHighlightedCandidate -> boardColors.userNumber
                                                else -> boardColors.notesText
                                            }
                                            val radius = if (isEliminated || isHighlightedCandidate) {
                                                accentDotRadius
                                            } else {
                                                baseDotRadius
                                            }
                                            drawCircle(
                                                color = dotColor,
                                                radius = radius,
                                                center = Offset(
                                                    x = subLeft + subCellWidth / 2f,
                                                    y = subTop + subCellHeight / 2f,
                                                ),
                                            )
                                        } else {
                                            val layout = when {
                                                isEliminated -> glyphCache.noteEliminatedSymbols[candidate - 1]
                                                isHighlightedCandidate -> glyphCache.noteBoldSymbols[candidate - 1]
                                                else -> glyphCache.noteRegularSymbols[candidate - 1]
                                            }
                                            val noteColor = when {
                                                isEliminated -> boardColors.errorNumber
                                                isHighlightedCandidate -> boardColors.userNumber
                                                else -> boardColors.notesText
                                            }
                                            drawText(
                                                textLayoutResult = layout,
                                                color = noteColor,
                                                topLeft = Offset(
                                                    x = subLeft + (subCellWidth - layout.size.width) / 2f,
                                                    y = subTop + (subCellHeight - layout.size.height) / 2f,
                                                ),
                                            )
                                            if (isEliminated) {
                                                val midY = subTop + subCellHeight / 2f
                                                drawLine(
                                                    color = boardColors.errorNumber,
                                                    start = Offset(subLeft + subCellWidth * 0.14f, midY),
                                                    end = Offset(subLeft + subCellWidth * 0.86f, midY),
                                                    strokeWidth = thinStrokePx * 1.15f,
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
        }
    }
}

@Immutable
private data class HexadokuGlyphCache(
    val givenSymbols: List<TextLayoutResult>,
    val userSymbols: List<TextLayoutResult>,
    val errorSymbols: List<TextLayoutResult>,
    val noteRegularSymbols: List<TextLayoutResult>,
    val noteBoldSymbols: List<TextLayoutResult>,
    val noteEliminatedSymbols: List<TextLayoutResult>,
)

@Immutable
private data class HexadokuHintVisualData(
    val targetIndex: Int,
    val relatedUnitCells: Set<Int>,
    val relatedCells: Set<Int>,
    val eliminationsByCell: Map<Int, Set<Int>>,
)

private fun buildPreviewHexadokuInitial(): SudokuGrid16x16 {
    val cells = IntArray(HexadokuGeometry.CELL_COUNT) { index ->
        val r = index / 16
        val c = index % 16
        if ((r + c) % 2 == 0) ((r % 4) * 4 + (r / 4) + c) % 16 + 1 else 0
    }
    return SudokuGrid16x16.fromIntArray(cells)
}

private val PreviewHexInitialBoard: SudokuGrid16x16 = buildPreviewHexadokuInitial()

private val PreviewHexCurrentBoard: SudokuGrid16x16 = PreviewHexInitialBoard
    .withValue(row = 0, col = 1, value = 2)
    .withValue(row = 0, col = 9, value = 10) // 'A'
    .withValue(row = 0, col = 15, value = 16) // 'G'

private val PreviewHexNotes: List<Int> = HexadokuGameUiState.EMPTY_NOTES.toMutableList().apply {
    this[HexadokuGeometry.indexOf(row = 1, col = 2)] =
        HexadokuGeometry.symbolBit(1) or
            HexadokuGeometry.symbolBit(4) or
            HexadokuGeometry.symbolBit(10) or
            HexadokuGeometry.symbolBit(16)
    this[HexadokuGeometry.indexOf(row = 2, col = 5)] =
        HexadokuGeometry.symbolBit(3) or HexadokuGeometry.symbolBit(11) or HexadokuGeometry.symbolBit(15)
}.toList()

private val PreviewHexHint = HexadokuSmartHint(
    technique = HexadokuLogicTechnique.LOCKED_CANDIDATES,
    actionType = HexadokuHintActionType.ELIMINATE_CANDIDATES,
    targetCell = HexadokuCellCoord(row = 1, col = 2),
    suggestedValue = 16,
    eliminations = listOf(
        HexadokuCandidateElimination(
            cell = HexadokuCellCoord(row = 1, col = 2),
            values = setOf(16),
        ),
    ),
    relatedCells = listOf(HexadokuCellCoord(row = 1, col = 2)),
    relatedUnits = listOf(HexadokuUnit(HexadokuUnitType.BOX, 0)),
    title = HexadokuLogicTechnique.LOCKED_CANDIDATES.displayName,
    explanation = "Symbol G can be eliminated from R2C3.",
)

@Preview(name = "Hexadoku Board Light")
@Composable
private fun HexadokuSudokuBoardLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        HexadokuSudokuBoard(
            initialBoard = PreviewHexInitialBoard,
            board = PreviewHexCurrentBoard,
            notes = PreviewHexNotes,
            selectedCellIndex = HexadokuGeometry.indexOf(row = 0, col = 9),
            highlightedValue = 10,
            wrongCellIndices = emptySet(),
            conflictingCellIndices = emptySet(),
            activeHint = null,
            isInteractive = true,
            onCellTapped = {},
            modifier = Modifier.padding(8.dp),
        )
    }
}

@Preview(name = "Hexadoku Board AMOLED Hint")
@Composable
private fun HexadokuSudokuBoardAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        HexadokuSudokuBoard(
            initialBoard = PreviewHexInitialBoard,
            board = PreviewHexCurrentBoard,
            notes = PreviewHexNotes,
            selectedCellIndex = HexadokuGeometry.indexOf(row = 1, col = 2),
            highlightedValue = 16,
            wrongCellIndices = emptySet(),
            conflictingCellIndices = emptySet(),
            activeHint = PreviewHexHint,
            isInteractive = true,
            onCellTapped = {},
            modifier = Modifier.padding(8.dp),
        )
    }
}
