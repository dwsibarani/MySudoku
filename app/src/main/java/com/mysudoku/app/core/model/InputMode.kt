package com.mysudoku.app.core.model

enum class InputMode(val displayName: String) {
    CELL_FIRST("Cell-First"),
    NUMBER_FIRST("Number-First");

    companion object {
        fun fromNameOrDefault(
            value: String?,
            default: InputMode = CELL_FIRST,
        ): InputMode {
            val normalized = value?.trim() ?: return default
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: default
        }
    }
}
