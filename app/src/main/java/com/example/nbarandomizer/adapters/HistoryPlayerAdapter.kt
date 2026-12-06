package com.example.nbarandomizer.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.nbarandomizer.R
import com.example.nbarandomizer.callbacks.PlayerDiffCallback
import com.example.nbarandomizer.databinding.ItemHistoryPlayerPagerBinding
import com.example.nbarandomizer.listeners.IPlayerDetailsListener
import com.example.nbarandomizer.models.Game
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.ui.components.PlayerRowView
import com.example.nbarandomizer.viewModels.HistoryViewModel

internal data class HistoryPlayerSlot(val gameIndex: Int, val slotIndex: Int, val players: List<Player>)

internal class HistoryPlayerAdapter(
    private val listener: IPlayerDetailsListener,
    private val historyViewModel: HistoryViewModel
) : ListAdapter<HistoryPlayerSlot, RecyclerView.ViewHolder>(SlotDiffCallback()) {
    private companion object {
        const val PLAYER = 0
        const val REPLACEMENT_PAGER = 1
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
        val controlsHeight = resources.getDimensionPixelSize(R.dimen.history_player_controls_height)
        val contentHeight = maxOf(
            resources.getDimensionPixelSize(R.dimen.history_player_content_height),
            resources.getDimensionPixelSize(R.dimen.history_player_scaled_content_height)
        )
        val cardHeight = contentHeight + controlsHeight
        if (viewType == REPLACEMENT_PAGER) {
            val binding = ItemHistoryPlayerPagerBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            binding.root.updateLayoutParams<ViewGroup.LayoutParams> { height = cardHeight }
            return ReplacementPagerHolder(binding, controlsHeight)
        }

        val row = PlayerRowView.history(parent)
        val margin = resources.getDimensionPixelSize(R.dimen.history_player_card_margin)
        row.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            height = cardHeight
            setMargins(margin, margin, margin, margin)
            marginStart = margin
            marginEnd = margin
        }
        return SinglePlayerHolder(row)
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

    private class SinglePlayerHolder(private val row: PlayerRowView<Player>) : RecyclerView.ViewHolder(row.root) {
        fun bind(player: Player, listener: IPlayerDetailsListener) {
            row.bind(player)
            itemView.setOnLongClickListener {
                listener.showPlayerDetails(player, it)
                true
            }
        }
    }

    private class ReplacementPagerHolder(
        private val binding: ItemHistoryPlayerPagerBinding,
        private val controlsHeight: Int
    ) : RecyclerView.ViewHolder(binding.root) {
        private var saveSelectedPage: ((Int) -> Unit)? = null
        private var lastPage = 0

        init {
            binding.previousPlayer.setOnClickListener {
                binding.playerPager.setCurrentItem(binding.playerPager.currentItem - 1, true)
            }
            binding.nextPlayer.setOnClickListener {
                binding.playerPager.setCurrentItem(binding.playerPager.currentItem + 1, true)
            }
            binding.playerPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    updateControls(position)
                    saveSelectedPage?.invoke(position)
                }
            })
        }

        fun bind(players: List<Player>, selectedPage: Int?, listener: IPlayerDetailsListener, savePage: (Int) -> Unit) {
            saveSelectedPage = null
            lastPage = players.lastIndex
            val page = selectedPage?.coerceIn(0, lastPage) ?: lastPage
            val adapter = PlayerRowAdapter.history(listener, controlsHeight)
            adapter.submitList(players)
            binding.playerPager.adapter = adapter
            binding.playerPager.setCurrentItem(page, false)
            binding.replacementsCount.text = itemView.context.getString(R.string.history_replacements_count, lastPage)
            updateControls(page)
            saveSelectedPage = savePage
        }

        fun recycle() {
            saveSelectedPage = null
            binding.playerPager.adapter = null
        }

        private fun updateControls(page: Int) {
            binding.previousPlayer.isEnabled = page > 0
            binding.previousPlayer.alpha = if (binding.previousPlayer.isEnabled) 1f else 0.38f
            binding.nextPlayer.isEnabled = page < lastPage
            binding.nextPlayer.alpha = if (binding.nextPlayer.isEnabled) 1f else 0.38f
        }
    }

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
