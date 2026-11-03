package com.example.nbarandomizer.animators

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.RecyclerView
import com.example.nbarandomizer.adapters.viewholders.TeamViewHolder

class PlayerCardAnimator : DefaultItemAnimator() {
    private class Replacement(val old: TeamViewHolder, val new: TeamViewHolder) {
        val oldCameraDistance = old.itemView.cameraDistance
        val newCameraDistance = new.itemView.cameraDistance
        val oldLayerType = old.itemView.layerType
        val newLayerType = new.itemView.layerType
        var animator: ValueAnimator? = null
    }
    private val replacements = mutableSetOf<Replacement>()
    private val turnAway = AccelerateInterpolator()
    private val turnTowards = OvershootInterpolator(OVERSHOOT_TENSION)

    override fun animateChange(
        oldHolder: RecyclerView.ViewHolder,
        newHolder: RecyclerView.ViewHolder,
        preInfo: ItemHolderInfo,
        postInfo: ItemHolderInfo
    ): Boolean {
        endAnimation(oldHolder)
        endAnimation(newHolder)

        if ((oldHolder as TeamViewHolder).playerId == (newHolder as TeamViewHolder).playerId) {
            resetPose(oldHolder.itemView)
            resetPose(newHolder.itemView)

            return super.animateChange(oldHolder, newHolder, preInfo, postInfo)
        }

        oldHolder.isAnimating = true
        newHolder.isAnimating = true
        val replacement = Replacement(oldHolder, newHolder)
        replacements.add(replacement)

        val oldView = oldHolder.itemView
        val newView = newHolder.itemView
        resetPose(oldView)
        resetPose(newView)
        prepareLayer(oldView)
        prepareLayer(newView)
        val cameraDistance = CAMERA_DISTANCE_DP * oldView.resources.displayMetrics.density
        oldView.cameraDistance = cameraDistance
        newView.cameraDistance = cameraDistance
        newView.rotationY = -90f
        newView.alpha = 0f

        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = FLIP_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                val progress = it.animatedValue as Float
                if (progress < FACE_SWAP_FRACTION) {
                    oldView.rotationY = 90f * turnAway.getInterpolation(progress / FACE_SWAP_FRACTION)
                } else {
                    // Exchange the faces only while the card is edge-on.
                    oldView.alpha = 0f
                    oldView.rotationY = 90f
                    newView.alpha = 1f
                    val revealProgress = (progress - FACE_SWAP_FRACTION) / (1f - FACE_SWAP_FRACTION)
                    newView.rotationY = -90f * (1f - turnTowards.getInterpolation(revealProgress))
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    finish(replacement)
                }
            })
        }
        replacement.animator = animator
        dispatchChangeStarting(oldHolder, true)
        dispatchChangeStarting(newHolder, false)
        animator.start()

        return true
    }

    override fun isRunning() = replacements.isNotEmpty() || super.isRunning()

    override fun endAnimation(item: RecyclerView.ViewHolder) {
        replacements.filter { it.old === item || it.new === item }.forEach(::finish)
        super.endAnimation(item)
    }

    override fun endAnimations() {
        replacements.toList().forEach(::finish)
        super.endAnimations()
    }

    private fun finish(replacement: Replacement) {
        if (!replacements.remove(replacement)) return
        replacement.animator?.apply {
            removeAllUpdateListeners()
            removeAllListeners()
            cancel()
        }
        replacement.animator = null
        listOf(replacement.old, replacement.new).forEach { holder ->
            resetPose(holder.itemView)
            holder.isAnimating = false
        }
        replacement.old.itemView.cameraDistance = replacement.oldCameraDistance
        replacement.new.itemView.cameraDistance = replacement.newCameraDistance
        restoreLayer(replacement.old.itemView, replacement.oldLayerType)
        restoreLayer(replacement.new.itemView, replacement.newLayerType)
        dispatchChangeFinished(replacement.old, true)
        dispatchChangeFinished(replacement.new, false)
        if (!isRunning) dispatchAnimationsFinished()
    }

    private fun resetPose(view: View) {
        view.rotationY = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        view.alpha = 1f
    }

    private fun prepareLayer(view: View) {
        if (!view.isHardwareAccelerated) return
        if (view.layerType == View.LAYER_TYPE_NONE) {
            view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }
        // Build the flat card, including elevated ratings, before applying the 3D rotation.
        if (view.isAttachedToWindow && view.width > 0 && view.height > 0) {
            view.buildLayer()
        }
    }

    private fun restoreLayer(view: View, layerType: Int) {
        if (view.layerType != layerType) {
            view.setLayerType(layerType, null)
        }
    }

    private companion object {
        const val FLIP_DURATION_MS = 460L
        const val CAMERA_DISTANCE_DP = 8_000f
        const val OVERSHOOT_TENSION = 2.78f // About 20 degrees past the resting position.
        // Match angular velocity at the face swap; leave more time for the spring to settle.
        const val FACE_SWAP_FRACTION = 2f / (5f + OVERSHOOT_TENSION)
    }
}
