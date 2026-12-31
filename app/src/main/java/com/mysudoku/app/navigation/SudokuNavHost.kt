package com.mysudoku.app.navigation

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
import com.mysudoku.app.core.di.AppContainer
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.feature.game.GamePlaceholderScreen
import com.mysudoku.app.feature.game.presentation.classic.ClassicGameScreen
import com.mysudoku.app.feature.game.presentation.classic.ClassicGameViewModel
import com.mysudoku.app.feature.home.HomeScreen
import com.mysudoku.app.feature.home.HomeUiState
import com.mysudoku.app.feature.settings.SettingsPlaceholderScreen
import com.mysudoku.app.feature.stats.StatisticsPlaceholderScreen

@Composable
fun SudokuNavHost(
    appContainer: AppContainer,
    homeUiState: HomeUiState,
    onCycleThemeMode: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = SudokuDestinations.HOME,
        modifier = modifier,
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

            if (mode == GameMode.CLASSIC_9X9) {
                val gameViewModel: ClassicGameViewModel = viewModel(
                    factory = ClassicGameViewModel.provideFactory(
                        initialDifficulty = difficulty ?: Difficulty.MEDIUM,
                        puzzleGenerator = appContainer.classicPuzzleGenerator,
                        smartHintEngine = appContainer.classicSmartHintEngine,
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
            } else {
                GamePlaceholderScreen(
                    mode = mode,
                    difficulty = difficulty,
                    isContinuingSession = isContinuingSession,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }

        composable(route = SudokuDestinations.STATISTICS) {
            StatisticsPlaceholderScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable(route = SudokuDestinations.SETTINGS) {
            SettingsPlaceholderScreen(
                currentThemeMode = homeUiState.themeMode,
                onSelectThemeMode = onSelectThemeMode,
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
