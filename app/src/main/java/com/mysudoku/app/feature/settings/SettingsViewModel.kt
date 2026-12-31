package com.mysudoku.app.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.core.preferences.ThemePreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val gameplayPreferences: GameplayPreferences = GameplayPreferences(),
)

class SettingsViewModel(
    private val themePreferences: ThemePreferences,
    private val gameplayPreferencesStore: GameplayPreferencesStore,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        themePreferences.themeMode,
        gameplayPreferencesStore.gameplayPreferences,
    ) { theme, gameplay ->
        SettingsUiState(
            themeMode = theme,
            gameplayPreferences = gameplay,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            gameplayPreferencesStore.setHapticFeedbackEnabled(enabled)
        }
    }

    fun setAutoCleanNotesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            gameplayPreferencesStore.setAutoCleanNotesEnabled(enabled)
        }
    }

    fun setHighlightPeersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            gameplayPreferencesStore.setHighlightPeersEnabled(enabled)
        }
    }

    fun setHighlightSameNumbersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            gameplayPreferencesStore.setHighlightSameNumbersEnabled(enabled)
        }
    }

    fun setDefaultInputMode(mode: InputMode) {
        viewModelScope.launch {
            gameplayPreferencesStore.setDefaultInputMode(mode)
        }
    }

    companion object {
        fun provideFactory(
            themePreferences: ThemePreferences,
            gameplayPreferencesStore: GameplayPreferencesStore,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                    return SettingsViewModel(
                        themePreferences = themePreferences,
                        gameplayPreferencesStore = gameplayPreferencesStore,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
