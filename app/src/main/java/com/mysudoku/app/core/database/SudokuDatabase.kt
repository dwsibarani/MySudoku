package com.mysudoku.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.mysudoku.app.core.database.dao.GameHistoryDao
import com.mysudoku.app.core.database.dao.GameSessionDao
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.database.entity.GameSessionEntity

@Database(
    entities = [
        GameSessionEntity::class,
        GameHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SudokuDatabase : RoomDatabase() {

    abstract fun gameSessionDao(): GameSessionDao

    abstract fun gameHistoryDao(): GameHistoryDao

    companion object {
        const val DATABASE_NAME = "mysudoku.db"

        fun create(context: Context): SudokuDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                SudokuDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
