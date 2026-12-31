package com.mysudoku.app.feature.game.presentation.fast6x6

import androidx.compose.runtime.Immutable
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6HintActionType
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHint
import com.mysudoku.app.feature.game.domain.fast6x6.SudokuGrid6x6
import com.mysudoku.app.feature.game.presentation.common.SpecialGameStatus
import com.mysudoku.app.feature.game.presentation.common.SpecialHintDisplay

@Immutable
data class Fast6x6GameUiState(
    val status: SpecialGameStatus = SpecialGameStatus.LOADING,
    val initialBoard: SudokuGrid6x6 = SudokuGrid6x6.EMPTY,
    val board: SudokuGrid6x6 = SudokuGrid6x6.EMPTY,
    val solution: SudokuGrid6x6 = SudokuGrid6x6.EMPTY,
    val notes: List<Int> = EMPTY_NOTES,
    val selectedCellIndex: Int? = null,
    val inputMode: InputMode = InputMode.CELL_FIRST,
    val lockedDigit: Int? = null,
    val isPencilMode: Boolean = false,
    val mistakes: Int = 0,
    val maxMistakes: Int = MAX_MISTAKES,
    val canUndo: Boolean = false,
    val activeHint: Fast6x6SmartHint? = null,
    val isComputingHint: Boolean = false,
    val bannerMessage: String? = null,
    val wrongCellIndices: Set<Int> = emptySet(),
    val conflictingCellIndices: Set<Int> = emptySet(),
    val remainingDigitCounts: List<Int> = FULL_REMAINING_COUNTS,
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

    val highlightedDigit: Int?
        get() {
            if (inputMode == InputMode.NUMBER_FIRST && lockedDigit != null) {
                return lockedDigit
            }
            val selected = selectedCellIndex ?: return null
            if (selected !in 0 until Fast6x6Geometry.CELL_COUNT) return null
            val value = board[selected]
            return value.takeIf { it in 1..Fast6x6Geometry.GRID_SIZE }
        }

    val activeHintDisplay: SpecialHintDisplay?
        get() {
            val hint = activeHint ?: return null
            val applyLabel = when (hint.actionType) {
                Fast6x6HintActionType.PLACE_DIGIT -> "Apply"
                Fast6x6HintActionType.ELIMINATE_CANDIDATES -> "Eliminate"
            }
            return SpecialHintDisplay(
                title = hint.title,
                explanation = hint.explanation,
                applyButtonLabel = applyLabel,
            )
        }

    fun isGivenCell(index: Int): Boolean =
        index in 0 until Fast6x6Geometry.CELL_COUNT && initialBoard[index] != 0

    companion object {
        const val MAX_MISTAKES: Int = 3

        val EMPTY_NOTES: List<Int> = List(Fast6x6Geometry.CELL_COUNT) { 0 }

        val FULL_REMAINING_COUNTS: List<Int> =
            List(Fast6x6Geometry.GRID_SIZE) { Fast6x6Geometry.GRID_SIZE }
    }
}
