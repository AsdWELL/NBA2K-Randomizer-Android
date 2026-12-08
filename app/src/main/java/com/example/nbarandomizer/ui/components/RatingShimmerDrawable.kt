package com.example.nbarandomizer.ui.components

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.view.animation.LinearInterpolator

class RatingShimmerDrawable(
    private val highlightColor: Int,
    private var cornerRadius: Float
) : Drawable(), Animatable {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardBounds = RectF()
    private val gradientMatrix = Matrix()
    private var progress = 0f
    private val onProgress: (Float) -> Unit = {
        progress = it
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        cardBounds.set(bounds)
        paint.shader = if (bounds.isEmpty) null else LinearGradient(
            0f, 0f,
            bounds.width() * 0.85f, bounds.height() * 0.45f,
            intArrayOf(Color.TRANSPARENT, highlightColor, Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        if (cardBounds.isEmpty) return
        gradientMatrix.setTranslate(
            cardBounds.left + cardBounds.width() * (-1f + 3f * progress),
            cardBounds.top
        )
        paint.shader?.setLocalMatrix(gradientMatrix)
        canvas.drawRoundRect(cardBounds, cornerRadius, cornerRadius, paint)
    }

    fun setCornerRadius(radius: Float) {
        if (cornerRadius == radius) return
        cornerRadius = radius
        invalidateSelf()
    }

    override fun start() {
        RatingShimmerClock.subscribe(onProgress)
    }

    override fun stop() {
        RatingShimmerClock.unsubscribe(onProgress)
        progress = 0f
        invalidateSelf()
    }

    override fun isRunning(): Boolean = RatingShimmerClock.isRunning(onProgress)

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private object RatingShimmerClock {
    private val observers = mutableSetOf<(Float) -> Unit>()
    private var progress = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2500L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            progress = ((it.animatedValue as Float) / 0.7f).coerceAtMost(1f)
            observers.toList().forEach { observer -> observer(progress) }
        }
    }

    fun subscribe(observer: (Float) -> Unit) {
        if (!ValueAnimator.areAnimatorsEnabled() || !observers.add(observer)) return
        if (animator.isStarted) observer(progress) else animator.start()
    }

    fun unsubscribe(observer: (Float) -> Unit) {
        if (observers.remove(observer) && observers.isEmpty()) {
            animator.cancel()
            progress = 0f
        }
    }

    fun isRunning(observer: (Float) -> Unit): Boolean = observer in observers && animator.isRunning
}
