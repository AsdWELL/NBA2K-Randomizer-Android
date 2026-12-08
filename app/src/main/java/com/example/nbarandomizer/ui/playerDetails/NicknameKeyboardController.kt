package com.example.nbarandomizer.ui.playerDetails

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.OneShotPreDrawListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.updateLayoutParams
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.FragmentPlayerDetailsBinding
import com.google.android.material.appbar.AppBarLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.math.abs

internal class NicknameKeyboardController(
    private val binding: FragmentPlayerDetailsBinding,
    private val window: Window,
    private val onEditingChanged: () -> Unit
) {
    private val originalSoftInputMode = window.attributes.softInputMode
    private val contentTranslation = binding.heroContent.translationY
    private val overallTranslation = binding.overallLayout.translationY
    private val contentHeight = binding.heroContent.layoutParams.height
    private val contentClipping = binding.heroContent.clipChildren
    private val headerClipping = binding.expandedHeader.clipChildren
    private val previousFocusListener = binding.nickname.onFocusChangeListener
    private val fieldLocation = IntArray(2)
    private val toolbarLocation = IntArray(2)
    private val appBarLocation = IntArray(2)
    private val visibleFrame = Rect()
    private val gap = binding.root.resources.getDimension(R.dimen.player_details_nickname_ime_gap)
    private var imeBottom = 0
    private var targetImeBottom = 0
    private var windowBottom = 0
    private var originalAppBarOffset = 0
    private var expandedForKeyboard = false
    private val imeAnimations = mutableSetOf<WindowInsetsAnimationCompat>()
    private val imeAnimating get() = imeAnimations.isNotEmpty()
    private var maximumImeBottom = 0
    private var imeStartShift = 0f
    private var imeStartEditingFraction = 0f
    private var returnDuration = 250L
    private var returnAnimator: ValueAnimator? = null
    private var closed = false
    private var pendingUpdate: OneShotPreDrawListener? = null

    var isEditing = false
        private set

    var editingFraction = 0f
        private set

    private val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (isEditing) scheduleUpdate()
    }

    init {
        val adjustMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        else WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        window.setSoftInputMode((originalSoftInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv())
            or adjustMode)
        binding.nickname.onFocusChangeListener = View.OnFocusChangeListener { view, focused ->
            previousFocusListener?.onFocusChange(view, focused)
            scheduleUpdate()
        }
        binding.root.addOnLayoutChangeListener(layoutListener)
        ViewCompat.setWindowInsetsAnimationCallback(binding.root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    if (!closed && animation.typeMask and WindowInsetsCompat.Type.ime() != 0) {
                        cancelReturnAnimation()
                        imeStartShift = binding.heroContent.translationY - contentTranslation
                        imeStartEditingFraction = editingFraction
                        if (animation.durationMillis > 0) returnDuration = animation.durationMillis
                        imeAnimations.add(animation)
                    }
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>
                ): WindowInsetsCompat {
                    if (imeAnimating && !closed) {
                        imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                        updatePosition(imeAnimations.lastOrNull())
                    }
                    return insets
                }

                override fun onEnd(animation: WindowInsetsAnimationCompat) {
                    if (closed || animation.typeMask and WindowInsetsCompat.Type.ime() == 0) return
                    imeAnimations.remove(animation)
                    if (imeAnimating) return
                    imeBottom = targetImeBottom
                    if (targetImeBottom > 0) maximumImeBottom = targetImeBottom
                    scheduleUpdate()
                }
            })
    }

    fun onInsets(insets: WindowInsetsCompat) {
        if (closed) return
        targetImeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        if (targetImeBottom > 0) cancelReturnAnimation()
        windowBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            binding.root.context.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds.bottom
        } else {
            binding.root.getWindowVisibleDisplayFrame(visibleFrame)
            visibleFrame.bottom + targetImeBottom
        }
        if (!imeAnimating) {
            imeBottom = targetImeBottom
            scheduleUpdate()
        }
    }

    fun onHeaderOffsetChanged() {
        if (isEditing) scheduleUpdate()
    }

    private fun scheduleUpdate() {
        if (closed || pendingUpdate != null) return
        pendingUpdate = binding.root.doOnPreDraw {
            pendingUpdate = null
            if (!closed && !imeAnimating) updatePosition()
        }
        binding.root.invalidate()
    }

    private fun updatePosition(imeAnimation: WindowInsetsAnimationCompat? = null) {
        if (!binding.root.isLaidOut || !binding.nicknameLayout.isShown) return
        if (isEditing && targetImeBottom == 0) {
            if (imeAnimation != null) {
                applyReturnProgress(imeStartShift, imeStartEditingFraction,
                    imeAnimation.interpolatedFraction.coerceIn(0f, 1f))
            } else {
                animateReturn()
            }
            return
        }
        if (imeBottom == 0) return
        if (!isEditing) {
            if (!binding.nickname.hasFocus()) return
            isEditing = true
            originalAppBarOffset = appBarBehavior()?.topAndBottomOffset ?: 0
            binding.heroContent.clipChildren = false
            binding.expandedHeader.clipChildren = false
            // Keep the input's ancestors tall enough to receive touches after legacy IME resizing.
            val lastChild = binding.heroContent.getChildAt(binding.heroContent.childCount - 1)
            val fullHeight = max(binding.heroContent.height, lastChild.bottom + binding.heroContent.paddingBottom)
            binding.heroContent.updateLayoutParams<ViewGroup.LayoutParams> { height = fullHeight }
        }
        maximumImeBottom = max(maximumImeBottom, max(targetImeBottom, imeBottom))
        editingFraction = (imeBottom.toFloat() / maximumImeBottom).coerceIn(0f, 1f)
        val remaining = 1f - (imeAnimation?.interpolatedFraction?.coerceIn(0f, 1f) ?: 1f)
        editingFraction = max(editingFraction, imeStartEditingFraction * remaining)
        onEditingChanged()
        binding.nicknameLayout.getLocationOnScreen(fieldLocation)
        binding.toolbar.getLocationOnScreen(toolbarLocation)
        binding.appBarLayout.getLocationOnScreen(appBarLocation)
        val visibleTop = toolbarLocation[1] + binding.toolbar.height + gap
        val visibleBottom = min(windowBottom - imeBottom,
            appBarLocation[1] + binding.appBarLayout.height).toFloat() - gap
        if (visibleBottom - visibleTop < binding.nicknameLayout.height && !expandedForKeyboard) {
            expandedForKeyboard = true
            binding.appBarLayout.setExpanded(true, false)
            scheduleUpdate()
            return
        }
        val unshiftedTop = fieldLocation[1] - (binding.heroContent.translationY - contentTranslation)
        val targetTop = unshiftedTop.coerceIn(visibleTop,
            max(visibleTop, visibleBottom - binding.nicknameLayout.height))
        var shift = targetTop - unshiftedTop
        if (remaining > 0f && imeStartShift < 0f) shift = min(shift, imeStartShift * remaining)
        binding.heroContent.translationY = contentTranslation + shift
        binding.overallLayout.translationY = overallTranslation + shift
    }

    private fun applyReturnProgress(startShift: Float, startFraction: Float, progress: Float) {
        val remaining = 1f - progress
        binding.heroContent.translationY = contentTranslation + startShift * remaining
        binding.overallLayout.translationY = overallTranslation + startShift * remaining
        editingFraction = startFraction * remaining
        onEditingChanged()
    }

    private fun animateReturn() {
        if (returnAnimator != null) return
        val startShift = binding.heroContent.translationY - contentTranslation
        val startFraction = editingFraction
        if (!ValueAnimator.areAnimatorsEnabled() || (abs(startShift) < 0.5f && startFraction < 0.01f)) {
            finishEditing()
            return
        }
        // Some IMEs deliver the final hidden insets without a corresponding animation callback.
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = returnDuration
            interpolator = LinearOutSlowInInterpolator()
            addUpdateListener { applyReturnProgress(startShift, startFraction, it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (returnAnimator !== animation) return
                    returnAnimator = null
                    finishEditing()
                }
            })
        }
        returnAnimator = animator
        animator.start()
    }

    private fun cancelReturnAnimation() {
        val previous = returnAnimator
        returnAnimator = null
        previous?.cancel()
    }

    private fun finishEditing() {
        if (!isEditing) return
        isEditing = false
        editingFraction = 0f
        maximumImeBottom = 0
        restoreContent()
        onEditingChanged()
        if (expandedForKeyboard) {
            expandedForKeyboard = false
            binding.root.doOnPreDraw {
                if (!closed && !isEditing) {
                    appBarBehavior()?.let { behavior ->
                        val scroll = behavior.topAndBottomOffset - originalAppBarOffset
                        if (scroll > 0) behavior.onNestedPreScroll(binding.root, binding.appBarLayout,
                            binding.viewPager, 0, scroll, IntArray(2), ViewCompat.TYPE_NON_TOUCH)
                    }
                }
            }
        }
    }

    private fun appBarBehavior() =
        (binding.appBarLayout.layoutParams as CoordinatorLayout.LayoutParams).behavior as? AppBarLayout.Behavior

    private fun restoreContent() {
        binding.heroContent.translationY = contentTranslation
        binding.overallLayout.translationY = overallTranslation
        binding.heroContent.clipChildren = contentClipping
        binding.expandedHeader.clipChildren = headerClipping
        binding.heroContent.updateLayoutParams<ViewGroup.LayoutParams> { height = contentHeight }
    }

    fun close() {
        closed = true
        cancelReturnAnimation()
        imeAnimations.clear()
        pendingUpdate?.removeListener()
        pendingUpdate = null
        ViewCompat.setWindowInsetsAnimationCallback(binding.root, null)
        binding.root.removeOnLayoutChangeListener(layoutListener)
        binding.nickname.onFocusChangeListener = previousFocusListener
        restoreContent()
        window.setSoftInputMode(originalSoftInputMode)
    }
}
