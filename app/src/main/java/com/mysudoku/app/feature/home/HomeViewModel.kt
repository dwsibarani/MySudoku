package com.mysudoku.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.preferences.ThemePreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(
    private val themePreferences: ThemePreferences,
    private val gameSessionDao: GameSessionDao,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        themePreferences.themeMode,
        gameSessionDao.observeLatestSession(),
    ) { themeMode, sessionEntity ->
        HomeUiState(
            themeMode = themeMode,
            activeSession = sessionEntity?.toActiveSessionSummaryOrNull(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(),
    )

    fun cycleThemeMode() {
        viewModelScope.launch {
            val currentMode = themePreferences.themeMode.first()
            themePreferences.setThemeMode(currentMode.next())
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    private fun GameSessionEntity.toActiveSessionSummaryOrNull(): ActiveSessionSummary? {
        val parsedMode = GameMode.fromNameOrNull(mode) ?: return null
        val parsedDifficulty = Difficulty.fromNameOrNull(difficulty)
        return ActiveSessionSummary(
            mode = parsedMode,
            difficulty = parsedDifficulty,
            elapsedSeconds = elapsedSeconds,
            mistakes = mistakes,
        )
    }

    companion object {
        fun provideFactory(
            themePreferences: ThemePreferences,
            gameSessionDao: GameSessionDao,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                    return HomeViewModel(
                        themePreferences = themePreferences,
                        gameSessionDao = gameSessionDao,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
