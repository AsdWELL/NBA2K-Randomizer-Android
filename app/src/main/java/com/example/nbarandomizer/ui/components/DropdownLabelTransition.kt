package com.example.nbarandomizer.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import kotlin.math.roundToInt

internal class DropdownLabelTransition private constructor(
    private val source: TextView,
    private val target: TextView,
    private val container: ViewGroup
) : ViewTreeObserver.OnPreDrawListener {
    private val sourceAlpha = source.alpha
    private val sourceLocation = IntArray(2)
    private val targetLocation = IntArray(2)
    private val containerLocation = IntArray(2)
    private val snapshot = BitmapDrawable(source.resources,
        Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            density = source.resources.displayMetrics.densityDpi
            source.draw(Canvas(this))
        }).apply {
        isFilterBitmap = true
        alpha = 0
    }
    private val observer = container.viewTreeObserver

    var progress = 0f
        private set

    init {
        container.overlay.add(snapshot)
        observer.addOnPreDrawListener(this)
    }

    fun setProgress(value: Float) {
        progress = value
    }

    override fun onPreDraw(): Boolean {
        source.getLocationOnScreen(sourceLocation)
        target.getLocationOnScreen(targetLocation)
        container.getLocationOnScreen(containerLocation)

        val motion = ((progress - 0.12f) / 0.53f).coerceIn(0f, 1f)
        val sourceBlend = (1f - progress / 0.12f).coerceIn(0f, 1f)
        val targetBlend = ((progress - 0.65f) / 0.3f).coerceIn(0f, 1f)
        val targetScale = target.textSize / source.textSize
        val scale = interpolate(1f, targetScale, motion)
        val sourceTextLeft = source.totalPaddingLeft + (source.layout?.getLineLeft(0) ?: 0f)
        val targetTextLeft = target.totalPaddingLeft + (target.layout?.getLineLeft(0) ?: 0f)
        val startX = (sourceLocation[0] - containerLocation[0]).toFloat()
        val startY = (sourceLocation[1] - containerLocation[1]).toFloat()
        val endX = targetLocation[0] - containerLocation[0] + targetTextLeft - sourceTextLeft * targetScale
        val endY = targetLocation[1] - containerLocation[1] + target.baseline - source.baseline * targetScale
        val left = interpolate(startX, endX, motion)
        val top = interpolate(startY, endY, motion)
        snapshot.setBounds(left.roundToInt(), top.roundToInt(),
            (left + source.width * scale).roundToInt(), (top + source.height * scale).roundToInt())
        snapshot.alpha = (255f * sourceAlpha * (1f - sourceBlend) * (1f - targetBlend)).roundToInt()
        source.alpha = sourceAlpha * sourceBlend
        target.alpha = targetBlend
        return true
    }

    fun close() {
        if (observer.isAlive) observer.removeOnPreDrawListener(this)
        container.overlay.remove(snapshot)
        source.alpha = sourceAlpha
    }

    private fun interpolate(start: Float, end: Float, progress: Float) = start + (end - start) * progress

    companion object {
        fun create(source: TextView?, target: TextView, container: ViewGroup): DropdownLabelTransition? {
            if (source == null || !source.isShown || source.width == 0 || source.height == 0) return null
            return DropdownLabelTransition(source, target, container)
        }
    }
}
