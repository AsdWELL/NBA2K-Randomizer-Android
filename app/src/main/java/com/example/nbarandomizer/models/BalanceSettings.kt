package com.example.nbarandomizer.models

import kotlin.math.abs

internal data class BalanceThresholds(
    val overall: Int = 4,
    val threePoint: Int = 7,
    val dunk: Int = 7
)

internal data class BalanceSettings(
    val initialThresholds: BalanceThresholds = BalanceThresholds(),
    val retries: Int = 3,
    val relaxationStep: Int = 1,
    val maxAverageOverallDifference: Int = 2
) {
    fun allowsTeamOverallDifference(firstTotal: Int, secondTotal: Int, teamSize: Int): Boolean =
        teamSize == 1 || abs(firstTotal - secondTotal) <= maxAverageOverallDifference * teamSize

    fun thresholdsFor(attempt: Int): BalanceThresholds {
        val extra = attempt * relaxationStep
        return BalanceThresholds(
            overall = initialThresholds.overall + extra,
            threePoint = initialThresholds.threePoint + extra,
            dunk = initialThresholds.dunk + extra
        )
    }
}
