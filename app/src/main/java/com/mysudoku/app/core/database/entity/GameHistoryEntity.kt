package com.mysudoku.app.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "game_history",
    indices = [
        Index(value = ["mode", "difficulty"]),
        Index(value = ["completed_at_epoch_ms"]),
    ],
)
data class GameHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "mode")
    val mode: String,
    @ColumnInfo(name = "difficulty")
    val difficulty: String?,
    @ColumnInfo(name = "completed")
    val completed: Boolean,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Long,
    @ColumnInfo(name = "mistakes")
    val mistakes: Int,
    @ColumnInfo(name = "completed_at_epoch_ms")
    val completedAtEpochMs: Long,
)
