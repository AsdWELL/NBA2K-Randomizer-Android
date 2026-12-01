package com.example.nbarandomizer.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.example.nbarandomizer.databinding.ViewRosterStatusBinding
import com.example.nbarandomizer.viewModels.RosterStatusHost
import com.example.nbarandomizer.viewModels.UiState

class RosterStatusView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {
    private val binding = ViewRosterStatusBinding.inflate(LayoutInflater.from(context), this)

    var progress: Int
        get() = binding.progressBar.progress
        set(value) { binding.progressBar.progress = value }

    init {
        orientation = VERTICAL
    }

    fun render(state: UiState, host: RosterStatusHost) {
        val message = when (state) {
            is UiState.LoadingRoster -> "Загрузка ростера..."
            is UiState.LoadingDetails -> "Загрузка атрибутов игроков..."
            is UiState.Error -> state.msg.takeIf { state.host == host }
            else -> null
        }
        binding.statusTextView.text = message.orEmpty()
        isVisible = message != null
        if (state is UiState.LoadingDetails) binding.progressBar.show()
        else binding.progressBar.hide()
    }
}
