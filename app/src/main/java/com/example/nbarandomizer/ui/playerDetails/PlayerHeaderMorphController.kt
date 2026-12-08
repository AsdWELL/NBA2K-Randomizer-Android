package com.example.nbarandomizer.ui.playerDetails

import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import com.example.nbarandomizer.databinding.FragmentPlayerDetailsBinding

internal class PlayerHeaderMorphController(
    private val binding: FragmentPlayerDetailsBinding
) : ViewTreeObserver.OnPreDrawListener {
    private val observer = binding.root.viewTreeObserver
    private val sourceLocation = IntArray(2)
    private val targetLocation = IntArray(2)
    private val hostLocation = IntArray(2)
    private val backgroundClip = Rect()
    private val sourceRadius = binding.overallCardView.radius
    private val sourceTextSize = binding.overallCardView.valueTextSize
    private val sourcePivotX = binding.overallCardView.pivotX
    private val sourcePivotY = binding.overallCardView.pivotY
    private val sourceLogoAlpha = binding.teamLogo.alpha
    private val targetLogoAlpha = binding.collapsedTeamLogo.alpha
    private val targetRatingVisibility = binding.collapsedOverall.visibility
    private var progress = 0f
    private var scrollingFraction = 1f

    init {
        binding.overallCardView.pivotX = 0f
        binding.overallCardView.pivotY = 0f
        binding.collapsedOverall.visibility = View.INVISIBLE
        observer.addOnPreDrawListener(this)
    }

    fun update(collapseFraction: Float, editingFraction: Float) {
        scrollingFraction = (1f - editingFraction).coerceIn(0f, 1f)
        progress = (collapseFraction * scrollingFraction).coerceIn(0f, 1f)
    }

    override fun onPreDraw(): Boolean {
        with(binding) {
            // Cancel the expanded header's scrolling/parallax displacement so each element
            // follows one path to its pinned slot, rather than passing it and moving back.
            val sourceOffsetY = (-appBarLayout.top - expandedHeader.top) * scrollingFraction
            photoMorph.update(photo, smallPhoto, progress, circular = true, sourceOffsetY = sourceOffsetY)
            logoMorph.update(teamLogo, collapsedTeamLogo, progress, sourceLogoAlpha, targetLogoAlpha,
                sourceOffsetY = sourceOffsetY)
            photo.alpha = if (progress == 0f) 1f else 0f
            smallPhotoContainer.alpha = if (progress == 1f) 1f else 0f
            teamLogo.alpha = if (progress == 0f) sourceLogoAlpha else 0f
            collapsedTeamLogo.alpha = if (progress == 1f) targetLogoAlpha else 0f
            updateBackground()
            updateRating(sourceOffsetY)
        }
        return true
    }

    private fun updateBackground() = with(binding) {
        // Keep one team surface throughout the remaining app bar. Only hand it over
        // to the translucent pinned backdrop once the header has almost collapsed.
        val finalProgress = ((progress - 0.94f) / 0.06f).coerceIn(0f, 1f)
        val backdropAlpha = finalProgress * finalProgress * (3f - 2f * finalProgress)
        teamBackground.alpha = 1f - backdropAlpha
        headerBottomFade.alpha = 1f - backdropAlpha
        backgroundClip.set(0, 0, teamBackground.width,
            (appBarLayout.height - expandedHeader.top).coerceIn(0, teamBackground.height))
        teamBackground.clipBounds = backgroundClip
        headerShade.clipBounds = backgroundClip
        headerBottomFade.translationY = -expandedHeader.top.toFloat()
        collapsedBackground.alpha = backdropAlpha
        val visibility = if (backdropAlpha > 0f) View.VISIBLE else View.INVISIBLE
        if (collapsedHeaderBlur.visibility != visibility) {
            collapsedHeaderBlur.visibility = visibility
            collapsedHeaderBlur.setBlurSource(if (visibility == View.VISIBLE) viewPager else null)
        }
    }

    private fun updateRating(sourceOffsetY: Float) = with(binding) {
        val source = overallCardView
        val target = collapsedOverall
        if (source.width == 0 || target.width == 0) return@with
        expandedOverallAnchor.getLocationOnScreen(sourceLocation)
        target.getLocationOnScreen(targetLocation)
        overallMotionLayer.getLocationOnScreen(hostLocation)
        val sourceX = sourceLocation[0]
        val sourceY = sourceLocation[1]
        val scale = 1f + (target.width.toFloat() / source.width - 1f) * progress
        source.translationX = sourceX - hostLocation[0] - source.left +
            (targetLocation[0] - sourceX) * progress
        source.translationY = sourceY - hostLocation[1] - source.top +
            (targetLocation[1] - sourceY) * progress + sourceOffsetY * (1f - progress)
        source.scaleX = scale
        source.scaleY = scale
        source.radius = (sourceRadius + (target.radius - sourceRadius) * progress) / scale
        val textSize = sourceTextSize + (target.valueTextSize - sourceTextSize) * progress
        source.setValueTextScale(textSize / (sourceTextSize * scale))
    }

    fun close() = with(binding) {
        if (observer.isAlive) observer.removeOnPreDrawListener(this@PlayerHeaderMorphController)
        photo.alpha = 1f
        smallPhotoContainer.alpha = 1f
        teamLogo.alpha = sourceLogoAlpha
        collapsedTeamLogo.alpha = targetLogoAlpha
        collapsedOverall.visibility = targetRatingVisibility
        teamBackground.clipBounds = null
        headerShade.clipBounds = null
        headerBottomFade.translationY = 0f
        overallCardView.apply {
            translationX = 0f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
            pivotX = sourcePivotX
            pivotY = sourcePivotY
            radius = sourceRadius
            setValueTextScale(1f)
        }
    }
}
