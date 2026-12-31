package com.mysudoku.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.home.HomeViewModel
import com.mysudoku.app.navigation.SudokuNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = (application as SudokuApplication).container
        enableEdgeToEdge()
        setContent {
            val homeViewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.provideFactory(
                    themePreferences = appContainer.themePreferences,
                    gameSessionDao = appContainer.gameSessionDao,
                ),
            )
            val homeUiState by homeViewModel.uiState.collectAsState()
            val isDarkTheme = homeUiState.themeMode != ThemeMode.LIGHT

            LaunchedEffect(isDarkTheme) {
                if (isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                        ),
                    )
                }
            }

            SudokuTheme(themeMode = homeUiState.themeMode) {
                SudokuNavHost(
                    appContainer = appContainer,
                    homeUiState = homeUiState,
                    onCycleThemeMode = homeViewModel::cycleThemeMode,
                    onSelectThemeMode = homeViewModel::setThemeMode,
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as SudokuApplication).container.notifyAppBackgrounded()
    }
}
