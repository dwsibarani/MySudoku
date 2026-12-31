package com.mysudoku.app.feature.game.presentation.classic.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme

@Composable
fun ClassicGameOverDialog(
    difficulty: Difficulty,
    progressPercent: Int,
    mistakes: Int,
    maxMistakes: Int,
    formattedTime: String,
    onRestartClick: () -> Unit,
    onNewGameClick: () -> Unit,
    onBackHomeClick: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        icon = {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "Game Over",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "You reached $mistakes/$maxMistakes mistakes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DialogStatRow(label = "Progress", value = "$progressPercent%")
                        DialogStatRow(label = "Difficulty", value = difficulty.displayName)
                        DialogStatRow(
                            label = "Time",
                            value = formattedTime,
                            useTabularNumbers = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRestartClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Restart Puzzle")
                }
                FilledTonalButton(
                    onClick = onNewGameClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "New Game")
                }
                TextButton(
                    onClick = onBackHomeClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Back to Home")
                }
            }
        },
    )
}

@Composable
fun ClassicVictoryDialog(
    difficulty: Difficulty,
    formattedTime: String,
    mistakes: Int,
    maxMistakes: Int,
    onNewGameClick: () -> Unit,
    onBackHomeClick: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        icon = {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "Puzzle Solved!",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Classic 9×9 • ${difficulty.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DialogStatRow(
                            label = "Time",
                            value = formattedTime,
                            useTabularNumbers = true,
                        )
                        DialogStatRow(
                            label = "Mistakes",
                            value = "$mistakes/$maxMistakes",
                            useTabularNumbers = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onNewGameClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "New Game")
                }
                FilledTonalButton(
                    onClick = onBackHomeClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Back to Home")
                }
            }
        },
    )
}

@Composable
fun ClassicNewGameDifficultyDialog(
    currentDifficulty: Difficulty,
    onSelectDifficulty: (Difficulty) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Classic 9×9 Game",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (difficulty in Difficulty.entries) {
                    val isCurrent = difficulty == currentDifficulty
                    Surface(
                        onClick = { onSelectDifficulty(difficulty) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) {
                            colorScheme.primaryContainer
                        } else {
                            colorScheme.surfaceContainerHigh
                        },
                        border = if (isCurrent) {
                            BorderStroke(1.5.dp, colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = difficulty.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) {
                                    colorScheme.onPrimaryContainer
                                } else {
                                    colorScheme.onSurface
                                },
                            )
                            if (isCurrent) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colorScheme.primary,
                                ) {
                                    Text(
                                        text = "Current",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onPrimary,
                                        modifier = Modifier.padding(
                                            horizontal = 8.dp,
                                            vertical = 2.dp,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        },
    )
}

@Composable
fun ClassicRestartConfirmDialog(
    onConfirmRestart: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Restart Puzzle?",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = "Your current progress and timer will reset to 0.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmRestart,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = "Restart")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        },
    )
}

@Composable
private fun DialogStatRow(
    label: String,
    value: String,
    useTabularNumbers: Boolean = false,
) {
    val valueStyle = if (useTabularNumbers) {
        MaterialTheme.typography.titleSmall.copy(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.SemiBold,
        )
    } else {
        MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.SemiBold,
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = valueStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(name = "Game Over Dialog Light")
@Composable
private fun ClassicGameOverDialogLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        ClassicGameOverDialog(
            difficulty = Difficulty.MEDIUM,
            progressPercent = 64,
            mistakes = 3,
            maxMistakes = 3,
            formattedTime = "08:15",
            onRestartClick = {},
            onNewGameClick = {},
            onBackHomeClick = {},
        )
    }
}

@Preview(name = "Victory Dialog AMOLED")
@Composable
private fun ClassicVictoryDialogAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        ClassicVictoryDialog(
            difficulty = Difficulty.HARD,
            formattedTime = "09:42",
            mistakes = 1,
            maxMistakes = 3,
            onNewGameClick = {},
            onBackHomeClick = {},
        )
    }
}

@Preview(name = "New Game Difficulty Dialog Dark")
@Composable
private fun ClassicNewGameDifficultyDialogDarkPreview() {
    SudokuTheme(themeMode = ThemeMode.DARK) {
        ClassicNewGameDifficultyDialog(
            currentDifficulty = Difficulty.MEDIUM,
            onSelectDifficulty = {},
            onDismiss = {},
        )
    }
}
