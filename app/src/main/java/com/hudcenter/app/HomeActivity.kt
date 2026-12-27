package com.hudcenter.app

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.example.autocast.BuildConfig
import com.example.autocast.ConnectionStateDetector
import com.example.autocast.PromptActivity
import com.example.autocast.MainActivity as ConnectionActivity
import com.example.gpsspeedoverlay.MainActivity as SpeedActivity
import com.hudswitch.test.MainActivity as DisplayActivity

/** Man hinh chinh: mo ba phan Ket noi, Hien thi va Toc do. */
class HomeActivity : Activity() {

    private lateinit var root: LinearLayout
    private var movedToCar = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            setBackgroundColor(Color.rgb(16, 20, 24))
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        // HUD khong co cam ung: neu Android mo app tren HUD thi dua ve man hinh xe.
        @Suppress("DEPRECATION")
        if (!movedToCar && windowManager.defaultDisplay.displayId != Display.DEFAULT_DISPLAY) {
            movedToCar = true
            startActivity(
                Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
            )
        }
        build()
    }

    private fun build() {
        root.removeAllViews()
        text("HUD CENTER ${BuildConfig.VERSION_NAME}", 24, Color.WHITE)

        val hud = ConnectionStateDetector.detect(this)
        if (hud.connected) {
            text("Đã kết nối: ${hud.displayName ?: "HUD"}", 18, GREEN)
        } else {
            text("Chưa kết nối HUD", 18, ORANGE)
        }

        if (BootGuard.isSafeMode(this)) {
            text(
                "CHẾ ĐỘ AN TOÀN: box vừa khởi động lại nhiều lần liên tiếp, nên lần này app " +
                    "không tự nối HUD và không tự vào Extend. Bạn vẫn bấm tay được bình thường.",
                16, ORANGE
            )
        }

        val oldApps = OLD_APPS.filter { isActive(it.key) }
        if (oldApps.isNotEmpty()) {
            text(
                "App cũ vẫn đang bật và sẽ chạy trùng với HUD Center. " +
                    "Bấm từng app dưới đây rồi chọn Tắt hoặc Gỡ cài đặt.",
                16, ORANGE
            )
            oldApps.forEach { (packageName, name) ->
                button("Tắt $name cũ") {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }

        heading("Kết nối")
        button("KẾT NỐI / NGẮT HUD") { open(PromptActivity::class.java) }
        button("Cài đặt kết nối HUD và Bluetooth") {
            open(ConnectionActivity::class.java)
        }
        heading("Hiển thị")
        button("Duplicate / Extend, nút nổi, VietMap") {
            open(DisplayActivity::class.java)
        }
        heading("Tốc độ")
        button("Vòng tốc độ GPS") { open(SpeedActivity::class.java) }
        buildWelcomeSettings()
        heading("Nhật ký khởi động (chụp ảnh phần này nếu box khởi động lại)")
        text(BootGuard.history(this).take(10).joinToString("\n").ifEmpty { "Chưa có" }, 14, Color.LTGRAY)
    }

    private fun buildWelcomeSettings() {
        heading("Lời chào khi box khởi động")
        root.addView(Switch(this).apply {
            text = "Hiện lời chào"
            textSize = 18f
            setTextColor(Color.WHITE)
            minHeight = dp(60)
            isChecked = Welcome.isEnabled(this@HomeActivity)
            setOnCheckedChangeListener { _, on -> Welcome.setEnabled(this@HomeActivity, on) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        text("Tên chủ xe (để trống sẽ dùng “${Welcome.DEFAULT_OWNER}”)", 16, Color.LTGRAY)
        root.addView(EditText(this).apply {
            setText(Welcome.owner(this@HomeActivity))
            hint = Welcome.DEFAULT_OWNER
            textSize = 20f
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            filters = arrayOf(InputFilter.LengthFilter(Welcome.MAX_NAME_LENGTH))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable) =
                    Welcome.setOwner(this@HomeActivity, s.toString())
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        button("Xem thử lời chào") {
            if (!Welcome.show(this)) {
                Toast.makeText(
                    this, "Hãy cấp quyền Hiển thị trên ứng dụng khác.", Toast.LENGTH_LONG
                ).show()
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
    }

    private fun isActive(packageName: String): Boolean = try {
        packageManager.getApplicationInfo(packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun open(activity: Class<*>) = startActivity(Intent(this, activity))

    private fun heading(value: String) = text(value, 20, Color.rgb(77, 208, 225))

    private fun text(value: String, sp: Int, color: Int) {
        root.addView(TextView(this).apply {
            text = value
            textSize = sp.toFloat()
            setTextColor(color)
            setPadding(0, dp(12), 0, dp(4))
        })
    }

    private fun button(label: String, onClick: () -> Unit) {
        root.addView(Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 18f
            minHeight = dp(68)
            gravity = Gravity.CENTER
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun dp(value: Int): Int = Math.round(value * resources.displayMetrics.density)

    companion object {
        private val GREEN = Color.rgb(129, 199, 132)
        private val ORANGE = Color.rgb(255, 183, 77)
        private val OLD_APPS = linkedMapOf(
            "com.example.autocast" to "AutoCast HUD",
            "com.example.gpsspeedoverlay" to "GPS Speed Overlay",
            "com.hudswitch.test" to "HUD Switch"
        )
    }
}
