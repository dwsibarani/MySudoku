package com.mysudoku.app.feature.game.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme

@Composable
fun SpecialModeGameOverDialog(
    modeName: String,
    progressPercent: Int,
    elapsedSeconds: Long,
    mistakes: Int,
    maxMistakes: Int,
    onRestartPuzzle: () -> Unit,
    onNewGame: () -> Unit,
    onBackToHome: () -> Unit,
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
                        SpecialDialogStatRow(label = "Mode", value = modeName)
                        SpecialDialogStatRow(
                            label = "Progress",
                            value = "${progressPercent.coerceIn(0, 100)}%",
                        )
                        SpecialDialogStatRow(
                            label = "Time",
                            value = formatSpecialElapsedTime(elapsedSeconds),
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
                    onClick = onRestartPuzzle,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Restart Puzzle")
                }
                FilledTonalButton(
                    onClick = onNewGame,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "New Game")
                }
                TextButton(
                    onClick = onBackToHome,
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
fun SpecialModeVictoryDialog(
    modeName: String,
    elapsedSeconds: Long,
    mistakes: Int,
    maxMistakes: Int,
    onNewGame: () -> Unit,
    onBackToHome: () -> Unit,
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
                modifier = Modifier.size(34.dp),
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
                    SpecialDialogStatRow(label = "Mode", value = modeName)
                    SpecialDialogStatRow(
                        label = "Time",
                        value = formatSpecialElapsedTime(elapsedSeconds),
                        useTabularNumbers = true,
                    )
                    SpecialDialogStatRow(
                        label = "Mistakes",
                        value = "$mistakes/$maxMistakes",
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onNewGame,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "New Game")
                }
                TextButton(
                    onClick = onBackToHome,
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
fun SpecialModeRestartConfirmDialog(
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
                text = "All your entries and notes will be cleared, and your timer and mistakes will reset to 0 on this puzzle.",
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
private fun SpecialDialogStatRow(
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

@Preview(name = "Special Game Over Light")
@Composable
private fun SpecialModeGameOverLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        SpecialModeGameOverDialog(
            modeName = "Fast 6×6",
            progressPercent = 72,
            elapsedSeconds = 148L,
            mistakes = 3,
            maxMistakes = 3,
            onRestartPuzzle = {},
            onNewGame = {},
            onBackToHome = {},
        )
    }
}

@Preview(name = "Special Victory AMOLED")
@Composable
private fun SpecialModeVictoryAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        SpecialModeVictoryDialog(
            modeName = "16×16 Hexadoku",
            elapsedSeconds = 1284L,
            mistakes = 1,
            maxMistakes = 3,
            onNewGame = {},
            onBackToHome = {},
        )
    }
}

@Preview(name = "Special Restart Confirm AMOLED")
@Composable
private fun SpecialModeRestartConfirmAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        SpecialModeRestartConfirmDialog(
            onConfirmRestart = {},
            onDismiss = {},
        )
    }
}
