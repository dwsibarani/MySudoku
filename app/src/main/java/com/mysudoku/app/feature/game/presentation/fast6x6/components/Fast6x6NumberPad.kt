package com.mysudoku.app.feature.game.presentation.fast6x6.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6Geometry

@Composable
fun Fast6x6NumberPad(
    remainingDigitCounts: List<Int>,
    inputMode: InputMode,
    lockedDigit: Int?,
    isPencilMode: Boolean,
    isInteractive: Boolean,
    onDigitPressed: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (digit in 1..Fast6x6Geometry.GRID_SIZE) {
            val remaining = remainingDigitCounts.getOrElse(digit - 1) { 0 }.coerceAtLeast(0)
            val isCompleted = remaining == 0
            val isLocked = inputMode == InputMode.NUMBER_FIRST &&
                lockedDigit == digit &&
                !isCompleted
            val isKeyEnabled = isInteractive && (
                !isCompleted || (inputMode == InputMode.CELL_FIRST && isPencilMode)
            )

            Fast6x6NumberPadKey(
                digit = digit,
                remaining = remaining,
                isCompleted = isCompleted,
                isLocked = isLocked,
                isPencilMode = isPencilMode,
                enabled = isKeyEnabled,
                onClick = { onDigitPressed(digit) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Fast6x6NumberPadKey(
    digit: Int,
    remaining: Int,
    isCompleted: Boolean,
    isLocked: Boolean,
    isPencilMode: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val boardColors = SudokuThemeTokens.boardColors

    val containerColor = when {
        isLocked && enabled -> colorScheme.primaryContainer
        isCompleted && !isPencilMode -> colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        !enabled -> colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
        isPencilMode -> colorScheme.surfaceContainer
        else -> colorScheme.surfaceContainerHigh
    }

    val digitColor = when {
        isLocked && enabled -> colorScheme.onPrimaryContainer
        isCompleted && !isPencilMode -> colorScheme.onSurface.copy(alpha = 0.28f)
        !enabled -> colorScheme.onSurface.copy(alpha = 0.38f)
        isPencilMode -> boardColors.notesText
        else -> colorScheme.onSurface
    }

    val counterColor = when {
        isLocked && enabled -> colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
        isCompleted -> colorScheme.onSurface.copy(alpha = 0.22f)
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        else -> colorScheme.onSurfaceVariant
    }

    val border = when {
        isLocked && enabled -> BorderStroke(1.75.dp, colorScheme.primary)
        isCompleted && !isPencilMode -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.3f))
        isPencilMode && enabled -> BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.6f))
        else -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = border,
        modifier = modifier
            .height(58.dp)
            .semantics {
                contentDescription = if (isCompleted) {
                    "Digit $digit completed"
                } else {
                    "Digit $digit, $remaining remaining"
                }
            },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = digit.toString(),
                fontSize = 22.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.Bold,
                color = digitColor,
                maxLines = 1,
            )
            Text(
                text = if (isCompleted) "" else remaining.toString(),
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                color = counterColor,
                maxLines = 1,
            )
        }
    }
}

@Preview(name = "Fast 6x6 Number Pad Light")
@Composable
private fun Fast6x6NumberPadLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Fast6x6NumberPad(
                remainingDigitCounts = listOf(2, 0, 4, 3, 1, 5),
                inputMode = InputMode.CELL_FIRST,
                lockedDigit = null,
                isPencilMode = false,
                isInteractive = true,
                onDigitPressed = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(name = "Fast 6x6 Number Pad AMOLED Locked")
@Composable
private fun Fast6x6NumberPadAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Fast6x6NumberPad(
                remainingDigitCounts = listOf(2, 1, 0, 3, 4, 2),
                inputMode = InputMode.NUMBER_FIRST,
                lockedDigit = 4,
                isPencilMode = true,
                isInteractive = true,
                onDigitPressed = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
