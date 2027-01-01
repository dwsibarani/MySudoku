package com.mysudoku.app.core.preferences

import android.app.UiModeManager
import android.content.Context
import android.os.Build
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

object ThemeSplashCache {
    private const val PREFS_NAME = "sudoku_splash_theme_cache"
    private const val KEY_THEME_MODE = "theme_mode"

    fun readCachedThemeMode(context: Context): ThemeMode = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE,
        )
        ThemeMode.fromNameOrDefault(
            value = prefs.getString(KEY_THEME_MODE, null),
            default = ThemeMode.LIGHT,
        )
    }.getOrDefault(ThemeMode.LIGHT)

    fun syncThemeMode(context: Context, mode: ThemeMode) {
        val appContext = context.applicationContext
        runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getString(KEY_THEME_MODE, null) != mode.name) {
                prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val uiModeManager = appContext.getSystemService(UiModeManager::class.java)
                val targetNightMode = when (mode) {
                    ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                    ThemeMode.DARK,
                    ThemeMode.AMOLED -> UiModeManager.MODE_NIGHT_YES
                }
                uiModeManager?.setApplicationNightMode(targetNightMode)
            }
        }
    }
}

typealias DataStoreThemePreferences = DataStoreAppPreferences

private val Context.sudokuPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sudoku_preferences",
)

class DataStoreAppPreferences(
    private val dataStore: DataStore<Preferences>,
    private val appContext: Context? = null,
) : ThemePreferences, GameplayPreferencesStore {

    constructor(context: Context) : this(
        dataStore = context.applicationContext.sudokuPreferencesDataStore,
        appContext = context.applicationContext,
    )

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
        appContext?.let { ThemeSplashCache.syncThemeMode(it, mode) }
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
