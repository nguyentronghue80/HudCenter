package com.example.autocast

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.hudcenter.app.Coordinator
import com.hudcenter.app.HomeActivity
import com.hudcenter.app.Welcome

class PromptActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var countDownTimer: CountDownTimer? = null
    private var promptScheduled = false
    private var closing = false
    private var promptMode = Mode.CONNECT
    private var connectedDisplayName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)

        DiagnosticRecorder.snapshot(this, "prompt_open")
        determinePromptMode()

        // Che do tu ket noi khi khoi dong khong can cua so overlay.
        if (isSilentBootMode()) {
            schedulePromptIfNeeded()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            if (source() == Source.MANUAL) {
                startActivity(
                    HomeActivity.settingsIntent(
                        context = this,
                        returnToPrompt = true
                    )
                )
                finish()
            } else {
                finishAndRemoveTask()
            }
            return
        }

        schedulePromptIfNeeded()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (overlayView == null) {
            closing = false
            promptScheduled = false
            determinePromptMode()
            schedulePromptIfNeeded()
        }
    }

    override fun onDestroy() {
        if (source() == Source.BOOT) Coordinator.onPromptClosed()
        handler.removeCallbacksAndMessages(null)
        countDownTimer?.cancel()
        removeOverlay()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Khong dong cua so bang phim Back de tranh bam nham khi dang lai xe.
    }

    private fun source(): Source {
        val value = intent.getStringExtra(EXTRA_SOURCE) ?: Source.MANUAL.name
        return runCatching { Source.valueOf(value) }.getOrDefault(Source.MANUAL)
    }

    private fun isSilentBootMode(): Boolean =
        source() == Source.BOOT &&
            AppPreferences.getBootConnectMode(this) ==
            AppPreferences.BootConnectMode.AUTO_CONNECT_SILENT

    private fun determinePromptMode() {
        if (source() == Source.BOOT) {
            promptMode = Mode.CONNECT
            connectedDisplayName = null
            return
        }

        val state = ConnectionStateDetector.detect(this)
        DiagnosticRecorder.state(this, "prompt", state)
        promptMode = if (state.connected) Mode.DISCONNECT else Mode.CONNECT
        connectedDisplayName = state.displayName
    }

    private fun schedulePromptIfNeeded() {
        if (promptScheduled || overlayView != null) return
        promptScheduled = true

        val applyDelay = intent.getBooleanExtra(EXTRA_APPLY_CONFIGURED_DELAY, false)
        val delaySeconds = if (applyDelay) {
            AppPreferences.getBootDelaySeconds(this)
        } else {
            0
        }

        handler.postDelayed(
            {
                if (isSilentBootMode()) {
                    startSilentBootConnection()
                } else {
                    showOverlay()
                }
            },
            maxOf(
                delaySeconds.coerceAtLeast(0) * 1_000L,
                if (applyDelay) Welcome.bootWaitMs(this) else 0L
            )
        )
    }

    private fun startSilentBootConnection() {
        if (closing || isFinishing || isDestroyed) return
        closing = true

        val currentState = ConnectionStateDetector.detect(this)
        if (currentState.connected) {
            BluetoothSyncManager.startForHudState(
                context = this,
                hudConnected = true,
                hudName = currentState.displayName
            )
            finishPrompt(removeTask = true)
            return
        }

        if (!AppPreferences.isAutoSelectEnabled(this)) {
            Toast.makeText(
                this,
                R.string.silent_error_auto_select_disabled,
                Toast.LENGTH_LONG
            ).show()
            finishPrompt(removeTask = true)
            return
        }

        if (!AccessibilityHelper.isHudServiceEnabled(this)) {
            Toast.makeText(
                this,
                R.string.silent_error_accessibility_disabled,
                Toast.LENGTH_LONG
            ).show()
            finishPrompt(removeTask = true)
            return
        }

        CastSettingsLauncher.openAndStartConnect(this, silent = true)
        finishPrompt(removeTask = true)
    }

    private fun showOverlay() {
        if (isFinishing || isDestroyed || overlayView != null) return
        if (!Settings.canDrawOverlays(this)) {
            finishPrompt(removeTask = true)
            return
        }

        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_prompt_overlay, null)
        val titleText = view.findViewById<TextView>(R.id.textPromptTitle)
        val messageText = view.findViewById<TextView>(R.id.textPromptMessage)
        val yesButton = view.findViewById<Button>(R.id.buttonYes)
        val noButton = view.findViewById<Button>(R.id.buttonNo)
        val settingsButton = view.findViewById<Button>(R.id.buttonSettings)
        val countdownText = view.findViewById<TextView>(R.id.textCountdown)

        if (promptMode == Mode.DISCONNECT) {
            titleText.setText(R.string.disconnect_prompt_title)
            messageText.setText(R.string.disconnect_prompt_message)
        } else {
            titleText.setText(R.string.prompt_title)
            messageText.setText(R.string.prompt_message)
        }

        settingsButton.setOnClickListener {
            if (closing) return@setOnClickListener
            closing = true
            countDownTimer?.cancel()
            removeOverlay()
            startActivity(
                HomeActivity.settingsIntent(
                    context = this,
                    returnToPrompt = true
                )
            )
            finish()
        }

        yesButton.setOnClickListener {
            if (closing) return@setOnClickListener
            closing = true
            countDownTimer?.cancel()
            removeOverlay()
            handlePositiveChoice()
        }

        noButton.setOnClickListener {
            if (closing) return@setOnClickListener
            closing = true
            finishPrompt(removeTask = true)
        }

        val horizontalMargin = dpToPx(24)
        val preferredWidth = dpToPx(360)
        val availableWidth =
            (resources.displayMetrics.widthPixels - horizontalMargin).coerceAtLeast(dpToPx(270))

        val params = WindowManager.LayoutParams(
            minOf(preferredWidth, availableWidth),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            windowAnimations = android.R.style.Animation_Dialog
        }

        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager?.addView(view, params)
            overlayView = view
            startAutoClose(countdownText)
        } catch (error: Exception) {
            Log.e(TAG, "Khong the them cua so overlay.", error)
            Toast.makeText(this, R.string.prompt_show_failed, Toast.LENGTH_LONG).show()
            finishPrompt(removeTask = true)
        }
    }

    private fun handlePositiveChoice() {
        when (promptMode) {
            Mode.CONNECT -> handleConnectChoice()
            Mode.DISCONNECT -> handleDisconnectChoice()
        }
    }

    private fun handleConnectChoice() {
        if (!AppPreferences.isAutoSelectEnabled(this)) {
            CastSettingsLauncher.open(this)
            finishPrompt(removeTask = true)
            return
        }

        if (AccessibilityHelper.isHudServiceEnabled(this)) {
            CastSettingsLauncher.openAndStartConnect(this, silent = false)
            finishPrompt(removeTask = true)
        } else {
            AppPreferences.setPendingOperation(this, AutoConnectSession.Mode.CONNECT)
            openAccessibilitySetup()
        }
    }

    private fun handleDisconnectChoice() {
        if (AccessibilityHelper.isHudServiceEnabled(this)) {
            CastSettingsLauncher.openAndStartDisconnect(this, connectedDisplayName)
            finishPrompt(removeTask = true)
        } else {
            AppPreferences.setPendingOperation(this, AutoConnectSession.Mode.DISCONNECT)
            openAccessibilitySetup()
        }
    }

    private fun openAccessibilitySetup() {
        startActivity(
            HomeActivity.settingsIntent(
                context = this,
                returnToPrompt = true,
                showAccessibilitySetup = true
            )
        )
        finish()
    }

    private fun startAutoClose(countdownText: TextView) {
        val seconds = AppPreferences.getAutoCloseSeconds(this)
        if (seconds <= 0) {
            countdownText.text = getString(R.string.no_auto_close)
            return
        }

        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(seconds * 1_000L, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val remaining = ((millisUntilFinished + 999L) / 1_000L).toInt()
                countdownText.text = getString(R.string.close_after_seconds, remaining)
            }

            override fun onFinish() {
                if (!closing) {
                    closing = true
                    finishPrompt(removeTask = true)
                }
            }
        }.start()
    }

    private fun dpToPx(dp: Int): Int =
        (dp * resources.displayMetrics.density).toInt()

    private fun removeOverlay() {
        val view = overlayView ?: return
        overlayView = null
        try {
            windowManager?.removeViewImmediate(view)
        } catch (_: Exception) {
            // Cua so co the da duoc he thong thu hoi.
        }
    }

    private fun finishPrompt(removeTask: Boolean) {
        closing = true
        handler.removeCallbacksAndMessages(null)
        countDownTimer?.cancel()
        removeOverlay()
        if (removeTask) {
            finishAndRemoveTask()
        } else {
            finish()
        }
    }

    enum class Source {
        BOOT,
        MANUAL
    }

    private enum class Mode {
        CONNECT,
        DISCONNECT
    }

    companion object {
        private const val TAG = "AutoCastPrompt"
        private const val EXTRA_SOURCE = "source"
        private const val EXTRA_APPLY_CONFIGURED_DELAY = "apply_configured_delay"

        fun createIntent(
            context: Context,
            source: Source,
            applyConfiguredDelay: Boolean
        ): Intent {
            return Intent(context, PromptActivity::class.java).apply {
                putExtra(EXTRA_SOURCE, source.name)
                putExtra(EXTRA_APPLY_CONFIGURED_DELAY, applyConfiguredDelay)
            }
        }
    }
}
