package com.hudcenter.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.autocast.AccessibilityHelper
import com.example.autocast.AppPreferences
import com.example.autocast.AutoConnectSession
import com.example.autocast.CastSettingsLauncher
import com.example.autocast.ConnectionPanel
import com.example.autocast.ConnectionStateDetector
import com.example.autocast.PromptActivity
import com.example.autocast.R
import com.example.gpsspeedoverlay.SpeedPanel
import com.hudswitch.test.DisplayPanel

/** Man hinh duy nhat cua app: noi dung ben trai, danh sach muc ben phai. */
class HomeActivity : AppCompatActivity() {

    private class Tab(val id: String, val title: String, val panel: Panel) {
        var view: View? = null
        lateinit var button: Button
    }

    lateinit var permissions: Permissions
        private set
    private lateinit var tabs: List<Tab>
    private lateinit var content: FrameLayout
    private lateinit var current: Tab
    private var inFront = false
    private var movedToCar = false
    private var waitingForAccessibility = false
    private var accessibilityDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissions = Permissions(this)
        tabs = listOf(
            Tab(TAB_MAIN, "Trang chính", MainPanel(this)),
            Tab(TAB_CONNECTION, "Kết nối", ConnectionPanel(this)),
            Tab(TAB_DISPLAY, "Hiển thị", DisplayPanel(this)),
            Tab(TAB_SPEED, "Tốc độ", SpeedPanel(this)),
            Tab(TAB_WELCOME, "Lời chào", WelcomePanel(this)),
            Tab(TAB_LOG, "Nhật ký", LogPanel(this))
        )
        buildFrame()
        current = tabs.first()
        select(savedInstanceState?.getString(EXTRA_TAB) ?: intent.getStringExtra(EXTRA_TAB))
        waitingForAccessibility = savedInstanceState?.getBoolean(KEY_WAITING) ?: false

        onBackPressedDispatcher.addCallback(this) {
            when {
                intent.getBooleanExtra(EXTRA_RETURN_TO_PROMPT, false) -> {
                    intent.removeExtra(EXTRA_RETURN_TO_PROMPT)
                    openPrompt()
                }
                current.id != TAB_MAIN -> select(TAB_MAIN)
                else -> finish()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        select(intent.getStringExtra(EXTRA_TAB))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(EXTRA_TAB, current.id)
        outState.putBoolean(KEY_WAITING, waitingForAccessibility)
    }

    override fun onResume() {
        super.onResume()
        // HUD khong co cam ung: neu Android mo app tren HUD thi dua ve man hinh xe.
        @Suppress("DEPRECATION")
        if (!movedToCar && windowManager.defaultDisplay.displayId != Display.DEFAULT_DISPLAY) {
            movedToCar = true
            startActivity(
                intent(this, current.id),
                ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
            )
        }
        inFront = true
        SpeedPanel.refreshOverlay(this)
        current.panel.onShow()
        resumePendingOperation()
        if (intent.getBooleanExtra(EXTRA_ACCESSIBILITY_SETUP, false)) {
            intent.removeExtra(EXTRA_ACCESSIBILITY_SETUP)
            explainAccessibility()
        }
    }

    override fun onPause() {
        inFront = false
        current.panel.onHide()
        super.onPause()
    }

    override fun onDestroy() {
        accessibilityDialog?.dismiss()
        tabs.forEach { if (it.view != null) it.panel.onDestroy() }
        super.onDestroy()
    }

    /** Ten khong ro hoac null: giu nguyen muc dang mo. */
    fun select(id: String?) {
        val next = tabs.firstOrNull { it.id == id } ?: current
        if (next !== current && inFront) current.panel.onHide()
        val changed = next !== current
        current = next
        val shown = next.view ?: next.panel.createView().also {
            next.view = it
            content.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        tabs.forEach { tab ->
            tab.view?.visibility = if (tab.view === shown) View.VISIBLE else View.GONE
            tab.button.backgroundTintList = ColorStateList.valueOf(
                if (tab === next) Color.rgb(0, 131, 143) else Color.rgb(38, 44, 50)
            )
        }
        if (changed && inFront) next.panel.onShow()
    }

    fun openPrompt() = startActivity(
        PromptActivity.createIntent(this, PromptActivity.Source.MANUAL, applyConfiguredDelay = false)
    )

    private fun buildFrame() {
        val wide = resources.configuration.screenWidthDp >= 600
        content = FrameLayout(this)
        val menu = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        tabs.forEach { tab ->
            tab.button = Button(this).apply {
                text = tab.title
                isAllCaps = false
                textSize = 18f
                setTextColor(Color.WHITE)
                minHeight = dp(64)
                gravity = Gravity.CENTER
                setOnClickListener { select(tab.id) }
            }
            menu.addView(
                tab.button, LinearLayout.LayoutParams(if (wide) MATCH_PARENT else WRAP_CONTENT, WRAP_CONTENT)
            )
        }
        setContentView(LinearLayout(this).apply {
            fitsSystemWindows = true
            setBackgroundColor(Color.rgb(16, 20, 24))
            if (wide) {
                // Ben phai: vong toc do va nut noi mac dinh nam ben trai, se de len menu.
                addView(content, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
                addView(ScrollView(context).apply { addView(menu) }, LinearLayout.LayoutParams(dp(170), MATCH_PARENT))
            } else {
                orientation = LinearLayout.VERTICAL
                addView(HorizontalScrollView(context).apply { addView(menu) }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            }
        })
    }

    // ----- Quyen Tro nang: giai thich, mo trang cai dat, roi lam tiep viec dang cho -----

    fun explainAccessibility() {
        if (accessibilityDialog?.isShowing == true) return
        accessibilityDialog = AlertDialog.Builder(this)
            .setTitle(R.string.accessibility_required_title)
            .setMessage(getString(R.string.accessibility_required_message, AppPreferences.getPreferredHudName(this)))
            .setNegativeButton(R.string.cancel) { _, _ -> AppPreferences.clearPendingOperation(this) }
            .setOnCancelListener { AppPreferences.clearPendingOperation(this) }
            .setPositiveButton(R.string.open_accessibility_settings) { _, _ ->
                waitingForAccessibility = true
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this, R.string.cannot_open_settings, Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun resumePendingOperation() {
        val waited = waitingForAccessibility
        waitingForAccessibility = false
        val pending = AppPreferences.getPendingOperation(this) ?: return
        if (AccessibilityHelper.isHudServiceEnabled(this)) {
            AppPreferences.clearPendingOperation(this)
            when (pending) {
                AutoConnectSession.Mode.CONNECT -> CastSettingsLauncher.openAndStartConnect(this)
                AutoConnectSession.Mode.DISCONNECT -> CastSettingsLauncher.openAndStartDisconnect(
                    this, ConnectionStateDetector.detect(this).displayName
                )
            }
        } else if (waited) {
            AppPreferences.clearPendingOperation(this)
            Toast.makeText(this, R.string.accessibility_not_enabled, Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(value: Int): Int = Math.round(value * resources.displayMetrics.density)

    companion object {
        const val TAB_MAIN = "main"
        const val TAB_CONNECTION = "connection"
        const val TAB_DISPLAY = "display"
        const val TAB_SPEED = "speed"
        const val TAB_WELCOME = "welcome"
        const val TAB_LOG = "log"

        private const val EXTRA_TAB = "tab"
        private const val EXTRA_RETURN_TO_PROMPT = "return_to_prompt"
        private const val EXTRA_ACCESSIBILITY_SETUP = "show_accessibility_setup"
        private const val KEY_WAITING = "waiting_accessibility"

        @JvmStatic
        fun intent(context: Context, tab: String): Intent =
            Intent(context, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_TAB, tab)

        /** Mo tu cua so hoi ket noi; bam Back se quay lai cua so do. */
        fun settingsIntent(
            context: Context,
            returnToPrompt: Boolean = true,
            showAccessibilitySetup: Boolean = false
        ): Intent = intent(context, TAB_CONNECTION)
            .putExtra(EXTRA_RETURN_TO_PROMPT, returnToPrompt)
            .putExtra(EXTRA_ACCESSIBILITY_SETUP, showAccessibilitySetup)
    }
}
