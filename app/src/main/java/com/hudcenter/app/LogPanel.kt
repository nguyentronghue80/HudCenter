package com.hudcenter.app

import android.graphics.Color
import android.view.View
import android.widget.TextView
import com.example.autocast.DiagnosticExporter
import com.example.autocast.R
import com.example.gpsspeedoverlay.SpeedPanel
import com.hudswitch.test.Hud

/** Moi nhat ky o mot cho, de chup anh hoac gui di khi can tim loi. */
class LogPanel(host: HomeActivity) : Panel(host) {
    private lateinit var steps: TextView
    private lateinit var boots: TextView
    private lateinit var speed: TextView
    private lateinit var display: TextView

    override fun createView(): View = Page(host).apply {
        heading("Các bước từ lúc box khởi động")
        steps = log()
        heading("Nhật ký khởi động (chụp ảnh phần này nếu box khởi động lại)")
        boots = log()
        heading("Vòng tốc độ")
        speed = log()
        heading("Hiển thị")
        display = log()
        val card = host.layoutInflater.inflate(R.layout.panel_diagnostic, root, false)
        root.addView(card)
        DiagnosticExporter.bind(host, card)
    }.view

    override fun onShow() {
        steps.text = Coordinator.timeline().joinToString("\n").ifEmpty { "Chưa có" }
        boots.text = BootGuard.history(host).take(10).joinToString("\n").ifEmpty { "Chưa có" }
        speed.text = SpeedPanel.bootStatus(host)
        display.text = Hud.get(host).logText().trim().ifEmpty { "Chưa có" }
    }

    private fun Page.log() = text("", 14, Color.LTGRAY).apply { setTextIsSelectable(true) }
}
