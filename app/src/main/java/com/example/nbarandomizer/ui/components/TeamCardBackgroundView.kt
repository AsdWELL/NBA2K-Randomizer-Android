package com.example.nbarandomizer.ui.components

import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.Target
import com.example.nbarandomizer.R
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider

class TeamCardBackgroundView(
    private val background: View,
    private val logo: ImageView,
    cornerRadiusPx: Float,
    private val appearances: TeamAppearanceProvider
) {
    private val fallbackColors = intArrayOf(
        ContextCompat.getColor(background.context, R.color.roster_team_fallback_start),
        ContextCompat.getColor(background.context, R.color.roster_team_fallback_end)
    )
    private val gradient = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, fallbackColors).apply {
        cornerRadius = cornerRadiusPx
    }
    private val logoSize = logo.layoutParams.width.takeIf { it > 0 } ?: Target.SIZE_ORIGINAL

    init {
        background.background = gradient
    }

    fun bind(team: String) {
        val appearance = appearances.find(team)
        gradient.colors = appearance?.gradientColors ?: fallbackColors
        if (appearance == null) {
            Glide.with(logo).clear(logo)
            logo.setImageDrawable(null)
            logo.visibility = View.GONE
            return
        }

        logo.visibility = View.VISIBLE
        Glide.with(logo)
            .load(appearance.logoUri)
            .override(logoSize, logoSize)
            .placeholder(null)
            .dontAnimate()
            .into(logo)
    }
}
