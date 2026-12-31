package com.mysudoku.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThemeModeTest {

    @Test
    fun nextCyclesThroughLightDarkAmoledAndBackToLight() {
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.AMOLED, ThemeMode.DARK.next())
        assertEquals(ThemeMode.LIGHT, ThemeMode.AMOLED.next())
    }

    @Test
    fun fromNameOrDefaultParsesCaseInsensitiveNames() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromNameOrDefault("Light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromNameOrDefault("dark"))
        assertEquals(ThemeMode.AMOLED, ThemeMode.fromNameOrDefault("AMOLED"))
        assertEquals(ThemeMode.AMOLED, ThemeMode.fromNameOrDefault("  amoled  "))
    }

    @Test
    fun fromNameOrDefaultReturnsDefaultOnNullOrUnknown() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromNameOrDefault(null))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromNameOrDefault("UNKNOWN"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromNameOrDefault(""))
        assertEquals(
            ThemeMode.DARK,
            ThemeMode.fromNameOrDefault("invalid", default = ThemeMode.DARK),
        )
        assertEquals(
            ThemeMode.AMOLED,
            ThemeMode.fromNameOrDefault(null, default = ThemeMode.AMOLED),
        )
    }

    @Test
    fun gameModeCellCountAndParsingWorkSafely() {
        assertEquals(81, GameMode.CLASSIC_9X9.cellCount)
        assertEquals(36, GameMode.FAST_6X6.cellCount)
        assertEquals(256, GameMode.HEXADOKU_16X16.cellCount)

        assertEquals(GameMode.CLASSIC_9X9, GameMode.fromNameOrNull("classic_9x9"))
        assertEquals(GameMode.FAST_6X6, GameMode.fromNameOrNull("FAST_6X6"))
        assertEquals(GameMode.HEXADOKU_16X16, GameMode.fromNameOrNull(" Hexadoku_16x16 "))
        assertNull(GameMode.fromNameOrNull(null))
        assertNull(GameMode.fromNameOrNull("UNKNOWN_MODE"))
    }

    @Test
    fun difficultyParsingWorksSafely() {
        assertEquals(Difficulty.BEGINNER, Difficulty.fromNameOrNull("beginner"))
        assertEquals(Difficulty.MEDIUM, Difficulty.fromNameOrNull("MEDIUM"))
        assertEquals(Difficulty.EXTREME, Difficulty.fromNameOrNull(" Extreme "))
        assertNull(Difficulty.fromNameOrNull(null))
        assertNull(Difficulty.fromNameOrNull("IMPOSSIBLE"))
    }
}
