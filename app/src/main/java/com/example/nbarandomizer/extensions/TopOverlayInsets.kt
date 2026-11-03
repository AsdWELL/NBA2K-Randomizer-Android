package com.example.nbarandomizer.extensions

import android.view.View

fun View.applyTopOverlayInset(overlay: View, onInsetChanged: (Int) -> Unit) {
    val contentLocation = IntArray(2)
    val overlayLocation = IntArray(2)
    var lastInset = -1

    fun updateInset() {
        if (!isAttachedToWindow || !isLaidOut || !overlay.isLaidOut) return
        getLocationInWindow(contentLocation)
        overlay.getLocationInWindow(overlayLocation)
        val inset = (overlayLocation[1] + overlay.height - contentLocation[1]).coerceAtLeast(0)
        if (inset != lastInset) {
            lastInset = inset
            onInsetChanged(inset)
        }
    }

    val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateInset() }
    fun observe() {
        overlay.addOnLayoutChangeListener(layoutListener)
        addOnLayoutChangeListener(layoutListener)
        updateInset()
    }

    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(view: View) = observe()

        override fun onViewDetachedFromWindow(view: View) {
            overlay.removeOnLayoutChangeListener(layoutListener)
            removeOnLayoutChangeListener(layoutListener)
        }
    })
    if (isAttachedToWindow) observe()
}
