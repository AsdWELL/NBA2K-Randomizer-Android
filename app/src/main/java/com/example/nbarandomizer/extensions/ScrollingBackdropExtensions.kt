package com.example.nbarandomizer.extensions

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import com.example.nbarandomizer.R
import com.example.nbarandomizer.ui.components.FadingBackdropView
import com.google.android.material.appbar.AppBarLayout

fun FadingBackdropView.applyStatusBarBlurHeight() {
    val fadeHeight = resources.getDimensionPixelSize(R.dimen.header_blur_fade_height)

    fun applyInsets(insets: WindowInsetsCompat) {
        updateLayoutParams<ViewGroup.LayoutParams> {
            height = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top + fadeHeight
        }
    }

    ViewCompat.getRootWindowInsets(this)?.let(::applyInsets)
    ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
        applyInsets(insets)
        insets
    }
    doOnAttach { ViewCompat.requestApplyInsets(it) }
}

fun FadingBackdropView.bindToScrollingContent(
    recyclerView: RecyclerView,
    source: View,
    appBar: AppBarLayout? = null
) {
    var appBarOffset = 0
    var observing = false
    var backdropActive = false

    fun updateBackdrop() {
        if (!isAttachedToWindow) return
        val listOffset = if (recyclerView.canScrollVertically(-1)) {
            recyclerView.computeVerticalScrollOffset().coerceAtLeast(1)
        } else 0
        val opacity = if (height > 0) {
            ((appBarOffset + listOffset).toFloat() / height).coerceIn(0f, 1f)
        } else 0f
        alpha = opacity
        visibility = if (opacity > 0f) View.VISIBLE else View.INVISIBLE
        if ((opacity > 0f) != backdropActive) {
            backdropActive = opacity > 0f
            setBlurSource(if (backdropActive) source else null, excludeHost = true)
        }
    }

    val scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) = updateBackdrop()
    }
    val offsetListener = AppBarLayout.OnOffsetChangedListener { _, offset ->
        appBarOffset = (-offset).coerceAtLeast(0)
        updateBackdrop()
    }
    val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBackdrop() }

    fun observe() {
        if (observing) return
        observing = true
        appBarOffset = (-(appBar?.top ?: 0)).coerceAtLeast(0)
        recyclerView.addOnScrollListener(scrollListener)
        recyclerView.addOnLayoutChangeListener(layoutListener)
        addOnLayoutChangeListener(layoutListener)
        appBar?.addOnOffsetChangedListener(offsetListener)
        updateBackdrop()
    }

    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = observe()

        override fun onViewDetachedFromWindow(view: View) {
            recyclerView.removeOnScrollListener(scrollListener)
            recyclerView.removeOnLayoutChangeListener(layoutListener)
            removeOnLayoutChangeListener(layoutListener)
            appBar?.removeOnOffsetChangedListener(offsetListener)
            setBlurSource(null)
            backdropActive = false
            observing = false
            alpha = 0f
            visibility = View.INVISIBLE
        }
    })
    if (isAttachedToWindow) observe()
}
