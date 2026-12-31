package com.mysudoku.app.core.di

import android.content.Context
import com.mysudoku.app.core.database.GameSessionRepository
import com.mysudoku.app.core.database.RoomGameSessionRepository
import com.mysudoku.app.core.database.SudokuDatabase
import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.preferences.DataStoreAppPreferences
import com.mysudoku.app.core.preferences.GameplayPreferencesStore
import com.mysudoku.app.core.preferences.ThemePreferences
import com.mysudoku.app.feature.game.domain.classic.ClassicHumanSolver
import com.mysudoku.app.feature.game.domain.classic.ClassicPuzzleGenerator
import com.mysudoku.app.feature.game.domain.classic.ClassicSmartHintEngine
import com.mysudoku.app.feature.game.domain.classic.FastBitmaskSolver
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6BitmaskSolver
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6PuzzleGenerator
import com.mysudoku.app.feature.game.domain.fast6x6.Fast6x6SmartHintEngine
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuBitmaskSolver
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuPuzzleGenerator
import com.mysudoku.app.feature.game.domain.hexadoku.HexadokuSmartHintEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

interface AppContainer {
    val themePreferences: ThemePreferences
    val gameplayPreferencesStore: GameplayPreferencesStore
    val database: SudokuDatabase
    val gameSessionDao: GameSessionDao
    val gameHistoryDao: GameHistoryDao
    val gameSessionRepository: GameSessionRepository
    val appBackgroundEvents: SharedFlow<Unit>
    val classicPuzzleGenerator: ClassicPuzzleGenerator
    val classicSmartHintEngine: ClassicSmartHintEngine
    val fast6x6PuzzleGenerator: Fast6x6PuzzleGenerator
    val fast6x6SmartHintEngine: Fast6x6SmartHintEngine
    val hexadokuPuzzleGenerator: HexadokuPuzzleGenerator
    val hexadokuSmartHintEngine: HexadokuSmartHintEngine

    fun notifyAppBackgrounded()
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val appContext: Context = context.applicationContext

    private val appPreferences: DataStoreAppPreferences by lazy {
        DataStoreAppPreferences(appContext)
    }

    private val persistenceScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val _appBackgroundEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val fastBitmaskSolver: FastBitmaskSolver by lazy {
        FastBitmaskSolver()
    }

    private val classicHumanSolver: ClassicHumanSolver by lazy {
        ClassicHumanSolver(fastBitmaskSolver)
    }

    private val fast6x6BitmaskSolver: Fast6x6BitmaskSolver by lazy {
        Fast6x6BitmaskSolver()
    }

    private val hexadokuBitmaskSolver: HexadokuBitmaskSolver by lazy {
        HexadokuBitmaskSolver()
    }

    override val themePreferences: ThemePreferences
        get() = appPreferences

    override val gameplayPreferencesStore: GameplayPreferencesStore
        get() = appPreferences

    override val database: SudokuDatabase by lazy {
        SudokuDatabase.create(appContext)
    }

    override val gameSessionDao: GameSessionDao by lazy {
        database.gameSessionDao()
    }

    override val gameHistoryDao: GameHistoryDao by lazy {
        database.gameHistoryDao()
    }

    override val gameSessionRepository: GameSessionRepository by lazy {
        RoomGameSessionRepository(
            gameSessionDao = gameSessionDao,
            gameHistoryDao = gameHistoryDao,
            applicationScope = persistenceScope,
        )
    }

    override val appBackgroundEvents: SharedFlow<Unit> = _appBackgroundEvents.asSharedFlow()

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

    override val fast6x6PuzzleGenerator: Fast6x6PuzzleGenerator by lazy {
        Fast6x6PuzzleGenerator(bitmaskSolver = fast6x6BitmaskSolver)
    }

    override val fast6x6SmartHintEngine: Fast6x6SmartHintEngine by lazy {
        Fast6x6SmartHintEngine(bitmaskSolver = fast6x6BitmaskSolver)
    }

    override val hexadokuPuzzleGenerator: HexadokuPuzzleGenerator by lazy {
        HexadokuPuzzleGenerator(bitmaskSolver = hexadokuBitmaskSolver)
    }

    override val hexadokuSmartHintEngine: HexadokuSmartHintEngine by lazy {
        HexadokuSmartHintEngine(bitmaskSolver = hexadokuBitmaskSolver)
    }

    override fun notifyAppBackgrounded() {
        _appBackgroundEvents.tryEmit(Unit)
    }
}
