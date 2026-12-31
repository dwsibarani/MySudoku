package com.mysudoku.app.feature.game.presentation.hexadoku.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuGeometry
import kotlinx.coroutines.launch

@Composable
fun HexadokuNumberPad(
    remainingSymbolCounts: List<Int>,
    inputMode: InputMode,
    lockedValue: Int?,
    isPencilMode: Boolean,
    isInteractive: Boolean,
    onSymbolPressed: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()

    val lockedOnPage0 = inputMode == InputMode.NUMBER_FIRST && lockedValue != null && lockedValue in 1..9
    val lockedOnPage1 = inputMode == InputMode.NUMBER_FIRST && lockedValue != null && lockedValue in 10..16

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HexadokuPageTab(
                label = "1–9",
                isSelected = pagerState.currentPage == 0,
                showLockedAccent = lockedOnPage0 && pagerState.currentPage != 0,
                enabled = isInteractive,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(0) }
                },
                modifier = Modifier.weight(1f),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                PageIndicatorDot(isActive = pagerState.currentPage == 0)
                PageIndicatorDot(isActive = pagerState.currentPage == 1)
            }

            HexadokuPageTab(
                label = "A–G",
                isSelected = pagerState.currentPage == 1,
                showLockedAccent = lockedOnPage1 && pagerState.currentPage != 1,
                enabled = isInteractive,
                onClick = {
                    coroutineScope.launch { pagerState.animateScrollToPage(1) }
                },
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
            userScrollEnabled = isInteractive,
        ) { page ->
            val range = if (page == 0) 1..9 else 10..16
            val spacing = if (page == 0) 4.dp else 6.dp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (value in range) {
                    val remaining = remainingSymbolCounts.getOrElse(value - 1) { 0 }.coerceAtLeast(0)
                    val isCompleted = remaining == 0
                    val isLocked = inputMode == InputMode.NUMBER_FIRST &&
                        lockedValue == value &&
                        !isCompleted
                    val isKeyEnabled = isInteractive && (
                        !isCompleted || (inputMode == InputMode.CELL_FIRST && isPencilMode)
                    )

                    HexadokuNumberPadKey(
                        value = value,
                        remaining = remaining,
                        isCompleted = isCompleted,
                        isLocked = isLocked,
                        isPencilMode = isPencilMode,
                        enabled = isKeyEnabled,
                        onClick = { onSymbolPressed(value) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HexadokuPageTab(
    label: String,
    isSelected: Boolean,
    showLockedAccent: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        isSelected -> colorScheme.secondaryContainer
        else -> colorScheme.surfaceContainerLow
    }
    val contentColor = when {
        isSelected -> colorScheme.onSecondaryContainer
        else -> colorScheme.onSurfaceVariant
    }
    val border = if (isSelected) {
        BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.65f))
    } else {
        BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier
            .height(34.dp)
            .semantics { contentDescription = "Symbol keypad page $label" },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
            )
            if (showLockedAccent) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun PageIndicatorDot(
    isActive: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(if (isActive) 7.dp else 5.dp)
            .clip(CircleShape)
            .background(
                if (isActive) {
                    colorScheme.primary
                } else {
                    colorScheme.outlineVariant
                },
            ),
    )
}

@Composable
private fun HexadokuNumberPadKey(
    value: Int,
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
    val symbol = HexadokuGeometry.valueToSymbol(value)

    val containerColor = when {
        isLocked && enabled -> colorScheme.primaryContainer
        isCompleted && !isPencilMode -> colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
        !enabled -> colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
        isPencilMode -> colorScheme.surfaceContainer
        else -> colorScheme.surfaceContainerHigh
    }

    val symbolColor = when {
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
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = border,
        modifier = modifier
            .height(58.dp)
            .semantics {
                contentDescription = if (isCompleted) {
                    "Symbol $symbol completed"
                } else {
                    "Symbol $symbol, $remaining remaining"
                }
            },
    ) {
        Column(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = symbol,
                fontSize = 20.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
                color = symbolColor,
                maxLines = 1,
            )
            Text(
                text = if (isCompleted) "" else remaining.toString(),
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                color = counterColor,
                maxLines = 1,
            )
        }
    }
}

@Preview(name = "Hexadoku Number Pad Light")
@Composable
private fun HexadokuNumberPadLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HexadokuNumberPad(
                remainingSymbolCounts = listOf(8, 0, 12, 7, 4, 9, 0, 5, 11, 6, 10, 3, 0, 9, 8, 7),
                inputMode = InputMode.CELL_FIRST,
                lockedValue = null,
                isPencilMode = false,
                isInteractive = true,
                onSymbolPressed = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(name = "Hexadoku Number Pad AMOLED Locked Letter")
@Composable
private fun HexadokuNumberPadAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            HexadokuNumberPad(
                remainingSymbolCounts = listOf(8, 5, 12, 7, 4, 9, 2, 5, 11, 6, 10, 3, 0, 9, 8, 7),
                inputMode = InputMode.NUMBER_FIRST,
                lockedValue = 12, // 'C' on page 1 -> shows accent dot on A-G tab
                isPencilMode = true,
                isInteractive = true,
                onSymbolPressed = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
