package com.mysudoku.app

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.preferences.ThemeSplashCache
import com.mysudoku.app.core.ui.theme.AmoledBackground
import com.mysudoku.app.core.ui.theme.DarkBackground
import com.mysudoku.app.core.ui.theme.LightBackground
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.home.HomeViewModel
import com.mysudoku.app.navigation.SudokuNavHost
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = (application as SudokuApplication).container
        val initialCachedTheme = ThemeSplashCache.readCachedThemeMode(applicationContext)
        window.setBackgroundDrawable(
            ColorDrawable(initialCachedTheme.toSplashBackgroundColor().toArgb()),
        )
        applyEdgeToEdgeForTheme(isDarkTheme = initialCachedTheme != ThemeMode.LIGHT)

        setContent {
            val homeViewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.provideFactory(
                    themePreferences = appContainer.themePreferences,
                    gameSessionDao = appContainer.gameSessionDao,
                ),
            )
            val homeUiState by homeViewModel.uiState.collectAsState()
            val activeThemeMode by appContainer.themePreferences.themeMode.collectAsState(
                initial = initialCachedTheme,
            )
            var showSplashOverlay by rememberSaveable { mutableStateOf(true) }

            LaunchedEffect(activeThemeMode) {
                ThemeSplashCache.syncThemeMode(applicationContext, activeThemeMode)
                window.setBackgroundDrawable(
                    ColorDrawable(activeThemeMode.toSplashBackgroundColor().toArgb()),
                )
                applyEdgeToEdgeForTheme(isDarkTheme = activeThemeMode != ThemeMode.LIGHT)
            }

            LaunchedEffect(Unit) {
                if (showSplashOverlay) {
                    delay(180L)
                    showSplashOverlay = false
                }
            }

            SudokuTheme(themeMode = activeThemeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    SudokuNavHost(
                        appContainer = appContainer,
                        homeUiState = homeUiState.copy(themeMode = activeThemeMode),
                        onCycleThemeMode = homeViewModel::cycleThemeMode,
                        onSelectThemeMode = homeViewModel::setThemeMode,
                    )

                    AnimatedVisibility(
                        visible = showSplashOverlay,
                        enter = EnterTransition.None,
                        exit = fadeOut(animationSpec = tween(durationMillis = 220)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(activeThemeMode.toSplashBackgroundColor()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_splash_logo),
                                contentDescription = null,
                                modifier = Modifier.size(216.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as SudokuApplication).container.notifyAppBackgrounded()
    }

    private fun applyEdgeToEdgeForTheme(isDarkTheme: Boolean) {
        if (isDarkTheme) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.TRANSPARENT,
                ),
                navigationBarStyle = SystemBarStyle.light(
                    AndroidColor.TRANSPARENT,
                    AndroidColor.TRANSPARENT,
                ),
            )
        }
    }
}

private fun ThemeMode.toSplashBackgroundColor(): Color = when (this) {
    ThemeMode.LIGHT -> LightBackground
    ThemeMode.DARK -> DarkBackground
    ThemeMode.AMOLED -> AmoledBackground
}
