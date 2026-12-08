package com.example.nbarandomizer.ui.playerDetails

import android.os.Bundle
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.transition.TransitionSet
import android.transition.TransitionValues
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.os.bundleOf
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.transition.doOnCancel
import androidx.core.transition.doOnEnd
import androidx.core.transition.doOnStart
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.viewModels
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.FitCenter
import com.bumptech.glide.signature.ObjectKey
import com.example.nbarandomizer.App
import com.example.nbarandomizer.R
import com.example.nbarandomizer.adapters.PlayerDetailsViewPagerAdapter
import com.example.nbarandomizer.databinding.FragmentPlayerDetailsBinding
import com.example.nbarandomizer.extensions.createEnterTransformation
import com.example.nbarandomizer.extensions.createReturnTransformation
import com.example.nbarandomizer.extensions.findByTransitionName
import com.example.nbarandomizer.extensions.gone
import com.example.nbarandomizer.extensions.show
import com.example.nbarandomizer.extensions.submitOnEnter
import com.example.nbarandomizer.models.IPlayerBase
import com.example.nbarandomizer.models.PlayerDetails
import com.example.nbarandomizer.models.SearchPlayerResult
import com.example.nbarandomizer.ui.components.TeamCardBackgroundView
import com.example.nbarandomizer.ui.components.GlassNavigationView
import com.example.nbarandomizer.ui.providers.TeamAppearanceProvider
import com.example.nbarandomizer.ui.transformations.BottomBlurTransformation
import com.example.nbarandomizer.viewModels.PlayerDetailsViewModel
import com.example.nbarandomizer.viewModels.SharedViewModel
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.transition.platform.MaterialContainerTransform
import kotlinx.serialization.json.Json
import java.io.File
import android.widget.Toast
import kotlin.math.abs

class PlayerDetailsFragment : Fragment() {
    companion object {
        const val TAG = "details"
        private const val ARG_TRANSITION_NAME = "sourceTransitionName"

        fun newInstance(
            player: IPlayerBase,
            transitionName: String?,
            details: PlayerDetails? = null,
            nicknameEditable: Boolean = true
        ) = PlayerDetailsFragment().apply {
            val preview = SearchPlayerResult(
                player.id, player.name, player.team, player.overall, player.url, player.photoUrl
            )
            arguments = bundleOf(
                PlayerDetailsViewModel.ARG_PLAYER to Json.encodeToString(preview),
                PlayerDetailsViewModel.ARG_DETAILS to details?.let { Json.encodeToString(it) },
                PlayerDetailsViewModel.ARG_NICKNAME to details?.nickname,
                PlayerDetailsViewModel.ARG_NICKNAME_EDITABLE to nicknameEditable,
                ARG_TRANSITION_NAME to transitionName
            )
        }
    }

    private var _binding: FragmentPlayerDetailsBinding? = null
    private val binding get() = _binding!!
    private val sharedViewModel: SharedViewModel by activityViewModels()
    private val detailsViewModel: PlayerDetailsViewModel by viewModels()
    private var enterFinished = false
    private var previousLightStatusBars: Boolean? = null
    private var fullscreenParent: ViewGroup? = null
    private var parentClippedToPadding = true
    private val readyPages = mutableSetOf<Class<out Fragment>>()
    private var nicknameKeyboardController: NicknameKeyboardController? = null
    private var headerMorphController: PlayerHeaderMorphController? = null
    private var headerOffset = 0

    private fun setMainInfo() {
        val player = detailsViewModel.player
        with(binding) {
            Glide.with(root)
                .load(player.photoUrl)
                .signature(ObjectKey("${player.team}_${player.photoUrl}"))
                .transform(FitCenter(), BottomBlurTransformation())
                .into(photo)
            Glide.with(root)
                .load(player.photoUrl)
                .signature(ObjectKey("${player.team}_${player.photoUrl}"))
                .circleCrop()
                .into(smallPhoto)
            name.text = player.name
            smallName.text = detailsViewModel.nicknameDraft.ifBlank { player.name }
            team.text = player.team
            collapsedDetails.text = player.team
            overallCardView.bind(player.overall)
            collapsedOverall.bind(player.overall)
            val appearances = TeamAppearanceProvider.get(requireContext())
            TeamCardBackgroundView(teamBackground, teamLogo, 0f, appearances).bind(player.team)
            TeamCardBackgroundView(collapsedTeamBackground, collapsedTeamLogo, 0f, appearances)
                .bind(player.team)
            collapsedHeaderBlur.setSurfaceTint(collapsedTeamBackground.background, 0.35f)
            val contentColor = MaterialColors.getColor(root, android.R.attr.colorBackground)
            headerBottomFade.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(ColorUtils.setAlphaComponent(contentColor, 0), contentColor)
            )
        }
    }

    private fun configureSystemInsets() {
        val header = binding
        val window = requireActivity().window
        previousLightStatusBars = WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars
        val toolbarHeight = header.toolbar.layoutParams.height
        val backdropFadeHeight = resources.getDimensionPixelSize(R.dimen.header_blur_fade_height)
        val overallTopMargin = resources.getDimensionPixelSize(R.dimen.player_details_overall_top_margin)
        val navigationBottomMargin = resources.getDimensionPixelSize(R.dimen.bottom_navigation_bottom_margin)
        ViewCompat.setOnApplyWindowInsetsListener(header.root) { root, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val parent = root.parent as? ViewGroup
            if (fullscreenParent == null && parent != null) {
                fullscreenParent = parent
                parentClippedToPadding = parent.clipToPadding
                parent.clipToPadding = false
            }
            root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = -(parent?.paddingTop ?: 0)
            }
            val compactHeaderHeight = toolbarHeight + systemBars.top
            header.heroContent.updatePadding(top = compactHeaderHeight)
            header.toolbar.updateLayoutParams { height = compactHeaderHeight }
            header.collapsedBackground.updateLayoutParams { height = compactHeaderHeight }
            header.collapsedHeaderBlur.updateLayoutParams { height = compactHeaderHeight + backdropFadeHeight }
            header.toolbar.updatePadding(top = systemBars.top)
            header.collapsingToolbar.minimumHeight = compactHeaderHeight
            // Let the page fill the space behind the pinned toolbar. Its top padding
            // preserves the initial content position and scrolls away with the page.
            header.viewPager.updateLayoutParams<CoordinatorLayout.LayoutParams> {
                topMargin = -compactHeaderHeight
            }
            header.overallLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = overallTopMargin + systemBars.top
            }
            header.detailsNavigation.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = navigationBottomMargin + systemBars.bottom
            }
            nicknameKeyboardController?.onInsets(insets)
            insets
        }
        ViewCompat.requestApplyInsets(header.root)
        updateHeaderChrome()
    }

    private fun updateHeaderChrome() {
        val window = requireActivity().window
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        val arrowColor = ContextCompat.getColor(requireContext(), R.color.roster_player_name)
        binding.backBtn.imageTintList = ColorStateList.valueOf(arrowColor)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        readyPages.clear()
        _binding = FragmentPlayerDetailsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        postponeEnterTransition()
        enterFinished = savedInstanceState != null
        if (detailsViewModel.nicknameEditable) {
            nicknameKeyboardController = NicknameKeyboardController(binding, requireActivity().window,
                ::updateHeaderAppearance)
        }
        configureSystemInsets()
        setMainInfo()
        headerMorphController = PlayerHeaderMorphController(binding)
        binding.detailsNavigation.setItems(listOf(
            GlassNavigationView.Item(R.id.attributes_navigation, R.drawable.bar_chart_24px,
                R.string.navigation_attributes, page = 0),
            GlassNavigationView.Item(R.id.badges_navigation, R.drawable.workspace_premium_24px,
                R.string.navigation_badges, page = 1)
        ))
        if (!detailsViewModel.nicknameEditable) binding.nicknameLayout.gone()
        binding.nickname.setText(detailsViewModel.nicknameDraft)
        binding.nickname.doAfterTextChanged {
            detailsViewModel.nicknameDraft = it?.toString().orEmpty()
            binding.smallName.text = detailsViewModel.nicknameDraft.ifBlank { detailsViewModel.player.name }
        }
        binding.nickname.submitOnEnter(EditorInfo.IME_ACTION_DONE)
        binding.nicknameLayout.setEndIconOnClickListener {
            binding.nickname.requestFocus()
            binding.nickname.setSelection(binding.nickname.text?.length ?: 0)
            WindowCompat.getInsetsController(requireActivity().window, binding.root)
                .show(WindowInsetsCompat.Type.ime())
        }
        binding.backBtn.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        binding.appBarLayout.addOnOffsetChangedListener { _, verticalOffset ->
            headerOffset = verticalOffset
            updateHeaderAppearance()
            nicknameKeyboardController?.onHeaderOffsetChanged()
        }

        detailsViewModel.details.observe(viewLifecycleOwner) { details ->
            if (details == null) {
                binding.nicknameLayout.gone()
                return@observe
            }
            if (detailsViewModel.nicknameEditable) binding.nicknameLayout.show()
            if (binding.nickname.text.toString() != detailsViewModel.nicknameDraft) {
                binding.nickname.setText(detailsViewModel.nicknameDraft)
            }
            binding.team.text = listOf(details.team, details.position, "${details.height}cm")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            binding.collapsedDetails.text = binding.team.text
            if (binding.viewPager.adapter == null) {
                binding.viewPager.offscreenPageLimit = 2
                binding.viewPager.adapter = PlayerDetailsViewPagerAdapter(this)
                binding.detailsNavigation.attachTo(binding.viewPager, ::scrollToTop)
            }
            if (enterFinished) showContent()
        }
        detailsViewModel.error.observe(viewLifecycleOwner) { message ->
            if (message != null) {
                detailsViewModel.consumeError()
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                if (!parentFragmentManager.isStateSaved &&
                    parentFragmentManager.fragments.lastOrNull { it.isVisible } === this) {
                    parentFragmentManager.popBackStack()
                }
            }
        }
        val service = (requireActivity().application as App).playersService
        detailsViewModel.loadDetails(service::downloadLatest2KVersionPlayerDetails)

        configureTransitions()
        view.doOnPreDraw { startPostponedEnterTransition() }
    }

    private fun scrollToTop(page: Int) {
        val pageFragment = childFragmentManager.fragments.firstOrNull {
            when (page) {
                0 -> it is AttributesFragment
                1 -> it is BadgesFragment
                else -> false
            }
        }
        (pageFragment?.view as? NestedScrollView)?.smoothScrollTo(0, 0)
        binding.appBarLayout.setExpanded(true, true)
    }

    private fun updateHeaderAppearance() {
        val total = binding.appBarLayout.totalScrollRange
        val percentage = if (total == 0) 0f else (abs(headerOffset).toFloat() / total).coerceIn(0f, 1f)
        val expandedAlpha = (1f - percentage * 1.5f).coerceIn(0f, 1f)
        val editingFraction = nicknameKeyboardController?.editingFraction ?: 0f
        val expandedContentAlpha = expandedAlpha + (1f - expandedAlpha) * editingFraction
        binding.heroContent.alpha = expandedContentAlpha
        binding.headerShade.alpha = expandedContentAlpha
        binding.collapsedText.alpha = percentage
        headerMorphController?.update(percentage, editingFraction)
    }

    internal fun onPageReady(page: Fragment) {
        val binding = _binding ?: return
        readyPages.add(page.javaClass)
        if (readyPages.size == binding.viewPager.adapter?.itemCount) {
            binding.progressBar.gone()
        }
    }

    internal fun configurePageInsets(page: View) {
        val contentPaddingTop = page.paddingTop
        val contentGap = maxOf(page.paddingBottom,
            resources.getDimensionPixelSize(R.dimen.bottom_navigation_action_gap))
        val reservedBottom = contentGap +
            resources.getDimensionPixelSize(R.dimen.bottom_navigation_height) +
            resources.getDimensionPixelSize(R.dimen.bottom_navigation_bottom_margin)
        ViewCompat.setOnApplyWindowInsetsListener(page) { view, insets ->
            view.updatePadding(top = contentPaddingTop + binding.toolbar.layoutParams.height,
                bottom = reservedBottom +
                insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom)
            insets
        }
        ViewCompat.requestApplyInsets(page)
    }

    private fun showContent() {
        _binding?.let {
            it.viewPager.show()
            it.detailsNavigation.show()
        }
    }

    private fun configureTransitions() {
        val transitionName = arguments?.getString(ARG_TRANSITION_NAME)
        binding.root.transitionName = transitionName
        val source = transitionName?.let {
            requireActivity().findViewById<View>(R.id.container).findByTransitionName(it, binding.root)
        }
        if (source == null) {
            enterFinished = true
            if (detailsViewModel.details.value != null) showContent()
            return
        }
        val sourcePhoto = source.findViewById<View>(R.id.photo)
        // ImageViews draw without a DST_OUT mask in the transition overlay.
        // Keep the source portrait circular through the transform's own clipping.
        val sourcePhotoShape = ShapeAppearanceModel.builder()
            .setAllCornerSizes(RelativeCornerSize(0.5f))
            .build()
        enterTransition = TransitionSet().apply {
            ordering = TransitionSet.ORDERING_TOGETHER
            addTransition(createEnterTransformation(source, binding.root) {
                enterFinished = true
                if (detailsViewModel.details.value != null) showContent()
            }.apply {
                isElevationShadowEnabled = false
                fadeMode = MaterialContainerTransform.FADE_MODE_CROSS
            })
            if (sourcePhoto != null) {
                addTransition(createEnterTransformation(sourcePhoto, binding.photoContainer).apply {
                    startShapeAppearanceModel = sourcePhotoShape
                    isElevationShadowEnabled = false
                    fadeMode = MaterialContainerTransform.FADE_MODE_CROSS
                })
            }
        }
        val header = binding
        val headerMorph = headerMorphController
        val photoReturn = sourcePhoto?.let {
            createReturnTransformation(header.photoContainer, it).apply {
                endShapeAppearanceModel = sourcePhotoShape
                isElevationShadowEnabled = false
                fadeMode = MaterialContainerTransform.FADE_MODE_CROSS
            }
        }
        returnTransition = object : TransitionSet() {
            override fun captureStartValues(transitionValues: TransitionValues) {
                // Fragment transitions clone their children. Configure the running copy.
                if (photoReturn != null) {
                    val currentPhotoReturn = getTransitionAt(1) as MaterialContainerTransform
                    val compact = header.smallPhotoContainer.alpha > 0f
                    currentPhotoReturn.startView = if (compact) {
                        header.smallPhotoContainer
                    } else header.photoContainer
                    currentPhotoReturn.startShapeAppearanceModel = if (compact) sourcePhotoShape else null
                }
                super.captureStartValues(transitionValues)
            }
        }.apply {
            ordering = TransitionSet.ORDERING_TOGETHER
            doOnStart { headerMorph?.setTransitionRunning(true) }
            doOnEnd { headerMorph?.setTransitionRunning(false) }
            doOnCancel { headerMorph?.setTransitionRunning(false) }
            addTransition(createReturnTransformation(header.root, source).apply {
                isElevationShadowEnabled = false
                fadeMode = MaterialContainerTransform.FADE_MODE_CROSS
            })
            photoReturn?.let(::addTransition)
        }
    }

    private fun saveNickname() {
        if (!detailsViewModel.nicknameEditable) return
        val details = detailsViewModel.details.value ?: return
        val nickname = detailsViewModel.nicknameDraft.trim().ifEmpty { null }
        if (details.nickname != nickname) {
            sharedViewModel.setNickname(details.name, nickname)
            sharedViewModel.saveNicknames(File(requireContext().filesDir, sharedViewModel.nicknamesFile))
        }
    }

    override fun onDestroyView() {
        if (isRemoving || activity?.isFinishing == true) saveNickname()
        nicknameKeyboardController?.close()
        nicknameKeyboardController = null
        headerMorphController?.close()
        headerMorphController = null
        headerOffset = 0
        binding.collapsedHeaderBlur.setBlurSource(null)
        binding.detailsNavigation.detachFromViewPager()
        binding.viewPager.adapter = null
        ViewCompat.setOnApplyWindowInsetsListener(binding.root, null)
        fullscreenParent?.clipToPadding = parentClippedToPadding
        fullscreenParent = null
        previousLightStatusBars?.let { light ->
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = light
            }
        }
        previousLightStatusBars = null
        readyPages.clear()
        super.onDestroyView()
        _binding = null
    }
}
