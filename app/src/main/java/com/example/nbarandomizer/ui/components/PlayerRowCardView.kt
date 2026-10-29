package com.example.nbarandomizer.ui.components

import android.text.TextUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.updateLayoutParams
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ItemPlayerBinding
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.models.SearchPlayerResult
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider

class PlayerRowCardView(parent: ViewGroup, private val mode: Mode) {
    enum class Mode { ROSTER, SEARCH, HISTORY }

    private val binding = ItemPlayerBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    val root: View get() = binding.root

    private val background = TeamCardBackgroundView(
        binding.teamBackground, binding.teamLogo, binding.root.radius,
        TeamAppearanceProvider.get(parent.context)
    )
    private val info = PlayerInfoView(binding.info.photo, binding.info.name, binding.info.details)
    private val ratings = PlayerRatingsView(binding.overallCardView, binding.threePtCardView, binding.dunkCardView)

    init {
        if (mode != Mode.ROSTER) {
            binding.threePtCardView.visibility = View.GONE
            binding.dunkCardView.visibility = View.GONE
        }
        if (mode == Mode.HISTORY) configureHistory()
    }

    fun bind(player: Player) {
        background.bind(player.team)
        info.bind(player)
        if (mode == Mode.ROSTER) ratings.bind(player)
    }

    fun bind(player: SearchPlayerResult) {
        background.bind(player.team)
        info.bind(player)
        binding.overallCardView.bind(player.overall)
    }

    private fun configureHistory() {
        binding.root.isClickable = false
        binding.overallCardView.visibility = View.GONE
        binding.playerContent.orientation = LinearLayout.VERTICAL
        binding.playerContent.gravity = Gravity.CENTER_HORIZONTAL
        binding.info.root.orientation = LinearLayout.VERTICAL
        binding.info.root.updateLayoutParams<LinearLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            weight = 0f
        }

        val photoSize = binding.root.resources.getDimensionPixelSize(R.dimen.history_player_photo_size)
        val textSpacing = binding.root.resources.getDimensionPixelSize(R.dimen.history_player_text_spacing)
        binding.info.photo.updateLayoutParams<LinearLayout.LayoutParams> {
            width = photoSize
            height = photoSize
            gravity = Gravity.CENTER_HORIZONTAL
        }
        binding.info.textContent.updateLayoutParams<LinearLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            weight = 0f
            marginStart = 0
            marginEnd = 0
            topMargin = textSpacing
        }
        binding.info.name.apply {
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        binding.info.details.textAlignment = View.TEXT_ALIGNMENT_CENTER
        binding.info.details.updateLayoutParams<LinearLayout.LayoutParams> {
            topMargin = textSpacing
        }
    }
}
