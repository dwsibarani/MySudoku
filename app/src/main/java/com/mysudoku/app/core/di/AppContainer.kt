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

    override fun notifyAppBackgrounded() {
        _appBackgroundEvents.tryEmit(Unit)
    }
}
