package com.mysudoku.app.feature.home

import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode

data class ActiveSessionSummary(
    val mode: GameMode,
    val difficulty: Difficulty?,
    val elapsedSeconds: Long,
    val mistakes: Int,
) {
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
}

data class HomeUiState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val activeSession: ActiveSessionSummary? = null,
) {
    val hasActiveSession: Boolean
        get() = activeSession != null
}
