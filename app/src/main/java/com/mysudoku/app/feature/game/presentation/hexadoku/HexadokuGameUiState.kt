package com.mysudoku.app.feature.game.presentation.hexadoku

import androidx.compose.runtime.Immutable
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuCellCoord
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuHintActionType
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHint
import com.mysudoku.app.feature.game.domain.hexadoku.SudokuGrid16x16
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
import com.mysudoku.app.feature.game.presentation.common.SpecialHintDisplay

@Immutable
data class HexadokuGameUiState(
    val status: SpecialGameStatus = SpecialGameStatus.LOADING,
    val initialBoard: SudokuGrid16x16 = SudokuGrid16x16.EMPTY,
    val board: SudokuGrid16x16 = SudokuGrid16x16.EMPTY,
    val solution: SudokuGrid16x16 = SudokuGrid16x16.EMPTY,
    val notes: List<Int> = EMPTY_NOTES,
    val selectedCellIndex: Int? = null,
    val inputMode: InputMode = InputMode.CELL_FIRST,
    val lockedValue: Int? = null,
    val isPencilMode: Boolean = false,
    val mistakes: Int = 0,
    val maxMistakes: Int = MAX_MISTAKES,
    val canUndo: Boolean = false,
    val activeHint: HexadokuSmartHint? = null,
    val isComputingHint: Boolean = false,
    val bannerMessage: String? = null,
    val wrongCellIndices: Set<Int> = emptySet(),
    val conflictingCellIndices: Set<Int> = emptySet(),
    val remainingSymbolCounts: List<Int> = FULL_REMAINING_COUNTS,
    val progressPercent: Int = 0,
    val highlightPeersEnabled: Boolean = true,
    val highlightSameNumbersEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
) {
    val isInteractive: Boolean
        get() = status == SpecialGameStatus.PLAYING

    val isPaused: Boolean
        get() = status == SpecialGameStatus.PAUSED

    val isGameOver: Boolean
        get() = status == SpecialGameStatus.GAME_OVER

    val isVictory: Boolean
        get() = status == SpecialGameStatus.VICTORY

    val highlightedValue: Int?
        get() {
            if (inputMode == InputMode.NUMBER_FIRST && lockedValue != null) {
                return lockedValue
            }
            val selected = selectedCellIndex ?: return null
            if (selected !in 0 until HexadokuGeometry.CELL_COUNT) return null
            val value = board[selected]
            return value.takeIf { it in 1..HexadokuGeometry.GRID_SIZE }
        }

    val selectedCellCoord: HexadokuCellCoord?
        get() = selectedCellIndex
            ?.takeIf { it in 0 until HexadokuGeometry.CELL_COUNT }
            ?.let(HexadokuCellCoord::fromIndex)

    val selectedCellNotesMask: Int
        get() {
            val selected = selectedCellIndex ?: return 0
            if (selected !in 0 until HexadokuGeometry.CELL_COUNT) return 0
            if (board[selected] != 0) return 0
            return notes.getOrElse(selected) { 0 } and HexadokuGeometry.ALL_SYMBOLS_MASK
        }

    val activeHintDisplay: SpecialHintDisplay?
        get() {
            val hint = activeHint ?: return null
            val applyLabel = when (hint.actionType) {
                HexadokuHintActionType.PLACE_SYMBOL -> "Apply"
                HexadokuHintActionType.ELIMINATE_CANDIDATES -> "Eliminate"
            }
            return SpecialHintDisplay(
                title = hint.title,
                explanation = hint.explanation,
                applyButtonLabel = applyLabel,
            )
        }

    fun isGivenCell(index: Int): Boolean =
        index in 0 until HexadokuGeometry.CELL_COUNT && initialBoard[index] != 0

    companion object {
        const val MAX_MISTAKES: Int = 3

        val EMPTY_NOTES: List<Int> = List(HexadokuGeometry.CELL_COUNT) { 0 }

        val FULL_REMAINING_COUNTS: List<Int> =
            List(HexadokuGeometry.GRID_SIZE) { HexadokuGeometry.GRID_SIZE }
    }
}
