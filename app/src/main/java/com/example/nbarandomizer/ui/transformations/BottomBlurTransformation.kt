package com.example.nbarandomizer.ui.transformations

import android.graphics.Bitmap
import android.graphics.Canvas
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import java.security.MessageDigest
import kotlin.math.min
import kotlin.math.roundToInt

class BottomBlurTransformation : BitmapTransformation() {
    override fun transform(
        pool: BitmapPool,
        toTransform: Bitmap,
        outWidth: Int,
        outHeight: Int
    ): Bitmap {
        val width = toTransform.width
        val height = toTransform.height
        if (width < 2 || height < 8) return toTransform

        val radius = (height * BLUR_RADIUS_FRACTION).roundToInt()
            .coerceIn(1, (height - 2) / (BLUR_PASSES * 2))
        val support = radius * BLUR_PASSES
        val edge = height - support
        val start = min((height * BLUR_START).toInt(), edge - 1)
        val stripTop = (start - support).coerceAtLeast(0)
        val stripHeight = height - stripTop
        val original = IntArray(width * stripHeight)
        toTransform.getPixels(original, 0, width, 0, stripTop, width, stripHeight)

        val blurred = IntArray(original.size) { index ->
            // Transparent space lets the convolution soften the bottom edge within the
            // existing image bounds. Premultiplied colors prevent dark fringes on PNGs.
            if (stripTop + index / width < edge) premultiply(original[index]) else 0
        }
        val scratch = IntArray(blurred.size)
        repeat(BLUR_PASSES) {
            boxBlur(blurred, scratch, width, stripHeight, radius, horizontal = true)
            boxBlur(scratch, blurred, width, stripHeight, radius, horizontal = false)
        }

        for (y in start until height) {
            val progress = ((y - start).toFloat() / (edge - start)).coerceIn(0f, 1f)
            val amount = progress * progress * (3f - 2f * progress)
            val row = (y - stripTop) * width
            for (x in 0 until width) {
                val index = row + x
                original[index] = unpremultiply(
                    blend(premultiply(original[index]), blurred[index], amount)
                )
            }
        }

        val result = pool.get(width, height, Bitmap.Config.ARGB_8888).apply {
            setHasAlpha(true)
            density = toTransform.density
        }
        Canvas(result).apply {
            drawBitmap(toTransform, 0f, 0f, null)
            setBitmap(null)
        }
        result.setPixels(original, 0, width, 0, stripTop, width, stripHeight)
        return result
    }

    private fun boxBlur(
        source: IntArray,
        destination: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        horizontal: Boolean
    ) {
        val lineCount = if (horizontal) height else width
        val length = if (horizontal) width else height
        val stride = if (horizontal) 1 else width
        val divisor = radius * 2 + 1
        for (line in 0 until lineCount) {
            val offset = if (horizontal) line * width else line
            var alpha = 0
            var red = 0
            var green = 0
            var blue = 0
            for (position in 0..min(radius, length - 1)) {
                val color = source[offset + position * stride]
                alpha += color ushr 24
                red += color ushr 16 and 255
                green += color ushr 8 and 255
                blue += color and 255
            }
            for (position in 0 until length) {
                destination[offset + position * stride] =
                    ((alpha / divisor) shl 24) or ((red / divisor) shl 16) or
                        ((green / divisor) shl 8) or (blue / divisor)

                val leaving = position - radius
                if (leaving >= 0) {
                    val color = source[offset + leaving * stride]
                    alpha -= color ushr 24
                    red -= color ushr 16 and 255
                    green -= color ushr 8 and 255
                    blue -= color and 255
                }
                val entering = position + radius + 1
                if (entering < length) {
                    val color = source[offset + entering * stride]
                    alpha += color ushr 24
                    red += color ushr 16 and 255
                    green += color ushr 8 and 255
                    blue += color and 255
                }
            }
        }
    }

    private fun premultiply(color: Int): Int {
        val alpha = color ushr 24
        if (alpha == 255) return color
        if (alpha == 0) return 0
        val red = ((color ushr 16 and 255) * alpha + 127) / 255
        val green = ((color ushr 8 and 255) * alpha + 127) / 255
        val blue = ((color and 255) * alpha + 127) / 255
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun unpremultiply(color: Int): Int {
        val alpha = color ushr 24
        if (alpha == 255) return color
        if (alpha == 0) return 0
        val red = (((color ushr 16 and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        val green = (((color ushr 8 and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        val blue = (((color and 255) * 255 + alpha / 2) / alpha).coerceAtMost(255)
        return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private fun blend(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = from ushr shift and 255
            val b = to ushr shift and 255
            return (a + (b - a) * amount).roundToInt()
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or
            (channel(8) shl 8) or channel(0)
    }

    override fun equals(other: Any?): Boolean = other is BottomBlurTransformation

    override fun hashCode(): Int = ID.hashCode()

    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update(ID_BYTES)
    }

    private companion object {
        const val BLUR_START = 0.96f
        const val BLUR_RADIUS_FRACTION = 0.005f
        const val BLUR_PASSES = 3
        const val ID = "com.example.nbarandomizer.BottomBlurTransformation.v1" +
            ".start$BLUR_START.radius$BLUR_RADIUS_FRACTION.passes$BLUR_PASSES"
        val ID_BYTES = ID.toByteArray(Charsets.UTF_8)
    }
}
