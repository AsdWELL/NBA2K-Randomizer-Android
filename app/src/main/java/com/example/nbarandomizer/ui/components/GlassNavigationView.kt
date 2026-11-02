package com.example.nbarandomizer.ui.components

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.LayoutInflater
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.appcompat.widget.AppCompatImageButton
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnLayout
import androidx.viewpager2.widget.ViewPager2
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.ViewGlassNavigationBinding
import com.example.nbarandomizer.databinding.ViewGlassNavigationItemBinding
import com.example.nbarandomizer.extensions.addNavigationIconGlow
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class GlassNavigationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : BlurredNavigationLayout(context, attrs, defStyleAttr) {
    data class Item(
        @IdRes val id: Int,
        @DrawableRes val icon: Int,
        @StringRes val label: Int,
        val page: Int? = null
    )

    private data class PageItem(
        val page: Int,
        val button: AppCompatImageButton,
        val glow: Drawable
    )

    private val binding = ViewGlassNavigationBinding.inflate(LayoutInflater.from(context), this)
    private var pageItems = emptyList<PageItem>()
    private var pager: ViewPager2? = null
    private var onReselected: ((Int) -> Unit)? = null
    private var navigationPosition = 0f
    private val activeColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary)
    private val inactiveColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)

    private val pageCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
            updateIndicator(position + positionOffset)
        }

        override fun onPageSelected(position: Int) = updateSelection(position)

        override fun onPageScrollStateChanged(state: Int) {
            val pager = pager ?: return
            if (!itemsLaidOut()) return
            if (state == ViewPager2.SCROLL_STATE_DRAGGING) {
                binding.bottomNavigationIndicator.beginDrag(indicatorLeft(navigationPosition))
            } else {
                binding.bottomNavigationIndicator.animateTo(indicatorLeft(pager.currentItem.toFloat()))
                if (state == ViewPager2.SCROLL_STATE_IDLE) updateIndicator(pager.currentItem.toFloat())
            }
        }
    }

    init {
        setBackgroundResource(R.drawable.bottom_navigation_background)
        elevation = resources.getDimension(R.dimen.bottom_navigation_elevation)
        clipChildren = false
        clipToPadding = false
    }

    fun setItems(items: List<Item>) {
        check(pager == null) { "Set navigation items before attaching a ViewPager2" }
        binding.bottomNavigationItems.removeAllViews()
        binding.bottomNavigationIndicator.visibility = INVISIBLE
        val inflater = LayoutInflater.from(context)
        pageItems = items.mapNotNull { item ->
            val button = ViewGlassNavigationItemBinding.inflate(inflater, binding.bottomNavigationItems, false).root
            button.id = item.id
            button.setImageResource(item.icon)
            button.contentDescription = context.getString(item.label)
            button.tooltipText = button.contentDescription
            button.isEnabled = item.page != null
            binding.bottomNavigationItems.addView(button)
            item.page?.let { page ->
                button.setOnClickListener {
                    val currentPager = pager ?: return@setOnClickListener
                    if (currentPager.currentItem == page) onReselected?.invoke(page)
                    else currentPager.currentItem = page
                }
                PageItem(page, button, button.addNavigationIconGlow())
            }
        }.sortedBy { it.page }
        require(pageItems.map { it.page } == pageItems.indices.toList()) {
            "Navigation pages must be consecutive and start at zero"
        }
    }

    fun attachTo(viewPager: ViewPager2, onReselected: ((Int) -> Unit)? = null) {
        require(pageItems.isNotEmpty()) { "Set navigation items before attaching a ViewPager2" }
        detachFromViewPager()
        pager = viewPager
        this.onReselected = onReselected
        setBlurSource(viewPager)
        binding.bottomNavigationIndicator.onPositionChanged = ::updateColors
        viewPager.registerOnPageChangeCallback(pageCallback)
        updateSelection(viewPager.currentItem)
        doOnLayout {
            if (pager === viewPager) {
                binding.bottomNavigationIndicator.snapTo(indicatorLeft(viewPager.currentItem.toFloat()))
                updateIndicator(viewPager.currentItem.toFloat())
            }
        }
    }

    fun detachFromViewPager() {
        pager?.unregisterOnPageChangeCallback(pageCallback)
        pager = null
        onReselected = null
        binding.bottomNavigationIndicator.onPositionChanged = null
    }

    private fun itemsLaidOut() = pageItems.firstOrNull()?.button?.width?.let { it > 0 } == true

    private fun updateSelection(position: Int) {
        pageItems.forEach { it.button.isSelected = it.page == position }
        val pager = pager ?: return
        if (!itemsLaidOut()) return
        if (pager.scrollState == ViewPager2.SCROLL_STATE_IDLE) {
            binding.bottomNavigationIndicator.snapTo(indicatorLeft(position.toFloat()))
            updateIndicator(position.toFloat())
        } else if (pager.scrollState == ViewPager2.SCROLL_STATE_SETTLING) {
            binding.bottomNavigationIndicator.animateTo(indicatorLeft(position.toFloat()))
        }
    }

    private fun itemLeft(index: Int): Float =
        (binding.bottomNavigationItems.left + pageItems[index].button.left).toFloat()

    private fun indicatorLeft(position: Float): Float {
        val bounded = position.coerceIn(0f, pageItems.lastIndex.toFloat())
        val start = bounded.toInt()
        val end = (start + 1).coerceAtMost(pageItems.lastIndex)
        return itemLeft(start) + (itemLeft(end) - itemLeft(start)) * (bounded - start)
    }

    private fun updateIndicator(position: Float) {
        navigationPosition = position.coerceIn(0f, pageItems.lastIndex.toFloat())
        if (!itemsLaidOut()) return
        if (pager?.scrollState == ViewPager2.SCROLL_STATE_DRAGGING) {
            val start = navigationPosition.toInt().coerceAtMost((pageItems.size - 2).coerceAtLeast(0))
            val end = (start + 1).coerceAtMost(pageItems.lastIndex)
            binding.bottomNavigationIndicator.followDrag(
                indicatorLeft(navigationPosition), itemLeft(start), itemLeft(end)
            )
        }
    }

    private fun updateColors(left: Float) {
        if (pageItems.isEmpty()) return
        var position = pageItems.indices.minByOrNull { abs(left - itemLeft(it)) }?.toFloat() ?: 0f
        for (index in 0 until pageItems.lastIndex) {
            val start = itemLeft(index)
            val end = itemLeft(index + 1)
            if (start != end && left in min(start, end)..max(start, end)) {
                position = index + ((left - start) / (end - start)).coerceIn(0f, 1f)
                break
            }
        }
        pageItems.forEachIndexed { index, item ->
            val strength = (1f - abs(index - position)).coerceIn(0f, 1f)
            item.button.imageTintList = ColorStateList.valueOf(
                ColorUtils.blendARGB(inactiveColor, activeColor, strength)
            )
            item.glow.alpha = (180 * strength).toInt()
        }
    }
}
