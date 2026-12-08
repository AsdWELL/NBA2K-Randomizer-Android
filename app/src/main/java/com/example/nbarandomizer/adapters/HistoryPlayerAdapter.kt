package com.example.nbarandomizer.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.nbarandomizer.R
import com.example.nbarandomizer.callbacks.PlayerDiffCallback
import com.example.nbarandomizer.databinding.ItemHistoryPlayerSlotBinding
import com.example.nbarandomizer.listeners.IPlayerDetailsListener
import com.example.nbarandomizer.models.Game
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.ui.components.PlayerRowCardView
import com.example.nbarandomizer.viewModels.HistoryViewModel

internal data class HistoryPlayerSlot(val gameIndex: Int, val slotIndex: Int, val players: List<Player>)

internal class HistoryPlayerAdapter(
    private val listener: IPlayerDetailsListener,
    private val historyViewModel: HistoryViewModel
) : ListAdapter<HistoryPlayerSlot, RecyclerView.ViewHolder>(SlotDiffCallback()) {
    private companion object {
        const val PLAYER = 0
        const val REPLACEMENT_PAGER = 1

        fun bindCard(card: PlayerRowCardView, player: Player, listener: IPlayerDetailsListener) {
            card.bind(player)
            card.root.transitionName = "history_player_${player.id}"
            card.root.setOnLongClickListener {
                listener.showPlayerDetails(player, it)
                true
            }
        }
    }

    fun submitGame(game: Game, gameIndex: Int) {
        submitList(game.playerChains().mapIndexed { slotIndex, players ->
            HistoryPlayerSlot(gameIndex, slotIndex, players)
        })
    }

    override fun getItemViewType(position: Int): Int =
        if (getItem(position).players.size > 1) REPLACEMENT_PAGER else PLAYER

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val resources = parent.resources
        val cardHeight = maxOf(
            resources.getDimensionPixelSize(R.dimen.history_player_content_height),
            resources.getDimensionPixelSize(R.dimen.history_player_scaled_content_height)
        )
        val container = ItemHistoryPlayerSlotBinding.inflate(LayoutInflater.from(parent.context), parent, false).root
        container.updateLayoutParams<ViewGroup.LayoutParams> { height = cardHeight }
        return if (viewType == REPLACEMENT_PAGER) ReplacementPagerHolder(container) else SinglePlayerHolder(container)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val slot = getItem(position)
        when (holder) {
            is ReplacementPagerHolder -> {
                val page = historyViewModel.selectedPage(slot.gameIndex, slot.slotIndex)
                holder.bind(slot.players, page, listener) { selected ->
                    historyViewModel.selectPage(slot.gameIndex, slot.slotIndex, selected)
                }
            }
            is SinglePlayerHolder -> holder.bind(slot.players.single(), listener)
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is ReplacementPagerHolder) holder.recycle()
        super.onViewRecycled(holder)
    }

    private class SinglePlayerHolder(container: FrameLayout) : RecyclerView.ViewHolder(container) {
        private val card = PlayerRowCardView(container, PlayerRowCardView.Mode.HISTORY).also {
            container.addView(it.root)
        }

        fun bind(player: Player, listener: IPlayerDetailsListener) {
            bindCard(card, player, listener)
        }
    }

    private class ReplacementPagerHolder(container: FrameLayout) : RecyclerView.ViewHolder(container) {
        private val pager = ViewPager2(container.context).apply {
            isSaveEnabled = false
            container.addView(this, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }
        private var saveSelectedPage: ((Int) -> Unit)? = null

        init {
            pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    saveSelectedPage?.invoke(position)
                }
            })
        }

        fun bind(players: List<Player>, selectedPage: Int?, listener: IPlayerDetailsListener, savePage: (Int) -> Unit) {
            saveSelectedPage = null
            val lastPage = players.lastIndex
            val page = selectedPage?.coerceIn(0, lastPage) ?: lastPage
            pager.adapter = ReplacementPagesAdapter(players, listener) { pager.setCurrentItem(it, true) }
            pager.setCurrentItem(page, false)
            saveSelectedPage = savePage
        }

        fun recycle() {
            saveSelectedPage = null
            pager.adapter = null
        }
    }

    private class ReplacementPagesAdapter(
        private val players: List<Player>,
        private val listener: IPlayerDetailsListener,
        private val showPage: (Int) -> Unit
    ) : RecyclerView.Adapter<ReplacementPageHolder>() {
        override fun getItemCount() = players.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ReplacementPageHolder(
            PlayerRowCardView(parent, PlayerRowCardView.Mode.HISTORY, showHistoryArrows = true)
        )

        override fun onBindViewHolder(holder: ReplacementPageHolder, position: Int) {
            bindCard(holder.card, players[position], listener)
            holder.card.bindReplacementNavigation(position > 0, position < players.lastIndex) { step ->
                val current = holder.bindingAdapterPosition
                if (current != RecyclerView.NO_POSITION && current + step in players.indices) {
                    showPage(current + step)
                }
            }
        }
    }

    private class ReplacementPageHolder(val card: PlayerRowCardView) : RecyclerView.ViewHolder(card.root)

    private class SlotDiffCallback : DiffUtil.ItemCallback<HistoryPlayerSlot>() {
        private val playerDiff = PlayerDiffCallback()

        override fun areItemsTheSame(oldItem: HistoryPlayerSlot, newItem: HistoryPlayerSlot): Boolean =
            oldItem.gameIndex == newItem.gameIndex && oldItem.slotIndex == newItem.slotIndex

        override fun areContentsTheSame(oldItem: HistoryPlayerSlot, newItem: HistoryPlayerSlot): Boolean =
            oldItem.players.size == newItem.players.size && oldItem.players.indices.all { index ->
                playerDiff.areContentsTheSame(oldItem.players[index], newItem.players[index])
            }
    }
}
