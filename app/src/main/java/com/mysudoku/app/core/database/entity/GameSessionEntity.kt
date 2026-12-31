package com.mysudoku.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "game_sessions")
data class GameSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int = ACTIVE_SESSION_ID,
    @ColumnInfo(name = "mode")
    val mode: String,
    @ColumnInfo(name = "difficulty")
    val difficulty: String?,
    @ColumnInfo(name = "initial_board_state")
    val initialBoardState: String,
    @ColumnInfo(name = "board_state")
    val boardState: String,
    @ColumnInfo(name = "solution_state")
    val solutionState: String,
    @ColumnInfo(name = "notes_state")
    val notesState: String = "",
    @ColumnInfo(name = "undo_stack_state")
    val undoStackState: String = "",
    @ColumnInfo(name = "elapsed_seconds")
    val elapsedSeconds: Long = 0L,
    @ColumnInfo(name = "mistakes")
    val mistakes: Int = 0,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
) {
    companion object {
        const val ACTIVE_SESSION_ID = 1
    }
}
