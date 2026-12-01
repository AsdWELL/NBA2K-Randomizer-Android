package com.example.nbarandomizer.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.Spinner
import android.widget.TextView
import com.example.nbarandomizer.databinding.ViewGlassDropdownFieldBinding

class GlassDropdownView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {
    private val binding = ViewGlassDropdownFieldBinding.inflate(LayoutInflater.from(context), this, true)
    private var items = emptyList<String>()
    private var blurSource: View? = null
    private var menu: GlassDropdownPopup? = null

    var onItemSelected: ((String) -> Unit)? = null

    var menuLabelView: TextView? = null

    var menuBackgroundColor: Int? = null
        set(value) {
            field = value
            menu?.updateBackgroundColor(value)
        }

    var menuTitle: CharSequence? = null
        set(value) {
            field = value
            menu?.updateTitle()
        }

    var selectedValue: String
        get() = binding.valueLabel.text.toString()
        set(value) {
            binding.valueLabel.text = value
            menu?.updateSelection(value)
        }

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener { toggleMenu() }
    }

    fun setItems(values: List<String>) {
        menu?.dismissImmediately()
        items = values.toList()
    }

    fun setBlurSource(source: View) {
        blurSource = source
    }

    private fun toggleMenu() {
        menu?.let {
            it.dismiss()
            return
        }
        if (items.isEmpty() || !isAttachedToWindow || width == 0) return
        menu = GlassDropdownPopup(this, items, selectedValue, blurSource ?: rootView,
            onSelected = { value ->
                selectedValue = value
                onItemSelected?.invoke(value)
            },
            onClosed = { menu = null }
        ).also { it.show() }
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = Spinner::class.java.name
        info.text = selectedValue
        info.setCanOpenPopup(true)
    }

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.className = Spinner::class.java.name
        event.text.add(selectedValue)
    }

    override fun onDetachedFromWindow() {
        menu?.dismissImmediately()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE) menu?.dismissImmediately()
    }
}
