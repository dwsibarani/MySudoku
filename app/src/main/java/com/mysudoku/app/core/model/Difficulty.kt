package com.mysudoku.app.core.model

enum class Difficulty(val displayName: String) {
    BEGINNER("Beginner"),
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard"),
    EXPERT("Expert"),
    EXTREME("Extreme");

    companion object {
        fun fromNameOrNull(value: String?): Difficulty? {
            val normalized = value?.trim() ?: return null
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        }
    }
}
