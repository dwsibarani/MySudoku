package com.mysudoku.app.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.help.HowToPlayBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onCycleThemeMode: () -> Unit,
    onContinueGame: (ActiveSessionSummary) -> Unit,
    onStartNewGame: (GameMode, Difficulty?) -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showNewGameSheet by rememberSaveable { mutableStateOf(false) }
    var showHowToPlaySheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Sudoku",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = { showHowToPlaySheet = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "How to Play",
                        )
                    }
                    IconButton(onClick = onCycleThemeMode) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = "Switch theme (${uiState.themeMode.displayName})",
                        )
                    }
                    IconButton(onClick = onOpenStatistics) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = "Statistics",
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                modifier = Modifier.size(84.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Sudoku",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Offline • Ad-Free",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(40.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val activeSession = uiState.activeSession

                if (activeSession != null) {
                    Button(
                        onClick = { onContinueGame(activeSession) },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Continue",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = formatSessionSubtitle(activeSession),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { showNewGameSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(
                            text = "New Game",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                } else {
                    Button(
                        onClick = { showNewGameSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp),
                    ) {
                        Text(
                            text = "New Game",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }

    if (showNewGameSheet) {
        NewGameBottomSheet(
            onSelectGame = { mode, difficulty ->
                showNewGameSheet = false
                onStartNewGame(mode, difficulty)
            },
            onDismiss = { showNewGameSheet = false },
        )
    }

    if (showHowToPlaySheet) {
        HowToPlayBottomSheet(
            onDismiss = { showHowToPlaySheet = false },
        )
    }
}

private fun formatSessionSubtitle(session: ActiveSessionSummary): String = buildString {
    append(session.formattedElapsedTime())
    append(" • ")
    append(session.mode.displayName)
    if (session.difficulty != null) {
        append(" • ")
        append(session.difficulty.displayName)
    }
}

@Preview(name = "Home Empty Light")
@Composable
private fun HomeScreenEmptyLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        HomeScreen(
            uiState = HomeUiState(
                themeMode = ThemeMode.LIGHT,
                activeSession = null,
            ),
            onCycleThemeMode = {},
            onContinueGame = {},
            onStartNewGame = { _, _ -> },
            onOpenStatistics = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Home Active Dark")
@Composable
private fun HomeScreenActiveDarkPreview() {
    SudokuTheme(themeMode = ThemeMode.DARK) {
        HomeScreen(
            uiState = HomeUiState(
                themeMode = ThemeMode.DARK,
                activeSession = ActiveSessionSummary(
                    mode = GameMode.CLASSIC_9X9,
                    difficulty = Difficulty.MEDIUM,
                    elapsedSeconds = 252L,
                    mistakes = 1,
                ),
            ),
            onCycleThemeMode = {},
            onContinueGame = {},
            onStartNewGame = { _, _ -> },
            onOpenStatistics = {},
            onOpenSettings = {},
        )
    }
}

@Preview(name = "Home Active AMOLED")
@Composable
private fun HomeScreenActiveAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        HomeScreen(
            uiState = HomeUiState(
                themeMode = ThemeMode.AMOLED,
                activeSession = ActiveSessionSummary(
                    mode = GameMode.HEXADOKU_16X16,
                    difficulty = null,
                    elapsedSeconds = 745L,
                    mistakes = 0,
                ),
            ),
            onCycleThemeMode = {},
            onContinueGame = {},
            onStartNewGame = { _, _ -> },
            onOpenStatistics = {},
            onOpenSettings = {},
        )
    }
}
