package com.example.nbarandomizer.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ItemGameBinding
import com.example.nbarandomizer.listeners.IPlayerDetailsListener
import com.example.nbarandomizer.models.Game
import com.example.nbarandomizer.viewModels.HistoryViewModel

class HistoryViewHolder(
    private val binding: ItemGameBinding,
    private val sharedRecycledPool: RecyclerView.RecycledViewPool,
    listener: IPlayerDetailsListener,
    historyViewModel: HistoryViewModel
) : RecyclerView.ViewHolder(binding.root) {
    private val singleGameAdapter = HistoryPlayerAdapter(listener, historyViewModel)

    private val gridLayoutManager = GridLayoutManager(itemView.context, 1).apply {
        isItemPrefetchEnabled = true
        initialPrefetchItemCount = 6
    }

    init {
        setupRecyclerView()
        binding.firstTeamLabel.root.text = itemView.context.getString(R.string.history_team_number, 1)
        binding.secondTeamLabel.root.text = itemView.context.getString(R.string.history_team_number, 2)
    }

    private fun setupRecyclerView() {
        with(binding.gamesRecyclerView) {
            itemAnimator = null
            setRecycledViewPool(sharedRecycledPool)
            layoutManager = gridLayoutManager
            adapter = singleGameAdapter
        }
    }

    fun bind(game: Game, index: Int) {
        singleGameAdapter.submitGame(game, index)
        gridLayoutManager.spanCount = game.teamsCount

        binding.gameLabel.text = itemView.context.getString(R.string.history_game_number, index + 1)
        binding.teamsCountLabel.text = itemView.resources.getQuantityString(
            R.plurals.history_teams_count, game.teamsCount, game.teamsCount
        )
        binding.teamLabels.visibility = if (game.teamsCount > 1) View.VISIBLE else View.GONE
    }
}

class HistoryAdapter(
    private val listener: IPlayerDetailsListener,
    private val historyViewModel: HistoryViewModel
) : RecyclerView.Adapter<HistoryViewHolder>() {
    lateinit var games: List<Game>

    private val sharedPool = RecyclerView.RecycledViewPool().apply {
        setMaxRecycledViews(0, 100)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemGameBinding.inflate(inflater, parent, false)

        return HistoryViewHolder(binding, sharedPool, listener, historyViewModel)
    }

    override fun getItemCount(): Int {
        return games.size
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(games[position], position)
    }
}
