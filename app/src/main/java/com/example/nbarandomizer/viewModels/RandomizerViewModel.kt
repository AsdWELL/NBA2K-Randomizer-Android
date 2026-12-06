package com.example.nbarandomizer.viewModels

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.nbarandomizer.extensions.generateCompleteTeams
import com.example.nbarandomizer.extensions.generateTeams
import com.example.nbarandomizer.extensions.getNextPlayer
import com.example.nbarandomizer.extensions.getNextPlayerByPosition
import com.example.nbarandomizer.extensions.randomize
import com.example.nbarandomizer.exceptions.PlayerNotFoundException
import com.example.nbarandomizer.models.BalanceThresholds
import com.example.nbarandomizer.models.History
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.models.Position
import com.example.nbarandomizer.services.BalancedTeamGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RandomizerViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private companion object {
        const val TWO_TEAMS = "twoTeams"
        const val BALANCED_MODE = "balancedMode"
    }

    var playersCount = 1
    var twoTeams: Boolean
        get() = savedState[TWO_TEAMS] ?: false
        set(value) {
            savedState[TWO_TEAMS] = value
            if (!value) balancedMode = false
        }
    var balancedMode: Boolean
        get() = twoTeams && savedState.get<Boolean>(BALANCED_MODE) == true
        set(value) {
            savedState[BALANCED_MODE] = twoTeams && value
        }

    private val _selectedPositions = mutableListOf<Position>()
    val selectedPositions: List<Position> get() = _selectedPositions.toList()

    private val _remainingPlayers = MutableLiveData<List<Player>>(emptyList())
    val remainingPlayers: LiveData<List<Player>> = _remainingPlayers

    private val _currentTeam = MutableLiveData<List<Player>>(emptyList())
    val currentTeam: LiveData<List<Player>> = _currentTeam

    var teamsCount = 1
        private set

    val history = History()

    private val balancedTeamGenerator = BalancedTeamGenerator()
    private var rosterRevision: Int? = null
    private var sessionRevision = 0
    private var teamPositions: List<Position> = emptyList()
    private var teamThresholds: BalanceThresholds? = null

    fun selectPosition(position: Position, selected: Boolean) {
        if (selected && position !in _selectedPositions) _selectedPositions.add(position)
        if (!selected) _selectedPositions.remove(position)
    }

    fun onRosterChanged(roster: List<Player>, revision: Int) {
        if (rosterRevision != revision) {
            rosterRevision = revision
            reset()
        } else {
            sessionRevision++
            _remainingPlayers.value = _remainingPlayers.value.orEmpty().map { roster[it.id] }
            _currentTeam.value = _currentTeam.value.orEmpty().map { roster[it.id] }
            history.updatePlayers(roster)
        }
    }

    suspend fun generate(roster: MutableList<Player>) {
        require(_selectedPositions.isEmpty() || _selectedPositions.size == playersCount) {
            "Хуйня"
        }

        val startNewSession = _remainingPlayers.value.orEmpty().isEmpty()
        val pool = if (startNewSession) roster.randomize()
            else _remainingPlayers.value.orEmpty().toMutableList()
        val count = if (twoTeams) 2 else 1
        val positions = selectedPositions
        val size = playersCount
        val balance = balancedMode
        val revision = sessionRevision
        val balancedLineup = if (balance) {
            val lineup = withContext(Dispatchers.Default) {
                balancedTeamGenerator.generate(pool, size, positions)
            }
            if (sessionRevision != revision || !balancedMode ||
                playersCount != size || selectedPositions != positions
            ) {
                throw CancellationException()
            }
            checkNotNull(lineup) { "Не удалось собрать балансные команды из оставшихся игроков" }
        } else null

        val players = when {
            balancedLineup != null -> balancedLineup.players.toMutableList().also { lineup ->
                val usedIds = lineup.mapTo(mutableSetOf()) { it.id }
                pool.removeAll { it.id in usedIds }
            }
            size == 1 -> MutableList(count) {
                if (positions.isEmpty()) pool.getNextPlayer()
                else pool.getNextPlayerByPosition(positions.first())
            }
            positions.isNotEmpty() -> pool.generateCompleteTeams(positions, count)
            else -> pool.generateTeams(size, count).toMutableList()
        }

        sessionRevision++
        if (startNewSession) history.clear()
        history.addPlayers(players, count)
        teamsCount = count
        teamPositions = balancedLineup?.positions ?: positions
        teamThresholds = balancedLineup?.thresholds
        _remainingPlayers.value = pool
        _currentTeam.value = players.toList()
    }

    fun replacePlayer(position: Int) {
        val team = _currentTeam.value.orEmpty().toMutableList()
        require(position in team.indices) { "Игрок не найден в текущем составе" }
        val pool = _remainingPlayers.value.orEmpty().toMutableList()
        val thresholds = teamThresholds
        val player = when {
            thresholds != null -> {
                val role = teamPositions[position / teamsCount]
                val replacement = balancedTeamGenerator.findReplacement(pool, team, position, role, thresholds)
                    ?: throw PlayerNotFoundException("подходящей позицией и рейтингами для балансной замены")
                pool.remove(replacement)
                replacement
            }
            teamPositions.isEmpty() -> pool.getNextPlayer()
            else -> pool.getNextPlayerByPosition(teamPositions[position / teamsCount])
        }

        sessionRevision++
        history.addPlayerReplacementToLastGame(position, player)
        team[position] = player
        _remainingPlayers.value = pool
        _currentTeam.value = team
    }

    fun reset() {
        sessionRevision++
        _remainingPlayers.value = emptyList()
        _currentTeam.value = emptyList()
        teamPositions = emptyList()
        teamThresholds = null
        history.clear()
    }
}
