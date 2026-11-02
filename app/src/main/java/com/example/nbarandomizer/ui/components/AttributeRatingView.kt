package com.example.nbarandomizer.ui.components

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ViewAttributeRatingBinding
import com.example.nbarandomizer.models.Rating

class AttributeRatingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    private val binding = ViewAttributeRatingBinding.inflate(LayoutInflater.from(context), this)

    fun bind(rating: Rating, summary: Boolean = false) {
        binding.rating.bind(rating, binding.name)
        binding.progress.setIndicatorColor(rating.color)
        binding.progress.progress = rating.value.coerceIn(0, binding.progress.max)
        binding.progress.contentDescription = rating.name
        binding.card.setCardBackgroundColor(ContextCompat.getColor(context,
            if (summary) R.color.player_details_attribute_summary
            else R.color.player_details_attribute_background
        ))
        binding.name.setTypeface(null, if (summary) Typeface.BOLD_ITALIC else Typeface.NORMAL)
    }
}
