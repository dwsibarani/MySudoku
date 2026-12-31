package com.mysudoku.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mysudoku.app.BuildConfig
import com.mysudoku.app.core.di.AppContainer
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.feature.game.presentation.classic.ClassicGameScreen
import com.mysudoku.app.feature.game.presentation.classic.ClassicGameViewModel
import com.mysudoku.app.feature.game.presentation.fast6x6.Fast6x6GameScreen
import com.mysudoku.app.feature.game.presentation.fast6x6.Fast6x6GameViewModel
import com.mysudoku.app.feature.game.presentation.hexadoku.HexadokuGameScreen
import com.mysudoku.app.feature.game.presentation.hexadoku.HexadokuGameViewModel
import com.mysudoku.app.feature.home.HomeScreen
import com.mysudoku.app.feature.home.HomeUiState
import com.mysudoku.app.feature.settings.SettingsScreen
import com.mysudoku.app.feature.settings.SettingsViewModel
import com.mysudoku.app.feature.stats.StatisticsScreen
import com.mysudoku.app.feature.stats.StatisticsViewModel

@Composable
fun SudokuNavHost(
    appContainer: AppContainer,
    homeUiState: HomeUiState,
    onCycleThemeMode: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onSelectThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = SudokuDestinations.HOME,
        modifier = modifier,
        enterTransition = {
            fadeIn(animationSpec = tween(180)) +
                slideInHorizontally(
                    animationSpec = tween(180),
                    initialOffsetX = { (it * 0.05f).toInt() },
                )
        },
        exitTransition = {
            fadeOut(animationSpec = tween(150)) +
                slideOutHorizontally(
                    animationSpec = tween(150),
                    targetOffsetX = { -(it * 0.03f).toInt() },
                )
        },
        popEnterTransition = {
            fadeIn(animationSpec = tween(180)) +
                slideInHorizontally(
                    animationSpec = tween(180),
                    initialOffsetX = { -(it * 0.05f).toInt() },
                )
        },
        popExitTransition = {
            fadeOut(animationSpec = tween(150)) +
                slideOutHorizontally(
                    animationSpec = tween(150),
                    targetOffsetX = { (it * 0.03f).toInt() },
                )
        },
    ) {
        composable(route = SudokuDestinations.HOME) {
            HomeScreen(
                uiState = homeUiState,
                onCycleThemeMode = onCycleThemeMode,
                onContinueGame = { session ->
                    navController.navigate(
                        SudokuDestinations.gameRoute(
                            mode = session.mode,
                            difficulty = session.difficulty,
                            isContinuingSession = true,
                        ),
                    ) {
                        launchSingleTop = true
                    }
                },
                onStartNewGame = { mode, difficulty ->
                    navController.navigate(
                        SudokuDestinations.gameRoute(
                            mode = mode,
                            difficulty = difficulty,
                            isContinuingSession = false,
                        ),
                    ) {
                        launchSingleTop = true
                    }
                },
                onOpenStatistics = {
                    navController.navigate(SudokuDestinations.STATISTICS) {
                        launchSingleTop = true
                    }
                },
                onOpenSettings = {
                    navController.navigate(SudokuDestinations.SETTINGS) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(
            route = SudokuDestinations.GAME_ROUTE,
            arguments = listOf(
                navArgument(SudokuDestinations.ARG_MODE) {
                    type = NavType.StringType
                },
                navArgument(SudokuDestinations.ARG_DIFFICULTY) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(SudokuDestinations.ARG_CONTINUE_SESSION) {
                    type = NavType.BoolType
                    defaultValue = false
                },
            ),
        ) { backStackEntry ->
            val args = backStackEntry.arguments
            val mode = GameMode.fromNameOrNull(args?.getString(SudokuDestinations.ARG_MODE))
                ?: GameMode.CLASSIC_9X9
            val difficulty = Difficulty.fromNameOrNull(
                args?.getString(SudokuDestinations.ARG_DIFFICULTY),
            )
            val isContinuingSession = args?.getBoolean(SudokuDestinations.ARG_CONTINUE_SESSION)
                ?: false

            when (mode) {
                GameMode.CLASSIC_9X9 -> {
                    val gameViewModel: ClassicGameViewModel = viewModel(
                        factory = ClassicGameViewModel.provideFactory(
                            initialDifficulty = difficulty ?: Difficulty.MEDIUM,
                            puzzleGenerator = appContainer.classicPuzzleGenerator,
                            smartHintEngine = appContainer.classicSmartHintEngine,
                            continueSession = isContinuingSession,
                            sessionRepository = appContainer.gameSessionRepository,
                            gameplayPreferencesStore = appContainer.gameplayPreferencesStore,
                            appBackgroundEvents = appContainer.appBackgroundEvents,
                        ),
                    )
                    val gameUiState by gameViewModel.uiState.collectAsState()

                    ClassicGameScreen(
                        uiState = gameUiState,
                        themeMode = homeUiState.themeMode,
                        onBackClick = { navController.popBackStack() },
                        onCycleThemeMode = onCycleThemeMode,
                        onTogglePause = gameViewModel::togglePause,
                        onResumeClick = gameViewModel::resumeGame,
                        onRestartConfirmed = gameViewModel::restartGame,
                        onStartNewGame = gameViewModel::startNewGame,
                        onCellTap = gameViewModel::onCellSelected,
                        onDigitClick = gameViewModel::onDigitPressed,
                        onSetInputMode = gameViewModel::setInputMode,
                        onUndoClick = gameViewModel::onUndoPressed,
                        onEraseClick = gameViewModel::onErasePressed,
                        onTogglePencilMode = gameViewModel::togglePencilMode,
                        onFastPencilClick = gameViewModel::onFastPencilPressed,
                        onSmartHintClick = gameViewModel::onRequestSmartHint,
                        onApplyHint = gameViewModel::onApplyActiveHint,
                        onDismissHint = gameViewModel::onDismissHint,
                        onDismissBanner = gameViewModel::onDismissBannerMessage,
                    )
                }

                GameMode.FAST_6X6 -> {
                    val fast6x6ViewModel: Fast6x6GameViewModel = viewModel(
                        factory = Fast6x6GameViewModel.provideFactory(
                            isContinuingSession = isContinuingSession,
                            puzzleGenerator = appContainer.fast6x6PuzzleGenerator,
                            smartHintEngine = appContainer.fast6x6SmartHintEngine,
                            sessionRepository = appContainer.gameSessionRepository,
                            gameplayPreferencesStore = appContainer.gameplayPreferencesStore,
                            appBackgroundEvents = appContainer.appBackgroundEvents,
                        ),
                    )
                    val uiState by fast6x6ViewModel.uiState.collectAsState()

                    Fast6x6GameScreen(
                        uiState = uiState,
                        elapsedSecondsFlow = fast6x6ViewModel.elapsedSeconds,
                        themeMode = homeUiState.themeMode,
                        onNavigateBack = { navController.popBackStack() },
                        onCycleThemeMode = onCycleThemeMode,
                        onTogglePause = fast6x6ViewModel::togglePause,
                        onResume = fast6x6ViewModel::resumeGame,
                        onRestartGame = fast6x6ViewModel::restartGame,
                        onStartNewGame = fast6x6ViewModel::startNewGame,
                        onCellSelected = fast6x6ViewModel::onCellSelected,
                        onDigitPressed = fast6x6ViewModel::onDigitPressed,
                        onToggleInputMode = fast6x6ViewModel::toggleInputMode,
                        onUndo = fast6x6ViewModel::onUndoPressed,
                        onErase = fast6x6ViewModel::onErasePressed,
                        onTogglePencil = fast6x6ViewModel::togglePencilMode,
                        onFastPencil = fast6x6ViewModel::onFastPencilPressed,
                        onRequestSmartHint = fast6x6ViewModel::onRequestSmartHint,
                        onApplyActiveHint = fast6x6ViewModel::onApplyActiveHint,
                        onDismissHint = fast6x6ViewModel::onDismissHint,
                        onDismissBannerMessage = fast6x6ViewModel::onDismissBannerMessage,
                    )
                }

                GameMode.HEXADOKU_16X16 -> {
                    val hexadokuViewModel: HexadokuGameViewModel = viewModel(
                        factory = HexadokuGameViewModel.provideFactory(
                            isContinuingSession = isContinuingSession,
                            puzzleGenerator = appContainer.hexadokuPuzzleGenerator,
                            smartHintEngine = appContainer.hexadokuSmartHintEngine,
                            sessionRepository = appContainer.gameSessionRepository,
                            gameplayPreferencesStore = appContainer.gameplayPreferencesStore,
                            appBackgroundEvents = appContainer.appBackgroundEvents,
                        ),
                    )
                    val uiState by hexadokuViewModel.uiState.collectAsState()

                    HexadokuGameScreen(
                        uiState = uiState,
                        elapsedSecondsFlow = hexadokuViewModel.elapsedSeconds,
                        themeMode = homeUiState.themeMode,
                        onNavigateBack = { navController.popBackStack() },
                        onCycleThemeMode = onCycleThemeMode,
                        onTogglePause = hexadokuViewModel::togglePause,
                        onResume = hexadokuViewModel::resumeGame,
                        onRestartGame = hexadokuViewModel::restartGame,
                        onStartNewGame = hexadokuViewModel::startNewGame,
                        onCellSelected = hexadokuViewModel::onCellSelected,
                        onSymbolPressed = hexadokuViewModel::onSymbolPressed,
                        onToggleInputMode = hexadokuViewModel::toggleInputMode,
                        onUndo = hexadokuViewModel::onUndoPressed,
                        onErase = hexadokuViewModel::onErasePressed,
                        onTogglePencil = hexadokuViewModel::togglePencilMode,
                        onFastPencil = hexadokuViewModel::onFastPencilPressed,
                        onRequestSmartHint = hexadokuViewModel::onRequestSmartHint,
                        onApplyActiveHint = hexadokuViewModel::onApplyActiveHint,
                        onDismissHint = hexadokuViewModel::onDismissHint,
                        onDismissBannerMessage = hexadokuViewModel::onDismissBannerMessage,
                    )
                }
            }
        }

        composable(route = SudokuDestinations.STATISTICS) {
            val statsViewModel: StatisticsViewModel = viewModel(
                factory = StatisticsViewModel.provideFactory(
                    gameHistoryDao = appContainer.gameHistoryDao,
                ),
            )
            val statsUiState by statsViewModel.uiState.collectAsState()

            StatisticsScreen(
                uiState = statsUiState,
                onBackClick = { navController.popBackStack() },
                onSelectMode = statsViewModel::selectMode,
                onSelectDifficulty = statsViewModel::selectDifficulty,
                onConfirmResetStatistics = statsViewModel::resetStatistics,
            )
        }

        composable(route = SudokuDestinations.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.provideFactory(
                    themePreferences = appContainer.themePreferences,
                    gameplayPreferencesStore = appContainer.gameplayPreferencesStore,
                ),
            )
            val settingsUiState by settingsViewModel.uiState.collectAsState()

            SettingsScreen(
                uiState = settingsUiState,
                onBackClick = { navController.popBackStack() },
                onSelectThemeMode = settingsViewModel::setThemeMode,
                onSetHapticFeedbackEnabled = settingsViewModel::setHapticFeedbackEnabled,
                onSetAutoCleanNotesEnabled = settingsViewModel::setAutoCleanNotesEnabled,
                onSetHighlightPeersEnabled = settingsViewModel::setHighlightPeersEnabled,
                onSetHighlightSameNumbersEnabled = settingsViewModel::setHighlightSameNumbersEnabled,
                onSetDefaultInputMode = settingsViewModel::setDefaultInputMode,
                appVersion = BuildConfig.VERSION_NAME,
            )
        }
    }
}
