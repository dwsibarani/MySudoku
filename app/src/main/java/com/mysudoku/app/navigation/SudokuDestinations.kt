package com.mysudoku.app.navigation

import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode

object SudokuDestinations {
    const val HOME = "home"
    const val STATISTICS = "statistics"
    const val SETTINGS = "settings"

    const val ARG_MODE = "mode"
    const val ARG_DIFFICULTY = "difficulty"
    const val ARG_CONTINUE_SESSION = "continueSession"

    const val GAME_ROUTE =
        "game/{$ARG_MODE}?$ARG_DIFFICULTY={$ARG_DIFFICULTY}&$ARG_CONTINUE_SESSION={$ARG_CONTINUE_SESSION}"

    fun gameRoute(
        mode: GameMode,
        difficulty: Difficulty?,
        isContinuingSession: Boolean,
    ): String = if (difficulty != null) {
        "game/${mode.name}?$ARG_DIFFICULTY=${difficulty.name}&$ARG_CONTINUE_SESSION=$isContinuingSession"
    } else {
        "game/${mode.name}?$ARG_CONTINUE_SESSION=$isContinuingSession"
    }
}
