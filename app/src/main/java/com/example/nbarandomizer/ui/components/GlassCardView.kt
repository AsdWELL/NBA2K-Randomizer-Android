package com.example.nbarandomizer.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.google.android.material.card.MaterialCardView
import com.google.android.material.shape.ShapeAppearancePathProvider

class GlassCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialCardViewStyle
) : MaterialCardView(context, attrs, defStyleAttr) {
    private val backdrop = BackdropBlurController(this)
    private val backdropClip = Path()
    private val backdropBounds = RectF()

    fun setBlurSource(source: View) = backdrop.setSource(source)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdropBounds.set(0f, 0f, w.toFloat(), h.toFloat())
        ShapeAppearancePathProvider.getInstance().calculatePath(
            shapeAppearanceModel, 1f, backdropBounds, backdropClip
        )
    }

    override fun draw(canvas: Canvas) {
        val saveCount = canvas.save()
        canvas.clipPath(backdropClip)
        backdrop.draw(canvas)
        canvas.restoreToCount(saveCount)
        super.draw(canvas)
    }
}
