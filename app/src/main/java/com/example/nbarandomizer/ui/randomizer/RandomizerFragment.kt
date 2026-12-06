package com.example.nbarandomizer.ui.randomizer

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.SeekBar
import android.widget.Toast
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.nbarandomizer.R
import com.example.nbarandomizer.databinding.FragmentRandomizerBinding
import com.example.nbarandomizer.extensions.avoidBottomNavigationOverlap
import com.example.nbarandomizer.extensions.applyTopOverlayInset
import com.example.nbarandomizer.models.Position
import com.example.nbarandomizer.viewModels.RandomizerViewModel
import com.example.nbarandomizer.viewModels.SharedViewModel
import com.google.android.material.chip.Chip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class RandomizerFragment : Fragment() {
    private var _binding: FragmentRandomizerBinding? = null
    private val binding get() = _binding!!
    private val sharedViewModel: SharedViewModel by activityViewModels()
    private val randomizerViewModel: RandomizerViewModel by activityViewModels()
    private var generationJob: Job? = null
    private var balancedModeAnimator: ValueAnimator? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRandomizerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        postponeEnterTransition()
        val controls = requireActivity().findViewById<View>(R.id.roster_controls)
        val contentPaddingTop = view.paddingTop
        view.applyTopOverlayInset(controls) { inset ->
            view.updatePadding(top = contentPaddingTop + inset)
        }
        binding.root.avoidBottomNavigationOverlap(binding.randomizeButton)
        binding.randomizeButton.setBlurSource(binding.root)

        binding.playersCountSeekBar.progress = randomizerViewModel.playersCount - 1
        binding.playersCountTextView.text = "Игроков: ${randomizerViewModel.playersCount}"
        binding.twoTeamsRow.apply {
            switchLabel.setText(R.string.twoTeamsText)
            modeSwitch.contentDescription = switchLabel.text
            modeSwitch.isChecked = randomizerViewModel.twoTeams
        }
        binding.balancedModeRow.apply {
            switchLabel.setText(R.string.balanced_mode_label)
            modeSwitch.contentDescription = switchLabel.text
        }
        updateBalancedModeRow(animate = false)
        binding.positionsChips.isSingleSelection = randomizerViewModel.playersCount == 1

        Position.entries.forEach { position ->
            val chip = layoutInflater.inflate(R.layout.chip, binding.positionsChips, false) as Chip
            chip.text = position.name
            chip.isSaveEnabled = false
            binding.positionsChips.addView(chip)
            chip.isChecked = position in randomizerViewModel.selectedPositions
            chip.setOnCheckedChangeListener { _, checked ->
                generationJob?.cancel()
                randomizerViewModel.selectPosition(position, checked)
            }
        }

        binding.playersCountSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (randomizerViewModel.playersCount != progress + 1) generationJob?.cancel()
                randomizerViewModel.playersCount = progress + 1
                binding.positionsChips.isSingleSelection = progress == 0
                binding.playersCountTextView.text = "Игроков: ${randomizerViewModel.playersCount}"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        binding.twoTeamsRow.modeSwitch.setOnCheckedChangeListener { _, checked ->
            generationJob?.cancel()
            randomizerViewModel.twoTeams = checked
            updateBalancedModeRow(animate = true)
        }
        binding.balancedModeRow.modeSwitch.setOnCheckedChangeListener { _, checked ->
            generationJob?.cancel()
            randomizerViewModel.balancedMode = checked
        }

        binding.randomizeButton.setOnClickListener { randomize() }
        binding.resetBtn.setOnClickListener {
            generationJob?.cancel()
            randomizerViewModel.reset()
        }
        binding.historyCard.setOnClickListener {
            generationJob?.cancel()
            parentFragmentManager.beginTransaction()
                .add(R.id.container, HistoryFragment(), HistoryFragment.TAG)
                .addToBackStack(HistoryFragment.TAG)
                .commit()
        }
        randomizerViewModel.remainingPlayers.observe(viewLifecycleOwner) {
            binding.remainingPlayersTextView.text = "Осталось игроков: ${it.size}"
        }

        view.doOnPreDraw { startPostponedEnterTransition() }
    }

    private fun updateBalancedModeRow(animate: Boolean) {
        val row = binding.balancedModeRow
        val container = binding.balancedModeContainer
        val show = randomizerViewModel.twoTeams
        row.modeSwitch.isChecked = randomizerViewModel.balancedMode
        row.modeSwitch.isEnabled = show
        stopBalancedModeAnimation()

        fun finish() {
            container.isVisible = show
            container.updateLayoutParams { height = WRAP_CONTENT }
            row.root.updateLayoutParams { height = WRAP_CONTENT }
        }

        val width = binding.twoTeamsRow.root.width
        if (!animate || width == 0) {
            finish()
            return
        }

        val startHeight = if (container.isVisible) {
            container.layoutParams.height.takeIf { it >= 0 } ?: container.height
        } else 0
        row.root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val fullHeight = row.root.measuredHeight
        val endHeight = if (show) fullHeight else 0
        if (startHeight == endHeight) {
            finish()
            return
        }

        // The row keeps its height and slides through the clipped area above the divider.
        row.root.updateLayoutParams { height = fullHeight }
        container.updateLayoutParams { height = startHeight }
        container.isVisible = true

        balancedModeAnimator = ValueAnimator.ofInt(startHeight, endHeight).apply {
            duration = 220L
            addUpdateListener { animator ->
                container.updateLayoutParams { height = animator.animatedValue as Int }
            }
            doOnEnd {
                finish()
                balancedModeAnimator = null
            }
        }
        balancedModeAnimator?.start()
    }

    private fun stopBalancedModeAnimation() {
        balancedModeAnimator?.apply {
            removeAllListeners()
            removeAllUpdateListeners()
            cancel()
        }
        balancedModeAnimator = null
    }

    private fun randomize() {
        if (generationJob?.isActive == true) return
        if (sharedViewModel.isDownloadingRoster()) {
            Toast.makeText(context, "Говно скачивается", Toast.LENGTH_SHORT).show()
            return
        }
        val button = binding.randomizeButton
        generationJob = viewLifecycleOwner.lifecycleScope.launch {
            button.isEnabled = false
            try {
                randomizerViewModel.generate(sharedViewModel.selectedRoster)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Toast.makeText(context, ex.message ?: "Не удалось сформировать состав", Toast.LENGTH_SHORT).show()
                return@launch
            } finally {
                button.isEnabled = true
            }

            parentFragmentManager.beginTransaction()
                .add(R.id.container, TeamFragment(), TeamFragment.TAG)
                .addToBackStack(TeamFragment.TAG)
                .commit()
        }
    }

    override fun onStop() {
        generationJob?.cancel()
        super.onStop()
    }

    override fun onDestroyView() {
        generationJob?.cancel()
        stopBalancedModeAnimation()
        binding.playersCountSeekBar.setOnSeekBarChangeListener(null)
        binding.twoTeamsRow.modeSwitch.setOnCheckedChangeListener(null)
        binding.balancedModeRow.modeSwitch.setOnCheckedChangeListener(null)
        super.onDestroyView()
        _binding = null
    }
}
