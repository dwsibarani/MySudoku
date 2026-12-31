package com.mysudoku.app.feature.game.presentation.classic.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.core.ui.theme.SudokuThemeTokens
import com.mysudoku.app.feature.game.domain.classic.CandidateElimination
import com.mysudoku.app.feature.game.domain.classic.CellCoord
import com.mysudoku.app.feature.game.domain.classic.HintActionType
import com.mysudoku.app.feature.game.domain.classic.LogicTechnique
import com.mysudoku.app.feature.game.domain.classic.SmartHint
import com.mysudoku.app.feature.game.domain.classic.SudokuUnit
import com.mysudoku.app.feature.game.domain.classic.UnitType

private sealed interface ClassicBannerContent {
    data class Hint(val hint: SmartHint) : ClassicBannerContent
    data class Message(val text: String) : ClassicBannerContent
}

@Composable
fun ClassicHintBanner(
    activeHint: SmartHint?,
    bannerMessage: String?,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentContent: ClassicBannerContent? = when {
        activeHint != null -> ClassicBannerContent.Hint(activeHint)
        !bannerMessage.isNullOrBlank() -> ClassicBannerContent.Message(bannerMessage)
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
            is ClassicBannerContent.Hint -> {
                SmartHintCard(
                    hint = contentToRender.hint,
                    onApplyHint = onApplyHint,
                    onDismissHint = onDismissHint,
                )
            }

            is ClassicBannerContent.Message -> {
                StatusMessageBanner(
                    message = contentToRender.text,
                    onDismiss = onDismissBanner,
                )
            }

            null -> Unit
        }
    }
}

@Composable
private fun SmartHintCard(
    hint: SmartHint,
    onApplyHint: () -> Unit,
    onDismissHint: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardColors = SudokuThemeTokens.boardColors
    val colorScheme = MaterialTheme.colorScheme
    val applyLabel = if (hint.actionType == HintActionType.PLACE_DIGIT && hint.suggestedDigit != null) {
        "Apply ${hint.suggestedDigit}"
    } else {
        "Apply"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = boardColors.hintRelatedCell,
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
                    text = hint.technique.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDismissHint,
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

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = hint.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 4.dp),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismissHint,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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
                        text = applyLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusMessageBanner(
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

@Preview(name = "Hint Banner Placement Light")
@Composable
private fun ClassicHintBannerPlacementLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassicHintBanner(
                activeHint = SmartHint(
                    technique = LogicTechnique.HIDDEN_SINGLE,
                    actionType = HintActionType.PLACE_DIGIT,
                    targetCell = CellCoord(row = 4, col = 4),
                    suggestedDigit = 5,
                    relatedUnits = listOf(SudokuUnit(UnitType.BOX, 4)),
                    title = LogicTechnique.HIDDEN_SINGLE.displayName,
                    explanation = "Digit 5 can only be placed at R5C5 within Box 5.",
                ),
                bannerMessage = null,
                onApplyHint = {},
                onDismissHint = {},
                onDismissBanner = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(name = "Hint Banner Elimination AMOLED")
@Composable
private fun ClassicHintBannerEliminationAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassicHintBanner(
                activeHint = SmartHint(
                    technique = LogicTechnique.POINTING_PAIR_TRIPLE,
                    actionType = HintActionType.ELIMINATE_CANDIDATES,
                    targetCell = CellCoord(row = 0, col = 5),
                    eliminations = listOf(
                        CandidateElimination(
                            cell = CellCoord(row = 0, col = 5),
                            digits = setOf(2),
                        ),
                    ),
                    relatedUnits = listOf(SudokuUnit(UnitType.ROW, 0)),
                    title = LogicTechnique.POINTING_PAIR_TRIPLE.displayName,
                    explanation = "Digit 2 in Box 1 is locked to Row 1, so it can be eliminated from R1C6.",
                ),
                bannerMessage = null,
                onApplyHint = {},
                onDismissHint = {},
                onDismissBanner = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Preview(name = "Hint Banner Message Dark")
@Composable
private fun ClassicHintBannerMessageDarkPreview() {
    SudokuTheme(themeMode = ThemeMode.DARK) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ClassicHintBanner(
                activeHint = null,
                bannerMessage = "Fix highlighted mistakes before using Smart Hint",
                onApplyHint = {},
                onDismissHint = {},
                onDismissBanner = {},
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}
