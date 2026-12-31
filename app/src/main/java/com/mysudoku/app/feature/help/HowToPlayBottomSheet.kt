package com.mysudoku.app.feature.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.ui.theme.SudokuTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HowToPlayBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        HowToPlaySheetContent(onDismiss = onDismiss)
    }
}

@Composable
fun HowToPlaySheetContent(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "How to Play",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "100% offline • No ads, coins, or limits",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        GuideSectionCard(
            title = "Core Rules",
            items = listOf(
                "Fill every row, column, and sub-box so each symbol appears exactly once with no repeats.",
            ),
        )

        GuideSectionCard(
            title = "Game Modes",
            items = listOf(
                "Classic 9×9: 3×3 boxes using digits 1–9 across 6 logic-graded difficulties (Beginner to Extreme).",
                "Fast 6×6: Quick 2×3 box puzzles using digits 1–6 for rapid sessions.",
                "16×16 Hexadoku: Large 4×4 box puzzles using symbols 1–9 and A–G.",
            ),
        )

        GuideSectionCard(
            title = "Strict Mistakes (0/3)",
            items = listOf(
                "Wrong entries turn red and highlight conflicts immediately. Reaching 3 mistakes ends the game — you can restart the same puzzle or start a new game.",
            ),
        )

        GuideSectionCard(
            title = "Input Modes",
            items = listOf(
                "Cell-First: Select a cell on the board, then tap a digit to place it.",
                "Number-First: Lock a digit on the number pad, then tap cells to fill rapidly. Switch anytime during play.",
            ),
        )

        GuideSectionCard(
            title = "Free Tools",
            items = listOf(
                "Undo & Erase: Step backward or clear mistakes and notes anytime.",
                "Pencil & Fast Pencil: Jot candidate notes manually (with optional auto-clean for peers), or auto-fill all valid candidates across empty cells.",
                "Smart Hint: Explains the next logical solving step visually before applying it.",
            ),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp),
        ) {
            Text(
                text = "Got it",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            items.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Preview(name = "How to Play Light")
@Composable
private fun HowToPlaySheetContentLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            HowToPlaySheetContent(
                onDismiss = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Preview(name = "How to Play AMOLED")
@Composable
private fun HowToPlaySheetContentAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            HowToPlaySheetContent(
                onDismiss = {},
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
