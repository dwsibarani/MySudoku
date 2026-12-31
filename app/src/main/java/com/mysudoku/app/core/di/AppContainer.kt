package com.mysudoku.app.core.di

import android.content.Context
import com.mysudoku.app.core.database.SudokuDatabase
import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.preferences.DataStoreThemePreferences
import com.mysudoku.app.core.preferences.ThemePreferences
import com.mysudoku.app.feature.game.domain.classic.ClassicHumanSolver
import com.mysudoku.app.feature.game.domain.classic.ClassicPuzzleGenerator
import com.mysudoku.app.feature.game.domain.classic.ClassicSmartHintEngine
import com.mysudoku.app.feature.game.domain.classic.FastBitmaskSolver

interface AppContainer {
    val themePreferences: ThemePreferences
    val database: SudokuDatabase
    val gameSessionDao: GameSessionDao
    val gameHistoryDao: GameHistoryDao
    val classicPuzzleGenerator: ClassicPuzzleGenerator
    val classicSmartHintEngine: ClassicSmartHintEngine
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext: Context = context.applicationContext

    private val fastBitmaskSolver: FastBitmaskSolver by lazy {
        FastBitmaskSolver()
    }

    private val classicHumanSolver: ClassicHumanSolver by lazy {
        ClassicHumanSolver(fastBitmaskSolver)
    }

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

    override val classicPuzzleGenerator: ClassicPuzzleGenerator by lazy {
        ClassicPuzzleGenerator(
            fastSolver = fastBitmaskSolver,
            humanSolver = classicHumanSolver,
        )
    }

    override val classicSmartHintEngine: ClassicSmartHintEngine by lazy {
        ClassicSmartHintEngine(
            humanSolver = classicHumanSolver,
            fastSolver = fastBitmaskSolver,
        )
    }
}
