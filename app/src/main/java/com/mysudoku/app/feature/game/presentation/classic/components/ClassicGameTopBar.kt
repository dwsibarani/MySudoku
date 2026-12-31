package com.mysudoku.app.feature.game.presentation.classic.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.presentation.classic.GameStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassicGameTopBar(
    difficulty: Difficulty,
    themeMode: ThemeMode,
    onBackClick: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onRestartClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHelpClick: () -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = "Classic 9×9 • ${difficulty.displayName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                )
            }
        },
        actions = {
            IconButton(onClick = onHelpClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = "How to Play",
                )
            }
            IconButton(onClick = onRestartClick) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Restart puzzle",
                )
            }
            IconButton(onClick = onCycleThemeMode) {
                Icon(
                    imageVector = Icons.Outlined.Palette,
                    contentDescription = "Switch theme (${themeMode.displayName})",
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onBackground,
            navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
            actionIconContentColor = MaterialTheme.colorScheme.onBackground,
        ),
    )
}

@Composable
fun ClassicGameStatusBar(
    mistakes: Int,
    maxMistakes: Int,
    formattedTime: String,
    status: GameStatus,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val boardColors = SudokuThemeTokens.boardColors
    val isWarningMistakes = mistakes >= 2
    val canTogglePause = status == GameStatus.PLAYING || status == GameStatus.PAUSED
    val isPaused = status == GameStatus.PAUSED

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Mistakes $mistakes/$maxMistakes",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isWarningMistakes) FontWeight.Bold else FontWeight.Medium,
            color = if (isWarningMistakes) {
                boardColors.errorNumber
            } else {
                colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formattedTime,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colorScheme.onBackground,
                maxLines = 1,
            )

            FilledTonalIconButton(
                onClick = onTogglePause,
                enabled = canTogglePause,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = if (isPaused) {
                        Icons.Rounded.PlayArrow
                    } else {
                        Icons.Rounded.Pause
                    },
                    contentDescription = if (isPaused) "Resume game" else "Pause game",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Preview(name = "Game Header Light")
@Composable
private fun ClassicGameHeaderLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ClassicGameTopBar(
                    difficulty = Difficulty.MEDIUM,
                    themeMode = ThemeMode.LIGHT,
                    onBackClick = {},
                    onCycleThemeMode = {},
                    onRestartClick = {},
                )
                ClassicGameStatusBar(
                    mistakes = 1,
                    maxMistakes = 3,
                    formattedTime = "04:32",
                    status = GameStatus.PLAYING,
                    onTogglePause = {},
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Preview(name = "Game Header AMOLED Paused")
@Composable
private fun ClassicGameHeaderAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth()) {
                ClassicGameTopBar(
                    difficulty = Difficulty.EXPERT,
                    themeMode = ThemeMode.AMOLED,
                    onBackClick = {},
                    onCycleThemeMode = {},
                    onRestartClick = {},
                )
                ClassicGameStatusBar(
                    mistakes = 2,
                    maxMistakes = 3,
                    formattedTime = "12:08",
                    status = GameStatus.PAUSED,
                    onTogglePause = {},
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
}
