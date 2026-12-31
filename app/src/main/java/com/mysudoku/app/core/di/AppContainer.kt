package com.mysudoku.app.core.di

import android.content.Context
import com.mysudoku.app.core.database.SudokuDatabase
import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.preferences.DataStoreThemePreferences
import com.mysudoku.app.core.preferences.ThemePreferences

interface AppContainer {
    val themePreferences: ThemePreferences
    val database: SudokuDatabase
    val gameSessionDao: GameSessionDao
    val gameHistoryDao: GameHistoryDao
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext: Context = context.applicationContext

    override val themePreferences: ThemePreferences by lazy {
        DataStoreThemePreferences(appContext)
    }

    override val database: SudokuDatabase by lazy {
        SudokuDatabase.create(appContext)
    }

    override val gameSessionDao: GameSessionDao by lazy {
        database.gameSessionDao()
    }

    override val gameHistoryDao: GameHistoryDao by lazy {
        database.gameHistoryDao()
    }
}
