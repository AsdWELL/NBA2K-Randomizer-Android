package com.example.nbarandomizer.services

import com.example.nbarandomizer.extensions.canPlay
import com.example.nbarandomizer.models.BalanceSettings
import com.example.nbarandomizer.models.BalanceThresholds
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.models.Position
import com.example.nbarandomizer.models.Position.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs

internal class BalancedTeamGenerator(private val settings: BalanceSettings = BalanceSettings()) {
    suspend fun generate(
        pool: List<Player>,
        playersCount: Int,
        selectedPositions: List<Position>
    ): BalancedLineup? {
        if (pool.size < playersCount * 2) return null

        val layouts = if (selectedPositions.isEmpty()) defaultLayouts(playersCount)
            else listOf(selectedPositions)
        val players = pool.shuffled()
        val context = currentCoroutineContext()

        for (attempt in 0..settings.retries) {
            val thresholds = settings.thresholdsFor(attempt)
            for (positions in layouts) {
                context.ensureActive()
                val search = LineupSearch(players, positions, thresholds, settings, context)
                search.find()?.let { return BalancedLineup(it, positions, thresholds) }
            }
        }
        return null
    }

    fun findReplacement(
        pool: List<Player>,
        lineup: List<Player>,
        slot: Int,
        position: Position,
        thresholds: BalanceThresholds
    ): Player? {
        val roleIndex = slot / 2
        val replaceFirstTeam = slot % 2 == 0
        val firstTeam = lineup.filterIndexed { index, _ -> index % 2 == 0 }.toMutableList()
        val secondTeam = lineup.filterIndexed { index, _ -> index % 2 == 1 }.toMutableList()
        val updatedTeam = if (replaceFirstTeam) firstTeam else secondTeam
        val opponent = if (replaceFirstTeam) secondTeam[roleIndex] else firstTeam[roleIndex]
        val profileOptions = IntArray(secondTeam.size)

        return pool.firstOrNull { candidate ->
            if (!candidate.canPlay(position) || !candidate.matchesOverall(opponent, thresholds)) {
                return@firstOrNull false
            }
            updatedTeam[roleIndex] = candidate
            val firstOverall = firstTeam.sumOf { it.overall.value }
            val secondOverall = secondTeam.sumOf { it.overall.value }
            if (!settings.allowsTeamOverallDifference(firstOverall, secondOverall, firstTeam.size)) {
                return@firstOrNull false
            }
            for (index in secondTeam.indices) {
                profileOptions[index] = secondTeam[index].profileOptions(firstTeam, thresholds)
            }
            canAssignProfiles(profileOptions, profileOptions.size)
        }
    }

    private fun defaultLayouts(playersCount: Int): List<List<Position>> {
        val backcourt = listOf(PG, SG)
        val wing = listOf(SF)
        val big = listOf(PF, C)
        val roles = when (playersCount) {
            1 -> listOf(Position.entries)
            2 -> listOf(backcourt + wing, big)
            3 -> listOf(backcourt, wing, big)
            4 -> listOf(backcourt, wing, listOf(PF), listOf(C))
            5 -> Position.entries.map { listOf(it) }
            else -> error("Недопустимый размер команды")
        }
        return roles.fold(listOf(emptyList<Position>())) { layouts, role ->
            layouts.flatMap { layout -> role.map { position -> layout + position } }
        }.shuffled()
    }

    private class LineupSearch(
        private val players: List<Player>,
        private val positions: List<Position>,
        private val thresholds: BalanceThresholds,
        private val settings: BalanceSettings,
        private val context: CoroutineContext
    ) {
        private val eligiblePlayers = positions.map { position ->
            players.indices.filter { players[it].canPlay(position) }
        }
        private val opponents = eligiblePlayers.map { eligible ->
            Array(players.size) { first ->
                eligible.filter { second ->
                    first != second && players[first].matchesOverall(players[second], thresholds)
                }.toIntArray()
            }
        }
        private val profileNeighbors = Array(players.size) { first ->
            players.indices.filter { second ->
                first != second && players[first].matchesProfile(players[second], thresholds)
            }.toIntArray()
        }
        private val available = BooleanArray(players.size) { player ->
            eligiblePlayers.indices.any { slot ->
                player in eligiblePlayers[slot] && opponents[slot][player].isNotEmpty()
            }
        }
        private val anchors = eligiblePlayers.mapIndexed { slot, eligible ->
            eligible.filter { player ->
                available[player] && opponents[slot][player].any { available[it] } &&
                    profileNeighbors[player].any { available[it] }
            }
        }
        private val firstOrder = positions.indices.sortedBy { anchors[it].size }
        private val firstTeam = IntArray(positions.size)
        private val secondTeam = IntArray(positions.size)
        private val used = BooleanArray(players.size)

        fun find(): List<Player>? {
            if (anchors.any { it.isEmpty() } || !selectFirst(0)) return null
            // The team grid and history store both players of each position next to each other.
            return positions.indices.flatMap { listOf(players[firstTeam[it]], players[secondTeam[it]]) }
        }

        private fun selectFirst(depth: Int): Boolean {
            context.ensureActive()
            if (depth == positions.size) return completeSecondTeam()

            val slot = firstOrder[depth]
            for (player in anchors[slot]) {
                if (used[player]) continue
                firstTeam[slot] = player
                used[player] = true
                val hasOpponents = (0..depth).all { assigned ->
                    val assignedSlot = firstOrder[assigned]
                    opponents[assignedSlot][firstTeam[assignedSlot]].any { available[it] && !used[it] }
                }
                if (hasOpponents && hasProfilePartners(depth + 1) && selectFirst(depth + 1)) return true
                used[player] = false
            }
            return false
        }

        private fun hasProfilePartners(count: Int): Boolean {
            // Even before both lineups are known, each chosen profile needs a distinct free player.
            fun assign(depth: Int): Boolean {
                if (depth == count) return true
                val player = firstTeam[firstOrder[depth]]
                for (partner in profileNeighbors[player]) {
                    if (!available[partner] || used[partner]) continue
                    used[partner] = true
                    val found = assign(depth + 1)
                    used[partner] = false
                    if (found) return true
                }
                return false
            }
            return assign(0)
        }

        private fun completeSecondTeam(): Boolean {
            val profileOptions = IntArray(players.size)
            firstTeam.forEachIndexed { index, player ->
                for (candidate in profileNeighbors[player]) {
                    if (available[candidate] && !used[candidate]) {
                        profileOptions[candidate] = profileOptions[candidate] or (1 shl index)
                    }
                }
            }
            val candidates = positions.indices.map { slot ->
                opponents[slot][firstTeam[slot]].filter { profileOptions[it] != 0 }
            }
            val profilesBySlot = IntArray(positions.size) { slot ->
                candidates[slot].fold(0) { options, candidate -> options or profileOptions[candidate] }
            }
            if (!canAssignProfiles(profilesBySlot, positions.size)) return false

            val order = positions.indices.sortedBy { candidates[it].size }
            val selectedProfiles = IntArray(positions.size)
            val firstOverall = firstTeam.sumOf { players[it].overall.value }
            fun selectSecond(depth: Int, secondOverall: Int): Boolean {
                context.ensureActive()
                if (depth == positions.size) {
                    return settings.allowsTeamOverallDifference(firstOverall, secondOverall, positions.size)
                }

                val slot = order[depth]
                for (candidate in candidates[slot]) {
                    if (used[candidate]) continue
                    selectedProfiles[depth] = profileOptions[candidate]
                    if (!canAssignProfiles(selectedProfiles, depth + 1)) continue
                    secondTeam[slot] = candidate
                    used[candidate] = true
                    if (selectSecond(depth + 1, secondOverall + players[candidate].overall.value)) return true
                    used[candidate] = false
                }
                return false
            }
            return selectSecond(0, 0)
        }
    }
}

internal data class BalancedLineup(
    val players: List<Player>,
    val positions: List<Position>,
    val thresholds: BalanceThresholds
)

private fun Player.matchesOverall(other: Player, thresholds: BalanceThresholds): Boolean =
    abs(overall.value - other.overall.value) <= thresholds.overall

private fun Player.matchesProfile(other: Player, thresholds: BalanceThresholds): Boolean =
    abs(threePointRating.value - other.threePointRating.value) <= thresholds.threePoint &&
        abs(dunkRating.value - other.dunkRating.value) <= thresholds.dunk

private fun Player.profileOptions(profiles: List<Player>, thresholds: BalanceThresholds): Int {
    var options = 0
    profiles.forEachIndexed { index, player ->
        if (matchesProfile(player, thresholds)) {
            options = options or (1 shl index)
        }
    }
    return options
}

// Each bit represents a distinct player profile, including when two players have equal ratings.
private fun canAssignProfiles(options: IntArray, count: Int): Boolean {
    fun assign(index: Int, usedProfiles: Int): Boolean {
        if (index == count) return true
        var available = options[index] and usedProfiles.inv()
        while (available != 0) {
            val profile = Integer.lowestOneBit(available)
            if (assign(index + 1, usedProfiles or profile)) return true
            available = available xor profile
        }
        return false
    }
    return assign(0, 0)
}
