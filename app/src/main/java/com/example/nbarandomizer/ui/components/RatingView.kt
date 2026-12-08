package com.example.nbarandomizer.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ViewRatingContentBinding
import com.example.nbarandomizer.models.Rating
import com.example.nbarandomizer.ui.providers.CardOutlineProvider

class RatingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.cardview.R.attr.cardViewStyle
) : CardView(context, attrs, defStyleAttr) {
    private val binding = ViewRatingContentBinding.inflate(LayoutInflater.from(context), this)
    private var shimmer: RatingShimmerDrawable? = null
    private var aggregatedVisible = false

    val valueTextSize: Float get() = binding.ratingValue.textSize

    init {
        context.withStyledAttributes(attrs, R.styleable.RatingView, defStyleAttr, 0) {
            setValueTextSize(getDimension(R.styleable.RatingView_ratingValueTextSize, binding.ratingValue.textSize))
        }
        cardElevation = 5f
        preventCornerOverlap = false
        clipToOutline = false
        outlineProvider = CardOutlineProvider(this)
    }

    fun setValueTextSize(sizePx: Float) {
        binding.ratingValue.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
    }

    fun setValueTextScale(scale: Float) {
        binding.ratingValue.scaleX = scale
        binding.ratingValue.scaleY = scale
    }

    override fun setRadius(radius: Float) {
        super.setRadius(radius)
        shimmer?.setCornerRadius(radius)
    }

    fun bind(rating: Rating, name: TextView? = null) {
        binding.ratingValue.text = rating.value.toString()
        name?.text = rating.name
        setCardBackgroundColor(rating.color)
        outlineSpotShadowColor = rating.color
        bindShimmer(rating)
    }

    private fun bindShimmer(rating: Rating) {
        shimmer?.stop()
        val highlightColor = when {
            rating.value in 97..98 && rating.color == ContextCompat.getColor(context, R.color.ovr9798) ->
                ContextCompat.getColor(context, R.color.ovr9798_shimmer)
            rating.value == 99 && rating.color == ContextCompat.getColor(context, R.color.ovr99) ->
                ContextCompat.getColor(context, R.color.ovr99_shimmer)
            else -> null
        }
        shimmer = highlightColor?.let { RatingShimmerDrawable(it, radius) }
        binding.ratingShimmer.background = shimmer
        binding.ratingShimmer.visibility = if (shimmer != null) VISIBLE else GONE
        updateShimmerAnimation()
    }

    private fun updateShimmerAnimation() {
        if (isAttachedToWindow && aggregatedVisible && ValueAnimator.areAnimatorsEnabled()) {
            shimmer?.start()
        } else {
            shimmer?.stop()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateShimmerAnimation()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        aggregatedVisible = isVisible
        updateShimmerAnimation()
    }

    override fun onDetachedFromWindow() {
        aggregatedVisible = false
        shimmer?.stop()
        super.onDetachedFromWindow()
    }
}
