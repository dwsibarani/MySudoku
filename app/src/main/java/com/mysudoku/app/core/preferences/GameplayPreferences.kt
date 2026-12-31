package com.mysudoku.app.core.preferences

import androidx.compose.runtime.Immutable
import com.mysudoku.app.core.model.InputMode
import kotlinx.coroutines.flow.Flow

@Immutable
data class GameplayPreferences(
    val hapticFeedbackEnabled: Boolean = true,
    val autoCleanNotesEnabled: Boolean = true,
    val highlightPeersEnabled: Boolean = true,
    val highlightSameNumbersEnabled: Boolean = true,
    val defaultInputMode: InputMode = InputMode.CELL_FIRST,
)

interface GameplayPreferencesStore {
    val gameplayPreferences: Flow<GameplayPreferences>
    suspend fun setHapticFeedbackEnabled(enabled: Boolean)
    suspend fun setAutoCleanNotesEnabled(enabled: Boolean)
    suspend fun setHighlightPeersEnabled(enabled: Boolean)
    suspend fun setHighlightSameNumbersEnabled(enabled: Boolean)
    suspend fun setDefaultInputMode(mode: InputMode)
}
