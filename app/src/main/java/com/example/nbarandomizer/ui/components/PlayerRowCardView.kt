package com.example.nbarandomizer.ui.components

import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.constraintlayout.widget.ConstraintLayout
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
        binding.root.isClickable = true
        binding.root.setRippleColorResource(R.color.player_card_ripple)
        binding.overallCardView.visibility = View.GONE
        val resources = binding.root.resources
        val margin = resources.getDimensionPixelSize(R.dimen.history_player_card_margin)
        binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            setMargins(margin, margin, margin, margin)
            marginStart = margin
            marginEnd = margin
        }
        val horizontalPadding = resources.getDimensionPixelSize(R.dimen.history_player_horizontal_padding)
        val verticalPadding = resources.getDimensionPixelSize(R.dimen.history_player_vertical_padding)
        binding.playerContent.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
        binding.teamLogo.updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = 0
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
        }
        configureHistoryInfo()
    }

    private fun configureHistoryInfo() {
        val resources = binding.root.resources
        val photoSize = resources.getDimensionPixelSize(R.dimen.history_player_photo_size)
        val textSpacing = resources.getDimensionPixelSize(R.dimen.history_player_text_spacing)
        val infoRoot = binding.info.root
        val header = binding.info.textContent

        // Reuse the same photo and text views: a photo/name row followed by the description.
        infoRoot.orientation = LinearLayout.VERTICAL
        header.removeView(binding.info.details)
        infoRoot.removeView(binding.info.photoContainer)
        header.addView(binding.info.photoContainer, 0, LinearLayout.LayoutParams(photoSize, photoSize))
        infoRoot.addView(binding.info.details)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.updateLayoutParams<LinearLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            weight = 0f
            marginStart = 0
            marginEnd = 0
        }
        binding.info.name.apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.history_player_name_size))
            updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 1f
                marginStart = textSpacing
            }
        }
        binding.info.details.apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.history_player_details_size))
            updateLayoutParams<LinearLayout.LayoutParams> {
                topMargin = textSpacing
            }
        }
    }
}
