package com.example.nbarandomizer.ui.components

import androidx.core.content.ContextCompat
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.PlayerCardBinding
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider

class PlayerCardView(private val binding: PlayerCardBinding) {
    val root get() = binding.root
    private val background = TeamCardBackgroundView(
        binding.teamBackground, binding.teamLogo,
        root.resources.getDimension(R.dimen.team_player_card_corner_radius),
        TeamAppearanceProvider.get(root.context)
    )
    private val info = PlayerInfoView(binding.photo, binding.name.root, binding.details.root)
    private val ratings = PlayerRatingsView(
        binding.overallCardView,
        binding.threePtCardView,
        binding.dunkCardView
    )

    init {
        binding.name.root.setTextColor(ContextCompat.getColor(root.context, R.color.roster_player_name))
        binding.details.root.setTextColor(ContextCompat.getColor(root.context, R.color.roster_player_details))
    }

    fun bind(player: Player, displayName: String = player.playerName) {
        root.transitionName = "team_player_${player.id}"
        background.bind(player.team)
        info.bind(player, circleCrop = true, displayName = displayName)
        ratings.bind(player)
    }

    fun onReplace(action: () -> Unit) {
        binding.refreshBtn.setOnClickListener { action() }
    }
}
