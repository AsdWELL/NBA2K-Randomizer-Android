package com.example.nbarandomizer.ui.roster

import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModelProvider
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.FragmentFilterBinding
import com.example.nbarandomizer.extensions.createEnterTransformation
import com.example.nbarandomizer.extensions.applyStatusBarInset
import com.example.nbarandomizer.extensions.createReturnTransformation
import com.example.nbarandomizer.extensions.hide
import com.example.nbarandomizer.extensions.makeBlurBackground
import com.example.nbarandomizer.extensions.show
import com.example.nbarandomizer.models.FilterSettings
import com.example.nbarandomizer.models.Position
import com.example.nbarandomizer.models.SortingAttrs
import com.example.nbarandomizer.ui.components.GlassDropdownView
import com.example.nbarandomizer.viewModels.SharedViewModel
import com.example.nbarandomizer.viewModels.FilterViewModel
import com.google.android.material.elevation.ElevationOverlayProvider

class FilterFragment : Fragment() {
    companion object {
        const val TAG = "filter"
    }

    private var _binding: FragmentFilterBinding? = null

    private val binding get() = _binding!!

    private var _sortAscending = false
    private var sortDirectionAnimator: ObjectAnimator? = null

    private lateinit var sharedViewModel: SharedViewModel
    private val filterViewModel: FilterViewModel by viewModels()

    private fun animateAndChangeSortDirection() {
        sortDirectionAnimator?.end()
        _sortAscending = !_sortAscending

        with(binding.sortDirectionView) {
            isClickable = false

            sortDirectionAnimator = ObjectAnimator.ofFloat(this, "iconRotation", iconRotation,
                iconRotation + 180f).apply {
                duration = 300
                interpolator = AccelerateDecelerateInterpolator()
                doOnEnd {
                    isClickable = true
                    sortDirectionAnimator = null
                }
                start()
            }
        }
    }

    private fun initializeDropdown(
        dropdown: GlassDropdownView,
        values: List<String>,
        selectedValue: String,
        label: TextView,
        addNoneValue: Boolean = true
    ) {
        dropdown.setItems(if (addNoneValue) listOf(FilterSettings.FILTER_NONE_VALUE) + values else values)
        dropdown.selectedValue = selectedValue
        dropdown.menuTitle = label.text
        dropdown.menuLabelView = label
    }

    private fun initializeFilters() {
        val settings = filterViewModel.draft ?: sharedViewModel.filterSettings.copy().also {
            filterViewModel.draft = it
        }
        with(binding.filterNameView) {
            setText(settings.name)
        }

        initializeDropdown(binding.filterPositionView.root, Position.entries.map { it.toString() },
            settings.position, binding.positionLabel)

        initializeDropdown(binding.filterTeamView.root,
            sharedViewModel.selectedRoster.map { it.team }.distinct().sorted(), settings.team, binding.teamLabel)

        initializeDropdown(binding.sortingView.root, SortingAttrs.entries.map { it.title },
            settings.sortingAttr, binding.sortingLabel, addNoneValue = false)

        with(binding.sortDirectionView) {
            if (settings.sortAscending)
                iconRotation = 90f
            else
                iconRotation = -90f

            _sortAscending = settings.sortAscending
        }
    }

    private fun setOnClickListeners() {
        binding.backBtn.setOnClickListener { requireActivity().onBackPressedDispatcher.onBackPressed() }
        binding.sortDirectionView.setOnClickListener {
            animateAndChangeSortDirection()
        }

        binding.resetBtn.setOnClickListener {
            with(binding) {
                filterNameView.text?.clear()
                filterPositionView.root.selectedValue = FilterSettings.FILTER_NONE_VALUE
                filterTeamView.root.selectedValue = FilterSettings.FILTER_NONE_VALUE
                sortingView.root.selectedValue = SortingAttrs.Overall.title

                if (_sortAscending)
                    animateAndChangeSortDirection()
            }
        }

        binding.saveFiltersBtn.setOnClickListener {
            saveDraft()
            val draft = filterViewModel.draft!!
            sharedViewModel.filterSettings = draft.copy(name = draft.name.trim())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFilterBinding.inflate(inflater, container, false)

        postponeEnterTransition()

        sharedViewModel = ViewModelProvider(requireActivity())[SharedViewModel::class.java]

        binding.root.setOnClickListener {}

        setOnClickListeners()
        
        initializeFilters()

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.applyStatusBarInset()
        val blurSource = requireActivity().findViewById<View>(R.id.viewPager)
        binding.filterContainer.setBlurSource(blurSource)
        val panelColor = ElevationOverlayProvider(requireContext()).compositeOverlayIfNeeded(
            binding.filterContainer.cardBackgroundColor.defaultColor,
            binding.filterContainer.cardElevation, binding.filterContainer)
        val menuColor = ColorUtils.compositeColors(
            ContextCompat.getColor(requireContext(), R.color.glass_surface_tint), panelColor)
        listOf(binding.filterTeamView.root, binding.filterPositionView.root, binding.sortingView.root)
            .forEach { dropdown ->
                dropdown.setBlurSource(blurSource)
                dropdown.menuBackgroundColor = menuColor
            }

        view.doOnPreDraw {
            startPostponedEnterTransition()
        }

        val searchButton = requireActivity().findViewById<View>(R.id.filter_button)

        if (searchButton != null) {
            enterTransition = createEnterTransformation(searchButton, binding.filterContainer) {
                searchButton.hide()
            }
            returnTransition = createReturnTransformation(binding.filterContainer, searchButton) {
                searchButton.show()
            }
        }

        makeBlurBackground()
    }

    private fun saveDraft() {
        filterViewModel.draft = FilterSettings(
            name = binding.filterNameView.text.toString(),
            team = binding.filterTeamView.root.selectedValue,
            position = binding.filterPositionView.root.selectedValue,
            sortingAttr = binding.sortingView.root.selectedValue,
            sortAscending = _sortAscending
        )
    }

    override fun onDestroyView() {
        saveDraft()
        sortDirectionAnimator?.cancel()
        super.onDestroyView()
        _binding = null
    }
}
