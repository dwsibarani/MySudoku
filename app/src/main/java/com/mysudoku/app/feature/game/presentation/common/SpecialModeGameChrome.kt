package com.mysudoku.app.feature.game.presentation.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import kotlinx.coroutines.flow.StateFlow

enum class SpecialGameStatus {
    LOADING,
    PLAYING,
    PAUSED,
    GAME_OVER,
    VICTORY,
}

@Immutable
data class SpecialHintDisplay(
    val title: String,
    val explanation: String,
    val applyButtonLabel: String,
)

fun formatSpecialElapsedTime(seconds: Long): String {
    val safeSeconds = seconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3600L
    val minutes = (safeSeconds % 3600L) / 60L
    val secs = safeSeconds % 60L
    val formattedMinutes = minutes.toString().padStart(2, '0')
    val formattedSeconds = secs.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:$formattedMinutes:$formattedSeconds"
    } else {
        "$formattedMinutes:$formattedSeconds"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialModeGameTopBar(
    title: String,
    themeMode: ThemeMode,
    isPaused: Boolean,
    canPause: Boolean,
    canRestart: Boolean,
    onNavigateBack: () -> Unit,
    onOpenHowToPlay: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onRequestRestart: () -> Unit,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                )
            }
        },
        actions = {
            IconButton(onClick = onOpenHowToPlay) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = "How to Play",
                )
            }
            IconButton(
                onClick = onRequestRestart,
                enabled = canRestart,
            ) {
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
            IconButton(
                onClick = onTogglePause,
                enabled = canPause,
            ) {
                Icon(
                    imageVector = if (isPaused) {
                        Icons.Rounded.PlayArrow
                    } else {
                        Icons.Rounded.Pause
                    },
                    contentDescription = if (isPaused) "Resume game" else "Pause game",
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
fun SpecialModeStatusBar(
    subtitle: String,
    progressPercent: Int,
    mistakes: Int,
    maxMistakes: Int,
    timerContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val boardColors = SudokuThemeTokens.boardColors
    val clampedProgress = progressPercent.coerceIn(0, 100)
    val hasMistakes = mistakes > 0

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$subtitle • $clampedProgress%",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        Spacer(modifier = Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Mistakes: $mistakes/$maxMistakes",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (hasMistakes) FontWeight.Bold else FontWeight.Medium,
                color = if (hasMistakes) {
                    boardColors.errorNumber
                } else {
                    colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )

            timerContent()
        }
    }
}

@Composable
fun SpecialModeTimerLabel(
    elapsedSeconds: Long,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Text(
        text = formatSpecialElapsedTime(elapsedSeconds),
        style = MaterialTheme.typography.titleSmall.copy(
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.SemiBold,
        ),
        color = if (isPaused) {
            colorScheme.onSurfaceVariant
        } else {
            colorScheme.onBackground
        },
        maxLines = 1,
        modifier = modifier,
    )
}

@Composable
fun SpecialModeLiveTimer(
    elapsedSecondsFlow: StateFlow<Long>,
    isPaused: Boolean,
    modifier: Modifier = Modifier,
) {
    val elapsedSeconds by elapsedSecondsFlow.collectAsState()
    SpecialModeTimerLabel(
        elapsedSeconds = elapsedSeconds,
        isPaused = isPaused,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpecialModeActionBar(
    inputMode: InputMode,
    isPencilMode: Boolean,
    canUndo: Boolean,
    isComputingHint: Boolean,
    isInteractive: Boolean,
    onToggleInputMode: () -> Unit,
    onUndo: () -> Unit,
    onErase: () -> Unit,
    onTogglePencil: () -> Unit,
    onFastPencil: () -> Unit,
    onRequestSmartHint: () -> Unit,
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
                onClick = {
                    if (inputMode != InputMode.CELL_FIRST) {
                        onToggleInputMode()
                    }
                },
                enabled = isInteractive,
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = {},
                label = {
                    Text(
                        text = InputMode.CELL_FIRST.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
            SegmentedButton(
                selected = inputMode == InputMode.NUMBER_FIRST,
                onClick = {
                    if (inputMode != InputMode.NUMBER_FIRST) {
                        onToggleInputMode()
                    }
                },
                enabled = isInteractive,
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = {},
                label = {
                    Text(
                        text = InputMode.NUMBER_FIRST.displayName,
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
            SpecialActionToolButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                label = "Undo",
                description = "Undo",
                enabled = isInteractive && canUndo,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onUndo,
                modifier = Modifier.weight(1f),
            )
            SpecialActionToolButton(
                icon = Icons.AutoMirrored.Outlined.Backspace,
                label = "Erase",
                description = "Erase",
                enabled = isInteractive,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onErase,
                modifier = Modifier.weight(1f),
            )
            SpecialActionToolButton(
                icon = if (isPencilMode) Icons.Rounded.Edit else Icons.Outlined.Edit,
                label = "Pencil",
                description = if (isPencilMode) "Pencil notes on" else "Pencil notes off",
                enabled = isInteractive,
                isActive = isPencilMode,
                badgeText = if (isPencilMode) "ON" else "OFF",
                isLoading = false,
                onClick = onTogglePencil,
                modifier = Modifier.weight(1f),
            )
            SpecialActionToolButton(
                icon = Icons.Rounded.AutoFixHigh,
                label = "Fast Pencil",
                description = "Fill all valid pencil candidates",
                enabled = isInteractive,
                isActive = false,
                badgeText = null,
                isLoading = false,
                onClick = onFastPencil,
                modifier = Modifier.weight(1f),
            )
            SpecialActionToolButton(
                icon = Icons.Outlined.Lightbulb,
                label = "Hint",
                description = "Smart Hint",
                enabled = isInteractive && !isComputingHint,
                isActive = false,
                badgeText = null,
                isLoading = isComputingHint,
                onClick = onRequestSmartHint,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun SpecialModeHintBanner(
    hint: SpecialHintDisplay,
    onApplyHint: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = boardColors.hintHighlight,
        border = BorderStroke(1.dp, boardColors.hintAccent),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = boardColors.hintAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = hint.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss hint",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = hint.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurface,
                modifier = Modifier.padding(end = 4.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = "Dismiss",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Button(
                    onClick = onApplyHint,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = hint.applyButtonLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
fun SpecialModeMessageBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = colorScheme.onSecondaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss message",
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private sealed interface SpecialBannerContent {
    data class Hint(val display: SpecialHintDisplay) : SpecialBannerContent
    data class Message(val text: String) : SpecialBannerContent
}

@Composable
fun SpecialModeBannerHost(
    activeHint: SpecialHintDisplay?,
    bannerMessage: String?,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentContent: SpecialBannerContent? = when {
        activeHint != null -> SpecialBannerContent.Hint(activeHint)
        !bannerMessage.isNullOrBlank() -> SpecialBannerContent.Message(bannerMessage)
        else -> null
    }
    var lastNonNullContent by remember { mutableStateOf(currentContent) }
    SideEffect {
        if (currentContent != null) {
            lastNonNullContent = currentContent
        }
    }

    val contentToRender = currentContent ?: lastNonNullContent

    AnimatedVisibility(
        visible = currentContent != null,
        enter = fadeIn(animationSpec = tween(180)) + expandVertically(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(140)) + shrinkVertically(animationSpec = tween(140)),
        modifier = modifier,
    ) {
        when (contentToRender) {
            is SpecialBannerContent.Hint -> {
                SpecialModeHintBanner(
                    hint = contentToRender.display,
                    onApplyHint = onApplyHint,
                    onDismiss = onDismissHint,
                )
            }

            is SpecialBannerContent.Message -> {
                SpecialModeMessageBanner(
                    message = contentToRender.text,
                    onDismiss = onDismissMessage,
                )
            }

            null -> Unit
        }
    }
}

@Composable
fun SpecialModePausedBoardOverlay(
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxSize(),
        color = boardColors.boardBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PauseCircleOutline,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Game Paused",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Board is hidden while the timer is paused.",
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onResume,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Resume",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SpecialActionToolButton(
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
                val badgeBg = if (isActive) {
                    colorScheme.primary
                } else {
                    colorScheme.surfaceContainerHighest
                }
                val badgeFg = if (isActive) {
                    colorScheme.onPrimary
                } else {
                    colorScheme.onSurfaceVariant
                }
                Text(
                    text = badgeText,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Preview(name = "Special Mode Chrome Light")
@Composable
private fun SpecialModeChromeLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpecialModeGameTopBar(
                    title = "Fast 6×6",
                    themeMode = ThemeMode.LIGHT,
                    isPaused = false,
                    canPause = true,
                    canRestart = true,
                    onNavigateBack = {},
                    onOpenHowToPlay = {},
                    onCycleThemeMode = {},
                    onRequestRestart = {},
                    onTogglePause = {},
                )
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpecialModeStatusBar(
                        subtitle = "2×3 Boxes",
                        progressPercent = 42,
                        mistakes = 1,
                        maxMistakes = 3,
                        timerContent = {
                            SpecialModeTimerLabel(elapsedSeconds = 185L, isPaused = false)
                        },
                    )
                    SpecialModeHintBanner(
                        hint = SpecialHintDisplay(
                            title = "Hidden Single",
                            explanation = "Digit 4 can only be placed at R2C5 within Box 2.",
                            applyButtonLabel = "Apply 4",
                        ),
                        onApplyHint = {},
                        onDismiss = {},
                    )
                    SpecialModeActionBar(
                        inputMode = InputMode.CELL_FIRST,
                        isPencilMode = false,
                        canUndo = true,
                        isComputingHint = false,
                        isInteractive = true,
                        onToggleInputMode = {},
                        onUndo = {},
                        onErase = {},
                        onTogglePencil = {},
                        onFastPencil = {},
                        onRequestSmartHint = {},
                    )
                }
            }
        }
    }
}

@Preview(name = "Special Mode Chrome AMOLED")
@Composable
private fun SpecialModeChromeAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpecialModeGameTopBar(
                    title = "16×16 Hexadoku",
                    themeMode = ThemeMode.AMOLED,
                    isPaused = false,
                    canPause = true,
                    canRestart = true,
                    onNavigateBack = {},
                    onOpenHowToPlay = {},
                    onCycleThemeMode = {},
                    onRequestRestart = {},
                    onTogglePause = {},
                )
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpecialModeStatusBar(
                        subtitle = "4×4 Boxes • 1–9 & A–G",
                        progressPercent = 68,
                        mistakes = 2,
                        maxMistakes = 3,
                        timerContent = {
                            SpecialModeTimerLabel(elapsedSeconds = 4215L, isPaused = false)
                        },
                    )
                    SpecialModeMessageBanner(
                        message = "Select an empty cell first",
                        onDismiss = {},
                    )
                    SpecialModeActionBar(
                        inputMode = InputMode.NUMBER_FIRST,
                        isPencilMode = true,
                        canUndo = true,
                        isComputingHint = false,
                        isInteractive = true,
                        onToggleInputMode = {},
                        onUndo = {},
                        onErase = {},
                        onTogglePencil = {},
                        onFastPencil = {},
                        onRequestSmartHint = {},
                    )
                }
            }
        }
    }
}
