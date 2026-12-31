package com.mysudoku.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mysudoku.app.core.model.InputMode
import com.mysudoku.app.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

interface ThemePreferences {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
}

typealias DataStoreThemePreferences = DataStoreAppPreferences

private val Context.sudokuPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sudoku_preferences",
)

class DataStoreAppPreferences(
    private val dataStore: DataStore<Preferences>,
) : ThemePreferences, GameplayPreferencesStore {

    constructor(context: Context) : this(context.applicationContext.sudokuPreferencesDataStore)

    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val hapticFeedbackEnabledKey = booleanPreferencesKey("haptic_feedback_enabled")
    private val autoCleanNotesEnabledKey = booleanPreferencesKey("auto_clean_notes_enabled")
    private val highlightPeersEnabledKey = booleanPreferencesKey("highlight_peers_enabled")
    private val highlightSameNumbersEnabledKey = booleanPreferencesKey("highlight_same_numbers_enabled")
    private val defaultInputModeKey = stringPreferencesKey("default_input_mode")

    private val safePreferencesFlow: Flow<Preferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }

    override val themeMode: Flow<ThemeMode> = safePreferencesFlow
        .map { preferences ->
            ThemeMode.fromNameOrDefault(
                value = preferences[themeModeKey],
                default = ThemeMode.LIGHT,
            )
        }
        .distinctUntilChanged()

    override val gameplayPreferences: Flow<GameplayPreferences> = safePreferencesFlow
        .map { preferences ->
            GameplayPreferences(
                hapticFeedbackEnabled = preferences[hapticFeedbackEnabledKey] ?: true,
                autoCleanNotesEnabled = preferences[autoCleanNotesEnabledKey] ?: true,
                highlightPeersEnabled = preferences[highlightPeersEnabledKey] ?: true,
                highlightSameNumbersEnabled = preferences[highlightSameNumbersEnabledKey] ?: true,
                defaultInputMode = InputMode.fromNameOrDefault(
                    value = preferences[defaultInputModeKey],
                    default = InputMode.CELL_FIRST,
                ),
            )
        }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[themeModeKey] = mode.name
        }
    }

    override suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[hapticFeedbackEnabledKey] = enabled
        }
    }

    override suspend fun setAutoCleanNotesEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[autoCleanNotesEnabledKey] = enabled
        }
    }

    override suspend fun setHighlightPeersEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[highlightPeersEnabledKey] = enabled
        }
    }

    override suspend fun setHighlightSameNumbersEnabled(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[highlightSameNumbersEnabledKey] = enabled
        }
    }

    override suspend fun setDefaultInputMode(mode: InputMode) {
        dataStore.edit { preferences ->
            preferences[defaultInputModeKey] = mode.name
        }
    }
}
