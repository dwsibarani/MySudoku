package com.mysudoku.app.feature.game.presentation.classic.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.game.presentation.classic.InputMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassicActionBar(
    inputMode: InputMode,
    isPencilMode: Boolean,
    canUndo: Boolean,
    isComputingHint: Boolean,
    enabled: Boolean,
    onSetInputMode: (InputMode) -> Unit,
    onUndoClick: () -> Unit,
    onEraseClick: () -> Unit,
    onTogglePencilMode: () -> Unit,
    onFastPencilClick: () -> Unit,
    onSmartHintClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth(),
        ) {
            SegmentedButton(
                selected = inputMode == InputMode.CELL_FIRST,
                onClick = { onSetInputMode(InputMode.CELL_FIRST) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = {},
                label = {
                    Text(
                        text = "Cell-First",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
            SegmentedButton(
                selected = inputMode == InputMode.NUMBER_FIRST,
                onClick = { onSetInputMode(InputMode.NUMBER_FIRST) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = {},
                label = {
                    Text(
                        text = "Number-First",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionToolButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                label = "Undo",
                description = "Undo",
                enabled = enabled && canUndo,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onUndoClick,
                modifier = Modifier.weight(1f),
            )
            ActionToolButton(
                icon = Icons.AutoMirrored.Outlined.Backspace,
                label = "Erase",
                description = "Erase",
                enabled = enabled,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onEraseClick,
                modifier = Modifier.weight(1f),
            )
            ActionToolButton(
                icon = if (isPencilMode) Icons.Rounded.Edit else Icons.Outlined.Edit,
                label = "Pencil",
                description = if (isPencilMode) "Pencil mode on" else "Pencil mode off",
                enabled = enabled,
                isActive = isPencilMode,
                badgeText = if (isPencilMode) "ON" else null,
                isLoading = false,
                onClick = onTogglePencilMode,
                modifier = Modifier.weight(1f),
            )
            ActionToolButton(
                icon = Icons.Rounded.AutoFixHigh,
                label = "Fast",
                description = "Fast Pencil",
                enabled = enabled,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onFastPencilClick,
                modifier = Modifier.weight(1f),
            )
            ActionToolButton(
                icon = Icons.Outlined.Lightbulb,
                label = "Hint",
                description = "Smart Hint",
                enabled = enabled && !isComputingHint,
                isActive = false,
                badgeText = null,
                isLoading = isComputingHint,
                onClick = onSmartHintClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ActionToolButton(
    icon: ImageVector,
    label: String,
    description: String,
    enabled: Boolean,
    isActive: Boolean,
    badgeText: String?,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when {
        isActive && enabled -> colorScheme.primaryContainer
        enabled -> colorScheme.surfaceContainer
        else -> colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
    }
    val contentColor = when {
        isActive && enabled -> colorScheme.onPrimaryContainer
        enabled -> colorScheme.onSurface
        else -> colorScheme.onSurface.copy(alpha = 0.38f)
    }
    val border = when {
        isActive && enabled -> BorderStroke(1.5.dp, colorScheme.primary)
        enabled -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f))
        else -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.25f))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier
            .height(54.dp)
            .semantics { contentDescription = description },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (badgeText != null) {
                Text(
                    text = badgeText,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colorScheme.primary)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Preview(name = "Action Bar Light")
@Composable
private fun ClassicActionBarLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassicActionBar(
                inputMode = InputMode.CELL_FIRST,
                isPencilMode = false,
                canUndo = true,
                isComputingHint = false,
                enabled = true,
                onSetInputMode = {},
                onUndoClick = {},
                onEraseClick = {},
                onTogglePencilMode = {},
                onFastPencilClick = {},
                onSmartHintClick = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(name = "Action Bar AMOLED Pencil Active")
@Composable
private fun ClassicActionBarAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassicActionBar(
                inputMode = InputMode.NUMBER_FIRST,
                isPencilMode = true,
                canUndo = false,
                isComputingHint = false,
                enabled = true,
                onSetInputMode = {},
                onUndoClick = {},
                onEraseClick = {},
                onTogglePencilMode = {},
                onFastPencilClick = {},
                onSmartHintClick = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
