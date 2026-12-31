package com.mysudoku.app.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StatisticsViewModel(
    private val gameHistoryDao: GameHistoryDao,
) : ViewModel() {

    private val selectedMode = MutableStateFlow<GameMode?>(null)
    private val selectedDifficulty = MutableStateFlow<Difficulty?>(null)

    val uiState: StateFlow<StatisticsUiState> = combine(
        gameHistoryDao.observeAllHistory(),
        selectedMode,
        selectedDifficulty,
    ) { history, mode, difficulty ->
        val effectiveDifficulty = if (mode == GameMode.CLASSIC_9X9) difficulty else null
        val summary = StatisticsCalculator.calculate(
            history = history,
            selectedMode = mode,
            selectedDifficulty = effectiveDifficulty,
        )
        StatisticsUiState(
            selectedMode = mode,
            selectedDifficulty = effectiveDifficulty,
            summary = summary,
            totalStoredGames = history.size,
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StatisticsUiState(),
    )

    fun selectMode(mode: GameMode?) {
        selectedMode.value = mode
        if (mode != GameMode.CLASSIC_9X9) {
            selectedDifficulty.value = null
        }
    }

    fun selectDifficulty(difficulty: Difficulty?) {
        if (selectedMode.value == GameMode.CLASSIC_9X9) {
            selectedDifficulty.value = difficulty
        }
    }

    fun resetStatistics() {
        viewModelScope.launch {
            gameHistoryDao.clearAllHistory()
        }
    }

    companion object {
        fun provideFactory(
            gameHistoryDao: GameHistoryDao,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(StatisticsViewModel::class.java)) {
                    return StatisticsViewModel(gameHistoryDao = gameHistoryDao) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
