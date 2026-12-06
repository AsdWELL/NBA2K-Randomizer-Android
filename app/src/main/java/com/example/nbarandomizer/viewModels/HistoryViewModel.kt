package com.example.nbarandomizer.viewModels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel

class HistoryViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    fun selectedPage(gameIndex: Int, slotIndex: Int): Int? = savedState[pageKey(gameIndex, slotIndex)]

    fun selectPage(gameIndex: Int, slotIndex: Int, page: Int) {
        savedState[pageKey(gameIndex, slotIndex)] = page
    }

    private fun pageKey(gameIndex: Int, slotIndex: Int) = "history_page_${gameIndex}_$slotIndex"
}
