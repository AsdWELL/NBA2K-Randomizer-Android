package com.example.nbarandomizer.ui.search

import android.content.Context
import android.os.Bundle
import android.transition.Fade
import android.transition.TransitionSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.transition.doOnEnd
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.nbarandomizer.App
import com.example.nbarandomizer.R
import com.example.nbarandomizer.adapters.PlayerRowAdapter
import com.example.nbarandomizer.databinding.FragmentSearchBinding
import com.example.nbarandomizer.extensions.createEnterTransformation
import com.example.nbarandomizer.extensions.applyStatusBarInset
import com.example.nbarandomizer.extensions.applyTopOverlayInset
import com.example.nbarandomizer.extensions.bindToScrollingContent
import com.example.nbarandomizer.extensions.createReturnTransformation
import com.example.nbarandomizer.extensions.submitOnEnter
import com.example.nbarandomizer.listeners.IPlayerDetailsListener
import com.example.nbarandomizer.models.IPlayerBase
import com.example.nbarandomizer.models.SearchPlayerResult
import com.example.nbarandomizer.ui.playerDetails.PlayerDetailsFragment
import com.example.nbarandomizer.viewModels.SearchViewModel

class SearchFragment : Fragment(), IPlayerDetailsListener {
    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!
    private val searchViewModel: SearchViewModel by viewModels()
    private lateinit var adapter: PlayerRowAdapter<SearchPlayerResult>

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        postponeEnterTransition()
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.searchContent.applyStatusBarInset()
        configureResultsInsets()
        binding.root.setOnClickListener {}
        binding.backBtn.setOnClickListener { parentFragmentManager.popBackStack() }
        binding.backBtn.setBlurSource(binding.resultsContainer)
        binding.searchCapsule.setBlurSource(binding.resultsContainer)
        binding.clearSearchButton.setOnClickListener { binding.searchView.text?.clear() }
        adapter = PlayerRowAdapter.search(this)
        adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
        binding.recyclerView.layoutManager = LinearLayoutManager(context)
        binding.recyclerView.adapter = adapter
        binding.headerBlur.root.bindToScrollingContent(binding.recyclerView, binding.resultsContainer)

        val service = (requireActivity().application as App).playersService
        binding.searchView.setText(searchViewModel.query)
        binding.searchView.doAfterTextChanged {
            updateClearButton()
            searchViewModel.search(it?.toString().orEmpty(), service::searchPlayers)
        }
        binding.searchView.setOnFocusChangeListener { _, _ -> updateClearButton() }
        updateClearButton()
        binding.searchView.submitOnEnter(EditorInfo.IME_ACTION_SEARCH)
        searchViewModel.results.observe(viewLifecycleOwner) { adapter.submitList(it) }
        searchViewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        }
        searchViewModel.error.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                searchViewModel.consumeError()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
        searchViewModel.search(searchViewModel.query, service::searchPlayers)

        val searchBar = requireActivity().findViewById<View>(R.id.search_bar)
        if (searchBar != null) {
            enterTransition = TransitionSet().apply {
                ordering = TransitionSet.ORDERING_TOGETHER
                addTransition(createEnterTransformation(searchBar, binding.searchCapsule))
                addTransition(createContentFade(Fade.IN))
                doOnEnd { showKeyboard() }
            }
            returnTransition = TransitionSet().apply {
                ordering = TransitionSet.ORDERING_TOGETHER
                addTransition(createReturnTransformation(binding.searchCapsule, searchBar))
                addTransition(createContentFade(Fade.OUT))
            }
        }
        view.doOnPreDraw { startPostponedEnterTransition() }
    }

    private fun updateClearButton() {
        val currentBinding = _binding ?: return
        currentBinding.clearSearchButton.isVisible = currentBinding.searchView.hasFocus() &&
            !currentBinding.searchView.text.isNullOrEmpty()
    }

    private fun configureResultsInsets() {
        val recyclerView = binding.recyclerView
        val progressBar = binding.progressBar
        val contentPaddingTop = recyclerView.paddingTop
        val contentPaddingBottom = recyclerView.paddingBottom
        val progressTopMargin = (progressBar.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        recyclerView.applyTopOverlayInset(binding.searchToolbar) { inset ->
            val contentTop = contentPaddingTop + inset
            recyclerView.updatePadding(top = contentTop)
            binding.headerBlur.root.updateLayoutParams<ViewGroup.LayoutParams> {
                height = inset
            }
            progressBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = contentTop + progressTopMargin
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(recyclerView) { view, insets ->
            view.updatePadding(
                bottom = contentPaddingBottom + insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(recyclerView)
    }

    private fun createContentFade(mode: Int) = Fade(mode).apply {
        duration = 350
        interpolator = LinearOutSlowInInterpolator()
        addTarget(binding.searchBackground)
        addTarget(binding.backBtn)
        addTarget(binding.resultsContainer)
        addTarget(binding.headerBlur.root)
    }

    private fun showKeyboard() {
        val searchView = _binding?.searchView ?: return
        if (!isAdded) return
        searchView.requestFocus()
        val keyboard = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        keyboard?.showSoftInput(searchView, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun showPlayerDetails(player: IPlayerBase, playerCard: View) {
        binding.searchView.clearFocus()
        val keyboard = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        keyboard?.hideSoftInputFromWindow(binding.searchView.windowToken, 0)

        parentFragmentManager.beginTransaction()
            .add(
                R.id.container,
                PlayerDetailsFragment.newInstance(
                    player, playerCard.transitionName, nicknameEditable = false
                ),
                PlayerDetailsFragment.TAG
            )
            .addToBackStack(PlayerDetailsFragment.TAG)
            .commit()
    }

    override fun onDestroyView() {
        binding.searchView.onFocusChangeListener = null
        binding.recyclerView.adapter = null
        super.onDestroyView()
        _binding = null
    }
}
