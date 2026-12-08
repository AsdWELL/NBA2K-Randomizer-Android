package com.example.nbarandomizer.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.example.nbarandomizer.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws an image between two measured header slots without resizing their layouts. */
class HeaderImageMorphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val sourceLocation = IntArray(2)
    private val targetLocation = IntArray(2)
    private val hostLocation = IntArray(2)
    private val startImage = RectF()
    private val endImage = RectF()
    private val startClip = RectF()
    private val endClip = RectF()
    private val nextImage = RectF()
    private val nextClip = RectF()
    private val imageBounds = RectF()
    private val clipBounds = RectF()
    private val clipPath = Path()
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.gray)
    }
    private var image: Drawable? = null
    private var progress = 0f
    private var imageAlpha = 1f
    private var circular = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // The moving image must not change its wrap_content header's measured size.
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(suggestedMinimumHeight, heightMeasureSpec))
    }

    fun update(
        source: ImageView,
        target: ImageView,
        fraction: Float,
        startAlpha: Float = 1f,
        endAlpha: Float = 1f,
        circular: Boolean = false,
        sourceOffsetY: Float = 0f
    ) {
        val drawable = source.drawable
        val active = fraction > 0f && fraction < 1f && drawable != null &&
            !drawable.bounds.isEmpty && source.width > 0 && target.width > 0 &&
            source.height > 0 && target.height > 0
        if (!active) {
            if (visibility != INVISIBLE) visibility = INVISIBLE
            image = null
            return
        }
        drawable ?: return
        source.getLocationOnScreen(sourceLocation)
        target.getLocationOnScreen(targetLocation)
        getLocationOnScreen(hostLocation)
        startClip.set(
            (sourceLocation[0] - hostLocation[0] + source.paddingLeft).toFloat(),
            (sourceLocation[1] - hostLocation[1] + source.paddingTop).toFloat(),
            (sourceLocation[0] - hostLocation[0] + source.width - source.paddingRight).toFloat(),
            (sourceLocation[1] - hostLocation[1] + source.height - source.paddingBottom).toFloat()
        )
        startClip.offset(0f, sourceOffsetY)
        endClip.set(
            (targetLocation[0] - hostLocation[0] + target.paddingLeft).toFloat(),
            (targetLocation[1] - hostLocation[1] + target.paddingTop).toFloat(),
            (targetLocation[0] - hostLocation[0] + target.width - target.paddingRight).toFloat(),
            (targetLocation[1] - hostLocation[1] + target.height - target.paddingBottom).toFloat()
        )
        startImage.set(drawable.bounds)
        source.imageMatrix.mapRect(startImage)
        startImage.offset(startClip.left, startClip.top)
        val scale = max(endClip.width() / drawable.bounds.width(),
            endClip.height() / drawable.bounds.height())
        val halfWidth = drawable.bounds.width() * scale / 2f
        val halfHeight = drawable.bounds.height() * scale / 2f
        endImage.set(endClip.centerX() - halfWidth, endClip.centerY() - halfHeight,
            endClip.centerX() + halfWidth, endClip.centerY() + halfHeight)
        interpolate(startImage, endImage, fraction, nextImage)
        interpolate(startClip, endClip, fraction, nextClip)
        val alpha = startAlpha + (endAlpha - startAlpha) * fraction
        val changed = image !== drawable || progress != fraction || imageAlpha != alpha ||
            this.circular != circular || imageBounds != nextImage || clipBounds != nextClip
        image = drawable
        progress = fraction
        imageAlpha = alpha
        this.circular = circular
        imageBounds.set(nextImage)
        clipBounds.set(nextClip)
        if (visibility != VISIBLE) visibility = VISIBLE
        if (changed) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val drawable = image ?: return
        val save = if (imageAlpha < 1f) {
            canvas.saveLayerAlpha(clipBounds, (255f * imageAlpha).roundToInt())
        } else canvas.save()
        if (circular) {
            val radius = min(clipBounds.width(), clipBounds.height()) * progress / 2f
            clipPath.rewind()
            clipPath.addRoundRect(clipBounds, radius, radius, Path.Direction.CW)
            canvas.clipPath(clipPath)
            val backgroundProgress = ((progress - 0.94f) / 0.06f).coerceIn(0f, 1f)
            backgroundPaint.alpha = (255f * backgroundProgress * backgroundProgress *
                (3f - 2f * backgroundProgress)).roundToInt()
            canvas.drawRoundRect(clipBounds, radius, radius, backgroundPaint)
        } else {
            canvas.clipRect(clipBounds)
        }
        canvas.translate(imageBounds.left, imageBounds.top)
        canvas.scale(imageBounds.width() / drawable.bounds.width(),
            imageBounds.height() / drawable.bounds.height())
        canvas.translate(-drawable.bounds.left.toFloat(), -drawable.bounds.top.toFloat())
        drawable.draw(canvas)
        canvas.restoreToCount(save)
    }

    private fun interpolate(start: RectF, end: RectF, fraction: Float, out: RectF) {
        out.set(start.left + (end.left - start.left) * fraction,
            start.top + (end.top - start.top) * fraction,
            start.right + (end.right - start.right) * fraction,
            start.bottom + (end.bottom - start.bottom) * fraction)
    }
}
