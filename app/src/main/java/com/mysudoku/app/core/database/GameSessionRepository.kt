package com.mysudoku.app.core.database

import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.database.entity.GameSessionEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

interface GameSessionRepository {
    suspend fun loadActiveSession(): GameSessionEntity?
    fun saveActiveSession(entity: GameSessionEntity)
    fun deleteActiveSession()
    fun finalizeSession(history: GameHistoryEntity)
}

class RoomGameSessionRepository(
    private val gameSessionDao: GameSessionDao,
    private val gameHistoryDao: GameHistoryDao,
    applicationScope: CoroutineScope,
) : GameSessionRepository {

    private val operationQueue = Channel<suspend () -> Unit>(capacity = Channel.UNLIMITED)

    init {
        applicationScope.launch {
            for (operation in operationQueue) {
                try {
                    operation()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Keep the FIFO persistence consumer alive if a single write fails.
                }
            }
        }
    }

    override suspend fun loadActiveSession(): GameSessionEntity? {
        val result = CompletableDeferred<GameSessionEntity?>()
        val sendResult = operationQueue.trySend {
            try {
                result.complete(
                    gameSessionDao.getSessionById(GameSessionEntity.ACTIVE_SESSION_ID),
                )
            } catch (t: Throwable) {
                result.completeExceptionally(t)
                if (t is CancellationException) throw t
            }
        }
        if (sendResult.isFailure) {
            return null
        }
        return result.await()
    }

    override fun saveActiveSession(entity: GameSessionEntity) {
        operationQueue.trySend {
            gameSessionDao.upsertSession(entity)
        }
    }

    override fun deleteActiveSession() {
        operationQueue.trySend {
            gameSessionDao.deleteSession(GameSessionEntity.ACTIVE_SESSION_ID)
        }
    }

    override fun finalizeSession(history: GameHistoryEntity) {
        operationQueue.trySend {
            gameSessionDao.deleteSession(GameSessionEntity.ACTIVE_SESSION_ID)
            gameHistoryDao.insertHistory(history)
        }
    }
}
