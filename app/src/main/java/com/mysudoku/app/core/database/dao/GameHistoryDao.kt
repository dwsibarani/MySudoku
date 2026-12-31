package com.mysudoku.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GameHistoryDao {

    @Query("SELECT * FROM game_history ORDER BY completed_at_epoch_ms DESC")
    fun observeAllHistory(): Flow<List<GameHistoryEntity>>

    @Insert
    suspend fun insertHistory(entry: GameHistoryEntity): Long

    @Query("DELETE FROM game_history")
    suspend fun clearAllHistory()
}
