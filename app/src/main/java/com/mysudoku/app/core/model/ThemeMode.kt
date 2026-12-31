package com.mysudoku.app.core.model

enum class ThemeMode(val displayName: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED");

    fun next(): ThemeMode = when (this) {
        LIGHT -> DARK
        DARK -> AMOLED
        AMOLED -> LIGHT
    }

    companion object {
        fun fromNameOrDefault(
            value: String?,
            default: ThemeMode = LIGHT,
        ): ThemeMode {
            val normalized = value?.trim() ?: return default
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: default
        }
    }
}
