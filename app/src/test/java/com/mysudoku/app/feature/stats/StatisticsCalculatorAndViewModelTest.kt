package com.mysudoku.app.feature.stats

import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsCalculatorAndViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun emptyHistoryProducesZeroMetricsAndPlaceholderTimes() {
        val summary = StatisticsCalculator.calculate(
            history = emptyList(),
            selectedMode = null,
            selectedDifficulty = null,
        )

        assertFalse(summary.hasGames)
        assertEquals(0, summary.gamesPlayed)
        assertEquals(0, summary.gamesWon)
        assertEquals(0, summary.winRatePercent)
        assertNull(summary.bestTimeSeconds)
        assertNull(summary.averageTimeSeconds)
        assertEquals(0, summary.currentWinStreak)
        assertEquals(0, summary.bestWinStreak)
        assertEquals("--:--", summary.formattedBestTime())
        assertEquals("--:--", summary.formattedAverageTime())
    }

    @Test
    fun formatDurationOrPlaceholderHandlesNullNegativeMinutesAndHours() {
        assertEquals("--:--", formatDurationOrPlaceholder(null))
        assertEquals("00:00", formatDurationOrPlaceholder(-20L))
        assertEquals("00:00", formatDurationOrPlaceholder(0L))
        assertEquals("04:05", formatDurationOrPlaceholder(245L))
        assertEquals("1:02:09", formatDurationOrPlaceholder(3729L))
    }

    @Test
    fun calculatorSortsChronologicallyComputesStreaksAndIgnoresLossesForTiming() {
        // Deliberately provided out of order (newest-first / mixed, like DAO DESC query)
        val initialEntries = listOf(
            historyEntry(id = 6, completed = true, duration = 200L, timestamp = 6_000L),
            historyEntry(id = 3, completed = false, duration = 10L, timestamp = 3_000L), // fast loss must be ignored
            historyEntry(id = 1, completed = true, duration = 300L, timestamp = 1_000L),
            historyEntry(id = 5, completed = true, duration = 240L, timestamp = 5_000L),
            historyEntry(id = 2, completed = true, duration = 180L, timestamp = 2_000L),
            historyEntry(id = 4, completed = true, duration = 180L, timestamp = 4_000L),
        )
        // Chronological: W, W, L, W, W, W

        val summary = StatisticsCalculator.calculate(
            history = initialEntries,
            selectedMode = null,
            selectedDifficulty = null,
        )

        assertTrue(summary.hasGames)
        assertEquals(6, summary.gamesPlayed)
        assertEquals(5, summary.gamesWon)
        assertEquals(83, summary.winRatePercent)
        assertEquals(180L, summary.bestTimeSeconds)
        assertEquals(220L, summary.averageTimeSeconds) // (300 + 180 + 180 + 240 + 200) / 5 = 220
        assertEquals(3, summary.currentWinStreak)
        assertEquals(3, summary.bestWinStreak)

        // Append one newest loss -> current streak resets to 0, best streak remains 3
        val withLatestLoss = initialEntries + historyEntry(
            id = 7,
            completed = false,
            duration = 5L,
            timestamp = 7_000L,
        )
        val afterLoss = StatisticsCalculator.calculate(
            history = withLatestLoss,
            selectedMode = null,
            selectedDifficulty = null,
        )

        assertEquals(7, afterLoss.gamesPlayed)
        assertEquals(5, afterLoss.gamesWon)
        assertEquals(71, afterLoss.winRatePercent)
        assertEquals(0, afterLoss.currentWinStreak)
        assertEquals(3, afterLoss.bestWinStreak)
        assertEquals(180L, afterLoss.bestTimeSeconds)
        assertEquals(220L, afterLoss.averageTimeSeconds)
    }

    @Test
    fun calculatorFiltersByModeAndOnlyAppliesDifficultyForClassicMode() {
        val entries = listOf(
            historyEntry(id = 1, mode = GameMode.CLASSIC_9X9, difficulty = Difficulty.EASY, completed = true, duration = 120L, timestamp = 1_000L),
            historyEntry(id = 2, mode = GameMode.CLASSIC_9X9, difficulty = Difficulty.MEDIUM, completed = true, duration = 260L, timestamp = 2_000L),
            historyEntry(id = 3, mode = GameMode.CLASSIC_9X9, difficulty = Difficulty.MEDIUM, completed = false, duration = 90L, timestamp = 3_000L),
            historyEntry(id = 4, mode = GameMode.FAST_6X6, difficulty = null, completed = true, duration = 45L, timestamp = 4_000L),
            historyEntry(id = 5, mode = GameMode.HEXADOKU_16X16, difficulty = null, completed = true, duration = 900L, timestamp = 5_000L),
        )

        val classicMedium = StatisticsCalculator.calculate(
            history = entries,
            selectedMode = GameMode.CLASSIC_9X9,
            selectedDifficulty = Difficulty.MEDIUM,
        )
        assertEquals(2, classicMedium.gamesPlayed)
        assertEquals(1, classicMedium.gamesWon)
        assertEquals(50, classicMedium.winRatePercent)
        assertEquals(260L, classicMedium.bestTimeSeconds)
        assertEquals(0, classicMedium.currentWinStreak)
        assertEquals(1, classicMedium.bestWinStreak)

        val fastMode = StatisticsCalculator.calculate(
            history = entries,
            selectedMode = GameMode.FAST_6X6,
            selectedDifficulty = Difficulty.MEDIUM, // ignored for non-classic mode
        )
        assertEquals(1, fastMode.gamesPlayed)
        assertEquals(1, fastMode.gamesWon)
        assertEquals(45L, fastMode.bestTimeSeconds)

        val hexadokuMode = StatisticsCalculator.calculate(
            history = entries,
            selectedMode = GameMode.HEXADOKU_16X16,
            selectedDifficulty = null,
        )
        assertEquals(1, hexadokuMode.gamesPlayed)
        assertEquals(900L, hexadokuMode.bestTimeSeconds)
    }

    @Test
    fun viewModelUpdatesModeDifficultyFiltersAndResetsStatistics() = runTest(testDispatcher) {
        val dao = FakeGameHistoryDao(
            initialEntries = listOf(
                historyEntry(id = 1, mode = GameMode.CLASSIC_9X9, difficulty = Difficulty.MEDIUM, completed = true, duration = 200L, timestamp = 1_000L),
                historyEntry(id = 2, mode = GameMode.CLASSIC_9X9, difficulty = Difficulty.HARD, completed = true, duration = 400L, timestamp = 2_000L),
                historyEntry(id = 3, mode = GameMode.FAST_6X6, difficulty = null, completed = false, duration = 30L, timestamp = 3_000L),
            ),
        )
        val viewModel = StatisticsViewModel(gameHistoryDao = dao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Default: All modes
        assertTrue(viewModel.uiState.value.isLoaded)
        assertEquals(3, viewModel.uiState.value.totalStoredGames)
        assertTrue(viewModel.uiState.value.canResetStatistics)
        assertFalse(viewModel.uiState.value.showsDifficultyFilter)
        assertEquals(3, viewModel.uiState.value.summary.gamesPlayed)

        // Select Classic 9x9 + Medium
        viewModel.selectMode(GameMode.CLASSIC_9X9)
        viewModel.selectDifficulty(Difficulty.MEDIUM)
        advanceUntilIdle()

        val classicMediumState = viewModel.uiState.value
        assertEquals(GameMode.CLASSIC_9X9, classicMediumState.selectedMode)
        assertEquals(Difficulty.MEDIUM, classicMediumState.selectedDifficulty)
        assertTrue(classicMediumState.showsDifficultyFilter)
        assertEquals(1, classicMediumState.summary.gamesPlayed)
        assertEquals(200L, classicMediumState.summary.bestTimeSeconds)

        // Switching to Fast 6x6 clears selectedDifficulty automatically
        viewModel.selectMode(GameMode.FAST_6X6)
        advanceUntilIdle()

        val fastState = viewModel.uiState.value
        assertEquals(GameMode.FAST_6X6, fastState.selectedMode)
        assertNull(fastState.selectedDifficulty)
        assertFalse(fastState.showsDifficultyFilter)
        assertEquals(1, fastState.summary.gamesPlayed)
        assertEquals(0, fastState.summary.gamesWon)

        // Reset statistics clears DAO and updates UI state
        viewModel.resetStatistics()
        advanceUntilIdle()

        val resetState = viewModel.uiState.value
        assertEquals(0, resetState.totalStoredGames)
        assertFalse(resetState.canResetStatistics)
        assertFalse(resetState.summary.hasGames)
    }

    private fun historyEntry(
        id: Long,
        mode: GameMode = GameMode.CLASSIC_9X9,
        difficulty: Difficulty? = Difficulty.MEDIUM,
        completed: Boolean,
        duration: Long,
        timestamp: Long,
    ): GameHistoryEntity = GameHistoryEntity(
        id = id,
        mode = mode.name,
        difficulty = difficulty?.name,
        completed = completed,
        durationSeconds = duration,
        mistakes = if (completed) 0 else 3,
        completedAtEpochMs = timestamp,
    )

    private class FakeGameHistoryDao(
        initialEntries: List<GameHistoryEntity> = emptyList(),
    ) : GameHistoryDao {
        private val historyFlow = MutableStateFlow(initialEntries)
        private var nextId = (initialEntries.maxOfOrNull { it.id } ?: 0L) + 1L

        override fun observeAllHistory(): Flow<List<GameHistoryEntity>> = historyFlow

        override suspend fun insertHistory(entry: GameHistoryEntity): Long {
            val id = if (entry.id == 0L) nextId++ else entry.id
            val stored = entry.copy(id = id)
            historyFlow.value = (historyFlow.value + stored)
                .sortedByDescending { it.completedAtEpochMs }
            return id
        }

        override suspend fun clearAllHistory() {
            historyFlow.value = emptyList()
        }
    }
}
