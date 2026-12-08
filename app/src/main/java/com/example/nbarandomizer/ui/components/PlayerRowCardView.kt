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
import com.example.nbarandomizer.databinding.ViewHistoryReplacementArrowBinding
import com.example.nbarandomizer.models.Player
import com.example.nbarandomizer.models.SearchPlayerResult
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider

class PlayerRowCardView(
    parent: ViewGroup,
    private val mode: Mode,
    showHistoryArrows: Boolean = false
) {
    enum class Mode { ROSTER, SEARCH, HISTORY }

    private val inflater = LayoutInflater.from(parent.context)
    private val binding = ItemPlayerBinding.inflate(inflater, parent, false)
    val root: View get() = binding.root

    private val background = TeamCardBackgroundView(
        binding.teamBackground, binding.teamLogo, binding.root.radius,
        TeamAppearanceProvider.get(parent.context)
    )
    private val info = PlayerInfoView(binding.info.photo, binding.info.name, binding.info.details)
    private val ratings = PlayerRatingsView(binding.overallCardView, binding.threePtCardView, binding.dunkCardView)
    private var previousReplacement: View? = null
    private var nextReplacement: View? = null

    init {
        if (mode != Mode.ROSTER) {
            binding.threePtCardView.visibility = View.GONE
            binding.dunkCardView.visibility = View.GONE
        }
        if (mode == Mode.HISTORY) configureHistory(showHistoryArrows)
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

    fun bindReplacementNavigation(hasPrevious: Boolean, hasNext: Boolean, onStep: (Int) -> Unit) {
        previousReplacement?.bindReplacementArrow(hasPrevious) { onStep(-1) }
        nextReplacement?.bindReplacementArrow(hasNext) { onStep(1) }
    }

    private fun View.bindReplacementArrow(enabled: Boolean, onClick: () -> Unit) {
        setOnClickListener { onClick() }
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.38f
    }

    private fun configureHistory(showArrows: Boolean) {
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
            verticalBias = 0f
        }
        val verticalPadding = resources.getDimensionPixelSize(R.dimen.history_player_vertical_padding)
        binding.playerContent.setPadding(0, verticalPadding, 0, verticalPadding)
        binding.teamLogo.updateLayoutParams<ConstraintLayout.LayoutParams> {
            width = 0
            startToStart = ConstraintLayout.LayoutParams.PARENT_ID
            topToTop = ConstraintLayout.LayoutParams.PARENT_ID
            bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
        }
        configureHistoryInfo(showArrows)
    }

    private fun configureHistoryInfo(showArrows: Boolean) {
        val resources = binding.root.resources
        val photoSize = resources.getDimensionPixelSize(R.dimen.history_player_photo_size)
        val textSpacing = resources.getDimensionPixelSize(R.dimen.history_player_text_spacing)
        val descriptionSpacing = resources.getDimensionPixelSize(R.dimen.history_player_description_spacing)
        val horizontalPadding = resources.getDimensionPixelSize(R.dimen.history_player_horizontal_padding)
        val infoRoot = binding.info.root
        val header = binding.info.textContent

        // Reuse the photo and name above a row with the description and overall rating.
        infoRoot.orientation = LinearLayout.VERTICAL
        infoRoot.clipChildren = false
        header.removeView(binding.info.details)
        infoRoot.removeView(binding.info.photoContainer)
        header.addView(binding.info.photoContainer, 0, LinearLayout.LayoutParams(photoSize, photoSize).apply {
            gravity = Gravity.TOP
        })
        header.setPaddingRelative(horizontalPadding, 0, horizontalPadding, 0)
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
            clipChildren = false
            clipToPadding = false
            minimumHeight = resources.getDimensionPixelSize(R.dimen.history_player_description_min_height)
            addView(binding.info.details, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(overall, LinearLayout.LayoutParams(ratingSize, ratingSize).apply {
                marginStart = textSpacing
            })
        }
        val descriptionPadding = if (showArrows) {
            addReplacementArrows(descriptionRow)
            resources.getDimensionPixelSize(R.dimen.history_player_navigation_padding)
        } else horizontalPadding
        descriptionRow.setPaddingRelative(descriptionPadding, 0, descriptionPadding, 0)
        infoRoot.addView(descriptionRow, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = descriptionSpacing })
    }

    private fun addReplacementArrows(row: LinearLayout) {
        previousReplacement = ViewHistoryReplacementArrowBinding.inflate(inflater, row, false).root.apply {
            contentDescription = context.getString(R.string.history_previous_player)
            rotation = 180f
            row.addView(this, 0)
        }
        nextReplacement = ViewHistoryReplacementArrowBinding.inflate(inflater, row, false).root.apply {
            contentDescription = context.getString(R.string.history_next_player)
            row.addView(this)
        }
    }
}
