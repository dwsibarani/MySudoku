package com.mysudoku.app.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import com.mysudoku.app.core.preferences.GameplayPreferences
import com.mysudoku.app.core.ui.theme.SudokuTheme
import com.mysudoku.app.feature.help.HowToPlayBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSetHapticFeedbackEnabled: (Boolean) -> Unit,
    onSetAutoCleanNotesEnabled: (Boolean) -> Unit,
    onSetHighlightPeersEnabled: (Boolean) -> Unit,
    onSetHighlightSameNumbersEnabled: (Boolean) -> Unit,
    onSetDefaultInputMode: (InputMode) -> Unit,
    modifier: Modifier = Modifier,
    appVersion: String = "1.0.0",
) {
    var showHowToPlaySheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionHeader(title = "Appearance")

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(modifier = Modifier.selectableGroup()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            val selected = mode == uiState.themeMode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = selected,
                                        onClick = { onSelectThemeMode(mode) },
                                        role = Role.RadioButton,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = null,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = mode.settingsDescription(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (index < ThemeMode.entries.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                SectionHeader(title = "Gameplay")

                val prefs = uiState.gameplayPreferences
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Default Input Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Applied when starting or resuming a puzzle",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                InputMode.entries.forEachIndexed { index, mode ->
                                    SegmentedButton(
                                        selected = prefs.defaultInputMode == mode,
                                        onClick = { onSetDefaultInputMode(mode) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = InputMode.entries.size,
                                        ),
                                        icon = {},
                                        label = {
                                            Text(
                                                text = mode.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        SettingsDivider()

                        PreferenceSwitchRow(
                            title = "Haptic Feedback",
                            subtitle = "Subtle vibration on taps and mistakes",
                            checked = prefs.hapticFeedbackEnabled,
                            onCheckedChange = onSetHapticFeedbackEnabled,
                        )

                        SettingsDivider()

                        PreferenceSwitchRow(
                            title = "Auto-Clean Notes",
                            subtitle = "Remove matching notes in related row, column, and box",
                            checked = prefs.autoCleanNotesEnabled,
                            onCheckedChange = onSetAutoCleanNotesEnabled,
                        )

                        SettingsDivider()

                        PreferenceSwitchRow(
                            title = "Highlight Related Cells",
                            subtitle = "Highlight row, column, and sub-box of the selected cell",
                            checked = prefs.highlightPeersEnabled,
                            onCheckedChange = onSetHighlightPeersEnabled,
                        )

                        SettingsDivider()

                        PreferenceSwitchRow(
                            title = "Highlight Same Numbers",
                            subtitle = "Highlight matching digits and notes across the board",
                            checked = prefs.highlightSameNumbersEnabled,
                            onCheckedChange = onSetHighlightSameNumbersEnabled,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                SectionHeader(title = "Help & About")

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.Button,
                                    onClick = { showHowToPlaySheet = true },
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "How to Play",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Rules, game modes, and free tools",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        SettingsDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Sudoku",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Version $appVersion",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "100% offline • No ads, coins, or tracking",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showHowToPlaySheet) {
        HowToPlayBottomSheet(
            onDismiss = { showHowToPlaySheet = false },
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

private fun ThemeMode.settingsDescription(): String = when (this) {
    ThemeMode.LIGHT -> "Clean high-contrast light surface for daylight clarity"
    ThemeMode.DARK -> "Balanced dark slate theme for comfortable low-light play"
    ThemeMode.AMOLED -> "Pure black #000000"
}

@Preview(name = "Settings Light")
@Composable
private fun SettingsScreenLightPreview() {
    SudokuTheme(themeMode = ThemeMode.LIGHT) {
        SettingsScreen(
            uiState = SettingsUiState(
                themeMode = ThemeMode.LIGHT,
                gameplayPreferences = GameplayPreferences(),
            ),
            onBackClick = {},
            onSelectThemeMode = {},
            onSetHapticFeedbackEnabled = {},
            onSetAutoCleanNotesEnabled = {},
            onSetHighlightPeersEnabled = {},
            onSetHighlightSameNumbersEnabled = {},
            onSetDefaultInputMode = {},
        )
    }
}

@Preview(name = "Settings AMOLED")
@Composable
private fun SettingsScreenAmoledPreview() {
    SudokuTheme(themeMode = ThemeMode.AMOLED) {
        SettingsScreen(
            uiState = SettingsUiState(
                themeMode = ThemeMode.AMOLED,
                gameplayPreferences = GameplayPreferences(
                    hapticFeedbackEnabled = false,
                    autoCleanNotesEnabled = true,
                    highlightPeersEnabled = false,
                    highlightSameNumbersEnabled = true,
                    defaultInputMode = InputMode.NUMBER_FIRST,
                ),
            ),
            onBackClick = {},
            onSelectThemeMode = {},
            onSetHapticFeedbackEnabled = {},
            onSetAutoCleanNotesEnabled = {},
            onSetHighlightPeersEnabled = {},
            onSetHighlightSameNumbersEnabled = {},
            onSetDefaultInputMode = {},
        )
    }
}
