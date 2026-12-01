package com.example.nbarandomizer.ui

import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.animation.LinearInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.widget.ViewPager2
import com.example.nbarandomizer.App
import com.example.nbarandomizer.R
import com.example.nbarandomizer.adapters.MainViewPagerAdapter
import com.example.nbarandomizer.databinding.ActivityMainBinding
import com.example.nbarandomizer.models.Epoch
import com.example.nbarandomizer.models.Version2K
import com.example.nbarandomizer.services.PlayersService
import com.example.nbarandomizer.ui.components.GlassNavigationView
import com.example.nbarandomizer.ui.components.GlassDropdownView
import com.example.nbarandomizer.ui.roster.RosterFragment
import com.example.nbarandomizer.ui.search.SearchFragment
import com.example.nbarandomizer.viewModels.SharedViewModel
import com.example.nbarandomizer.viewModels.RandomizerViewModel
import com.example.nbarandomizer.viewModels.RosterStatusHost
import com.example.nbarandomizer.viewModels.UiState
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    private lateinit var sharedViewModel: SharedViewModel

    private val playersService: PlayersService
        get() = (applicationContext as App).playersService

    private val downloadingAnimator by lazy {
        createDownloadingAnimation()
    }

    private val pageCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
            updateRosterHeaderBlur(position + positionOffset)
        }

        override fun onPageSelected(position: Int) {
            binding.loadingStatusContainer.isVisible = position == 0
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        sharedViewModel = ViewModelProvider(this)[SharedViewModel::class.java]

        binding = ActivityMainBinding.inflate(layoutInflater)

        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, 0)
            binding.rosterControls.updateLayoutParams<ConstraintLayout.LayoutParams> {
                topMargin = systemBars.top
            }
            binding.bottomNavigation.updateLayoutParams<ConstraintLayout.LayoutParams> {
                bottomMargin = resources.getDimensionPixelSize(R.dimen.bottom_navigation_bottom_margin) + systemBars.bottom
            }
            insets
        }

        initializeViewPager()

        binding.rosterPicker.setBlurSource(binding.viewPager)
        binding.searchBar.root.setBlurSource(binding.viewPager)
        binding.refreshBtn.setBlurSource(binding.viewPager)
        binding.epochSpinner.root.setBlurSource(binding.viewPager)
        binding.versionSpinner.root.setBlurSource(binding.viewPager)

        observeViewModelStates()

        binding.refreshBtn.setOnClickListener { downloadRoster() }

        setSearchListener()

        playersService.notifyProgressBar = sharedViewModel::onDetailsDownloaded

        val randomizerViewModel = ViewModelProvider(this)[RandomizerViewModel::class.java]
        sharedViewModel.selectedRosterBinding.observe(this) {
            randomizerViewModel.onRosterChanged(it, sharedViewModel.rosterRevision)
        }
        sharedViewModel.detailsProgress.observe(this) { binding.loadingStatus.progress = it }

        getNicknames()

        loadRosterAndDetailsIntoCache()
    }

    override fun onResume() {
        super.onResume()

        initializeSpinners()

        if (sharedViewModel.uiState.value is UiState.Idle)
            getRoster()
    }

    private fun setSearchListener() {
        binding.searchBar.root.setOnClickListener {
            supportFragmentManager
                .beginTransaction()
                .add(R.id.container, SearchFragment(), "search")
                .addToBackStack("search")
                .commit()
        }
    }

    private fun tryLoadResourceFileIntoCache(fileName: String, resourceName: String) {
        val file = File(applicationContext.filesDir, fileName)

        if (!file.exists()) {
            val resourceId = applicationContext.resources.getIdentifier(
                resourceName,
                "raw",
                applicationContext.packageName
            )

            val inputStream = applicationContext.resources.openRawResource(resourceId)

            FileOutputStream(file).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }
    }

    private fun loadRosterAndDetailsIntoCache() {
        Version2K.entries.forEach { version ->
            if (version == Version2K.latest())
                return@forEach

            Epoch.entries.forEach { epoch ->
                val rosterFileName = playersService.getRosterFileName(epoch, version)
                val detailsFileName = playersService.getDetailsFileName(epoch, version)

                tryLoadResourceFileIntoCache(rosterFileName, rosterFileName.substringBeforeLast("."))
                tryLoadResourceFileIntoCache(detailsFileName, detailsFileName.substringBeforeLast("."))
            }
        }
    }

    private fun getNicknames() {
        val file = File(applicationContext.filesDir, sharedViewModel.nicknamesFile)

        if (!file.exists()) {
            val inputStream = applicationContext.resources.openRawResource(R.raw.nicknames)

            FileOutputStream(file).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }

        sharedViewModel.getNicknames(file)
    }

    private fun initializeSpinners() {
        binding.epochSpinner.root.menuTitle = getString(R.string.roster_epoch_menu_title)
        binding.versionSpinner.root.menuTitle = getString(R.string.roster_version_menu_title)
        initializeSpinner(binding.epochSpinner.root, Epoch.entries.map { it.toString() })
        binding.epochSpinner.root.selectedValue = sharedViewModel.epoch.toString()

        initializeSpinner(binding.versionSpinner.root, Version2K.entries.map { it.toString() })
        binding.versionSpinner.root.selectedValue = sharedViewModel.version.toString()
    }

    private fun initializeSpinner(dropdown: GlassDropdownView, values: List<String>) {
        dropdown.setItems(values)
        dropdown.onItemSelected = { getRoster() }
    }

    private fun initializeViewPager() {
        with(binding.viewPager) {
            offscreenPageLimit = 2
            adapter = MainViewPagerAdapter(this@MainActivity)
            registerOnPageChangeCallback(pageCallback)
        }
        binding.loadingStatusContainer.isVisible = binding.viewPager.currentItem == 0
        updateRosterHeaderBlur(binding.viewPager.currentItem.toFloat())

        binding.bottomNavigation.setItems(listOf(
            GlassNavigationView.Item(R.id.tournament_navigation, R.drawable.emoji_events_24px,
                R.string.navigation_tournament),
            GlassNavigationView.Item(R.id.randomizer_navigation, R.drawable.dices_24px,
                R.string.navigation_randomizer, page = 0),
            GlassNavigationView.Item(R.id.roster_navigation, R.drawable.sports_basketball_24px,
                R.string.navigation_roster, page = 1),
            GlassNavigationView.Item(R.id.settings_navigation, R.drawable.settings_24px,
                R.string.navigation_settings)
        ))
        binding.bottomNavigation.attachTo(binding.viewPager) { page ->
            if (page == 1) {
                supportFragmentManager.fragments.filterIsInstance<RosterFragment>()
                    .firstOrNull()?.scrollToTop()
            }
        }
    }

    private fun updateRosterHeaderBlur(pagePosition: Float) {
        val opacity = (1f - abs(pagePosition - 1f)).coerceIn(0f, 1f)
        with(binding.rosterHeaderBlur) {
            alpha = opacity
            isVisible = opacity > 0f
            setBlurSource(if (isVisible) binding.viewPager else null)
        }
    }

    private fun createDownloadingAnimation(): ObjectAnimator {
        return ObjectAnimator.ofFloat(binding.refreshBtn, "iconRotation", 0f, 360f).apply {
            duration = 800
            repeatCount = ObjectAnimator.INFINITE
            interpolator = LinearInterpolator()
        }
    }

    private fun startDownloadingAnimation() {
        if (!downloadingAnimator.isRunning)
            downloadingAnimator.start()
    }

    private fun getSelectedEpoch(): Epoch {
        return Epoch.valueOf(binding.epochSpinner.root.selectedValue)
    }

    private fun getSelectedVersion(): Version2K {
        return Version2K.valueOf("_${binding.versionSpinner.root.selectedValue}")
    }

    private fun observeViewModelStates() {
        sharedViewModel.uiState.observe(this) {
            binding.loadingStatus.render(it, RosterStatusHost.Randomizer)
            when(it) {
                is UiState.LoadingRoster -> {
                    startDownloadingAnimation()
                }

                is UiState.SuccessRoster -> {
                    downloadingAnimator.end()
                }

                is UiState.LoadingDetails -> {
                    startDownloadingAnimation()
                }

                is UiState.SuccessDetails -> {
                    downloadingAnimator.end()
                }

                is UiState.Error -> {
                    downloadingAnimator.end()
                }

                else -> Unit
            }
        }
    }

    private fun downloadRoster() {
        if (sharedViewModel.version == Version2K.latest())
            sharedViewModel.downloadRosterAndDetails(playersService, getSelectedEpoch(), getRosterStatusHost())
    }

    private fun getRoster() {
        sharedViewModel.getRosterAndDetails(playersService, getSelectedEpoch(), getSelectedVersion(), getRosterStatusHost())
    }

    private fun getRosterStatusHost(): RosterStatusHost =
        if (binding.viewPager.currentItem == 1) RosterStatusHost.Roster else RosterStatusHost.Randomizer

    override fun onDestroy() {
        binding.viewPager.unregisterOnPageChangeCallback(pageCallback)
        binding.bottomNavigation.detachFromViewPager()
        downloadingAnimator.cancel()
        if (!isChangingConfigurations) playersService.notifyProgressBar = null

        super.onDestroy()
    }
}
