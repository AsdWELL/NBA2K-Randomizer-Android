package com.example.nbarandomizer.ui.components

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.PopupWindow
import androidx.annotation.ColorInt
import androidx.core.view.doOnLayout
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.PopupGlassDropdownBinding
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class GlassDropdownPopup(
    private val anchor: GlassDropdownView,
    private val items: List<String>,
    selectedValue: String,
    blurSource: View,
    private val onSelected: (String) -> Unit,
    private val onClosed: () -> Unit
) : PopupWindow(anchor.context) {
    private val binding = PopupGlassDropdownBinding.inflate(LayoutInflater.from(anchor.context))
    private val defaultBackgroundColor = binding.menuContainer.cardBackgroundColor
    private val sourceBounds = RectF()
    private val menuBounds = RectF()
    private var animator: ValueAnimator? = null
    private var progress = 0f
    private var closing = false
    private var pendingSelection: String? = null
    private var labelTransition: DropdownLabelTransition? = null

    init {
        contentView = binding.root
        width = ViewGroup.LayoutParams.MATCH_PARENT
        height = ViewGroup.LayoutParams.MATCH_PARENT
        isFocusable = true
        isClippingEnabled = false
        inputMethodMode = INPUT_METHOD_NOT_NEEDED
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        animationStyle = 0
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        binding.root.setOnClickListener { dismiss() }
        binding.menuContainer.setOnClickListener {}
        binding.menuHeader.root.setOnClickListener { dismiss() }
        binding.menuContainer.setBlurSource(blurSource)
        updateBackgroundColor(anchor.menuBackgroundColor)
        binding.optionsList.isVerticalScrollBarEnabled = false
        binding.optionsList.adapter = ArrayAdapter(anchor.context, R.layout.item_glass_dropdown_option, items)
        binding.optionsList.setOnItemClickListener { _, _, position, _ ->
            if (!closing) {
                pendingSelection = items[position]
                anchor.selectedValue = items[position]
                dismiss()
            }
        }
        updateSelection(selectedValue)
        setOnDismissListener {
            animator?.cancel()
            animator = null
            labelTransition?.close()
            labelTransition = null
            val selected = pendingSelection
            pendingSelection = null
            onClosed()
            selected?.let(onSelected)
        }
    }

    fun updateBackgroundColor(@ColorInt color: Int?) {
        binding.menuContainer.setCardBackgroundColor(color?.let { ColorStateList.valueOf(it) }
            ?: defaultBackgroundColor)
    }

    fun updateSelection(value: String) {
        binding.menuHeader.valueLabel.text = value
        updateTitle()
        val index = items.indexOf(value)
        if (index >= 0) binding.optionsList.setItemChecked(index, true)
    }

    fun updateTitle() {
        val title = anchor.menuTitle
        binding.menuHeader.titleLabel.text = title
        binding.menuHeader.titleLabel.isVisible = !title.isNullOrEmpty()
        binding.menuHeader.root.contentDescription = title?.takeIf { it.isNotEmpty() }
            ?: binding.menuHeader.valueLabel.text
        renderTitleProgress(progress)
    }

    fun show() {
        showAtLocation(anchor.rootView, Gravity.NO_GRAVITY, 0, 0)
        binding.root.doOnPreDraw {
            if (!isShowing) return@doOnPreDraw
            if (!anchor.isAttachedToWindow || !calculateBounds()) {
                dismissImmediately()
                return@doOnPreDraw
            }
            anchor.jumpDrawablesToCurrentState()
            if (binding.menuHeader.titleLabel.isVisible) {
                labelTransition = DropdownLabelTransition.create(anchor.menuLabelView,
                    binding.menuHeader.titleLabel, binding.root)
            }
            binding.menuContainer.isVisible = true
            renderProgress(0f)
            animateTo(1f)
        }
    }

    private fun calculateBounds(): Boolean {
        val rootLocation = IntArray(2)
        val anchorLocation = IntArray(2)
        binding.root.getLocationOnScreen(rootLocation)
        anchor.getLocationOnScreen(anchorLocation)
        sourceBounds.set((anchorLocation[0] - rootLocation[0]).toFloat(),
            (anchorLocation[1] - rootLocation[1]).toFloat(),
            (anchorLocation[0] - rootLocation[0] + anchor.width).toFloat(),
            (anchorLocation[1] - rootLocation[1] + anchor.height).toFloat())

        val visibleBounds = Rect()
        anchor.getWindowVisibleDisplayFrame(visibleBounds)
        visibleBounds.offset(-rootLocation[0], -rootLocation[1])
        if (!visibleBounds.intersect(0, 0, binding.root.width, binding.root.height)) return false
        val margin = anchor.resources.getDimensionPixelSize(R.dimen.dropdown_menu_screen_margin)
        // Preserve the anchor's edge when it is closer to the screen edge than the usual menu margin.
        val horizontalMargin = min(margin, min(sourceBounds.left - visibleBounds.left,
            visibleBounds.right - sourceBounds.right).coerceAtLeast(0f).roundToInt())
        visibleBounds.inset(horizontalMargin, 0)
        if (visibleBounds.width() <= 0 || visibleBounds.height() <= 0) return false

        val menuWidth = min(visibleBounds.width().toFloat(), max(sourceBounds.width(),
            anchor.resources.getDimension(R.dimen.dropdown_menu_min_width)))
        val rowHeight = anchor.resources.getDimension(R.dimen.roster_control_height)
        val listPadding = anchor.resources.getDimension(R.dimen.dropdown_menu_list_padding) * 2
        val availableHeight = (visibleBounds.bottom - margin - sourceBounds.top)
            .coerceAtLeast(sourceBounds.height())
        val menuHeight = min(availableHeight, anchor.height + items.size * rowHeight + listPadding)
        val alignEnd = sourceBounds.centerX() > binding.root.width / 2f
        val left = (if (alignEnd) sourceBounds.right - menuWidth else sourceBounds.left)
            .coerceIn(visibleBounds.left.toFloat(), visibleBounds.right - menuWidth)
        val top = sourceBounds.top
        menuBounds.set(left, top, left + menuWidth, top + menuHeight)
        return true
    }

    override fun dismiss() {
        if (!isShowing || closing) return
        closing = true
        binding.optionsList.isEnabled = false
        if (!anchor.isAttachedToWindow) dismissImmediately()
        else if (progress == 0f) finishDismiss()
        else animateTo(0f)
    }

    fun dismissImmediately() {
        pendingSelection = null
        finishDismiss()
    }

    private fun finishDismiss() {
        animator?.cancel()
        animator = null
        super.dismiss()
    }

    private fun animateTo(target: Float) {
        animator?.cancel()
        binding.optionsList.isVerticalScrollBarEnabled = false
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = (250L * abs(target - progress)).roundToInt().toLong()
            interpolator = LinearOutSlowInInterpolator()
            addUpdateListener { renderProgress(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false

                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    animator = null
                    if (target == 0f) finishDismiss()
                    else binding.menuContainer.doOnLayout {
                        if (isShowing && !closing && progress == 1f) {
                            binding.optionsList.isVerticalScrollBarEnabled = true
                            binding.optionsList.requestFocus()
                        }
                    }
                }
            })
            start()
        }
    }

    private fun renderProgress(value: Float) {
        progress = value
        fun interpolate(start: Float, end: Float) = start + (end - start) * value
        binding.menuContainer.layoutParams = (binding.menuContainer.layoutParams as FrameLayout.LayoutParams).apply {
            width = interpolate(sourceBounds.width(), menuBounds.width()).roundToInt().coerceAtLeast(1)
            height = interpolate(sourceBounds.height(), menuBounds.height()).roundToInt().coerceAtLeast(1)
            leftMargin = interpolate(sourceBounds.left, menuBounds.left).roundToInt()
            topMargin = interpolate(sourceBounds.top, menuBounds.top).roundToInt()
        }
        binding.menuContainer.radius = interpolate(sourceBounds.height() / 2f,
            anchor.resources.getDimension(R.dimen.dropdown_menu_corner_radius))
        binding.optionsList.alpha = ((value - 0.15f) / 0.5f).coerceIn(0f, 1f)
        binding.menuHeader.dropdownArrow.rotation = value * 180f
        renderTitleProgress(value)
    }

    private fun renderTitleProgress(value: Float) {
        labelTransition?.let {
            it.setProgress(value)
            binding.menuHeader.valueLabel.alpha = (1f - value / 0.25f).coerceIn(0f, 1f)
            return
        }
        val titleProgress = if (binding.menuHeader.titleLabel.isVisible)
            ((value - 0.1f) / 0.6f).coerceIn(0f, 1f) else 0f
        binding.menuHeader.valueLabel.alpha = 1f - titleProgress
        binding.menuHeader.titleLabel.alpha = titleProgress
    }
}
