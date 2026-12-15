package com.duquxian.toolbox.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.duquxian.toolbox.R
import com.duquxian.toolbox.databinding.ActivityLedMarqueeBinding
import com.duquxian.toolbox.debug.DebugLogger
import com.duquxian.toolbox.led.LedDensity
import com.duquxian.toolbox.led.LedDisplayConfig
import com.duquxian.toolbox.led.LedDisplayFormatter
import com.duquxian.toolbox.led.LedInkColor
import com.duquxian.toolbox.led.LedMode
import com.duquxian.toolbox.led.LedMotion
import com.duquxian.toolbox.led.LedPreferences
import com.duquxian.toolbox.led.LedSpeed
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class LedMarqueeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLedMarqueeBinding
    private lateinit var preferences: LedPreferences
    private lateinit var colorOptions: List<ColorOption>
    private var config = LedDisplayConfig()
    private var renderingControls = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLedMarqueeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemUi.configure(window, binding.root)
        DebugLogger.event("LedMarquee", "Tool opened")

        preferences = LedPreferences(this)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.layoutMessage.helperText = getString(
            R.string.led_marquee_helper,
            resources.getInteger(R.integer.led_max_message_length),
        )
        binding.editMessage.doAfterTextChanged {
            if (binding.layoutMessage.error != null && !it.isNullOrBlank()) {
                binding.layoutMessage.error = null
            }
        }
        binding.editMessage.setOnEditorActionListener { _, actionId, event ->
            val isDoneKey = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_DONE || isDoneKey) {
                playTypedMessage()
                true
            } else {
                false
            }
        }
        binding.buttonPlay.setOnClickListener { playTypedMessage() }
        binding.rowTime.setOnClickListener { openDisplay(LedMode.TIME) }
        binding.rowDateTime.setOnClickListener { openDisplay(LedMode.DATE_TIME) }

        bindColorOptions()
        bindDisplayControls()
        lifecycleScope.launch {
            config = preferences.settings.first()
            renderConfig()
        }
    }

    private fun bindColorOptions() {
        colorOptions = listOf(
            ColorOption(LedInkColor.RED, binding.colorRed, binding.swatchRed),
            ColorOption(LedInkColor.ORANGE, binding.colorOrange, binding.swatchOrange),
            ColorOption(LedInkColor.AMBER, binding.colorAmber, binding.swatchAmber),
            ColorOption(LedInkColor.GREEN, binding.colorGreen, binding.swatchGreen),
            ColorOption(LedInkColor.CYAN, binding.colorCyan, binding.swatchCyan),
            ColorOption(LedInkColor.BLUE, binding.colorBlue, binding.swatchBlue),
            ColorOption(LedInkColor.PURPLE, binding.colorPurple, binding.swatchPurple),
            ColorOption(LedInkColor.WHITE, binding.colorWhite, binding.swatchWhite),
        )
        colorOptions.forEach { option ->
            option.swatch.backgroundTintList = ColorStateList.valueOf(option.color.rgb)
            option.target.setOnClickListener {
                updateConfig(config.copy(color = option.color))
            }
        }
    }

    private fun bindDisplayControls() {
        binding.toggleMotion.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || renderingControls) return@addOnButtonCheckedListener
            val motion = if (checkedId == R.id.buttonMotionStatic) {
                LedMotion.STATIC
            } else {
                LedMotion.SCROLL
            }
            updateConfig(config.copy(motion = motion))
        }
        binding.toggleSpeed.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || renderingControls) return@addOnButtonCheckedListener
            speedForButton(checkedId)?.let { speed ->
                updateConfig(config.copy(speed = speed))
            }
        }
        binding.toggleDensity.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked || renderingControls) return@addOnButtonCheckedListener
            densityForButton(checkedId)?.let { density ->
                updateConfig(config.copy(density = density))
            }
        }
        binding.switchBorder.setOnClickListener {
            if (!renderingControls) {
                updateConfig(config.copy(borderEnabled = !config.borderEnabled))
            }
        }
    }

    private fun updateConfig(newConfig: LedDisplayConfig) {
        config = newConfig
        renderConfig()
        lifecycleScope.launch {
            preferences.update(newConfig)
        }
    }

    private fun renderConfig() {
        renderingControls = true
        binding.toggleMotion.check(
            if (config.motion == LedMotion.STATIC) {
                R.id.buttonMotionStatic
            } else {
                R.id.buttonMotionScroll
            },
        )
        binding.groupSpeed.visibility = if (config.motion == LedMotion.SCROLL) View.VISIBLE else View.GONE
        binding.toggleSpeed.check(buttonForSpeed(config.speed))
        binding.toggleDensity.check(buttonForDensity(config.density))
        binding.switchBorder.setText(
            if (config.borderEnabled) R.string.switch_enabled else R.string.switch_disabled,
        )
        binding.switchBorder.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (config.borderEnabled) R.color.red_primary else R.color.surface_alt,
            ),
        )
        binding.switchBorder.setTextColor(
            ContextCompat.getColor(
                this,
                if (config.borderEnabled) R.color.on_primary else R.color.red_primary,
            ),
        )
        binding.textSpeedValue.text = getString(
            R.string.led_level_value,
            speedLabel(config.speed),
            config.speed.percent,
        )
        binding.textDensityValue.text = getString(
            R.string.led_level_value,
            densityLabel(config.density),
            config.density.percent,
        )
        binding.textColorValue.text = colorLabel(config.color)
        colorOptions.forEach { option ->
            val selected = option.color == config.color
            option.target.isSelected = selected
            if (selected) {
                option.target.setBackgroundResource(R.drawable.bg_led_swatch_selected)
            } else {
                option.target.background = null
            }
        }
        renderingControls = false
    }

    private fun playTypedMessage() {
        val message = LedDisplayFormatter.normalizeMessage(
            binding.editMessage.text?.toString().orEmpty(),
        )
        if (message.isEmpty()) {
            binding.layoutMessage.error = getString(R.string.led_marquee_empty)
            binding.editMessage.requestFocus()
            return
        }
        binding.layoutMessage.error = null
        hideKeyboard()
        LedDisplayActivity.openMessage(this, message, config)
    }

    private fun openDisplay(mode: LedMode) {
        hideKeyboard()
        when (mode) {
            LedMode.TIME -> LedDisplayActivity.openTime(this, config)
            LedMode.DATE_TIME -> LedDisplayActivity.openDateTime(this, config)
            LedMode.MESSAGE -> Unit
        }
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.editMessage.windowToken, 0)
        binding.editMessage.clearFocus()
    }

    private fun speedForButton(buttonId: Int): LedSpeed? {
        return when (buttonId) {
            R.id.buttonSpeedVerySlow -> LedSpeed.VERY_SLOW
            R.id.buttonSpeedSlow -> LedSpeed.SLOW
            R.id.buttonSpeedStandard -> LedSpeed.STANDARD
            R.id.buttonSpeedFast -> LedSpeed.FAST
            R.id.buttonSpeedVeryFast -> LedSpeed.VERY_FAST
            else -> null
        }
    }

    private fun buttonForSpeed(speed: LedSpeed): Int {
        return when (speed) {
            LedSpeed.VERY_SLOW -> R.id.buttonSpeedVerySlow
            LedSpeed.SLOW -> R.id.buttonSpeedSlow
            LedSpeed.STANDARD -> R.id.buttonSpeedStandard
            LedSpeed.FAST -> R.id.buttonSpeedFast
            LedSpeed.VERY_FAST -> R.id.buttonSpeedVeryFast
        }
    }

    private fun densityForButton(buttonId: Int): LedDensity? {
        return when (buttonId) {
            R.id.buttonDensityVerySparse -> LedDensity.VERY_SPARSE
            R.id.buttonDensitySparse -> LedDensity.SPARSE
            R.id.buttonDensityStandard -> LedDensity.STANDARD
            R.id.buttonDensityDense -> LedDensity.DENSE
            R.id.buttonDensityVeryDense -> LedDensity.VERY_DENSE
            else -> null
        }
    }

    private fun buttonForDensity(density: LedDensity): Int {
        return when (density) {
            LedDensity.VERY_SPARSE -> R.id.buttonDensityVerySparse
            LedDensity.SPARSE -> R.id.buttonDensitySparse
            LedDensity.STANDARD -> R.id.buttonDensityStandard
            LedDensity.DENSE -> R.id.buttonDensityDense
            LedDensity.VERY_DENSE -> R.id.buttonDensityVeryDense
        }
    }

    private fun speedLabel(speed: LedSpeed): String {
        return getString(
            when (speed) {
                LedSpeed.VERY_SLOW -> R.string.led_speed_very_slow
                LedSpeed.SLOW -> R.string.led_speed_slow
                LedSpeed.STANDARD -> R.string.led_speed_standard
                LedSpeed.FAST -> R.string.led_speed_fast
                LedSpeed.VERY_FAST -> R.string.led_speed_very_fast
            },
        )
    }

    private fun densityLabel(density: LedDensity): String {
        return getString(
            when (density) {
                LedDensity.VERY_SPARSE -> R.string.led_density_very_sparse
                LedDensity.SPARSE -> R.string.led_density_sparse
                LedDensity.STANDARD -> R.string.led_density_standard
                LedDensity.DENSE -> R.string.led_density_dense
                LedDensity.VERY_DENSE -> R.string.led_density_very_dense
            },
        )
    }

    private fun colorLabel(color: LedInkColor): String {
        return getString(
            when (color) {
                LedInkColor.RED -> R.string.led_color_red
                LedInkColor.ORANGE -> R.string.led_color_orange
                LedInkColor.AMBER -> R.string.led_color_amber
                LedInkColor.GREEN -> R.string.led_color_green
                LedInkColor.CYAN -> R.string.led_color_cyan
                LedInkColor.BLUE -> R.string.led_color_blue
                LedInkColor.PURPLE -> R.string.led_color_purple
                LedInkColor.WHITE -> R.string.led_color_white
            },
        )
    }

    private data class ColorOption(
        val color: LedInkColor,
        val target: View,
        val swatch: View,
    )
}
