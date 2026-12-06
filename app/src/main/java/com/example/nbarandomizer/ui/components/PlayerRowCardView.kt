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

class PlayerRowCardView(
    parent: ViewGroup,
    private val mode: Mode,
    historyControlsHeight: Int = 0
) {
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
        if (mode == Mode.HISTORY) configureHistory(historyControlsHeight)
    }

    fun bind(player: Player) {
        background.bind(player.team)
        info.bind(player)
        if (mode == Mode.ROSTER) ratings.bind(player)
        else binding.overallCardView.bind(player.overall)
    }

    fun bind(player: SearchPlayerResult) {
        background.bind(player.team)
        info.bind(player)
        binding.overallCardView.bind(player.overall)
    }

    private fun configureHistory(controlsHeight: Int) {
        binding.root.isClickable = true
        binding.root.setRippleColorResource(R.color.player_card_ripple)
        val resources = binding.root.resources
        binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            height = ViewGroup.LayoutParams.MATCH_PARENT
            setMargins(0, 0, 0, 0)
            marginStart = 0
            marginEnd = 0
        }
        binding.teamBackground.updateLayoutParams<ViewGroup.LayoutParams> {
            height = ViewGroup.LayoutParams.MATCH_PARENT
        }
        binding.playerContent.updateLayoutParams<ConstraintLayout.LayoutParams> {
            bottomMargin = controlsHeight
        }
        val horizontalPadding = resources.getDimensionPixelSize(R.dimen.history_player_horizontal_padding)
        val verticalPadding = resources.getDimensionPixelSize(R.dimen.history_player_vertical_padding)
        binding.playerContent.setPadding(horizontalPadding, verticalPadding, horizontalPadding, verticalPadding)
        binding.teamLogo.updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = 0
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        }
        configureHistoryInfo()
    }

    private fun configureHistoryInfo() {
        val resources = binding.root.resources
        val photoSize = resources.getDimensionPixelSize(R.dimen.history_player_photo_size)
        val textSpacing = resources.getDimensionPixelSize(R.dimen.history_player_text_spacing)
        val infoRoot = binding.info.root
        val header = binding.info.textContent

        // Reuse the photo and name above a row with the description and overall rating.
        infoRoot.orientation = LinearLayout.VERTICAL
        header.removeView(binding.info.details)
        infoRoot.removeView(binding.info.photoContainer)
        header.addView(binding.info.photoContainer, 0, LinearLayout.LayoutParams(photoSize, photoSize))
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
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextSize(TypedValue.COMPLEX_UNIT_PX, resources.getDimension(R.dimen.history_player_details_size))
        }

        val overall = binding.overallCardView
        val ratingSize = resources.getDimensionPixelSize(R.dimen.history_player_rating_size)
        overall.radius = resources.getDimension(R.dimen.history_player_rating_radius)
        overall.setValueTextSize(resources.getDimension(R.dimen.history_player_rating_text_size))
        binding.playerContent.removeView(overall)

        val descriptionRow = LinearLayout(infoRoot.context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(binding.info.details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(overall, LinearLayout.LayoutParams(ratingSize, ratingSize).apply {
                marginStart = textSpacing
            })
        }
        infoRoot.addView(descriptionRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = textSpacing })
    }
}
