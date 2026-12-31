package com.mysudoku.app.feature.stats

import androidx.compose.runtime.Immutable
import com.mysudoku.app.core.database.entity.GameHistoryEntity
import com.mysudoku.app.core.model.Difficulty
import com.mysudoku.app.core.model.GameMode
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Immutable
data class StatisticsSummary(
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val winRatePercent: Int = 0,
    val bestTimeSeconds: Long? = null,
    val averageTimeSeconds: Long? = null,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
) {
    val hasGames: Boolean
        get() = gamesPlayed > 0

    fun formattedBestTime(): String = formatDurationOrPlaceholder(bestTimeSeconds)

    fun formattedAverageTime(): String = formatDurationOrPlaceholder(averageTimeSeconds)
}

@Immutable
data class StatisticsUiState(
    val selectedMode: GameMode? = null,
    val selectedDifficulty: Difficulty? = null,
    val summary: StatisticsSummary = StatisticsSummary(),
    val totalStoredGames: Int = 0,
    val isLoaded: Boolean = false,
) {
    val showsDifficultyFilter: Boolean
        get() = selectedMode == GameMode.CLASSIC_9X9

    val canResetStatistics: Boolean
        get() = totalStoredGames > 0
}

fun formatDurationOrPlaceholder(seconds: Long?): String {
    if (seconds == null) return "--:--"
    val safeSeconds = seconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3600L
    val minutes = (safeSeconds % 3600L) / 60L
    val secs = safeSeconds % 60L
    val formattedMinutes = minutes.toString().padStart(2, '0')
    val formattedSeconds = secs.toString().padStart(2, '0')
    return if (hours > 0L) {
        "$hours:$formattedMinutes:$formattedSeconds"
    } else {
        "$formattedMinutes:$formattedSeconds"
    }
}

object StatisticsCalculator {

    fun calculate(
        history: List<GameHistoryEntity>,
        selectedMode: GameMode?,
        selectedDifficulty: Difficulty?,
    ): StatisticsSummary {
        val filtered = history.filter { entry ->
            val matchesMode = selectedMode == null ||
                GameMode.fromNameOrNull(entry.mode) == selectedMode
            val matchesDifficulty = if (
                selectedMode == GameMode.CLASSIC_9X9 && selectedDifficulty != null
            ) {
                Difficulty.fromNameOrNull(entry.difficulty) == selectedDifficulty
            } else {
                true
            }
            matchesMode && matchesDifficulty
        }

        if (filtered.isEmpty()) {
            return StatisticsSummary()
        }

        val chronological = filtered.sortedWith(
            compareBy<GameHistoryEntity> { it.completedAtEpochMs }
                .thenBy { it.id },
        )

        val gamesPlayed = chronological.size
        val wonGames = chronological.filter { it.completed }
        val gamesWon = wonGames.size
        val winRatePercent = ((gamesWon * 100.0) / gamesPlayed).roundToInt()

        val bestTimeSeconds = wonGames.minOfOrNull { it.durationSeconds.coerceAtLeast(0L) }
        val averageTimeSeconds = if (wonGames.isEmpty()) {
            null
        } else {
            val totalWonSeconds = wonGames.sumOf { it.durationSeconds.coerceAtLeast(0L) }
            (totalWonSeconds.toDouble() / wonGames.size).roundToLong()
        }

        var runningStreak = 0
        var bestStreak = 0
        for (entry in chronological) {
            if (entry.completed) {
                runningStreak++
                if (runningStreak > bestStreak) {
                    bestStreak = runningStreak
                }
            } else {
                runningStreak = 0
            }
        }

        return StatisticsSummary(
            gamesPlayed = gamesPlayed,
            gamesWon = gamesWon,
            winRatePercent = winRatePercent,
            bestTimeSeconds = bestTimeSeconds,
            averageTimeSeconds = averageTimeSeconds,
            currentWinStreak = runningStreak,
            bestWinStreak = bestStreak,
        )
    }
}
