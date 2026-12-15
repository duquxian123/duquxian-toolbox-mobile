package com.duquxian.toolbox.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.duquxian.toolbox.R
import com.duquxian.toolbox.databinding.ActivityLedDisplayBinding
import com.duquxian.toolbox.debug.DebugLogger
import com.duquxian.toolbox.led.LedDisplayFormatter
import com.duquxian.toolbox.led.LedMode

class LedDisplayActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLedDisplayBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLedDisplayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val mode = intent.getStringExtra(EXTRA_MODE)
            ?.let { name -> runCatching { LedMode.valueOf(name) }.getOrNull() }
            ?: LedMode.MESSAGE
        val message = LedDisplayFormatter.normalizeMessage(
            intent.getStringExtra(EXTRA_MESSAGE).orEmpty(),
        )
        if (mode == LedMode.MESSAGE && message.isEmpty()) {
            finish()
            return
        }

        DebugLogger.event("LedDisplay", "Full-screen display started: ${mode.name}")
        configureWindow()
        binding.ledView.contentDescription = when (mode) {
            LedMode.MESSAGE -> getString(R.string.led_display_message_description, message)
            LedMode.TIME -> getString(R.string.led_display_time_description)
            LedMode.DATE_TIME -> getString(R.string.led_display_date_time_description)
        }
        binding.ledView.display(mode, message)
        binding.root.setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun configureWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, binding.root).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        private const val EXTRA_MODE = "led_mode"
        private const val EXTRA_MESSAGE = "led_message"

        fun openMessage(context: Context, message: String) {
            start(context, LedMode.MESSAGE, message)
        }

        fun openTime(context: Context) {
            start(context, LedMode.TIME)
        }

        fun openDateTime(context: Context) {
            start(context, LedMode.DATE_TIME)
        }

        private fun start(context: Context, mode: LedMode, message: String = "") {
            context.startActivity(
                Intent(context, LedDisplayActivity::class.java)
                    .putExtra(EXTRA_MODE, mode.name)
                    .putExtra(EXTRA_MESSAGE, message),
            )
        }
    }
}
