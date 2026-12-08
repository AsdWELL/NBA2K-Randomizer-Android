package com.example.nbarandomizer.ui.components

import android.content.Context
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.nbarandomizer.R
import com.google.android.material.color.MaterialColors
import kotlin.math.min
import kotlin.math.roundToInt

class FadingBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val backdrop = BackdropBlurController(this,
        resources.getDimension(R.dimen.screen_backdrop_blur_radius))
    private val surfaceColor = MaterialColors.getColor(this, android.R.attr.colorBackground)
    private val tintPaint = Paint().apply {
        color = ColorUtils.setAlphaComponent(surfaceColor, 64)
    }
    private val maskPaint = Paint().apply { blendMode = BlendMode.DST_IN }
    private val fallbackPaint = Paint()
    private val shadePaint = Paint()
    private var surfaceTint: Drawable? = null

    fun setBlurSource(source: View?, excludeHost: Boolean = false) = backdrop.setSource(source, excludeHost)

    fun setSurfaceTint(drawable: Drawable?, alpha: Float) {
        surfaceTint = drawable?.constantState?.newDrawable(resources)?.mutate()?.apply {
            this.alpha = (255f * alpha.coerceIn(0f, 1f)).roundToInt()
            setBounds(0, 0, width, height)
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // A decorative overlay must not expand a wrap_content parent beyond its content.
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(suggestedMinimumHeight, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        surfaceTint?.setBounds(0, 0, w, h)
        if (h == 0) return
        val fadeHeight = min(h.toFloat(), resources.getDimension(R.dimen.header_blur_fade_height))
        val fadeStart = h - fadeHeight
        maskPaint.shader = LinearGradient(0f, fadeStart, 0f, h.toFloat(),
            Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        fallbackPaint.shader = LinearGradient(0f, fadeStart, 0f, h.toFloat(),
            ColorUtils.setAlphaComponent(surfaceColor, 230),
            ColorUtils.setAlphaComponent(surfaceColor, 0), Shader.TileMode.CLAMP)
        shadePaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            ContextCompat.getColor(context, R.color.header_blur_top_shade),
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val right = width.toFloat()
        val bottom = height.toFloat()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated) {
            val saveCount = canvas.saveLayer(0f, 0f, right, bottom, null)
            canvas.clipRect(0f, 0f, right, bottom)
            backdrop.draw(canvas)
            canvas.drawRect(0f, 0f, right, bottom, tintPaint)
            surfaceTint?.draw(canvas)
            canvas.drawRect(0f, 0f, right, bottom, maskPaint)
            canvas.restoreToCount(saveCount)
        } else {
            canvas.drawRect(0f, 0f, right, bottom, fallbackPaint)
            surfaceTint?.let { tint ->
                val saveCount = canvas.saveLayer(0f, 0f, right, bottom, null)
                tint.draw(canvas)
                canvas.drawRect(0f, 0f, right, bottom, maskPaint)
                canvas.restoreToCount(saveCount)
            }
        }
        canvas.drawRect(0f, 0f, right, bottom, shadePaint)
    }
}
