package com.hudcenter.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import com.example.autocast.AppPreferences
import com.example.autocast.BuildConfig
import com.example.autocast.ConnectionStateDetector
import com.example.gpsspeedoverlay.Prefs
import com.hudswitch.test.Hud

/** Trang chinh: trang thai, hai nut dung hang ngay, quyen con thieu va nhung gi tu chay cung box. */
class MainPanel(host: HomeActivity) : Panel(host) {
    private lateinit var page: Page
    private val handler = Handler(Looper.getMainLooper())
    private var shown: Any? = null
    private val poll = object : Runnable {
        override fun run() {
            // Chi dung lai trang khi co gi thay doi.
            if (state() != shown) build()
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun createView(): View {
        page = Page(host)
        return page.view
    }

    override fun onShow() {
        shown = null
        poll.run()
    }

    override fun onHide() = handler.removeCallbacks(poll)

    private fun state(): Any {
        val hud = ConnectionStateDetector.detect(host)
        return listOf(
            hud.connected, hud.displayName, Hud.get(host).isExtend, Hud.get(host).hudAppLabel(),
            Coordinator.timeline().lastOrNull(), host.permissions.items().map { it.granted }
        )
    }

    private fun build() = page.run {
        shown = state()
        root.removeAllViews()
        text("HUD CENTER ${BuildConfig.VERSION_NAME}", 24, Color.WHITE)

        val hud = ConnectionStateDetector.detect(host)
        if (hud.connected) text("Đã kết nối: ${hud.displayName ?: "HUD"}", 18, Page.GREEN)
        else text("Chưa kết nối HUD", 18, Page.ORANGE)
        Coordinator.timeline().lastOrNull()?.let { text("Việc gần nhất: $it", 14, Color.LTGRAY) }

        if (BootGuard.isSafeMode(host)) {
            text(
                "CHẾ ĐỘ AN TOÀN: box vừa khởi động lại nhiều lần liên tiếp, nên lần này app " +
                    "không tự nối HUD và không tự vào Extend. Bạn vẫn bấm tay được bình thường.",
                16, Page.ORANGE
            )
        }
        warnOldApps()

        button(if (hud.connected) "NGẮT HUD" else "KẾT NỐI HUD") { host.openPrompt() }
        val display = Hud.get(host)
        button(
            if (display.isExtend) "Đang EXTEND · bấm để về DUPLICATE"
            else "Đang DUPLICATE · bấm để EXTEND" + (display.hudAppLabel()?.let { " ($it)" } ?: "")
        ) { display.toggle(host) }

        if (display.isExtend) button("Home trên xe") { display.homeOnCar() }

        val missing = host.permissions.items().filterNot { it.granted }
        heading("Quyền")
        if (missing.isEmpty()) {
            text("Đã đủ quyền", 16, Page.GREEN)
        } else {
            text("Còn thiếu ${missing.size} quyền. Bấm từng dòng để cấp:", 16, Page.ORANGE)
            missing.forEach { button("${it.name}\n(${it.why})", it.request) }
        }
        if (host.permissions.isBatteryOptimized()) {
            button("Nên làm: cho phép chạy nền không giới hạn pin") { host.permissions.openBattery() }
        }

        heading("Tự chạy khi box khởi động")
        switch("Hiện lời chào", Welcome.isEnabled(host)) { Welcome.setEnabled(host, it) }
        switch("Nối HUD và Bluetooth", AppPreferences.isAutoStartEnabled(host)) {
            AppPreferences.setAutoStartEnabled(host, it)
        }
        switch("Nút nổi Duplicate / Extend", display.isAutoStart) { display.isAutoStart = it }
        switch("Vòng tốc độ GPS", Prefs.isAutoStart(host)) { Prefs.setAutoStart(host, it) }
    }

    private fun warnOldApps() {
        val active = OLD_APPS.filter { isActive(it.key) }
        if (active.isEmpty()) return
        page.text(
            "App cũ vẫn đang bật và sẽ chạy trùng với HUD Center. " +
                "Bấm từng app dưới đây rồi chọn Tắt hoặc Gỡ cài đặt.",
            16, Page.ORANGE
        )
        active.forEach { (packageName, name) ->
            page.button("Tắt $name cũ") {
                host.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                )
            }
        }
    }

    private fun isActive(packageName: String): Boolean = try {
        host.packageManager.getApplicationInfo(packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        const val POLL_MS = 1_500L
        val OLD_APPS = linkedMapOf(
            "com.example.autocast" to "AutoCast HUD",
            "com.example.gpsspeedoverlay" to "GPS Speed Overlay",
            "com.hudswitch.test" to "HUD Switch"
        )
    }
}
