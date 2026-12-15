package com.duquxian.toolbox.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.duquxian.toolbox.R
import com.duquxian.toolbox.databinding.ActivityLedMarqueeBinding
import com.duquxian.toolbox.debug.DebugLogger
import com.duquxian.toolbox.led.LedMode
import com.duquxian.toolbox.led.LedDisplayFormatter

class LedMarqueeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLedMarqueeBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLedMarqueeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemUi.configure(window, binding.root)
        DebugLogger.event("LedMarquee", "Tool opened")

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
        LedDisplayActivity.openMessage(this, message)
    }

    private fun openDisplay(mode: LedMode) {
        hideKeyboard()
        when (mode) {
            LedMode.TIME -> LedDisplayActivity.openTime(this)
            LedMode.DATE_TIME -> LedDisplayActivity.openDateTime(this)
            LedMode.MESSAGE -> Unit
        }
    }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(binding.editMessage.windowToken, 0)
        binding.editMessage.clearFocus()
    }
}
