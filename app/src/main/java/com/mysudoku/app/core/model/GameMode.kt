package com.mysudoku.app.core.model

enum class GameMode(
    val gridSize: Int,
    val boxRows: Int,
    val boxCols: Int,
    val displayName: String,
    val supportsDifficulty: Boolean,
) {
    CLASSIC_9X9(
        gridSize = 9,
        boxRows = 3,
        boxCols = 3,
        displayName = "Classic 9×9",
        supportsDifficulty = true,
    ),
    FAST_6X6(
        gridSize = 6,
        boxRows = 2,
        boxCols = 3,
        displayName = "Fast 6×6",
        supportsDifficulty = false,
    ),
    HEXADOKU_16X16(
        gridSize = 16,
        boxRows = 4,
        boxCols = 4,
        displayName = "16×16 Hexadoku",
        supportsDifficulty = false,
    );

    val cellCount: Int
        get() = gridSize * gridSize

    companion object {
        fun fromNameOrNull(value: String?): GameMode? {
            val normalized = value?.trim() ?: return null
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        }
    }
}
