package com.mysudoku.app.feature.home

import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.database.entity.GameSessionEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.preferences.ThemePreferences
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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
    fun initialStateHasLightThemeAndNoActiveSession() = runTest(testDispatcher) {
        val themePreferences = FakeThemePreferences(initialMode = ThemeMode.LIGHT)
        val gameSessionDao = FakeGameSessionDao(initialSession = null)
        val viewModel = HomeViewModel(themePreferences, gameSessionDao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ThemeMode.LIGHT, state.themeMode)
        assertNull(state.activeSession)
        assertFalse(state.hasActiveSession)
    }

    @Test
    fun cycleThemeModeUpdatesStateAndPersistsSequentially() = runTest(testDispatcher) {
        val themePreferences = FakeThemePreferences(initialMode = ThemeMode.LIGHT)
        val gameSessionDao = FakeGameSessionDao()
        val viewModel = HomeViewModel(themePreferences, gameSessionDao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.cycleThemeMode()
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.DARK, themePreferences.currentMode)

        viewModel.cycleThemeMode()
        advanceUntilIdle()
        assertEquals(ThemeMode.AMOLED, viewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.AMOLED, themePreferences.currentMode)

        viewModel.cycleThemeMode()
        advanceUntilIdle()
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.LIGHT, themePreferences.currentMode)
    }

    @Test
    fun setThemeModeUpdatesUiStateToAmoled() = runTest(testDispatcher) {
        val themePreferences = FakeThemePreferences(initialMode = ThemeMode.LIGHT)
        val gameSessionDao = FakeGameSessionDao()
        val viewModel = HomeViewModel(themePreferences, gameSessionDao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.setThemeMode(ThemeMode.AMOLED)
        advanceUntilIdle()

        assertEquals(ThemeMode.AMOLED, viewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.AMOLED, themePreferences.currentMode)
    }

    @Test
    fun validSessionEntityMapsToActiveSessionSummary() = runTest(testDispatcher) {
        val themePreferences = FakeThemePreferences()
        val gameSessionDao = FakeGameSessionDao()
        val viewModel = HomeViewModel(themePreferences, gameSessionDao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        gameSessionDao.upsertSession(
            GameSessionEntity(
                mode = GameMode.CLASSIC_9X9.name,
                difficulty = Difficulty.MEDIUM.name,
                initialBoardState = "0".repeat(81),
                boardState = "0".repeat(81),
                solutionState = "1".repeat(81),
                elapsedSeconds = 252L,
                mistakes = 1,
                updatedAtEpochMs = 1_700_000_000_000L,
            ),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.hasActiveSession)
        val summary = state.activeSession
        assertNotNull(summary)
        assertEquals(GameMode.CLASSIC_9X9, summary?.mode)
        assertEquals(Difficulty.MEDIUM, summary?.difficulty)
        assertEquals(252L, summary?.elapsedSeconds)
        assertEquals(1, summary?.mistakes)
        assertEquals("04:12", summary?.formattedElapsedTime())
    }

    @Test
    fun corruptSessionModeMapsSafelyToNullWithoutCrash() = runTest(testDispatcher) {
        val themePreferences = FakeThemePreferences()
        val gameSessionDao = FakeGameSessionDao(
            initialSession = GameSessionEntity(
                mode = "CORRUPT_MODE",
                difficulty = Difficulty.HARD.name,
                initialBoardState = "",
                boardState = "",
                solutionState = "",
                elapsedSeconds = 90L,
                mistakes = 0,
                updatedAtEpochMs = 1_700_000_000_000L,
            ),
        )
        val viewModel = HomeViewModel(themePreferences, gameSessionDao)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.hasActiveSession)
        assertNull(state.activeSession)
    }

    @Test
    fun activeSessionSummaryFormatsElapsedTimeCorrectly() {
        fun summaryWithSeconds(seconds: Long) = ActiveSessionSummary(
            mode = GameMode.CLASSIC_9X9,
            difficulty = Difficulty.EASY,
            elapsedSeconds = seconds,
            mistakes = 0,
        )

        assertEquals("00:00", summaryWithSeconds(-15L).formattedElapsedTime())
        assertEquals("00:00", summaryWithSeconds(0L).formattedElapsedTime())
        assertEquals("04:12", summaryWithSeconds(252L).formattedElapsedTime())
        assertEquals("1:01:05", summaryWithSeconds(3665L).formattedElapsedTime())
    }

    private class FakeThemePreferences(
        initialMode: ThemeMode = ThemeMode.LIGHT,
    ) : ThemePreferences {
        private val modeFlow = MutableStateFlow(initialMode)

        val currentMode: ThemeMode
            get() = modeFlow.value

        override val themeMode: Flow<ThemeMode> = modeFlow

        override suspend fun setThemeMode(mode: ThemeMode) {
            modeFlow.value = mode
        }
    }

    private class FakeGameSessionDao(
        initialSession: GameSessionEntity? = null,
    ) : GameSessionDao {
        private val sessionFlow = MutableStateFlow(initialSession)

        override fun observeLatestSession(): Flow<GameSessionEntity?> = sessionFlow

        override suspend fun getSessionById(id: Int): GameSessionEntity? =
            sessionFlow.value?.takeIf { it.id == id }

        override suspend fun upsertSession(session: GameSessionEntity) {
            sessionFlow.value = session
        }

        override suspend fun deleteSession(id: Int) {
            if (sessionFlow.value?.id == id) {
                sessionFlow.value = null
            }
        }
    }
}
