package com.example.nbarandomizer.ui.components

import android.view.View
import android.view.ViewGroup
import com.example.nbarandomizer.models.IPlayerBase
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.models.SearchPlayerResult

class PlayerRowView<T : IPlayerBase> private constructor(val root: View, private val bindPlayer: (T) -> Unit) {
    fun bind(player: T) = bindPlayer(player)

    companion object {
        fun roster(parent: ViewGroup): PlayerRowView<Player> {
            val card = PlayerRowCardView(parent, PlayerRowCardView.Mode.ROSTER)
            return PlayerRowView(card.root) { player: Player ->
                card.root.transitionName = "roster_player_${player.id}"
                card.bind(player)
            }
        }

        fun search(parent: ViewGroup): PlayerRowView<SearchPlayerResult> {
            val card = PlayerRowCardView(parent, PlayerRowCardView.Mode.SEARCH)
            return PlayerRowView(card.root) { player: SearchPlayerResult ->
                card.root.transitionName = "search_player_${player.url}"
                card.bind(player)
            }
        }

        fun history(parent: ViewGroup, controlsHeight: Int = 0): PlayerRowView<Player> {
            val card = PlayerRowCardView(parent, PlayerRowCardView.Mode.HISTORY, controlsHeight)
            return PlayerRowView(card.root) { player: Player ->
                card.root.transitionName = "history_player_${player.id}"
                card.bind(player)
            }
        }
    }
}
