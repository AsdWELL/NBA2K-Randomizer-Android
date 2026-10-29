package com.example.nbarandomizer.ui.components

import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ItemPlayerBinding
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider

class RosterTeamBackgroundView(
    private val binding: ItemPlayerBinding,
    private val appearances: TeamAppearanceProvider
) {
    private val fallbackColors = intArrayOf(
        ContextCompat.getColor(binding.root.context, R.color.roster_team_fallback_start),
        ContextCompat.getColor(binding.root.context, R.color.roster_team_fallback_end)
    )
    private val gradient = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, fallbackColors).apply {
        cornerRadius = binding.root.radius
    }
    private val logoSize = binding.teamLogo.layoutParams.width

    init {
        binding.teamBackground.background = gradient
    }

    fun bind(team: String) {
        val appearance = appearances.find(team)
        gradient.colors = appearance?.gradientColors ?: fallbackColors
        if (appearance == null) {
            Glide.with(binding.teamLogo).clear(binding.teamLogo)
            binding.teamLogo.setImageDrawable(null)
            binding.teamLogo.visibility = View.GONE
            return
        }

        binding.teamLogo.visibility = View.VISIBLE
        Glide.with(binding.teamLogo)
            .load(appearance.logoUri)
            .override(logoSize, logoSize)
            .placeholder(null)
            .dontAnimate()
            .into(binding.teamLogo)
    }
}
