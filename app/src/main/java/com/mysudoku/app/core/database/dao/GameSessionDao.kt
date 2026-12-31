package com.mysudoku.app.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mysudoku.app.core.database.entity.GameSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GameSessionDao {

    @Query("SELECT * FROM game_sessions ORDER BY updated_at_epoch_ms DESC LIMIT 1")
    fun observeLatestSession(): Flow<GameSessionEntity?>

    @Query("SELECT * FROM game_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Int = GameSessionEntity.ACTIVE_SESSION_ID): GameSessionEntity?

    @Upsert
    suspend fun upsertSession(session: GameSessionEntity)

    @Query("DELETE FROM game_sessions WHERE id = :id")
    suspend fun deleteSession(id: Int = GameSessionEntity.ACTIVE_SESSION_ID)
}
