package com.mysudoku.app.feature.game.presentation.classic

import androidx.compose.runtime.Immutable
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.feature.game.domain.classic.ClassicGeometry
import com.mysudoku.app.feature.game.domain.classic.SmartHint
import com.mysudoku.app.feature.game.domain.classic.SudokuGrid9x9

typealias InputMode = com.mysudoku.app.core.model.InputMode

enum class GameStatus {
    LOADING,
    PLAYING,
    PAUSED,
    GAME_OVER,
    VICTORY,
}

@Immutable
data class ClassicUndoSnapshot(
    val board: SudokuGrid9x9,
    val notes: List<Int>,
) {
    init {
        require(notes.size == ClassicGeometry.CELL_COUNT) {
            "Notes snapshot must contain exactly ${ClassicGeometry.CELL_COUNT} masks, was ${notes.size}"
        }
    }
}

@Immutable
data class ClassicGameUiState(
    val difficulty: Difficulty = Difficulty.MEDIUM,
    val status: GameStatus = GameStatus.LOADING,
    val initialBoard: SudokuGrid9x9 = SudokuGrid9x9.EMPTY,
    val board: SudokuGrid9x9 = SudokuGrid9x9.EMPTY,
    val solution: SudokuGrid9x9 = SudokuGrid9x9.EMPTY,
    val notes: List<Int> = EMPTY_NOTES,
    val selectedCellIndex: Int? = null,
    val inputMode: InputMode = InputMode.CELL_FIRST,
    val lockedDigit: Int? = null,
    val isPencilMode: Boolean = false,
    val mistakes: Int = 0,
    val maxMistakes: Int = MAX_MISTAKES,
    val elapsedSeconds: Long = 0L,
    val canUndo: Boolean = false,
    val activeHint: SmartHint? = null,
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
    val isPlaying: Boolean
        get() = status == GameStatus.PLAYING

    val isPaused: Boolean
        get() = status == GameStatus.PAUSED

    val isGameOver: Boolean
        get() = status == GameStatus.GAME_OVER

    val isVictory: Boolean
        get() = status == GameStatus.VICTORY

    val highlightedDigit: Int?
        get() {
            if (inputMode == InputMode.NUMBER_FIRST && lockedDigit != null) {
                return lockedDigit
            }
            val selected = selectedCellIndex ?: return null
            if (selected !in 0 until ClassicGeometry.CELL_COUNT) return null
            val value = board[selected]
            return value.takeIf { it in 1..ClassicGeometry.GRID_SIZE }
        }

    fun isGivenCell(index: Int): Boolean =
        index in 0 until ClassicGeometry.CELL_COUNT && initialBoard[index] != 0

    fun formattedElapsedTime(): String {
        val safeSeconds = elapsedSeconds.coerceAtLeast(0L)
        val hours = safeSeconds / 3600L
        val minutes = (safeSeconds % 3600L) / 60L
        val seconds = safeSeconds % 60L
        val formattedMinutes = minutes.toString().padStart(2, '0')
        val formattedSeconds = seconds.toString().padStart(2, '0')
        return if (hours > 0L) {
            "$hours:$formattedMinutes:$formattedSeconds"
        } else {
            "$formattedMinutes:$formattedSeconds"
        }
    }

    companion object {
        const val MAX_MISTAKES: Int = 3

        val EMPTY_NOTES: List<Int> = List(ClassicGeometry.CELL_COUNT) { 0 }

        val FULL_REMAINING_COUNTS: List<Int> =
            List(ClassicGeometry.GRID_SIZE) { ClassicGeometry.GRID_SIZE }
    }
}
